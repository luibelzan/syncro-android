package com.celnet.syncro.audit;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.firestore.WriteBatch;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Sube a Firestore lo que AuditLog ha escrito en local y todavía no se ha enviado.
 *
 * <b>Qué se sube</b>: cada línea de los ficheros {@code auditoria/audit_AAAA-MM-DD.jsonl}.
 * <pre>
 *   S → auditoria_sesiones/{sesion}                       (cabecera de la sesión)
 *   P → auditoria_sesiones/{sesion}  campo "sonda"
 *   F → auditoria_sesiones/{sesion}  campos "fin" y "motivo_fin"
 *   E → auditoria_sesiones/{sesion}/eventos/{evt-000001}  (un documento por evento)
 * </pre>
 * Cada evento lleva además {@code json} (el texto exacto que se firmó con la cadena de hashes) y
 * {@code sesion}, para poder verificar la cadena en el servidor.
 *
 * <b>Sin duplicados</b>: los ids de documento son fijos, así que reenviar una línea escribe lo
 * mismo en el mismo sitio. Además se recuerda, por fichero, hasta qué byte está ya confirmado.
 * Solo se envían líneas completas (acabadas en salto de línea); una a medio escribir espera.
 *
 * <b>Si falla</b> (sin red, permisos…) se lanza la excepción, el avance no se guarda y WorkManager
 * reintenta más tarde. Los registros nunca se borran antes de confirmarse.
 */
final class AuditUploader {

    private static final String PREFS = "audit_sync";
    private static final String COLECCION = "auditoria_sesiones";
    private static final String SUBCOLECCION = "eventos";

    private static final int MAX_LINEAS_LOTE = 200;        // Firestore admite 500 operaciones por lote
    private static final int MAX_BYTES_LECTURA = 512 * 1024;
    private static final long ESPERA_COMMIT_S = 60;
    private static final long ESPERA_LOGIN_S = 30;

    /** Un fichero ya subido por completo se borra del dispositivo pasado este tiempo sin cambios. */
    private static final long RETENCION_MS = 30L * 24 * 60 * 60 * 1000;

    private static final Object CERROJO = new Object();

    private final Context app;
    private final SharedPreferences prefs;

