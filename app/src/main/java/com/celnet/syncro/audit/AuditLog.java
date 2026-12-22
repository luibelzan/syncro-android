package com.celnet.syncro.audit;

import android.content.Context;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Registro de auditoría v2 (formato "1.0").
 *
 * <b>Almacenamiento</b>: un fichero JSON Lines por día ({@code auditoria/audit_AAAA-MM-DD.jsonl}),
 * una línea por registro, siempre añadiendo al final (si la app se cierra a mitad solo se
 * pierde una línea, nunca el fichero). Cada línea es {@code {"t":T,"s":sesion,"d":{...}}} con
 * T = S (cabecera de sesión), P (sonda usada), E (evento) o F (fin de sesión).
 *
 * <b>Exportación</b> ({@link #exportar(File)}): un array de documentos con la forma acordada:
 * <pre>
 * {"version":"1.0",
 *  "sesion":{"id":..,"usuario":{"id","nombre","rol"},"inicio":..,"fin":..,"motivo_fin":..,
 *            "aplicacion":"Syncro","version_aplicacion":..,"instalacion":..,
 *            "dispositivo":{..},"sonda":{"nombre","mac"}},
 *  "eventos":[{"id":"evt-000001","timestamp":..,"tipo":..,"categoria":..,"nivel":..,
 *              "resultado":..,"descripcion":..,"recurso":{..},"error":{..},"detalles":{..},
 *              "hash_anterior":..,"hash":..}]}
 * </pre>
 * Los eventos de cada sesión forman una cadena SHA-256 (hash_anterior/hash) para detectar
 * modificaciones o borrados intermedios ({@link #verificarCadena(File)}).
 *
 * Registrar nunca lanza excepciones ni bloquea al llamante.
 */
public final class AuditLog {

    public static final String VERSION_FORMATO = "1.0";

    private static final String DIR = "auditoria";
    private static final String HASH_INICIAL = "0000000000000000000000000000000000000000000000000000000000000000";

    private static volatile AuditLog instancia;

    public static AuditLog get(Context contexto) {
        if (instancia == null) {
            synchronized (AuditLog.class) {
                if (instancia == null) {
                    Context app = contexto.getApplicationContext();
                    AuditLog nueva = new AuditLog(new File(app.getFilesDir(), DIR), AuditMeta.deContexto(app));
                    nueva.appCtx = app;
                    instancia = nueva;
                }
            }
        }
        return instancia;
    }

    /** Solo para pruebas fuera de Android. */
    public static AuditLog paraDirectorio(File dir) {
        return new AuditLog(dir, AuditMeta.porDefecto());
    }

    // -------------------------------------------------------------- atajos

    /** Empieza un evento tipado. Ver {@link AuditEvento}. */
    public static AuditEvento evento(Context contexto, AuditTipo tipo) {
        return get(contexto).evento(tipo);
    }

    public AuditEvento evento(AuditTipo tipo) {
        return new AuditEvento(this, tipo);
    }

    /** Compatibilidad: texto libre sobre un contador. Se guarda como LEGACY_ACTION. */
    public static void log(Context contexto, String accion, String contador) {
        get(contexto).registrar(accion, contador);
    }

    /** Compatibilidad: texto libre. Se guarda como LEGACY_ACTION. */
    public static void log(Context contexto, String accion) {
        get(contexto).registrar(accion);
    }

    // ------------------------------------------------------------- estado

    private final File dir;
    private final AuditMeta meta;
    private volatile Context appCtx; // para avisar a la subida (AuditSync); null en pruebas fuera de Android
    private final ExecutorService io = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "audit-log");
        t.setDaemon(true);
        return t;
    });

    // Solo se tocan desde el hilo "io".
    private File ficheroSesion;
    private String sesionId;
    private int contadorEventos;
    private String ultimoHash;
    private String sondaNombre, sondaMac; // última sonda anotada (se reaplica si hay que reabrir)

    private AuditLog(File dir, AuditMeta meta) {
        this.dir = dir;
        this.meta = meta;
    }

    // ----------------------------------------------------------------- API

    /** Compatibilidad: abre sesión solo con el nombre (id = nombre, sin rol). */
    public void iniciarSesion(String usuario) {
        iniciarSesion(usuario, usuario, null);
    }

    /** Abre una sesión nueva para el usuario que acaba de iniciar sesión. */
    public void iniciarSesion(final String usuarioId, final String usuarioNombre, final String rol) {
        final Date ahora = new Date();
        io.execute(() -> {
            try {
                if (sesionId != null) cerrarEnIo(new Date(), "NUEVA_SESION");
                sondaNombre = null; // la sonda se elige después del login: cada sesión empieza sin ella
                sondaMac = null;
                abrirSesionEnIo(usuarioId, usuarioNombre, rol, ahora, true);
                escribirEventoEnIo(new AuditEvento(this, AuditTipo.AUTH_LOGIN)
                        .descripcion("Inicio de sesión"), ahora);
            } catch (Exception e) {
                sesionId = null;
            }
        });
    }

    public void cerrarSesion() {
        cerrarSesion("LOGOUT");
    }

    /** @param motivo LOGOUT, TIMEOUT, APP_CERRADA… */
    public void cerrarSesion(final String motivo) {
        final Date ahora = new Date();
        io.execute(() -> {
            try {
                if (sesionId == null) return;
                escribirEventoEnIo(new AuditEvento(this, AuditTipo.AUTH_LOGOUT)
                        .descripcion("Cierre de sesión"), ahora);
                cerrarEnIo(ahora, motivo);
            } catch (Exception ignorada) { }
        });
    }

    /**
     * Anota la sonda usada en la sesión actual. Si se usan varias en una sesión, la sesión
     * queda con la última (cada conexión además lleva su recurso en el evento). Con nombre
     * null (conexión TCP) se limpia.
     */
    public void registrarSonda(final String nombre, final String mac) {
        io.execute(() -> {
            try {
                sondaNombre = nombre;
                sondaMac = mac;
                if (sesionId == null) return;
                anadir(ficheroSesion, linea("P", sesionId, sondaJson(nombre, mac)));
            } catch (Exception ignorada) { }
        });
    }

    /** Compatibilidad: texto libre en la sesión actual. */
    public void registrar(String accion) {
        registrar(accion, null);
    }

    /** Compatibilidad: texto libre sobre un contador. */
    public void registrar(String accion, String contador) {
        String a = accion == null ? "" : accion;
        AuditEvento e = new AuditEvento(this, AuditTipo.LEGACY_ACTION).descripcion(a);
        if (a.startsWith("SIN EXITO") || a.startsWith("ERROR")) e.resultado(AuditEvento.Resultado.FAILURE);
        else if (a.startsWith("PARCIAL")) e.resultado(AuditEvento.Resultado.PARTIAL);
        e.contador(contador, null);
        escribir(e);
    }

    /** Un acceso fallido o rechazado (no hay sesión): se guarda como sesión de un solo evento. */
    public void registrarSinSesion(final String usuario, final String accion) {
        final Date ahora = new Date();
        io.execute(() -> {
            try {
                String sidAnterior = sesionId;
                File fAnterior = ficheroSesion;
                int cAnterior = contadorEventos;
                String hAnterior = ultimoHash;
                sesionId = null;

                abrirSesionEnIo(null, usuario, null, ahora, false);
                escribirEventoEnIo(new AuditEvento(this, AuditTipo.AUTH_LOGIN_FAILED)
                        .descripcion(accion).fallo("AUTH_DENIED", accion), ahora);
                cerrarEnIo(ahora, "SIN_SESION");

                // Si había una sesión abierta (no debería) se retoma.
                sesionId = sidAnterior;
                ficheroSesion = fAnterior;
                contadorEventos = cAnterior;
                ultimoHash = hAnterior;
            } catch (Exception ignorada) { }
        });
    }

    /** Ficheros de registro, del más antiguo al más reciente. */
    public File[] ficheros() {
        File[] f = dir.listFiles((d, n) -> n.startsWith("audit_") && n.endsWith(".jsonl"));
        if (f == null) return new File[0];
        Arrays.sort(f);
        return f;
    }

    /** Espera a que se escriba lo pendiente (pruebas y cierre ordenado). */
    public void esperar() throws Exception {
        io.submit(() -> { }).get();
    }

    // ---------------------------------------------------------- escritura

    void escribir(final AuditEvento e) {
        io.execute(() -> {
            try {
                if (sesionId == null) return; // sin sesión no hay a quién atribuirlo
                escribirEventoEnIo(e, e.fecha);
            } catch (Exception ignorada) { }
        });
    }

    private void abrirSesionEnIo(String usuarioId, String usuarioNombre, String rol, Date ahora,
                                 boolean conSonda) throws IOException {
        sesionId = UUID.randomUUID().toString();
        contadorEventos = 0;
        ultimoHash = HASH_INICIAL;
        ficheroSesion = new File(dir, "audit_" + formato("yyyy-MM-dd", ahora) + ".jsonl");

        StringBuilder d = new StringBuilder("{");
        campo(d, "id", sesionId).append(',');
        d.append("\"usuario\":{");
        campo(d, "id", usuarioId).append(',');
        campo(d, "nombre", usuarioNombre).append(',');
        campo(d, "rol", rol).append("},");
        campo(d, "inicio", iso(ahora)).append(',');
        campo(d, "aplicacion", meta.aplicacion).append(',');
        campo(d, "version_aplicacion", meta.version).append(',');
        campo(d, "instalacion", meta.instalacion).append(',');
        d.append("\"dispositivo\":{");
        campo(d, "fabricante", meta.fabricante).append(',');
        campo(d, "modelo", meta.modelo).append(',');
        campo(d, "android", meta.android).append("}}");
        anadir(ficheroSesion, linea("S", sesionId, d.toString()));

        if (conSonda && (sondaNombre != null || sondaMac != null)) {
            anadir(ficheroSesion, linea("P", sesionId, sondaJson(sondaNombre, sondaMac)));
        }
    }

    private void cerrarEnIo(Date ahora, String motivo) throws IOException {
        StringBuilder d = new StringBuilder("{");
        campo(d, "fin", iso(ahora)).append(',');
        campo(d, "motivo_fin", motivo).append('}');
        anadir(ficheroSesion, linea("F", sesionId, d.toString()));
        sesionId = null;
        if (appCtx != null) AuditSync.solicitar(appCtx); // sesión completa: pedir la subida
    }

    private void escribirEventoEnIo(AuditEvento e, Date fecha) throws IOException {
        contadorEventos++;
        AuditEvento.Categoria cat = e.categoria != null ? e.categoria : e.tipo.categoria;
        AuditEvento.Nivel nivel = e.nivel;
        if (nivel == null) {
            nivel = e.tipo.nivel;
            if (e.resultado == AuditEvento.Resultado.FAILURE && nivel.ordinal() < AuditEvento.Nivel.ERROR.ordinal()
                    && e.tipo != AuditTipo.AUTH_LOGIN_FAILED) {
                nivel = AuditEvento.Nivel.ERROR;
            } else if (e.resultado == AuditEvento.Resultado.PARTIAL && nivel.ordinal() < AuditEvento.Nivel.WARN.ordinal()) {
                nivel = AuditEvento.Nivel.WARN;
            }
        }

        StringBuilder b = new StringBuilder("{");
        campo(b, "id", String.format(Locale.ROOT, "evt-%06d", contadorEventos)).append(',');
        campo(b, "timestamp", iso(fecha)).append(',');
        campo(b, "tipo", e.tipo.name()).append(',');
        campo(b, "categoria", cat.name()).append(',');
        campo(b, "nivel", nivel.name()).append(',');
        campo(b, "resultado", e.resultado.name()).append(',');
        campo(b, "descripcion", e.descripcion);

        if (e.recTipo != null) {
            b.append(",\"recurso\":{");
            campo(b, "tipo", e.recTipo).append(',');
            campo(b, "id", e.recId).append(',');
            campo(b, "nombre", e.recNombre).append(',');
            campo(b, "protocolo", e.recProtocolo).append('}');
        }
        if (e.errCodigo != null || e.errMensaje != null) {
            b.append(",\"error\":{");
            campo(b, "codigo", e.errCodigo).append(',');
            campo(b, "mensaje", e.errMensaje).append('}');
        }
        if (!e.detalles.isEmpty()) {
            b.append(",\"detalles\":{");
            boolean primero = true;
            for (Map.Entry<String, Object> en : e.detalles.entrySet()) {
                if (!primero) b.append(',');
                primero = false;
                b.append(cadena(en.getKey())).append(':').append(valor(en.getValue()));
            }
            b.append('}');
        }

        String base = b.append('}').toString();
        String hash = sha256(ultimoHash + base);
        String completo = base.substring(0, base.length() - 1)
                + ",\"hash_anterior\":\"" + ultimoHash + "\",\"hash\":\"" + hash + "\"}";
        ultimoHash = hash;
        anadir(ficheroSesion, linea("E", sesionId, completo));
    }

    private static String linea(String tipo, String sid, String d) {
        return "{\"t\":\"" + tipo + "\",\"s\":\"" + sid + "\",\"d\":" + d + "}";
    }

    private String sondaJson(String nombre, String mac) {
        if (nombre == null && mac == null) return "null";
        StringBuilder d = new StringBuilder("{");
        campo(d, "nombre", nombre).append(',');
        campo(d, "mac", mac).append('}');
        return d.toString();
    }

    private void anadir(File f, String linea) throws IOException {
        if (!dir.exists() && !dir.mkdirs()) throw new IOException("No se pudo crear " + dir);
        try (RandomAccessFile raf = new RandomAccessFile(f, "rw")) {
            long len = raf.length();
            String texto = linea + "\n";
            if (len > 0) {
                raf.seek(len - 1);
                if (raf.read() != '\n') texto = "\n" + texto; // línea anterior cortada por un cierre brusco
            }
            raf.seek(len);
            raf.write(texto.getBytes(StandardCharsets.UTF_8));
            raf.getFD().sync();
        }
    }

    // --------------------------------------------------------- exportación

    /** Convierte un fichero .jsonl del día en un array JSON de documentos (uno por sesión). */
    public String exportar(File jsonl) throws IOException {
        Map<String, Sesion> sesiones = leer(jsonl);
        StringBuilder out = new StringBuilder("[");
        boolean primera = true;
        for (Sesion s : sesiones.values()) {
            if (!primera) out.append(',');
            primera = false;
            out.append('\n').append(s.documento());
        }
        return out.append(sesiones.isEmpty() ? "]" : "\n]").toString();
    }

    /** Escribe en {@code destino} la exportación de todos los ficheros de registro. */
    public void exportarTodo(File destino) throws IOException {
        StringBuilder out = new StringBuilder("[");
        boolean primera = true;
        for (File f : ficheros()) {
            for (Sesion s : leer(f).values()) {
                if (!primera) out.append(',');
                primera = false;
                out.append('\n').append(s.documento());
            }
        }
        out.append(primera ? "]" : "\n]");
        try (java.io.FileOutputStream fos = new java.io.FileOutputStream(destino)) {
            fos.write(out.toString().getBytes(StandardCharsets.UTF_8));
            fos.getFD().sync();
        }
    }

    /** Comprueba la cadena de hashes de todas las sesiones del fichero. */
    public boolean verificarCadena(File jsonl) throws IOException {
        for (Sesion s : leer(jsonl).values()) {
            String prev = HASH_INICIAL;
            for (String ev : s.eventos) {
                int i = ev.lastIndexOf(",\"hash_anterior\":\"");
                if (i < 0) return false;
                String base = ev.substring(0, i) + "}";
                String hashAnt = ev.substring(i + 18, i + 18 + 64);
                String hash = ev.substring(ev.length() - 66, ev.length() - 2);
                if (!hashAnt.equals(prev) || !sha256(prev + base).equals(hash)) return false;
                prev = hash;
            }
        }
        return true;
    }

    private static final class Sesion {
        String cabecera;       // objeto JSON sin cerrar la llave final
        String sonda = null;
        String fin = null;
        final List<String> eventos = new ArrayList<>();

        String documento() {
            StringBuilder b = new StringBuilder();
            String cab = cabecera.substring(0, cabecera.length() - 1);
            b.append("{\"version\":\"").append(VERSION_FORMATO).append("\",\"sesion\":");
            // fin y motivo van tras "inicio" para que se lea como el resto del formato
            if (fin != null) {
                int ap = cab.indexOf(",\"aplicacion\"");
                cab = cab.substring(0, ap) + "," + fin.substring(1, fin.length() - 1) + cab.substring(ap);
            }
            b.append(cab);
            if (sonda != null && !sonda.equals("null")) b.append(",\"sonda\":").append(sonda);
            b.append("},\n \"eventos\":[");
            for (int i = 0; i < eventos.size(); i++) {
                b.append(i == 0 ? "\n  " : ",\n  ").append(eventos.get(i));
            }
            b.append(eventos.isEmpty() ? "]}" : "\n ]}");
            return b.toString();
        }
    }

    private static Map<String, Sesion> leer(File f) throws IOException {
        Map<String, Sesion> sesiones = new LinkedHashMap<>();
        if (!f.exists()) return sesiones;
        byte[] bytes = java.nio.file.Files.readAllBytes(f.toPath());
        String contenido = new String(bytes, StandardCharsets.UTF_8);
        for (String l : contenido.split("\n")) {
            // Formato fijo: {"t":"X","s":"<uuid>","d":<json>}  — las líneas cortadas se ignoran
            if (l.length() < 50 || !l.startsWith("{\"t\":\"") || !l.endsWith("}")) continue;
            char t = l.charAt(6);
            int ini = l.indexOf("\"s\":\"");
            int d = l.indexOf("\",\"d\":", ini);
            if (ini != 9 || d < 0) continue;
            String sid = l.substring(ini + 5, d);
            String datos = l.substring(d + 6, l.length() - 1);
            Sesion s = sesiones.get(sid);
            if (t == 'S') {
                if (s == null) { s = new Sesion(); sesiones.put(sid, s); }
                s.cabecera = datos;
            } else if (s != null) {
                if (t == 'E') s.eventos.add(datos);
                else if (t == 'P') s.sonda = datos;
                else if (t == 'F') s.fin = datos;
            }
        }
        return sesiones;
    }

    // -------------------------------------------------------------- JSON

    private static StringBuilder campo(StringBuilder b, String clave, String valor) {
        b.append(cadena(clave)).append(':').append(valor == null ? "null" : cadena(valor));
        return b;
    }

    private static String valor(Object v) {
        if (v == null) return "null";
        if (v instanceof Boolean) return v.toString();
        if (v instanceof Number) {
            double dv = ((Number) v).doubleValue();
            return (Double.isNaN(dv) || Double.isInfinite(dv)) ? "null" : v.toString();
        }
        return cadena(v.toString());
    }

    private static String iso(Date d) {
        String s = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.ROOT).format(d); // +0100
        return s.substring(0, s.length() - 2) + ":" + s.substring(s.length() - 2);
    }

    private static String formato(String patron, Date d) {
        return new SimpleDateFormat(patron, Locale.ROOT).format(d);
    }

    private static String sha256(String s) {
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(64);
            for (byte x : h) sb.append(String.format("%02x", x));
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Cadena JSON con comillas y escapes. */
    static String cadena(String s) {
        if (s == null) s = "";
        StringBuilder sb = new StringBuilder(s.length() + 2).append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"':  sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
            }
        }
        return sb.append('"').toString();
    }
}