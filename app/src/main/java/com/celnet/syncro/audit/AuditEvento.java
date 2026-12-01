package com.celnet.syncro.audit;

import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Un evento de auditoría en construcción. Se crea con {@code AuditLog.evento(ctx, TIPO)},
 * se rellena encadenando métodos y se guarda con {@link #registrar()}.
 *
 * <pre>
 * AuditLog.evento(this, AuditTipo.PASSWORD_CHANGE)
 *         .descripcion("Cambio de contraseña de lectura")
 *         .contador(serie, "DLMS")
 *         .detalle("tipo_contrasena", "LECTURA")
 *         .detalle("contrasena_modificada", true)
 *         .registrar();
 * </pre>
 */
public final class AuditEvento {

    public enum Categoria { AUTENTICACION, COMUNICACION, CONFIGURACION, LECTURA, CONTROL, EXPORTACION, SISTEMA, GENERAL }
    public enum Nivel { INFO, WARN, ERROR }
    public enum Resultado { SUCCESS, FAILURE, PARTIAL }

    private static final int MAX_TEXTO = 300;

    private final AuditLog log;
    final AuditTipo tipo;
    final Date fecha = new Date();
    Categoria categoria;
    Nivel nivel;
    Resultado resultado = Resultado.SUCCESS;
    String descripcion = "";
    String recTipo, recId, recNombre, recProtocolo;
    String errCodigo, errMensaje;
    final Map<String, Object> detalles = new LinkedHashMap<>();

    AuditEvento(AuditLog log, AuditTipo tipo) {
        this.log = log;
        this.tipo = tipo;
    }

    public AuditEvento descripcion(String d) { this.descripcion = recortar(d); return this; }
    public AuditEvento categoria(Categoria c) { this.categoria = c; return this; }
    public AuditEvento nivel(Nivel n) { this.nivel = n; return this; }
    public AuditEvento resultado(Resultado r) { if (r != null) this.resultado = r; return this; }

    /** Marca el evento como fallido, con un código corto y un mensaje breve (nunca una traza). */
    public AuditEvento fallo(String codigo, String mensaje) {
        this.resultado = Resultado.FAILURE;
        this.errCodigo = codigo;
        this.errMensaje = recortar(mensaje);
        return this;
    }

    /** Marca el evento como parcial (parte de la operación salió bien y parte no). */
    public AuditEvento parcial(String codigo, String mensaje) {
        this.resultado = Resultado.PARTIAL;
        this.errCodigo = codigo;
        this.errMensaje = recortar(mensaje);
        return this;
    }

    public AuditEvento recurso(String tipo, String id, String nombre, String protocolo) {
        this.recTipo = tipo; this.recId = id; this.recNombre = nombre; this.recProtocolo = protocolo;
        return this;
    }

    /** Recurso de tipo CONTADOR identificado por su número de serie. */
    public AuditEvento contador(String serie, String protocolo) {
        if (serie == null || serie.trim().isEmpty()) return this;
        return recurso("CONTADOR", serie.trim(), null, protocolo);
    }

    public AuditEvento detalle(String clave, String valor) { return poner(clave, valor == null ? null : recortar(valor)); }
    public AuditEvento detalle(String clave, boolean valor) { return poner(clave, valor); }
    public AuditEvento detalle(String clave, long valor) { return poner(clave, valor); }
    public AuditEvento detalle(String clave, double valor) { return poner(clave, valor); }

    /** Guarda el evento en el registro (asíncrono, nunca lanza). */
    public void registrar() {
        log.escribir(this);
    }

    // ------------------------------------------------------------ interno

    private AuditEvento poner(String clave, Object valor) {
        if (clave == null || clave.isEmpty()) return this;
        // Red de seguridad: nunca se guarda el valor de nada que parezca una credencial.
        if (!(valor instanceof Boolean) && pareceSecreto(clave)) return this;
        detalles.put(clave, valor);
        return this;
    }

    static boolean pareceSecreto(String clave) {
        String k = clave.toLowerCase(Locale.ROOT);
        return k.contains("pass") || k.contains("clave") || k.contains("contrase")
                || k.contains("secret") || k.contains("token") || k.contains("pwd");
    }

    private static String recortar(String s) {
        if (s == null) return "";
        s = s.replace('\n', ' ').replace('\r', ' ').trim();
        return s.length() > MAX_TEXTO ? s.substring(0, MAX_TEXTO) : s;
    }
}