    AuditUploader(Context contexto) {
        this.app = contexto.getApplicationContext();
        this.prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    void subirPendiente() throws Exception {
        synchronized (CERROJO) { // la petición puntual y la periódica no deben solaparse
            File[] ficheros = AuditLog.get(app).ficheros();
            boolean hayPendiente = false;
            for (File f : ficheros) {
                if (f.length() > prefs.getLong(f.getName(), 0L)) {
                    hayPendiente = true;
                    break;
                }
            }
            if (hayPendiente) {
                autenticar();
                FirebaseFirestore db = FirebaseFirestore.getInstance();
                for (File f : ficheros) {
                    subirFichero(db, f);
                }
            }
            depurar(ficheros);
        }
    }

    // ------------------------------------------------------------ interno

    /** Sesión anónima de Firebase Auth: las reglas de Firestore exigen estar autenticado. */
    private static void autenticar() throws Exception {
        FirebaseAuth auth = FirebaseAuth.getInstance();
        if (auth.getCurrentUser() == null) {
            Tasks.await(auth.signInAnonymously(), ESPERA_LOGIN_S, TimeUnit.SECONDS);
        }
    }

    private void subirFichero(FirebaseFirestore db, File f) throws Exception {
        long desde = prefs.getLong(f.getName(), 0L);
        if (desde > f.length()) desde = 0L; // fichero distinto al esperado: se reenvía (es idempotente)
        while (true) {
            Lote lote = leerLote(f, desde);
            if (lote.consumidos == 0) break; // nada completo pendiente
            WriteBatch lotefs = db.batch();
            int escrituras = 0;
            for (String linea : lote.lineas) {
                escrituras += anadir(db, lotefs, linea);
            }
            if (escrituras > 0) {
                Tasks.await(lotefs.commit(), ESPERA_COMMIT_S, TimeUnit.SECONDS);
            }
            desde += lote.consumidos;
            prefs.edit().putLong(f.getName(), desde).apply();
        }
    }

    private static final class Lote {
        final List<String> lineas = new ArrayList<>();
        long consumidos; // bytes hasta el final de la última línea completa leída
    }

    private static Lote leerLote(File f, long desde) throws IOException {
        Lote lote = new Lote();
        long restante = f.length() - desde;
        if (restante <= 0) return lote;
        byte[] buf = new byte[(int) Math.min(restante, MAX_BYTES_LECTURA)];
        try (RandomAccessFile raf = new RandomAccessFile(f, "r")) {
            raf.seek(desde);
            raf.readFully(buf);
        }
        int inicio = 0;
        for (int i = 0; i < buf.length && lote.lineas.size() < MAX_LINEAS_LOTE; i++) {
            if (buf[i] == '\n') {
                if (i > inicio) {
                    lote.lineas.add(new String(buf, inicio, i - inicio, StandardCharsets.UTF_8));
                }
                inicio = i + 1;
                lote.consumidos = inicio;
            }
        }
        return lote;
    }

    /**
     * Añade al lote la escritura de una línea del registro.
     * Formato fijo (igual que AuditLog.leer): {"t":"X","s":"<uuid>","d":<json>}
     * Las líneas cortadas o desconocidas se saltan.
     *
     * @return número de escrituras añadidas (0 o 1)
     */
    private static int anadir(FirebaseFirestore db, WriteBatch lote, String l) {
        if (l.length() < 50 || !l.startsWith("{\"t\":\"") || !l.endsWith("}")) return 0;
        char t = l.charAt(6);
        int ini = l.indexOf("\"s\":\"");
        int d = l.indexOf("\",\"d\":", ini);
        if (ini != 9 || d < 0) return 0;
        String sid = l.substring(ini + 5, d);
        String datos = l.substring(d + 6, l.length() - 1);
        DocumentReference sesion = db.collection(COLECCION).document(sid);
        try {
            Map<String, Object> m = objeto(datos);
            if (m == null) return 0;
            switch (t) {
                case 'S':
                case 'F':
                    lote.set(sesion, m, SetOptions.merge());
                    return 1;
                case 'P':
                    lote.set(sesion, Collections.<String, Object>singletonMap("sonda", m),
                            SetOptions.merge());
                    return 1;
                case 'E': {
                    Object id = m.get("id");
                    if (!(id instanceof String)) return 0;
                    m.put("json", datos);
                    m.put("sesion", sid);
                    lote.set(sesion.collection(SUBCOLECCION).document((String) id), m);
                    return 1;
                }
                default:
                    return 0;
            }
        } catch (JSONException e) {
            return 0;
        }
    }

    /** Objeto JSON a Map para Firestore; null si el texto es "null". */
    private static Map<String, Object> objeto(String json) throws JSONException {
        if (json.equals("null")) return null;
        return aMapa(new JSONObject(json));
    }

    private static Map<String, Object> aMapa(JSONObject o) throws JSONException {
        Map<String, Object> m = new LinkedHashMap<>();
        Iterator<String> claves = o.keys();
        while (claves.hasNext()) {
            String k = claves.next();
            m.put(k, aJava(o.get(k)));
        }
        return m;
    }

    private static Object aJava(Object v) throws JSONException {
        if (v == null || v == JSONObject.NULL) return null;
        if (v instanceof JSONObject) return aMapa((JSONObject) v);
        if (v instanceof JSONArray) {
            JSONArray a = (JSONArray) v;
            List<Object> lista = new ArrayList<>(a.length());
            for (int i = 0; i < a.length(); i++) lista.add(aJava(a.get(i)));
            return lista;
        }
        return v;
    }

    /** Borra los ficheros ya subidos del todo y sin cambios desde hace {@link #RETENCION_MS}. */
    private void depurar(File[] ficheros) {
        long limite = System.currentTimeMillis() - RETENCION_MS;
        for (File f : ficheros) {
            boolean subido = prefs.getLong(f.getName(), 0L) >= f.length();
            if (subido && f.lastModified() < limite && f.delete()) {
                prefs.edit().remove(f.getName()).apply();
            }
        }
    }
}