package com.celnet.syncro.export;

import android.app.Activity;
import android.os.Environment;
import android.widget.Toast;

import com.celnet.syncro.IecFtpActivity;
import com.celnet.syncro.IecStgActivity;
import com.celnet.syncro.audit.AuditEvento;
import com.celnet.syncro.audit.AuditLog;
import com.celnet.syncro.audit.AuditTipo;
import com.celnet.syncro.models.UploadResult;
import com.celnet.syncro.utils.AppLogger;
import com.celnet.syncro.utils.Utils;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.Calendar;

/**
 * Exportación de informes IEC-870 a Excel: genera el .xlsx (nombre con el id del contador) en
 * Descargas/Syncro/Reports/IEC y, según la configuración STG de IEC (afterGenerate/afterSend),
 * lo envía por FTP con la configuración FTP de IEC.
 */
public final class IecExcelExport {

    public interface Generador {
        void generar(OutputStream out) throws IOException;
    }

    public interface Nombre {
        /** Nombre del fichero (con .xlsx) para el id del contador indicado. */
        String de(String contador);
    }

    private static final String[] MESES = {"Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio",
            "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre"};

    private static final String SOLO_GUARDAR = "Solo guardar para enviar al FTP mas tarde";
    private static final String DEFECTO_AFTER_GENERATE = "Guardar e intentar enviar al FTP inmediatamente";
    private static final String DEFECTO_AFTER_SEND = "Mover a la carpeta de backup del dispositivo";

    private IecExcelExport() {
    }

    /** Genera el .xlsx directamente, sin pedir datos; el nombre lleva el id del contador (cnt). */
    public static void exportar(Activity activity, String contador, Nombre nombre, Generador generador) {
        exportar(activity, contador, nombre, generador, null, -1);
    }

    /**
     * Igual que {@link #exportar(Activity, String, Nombre, Generador)}, pero indicando qué informe
     * es (p. ej. "CURVA_CARGA") y cuántos registros lleva, para anotarlo en la auditoría.
     * informe puede ser null y registros negativo si no se conocen.
     */
    public static void exportar(Activity activity, String contador, Nombre nombre, Generador generador,
                                String informe, int registros) {
        String id = contador != null && !contador.trim().isEmpty() ? contador.trim() : "Contador";
        String serie = contador != null && !contador.trim().isEmpty() ? contador.trim() : null;
        new Thread(() -> {
            String nombreArchivo = null;
            boolean generado = false;
            try {
                File carpeta = new File(Environment.getExternalStoragePublicDirectory(
                        Environment.DIRECTORY_DOWNLOADS), "Syncro/Reports/IEC");
                if (!carpeta.exists()) carpeta.mkdirs();
                File fichero = new File(carpeta, nombre.de(id));
                nombreArchivo = fichero.getName();

                try (FileOutputStream fos = new FileOutputStream(fichero)) {
                    generador.generar(fos);
                }
                generado = true;
                auditarGeneracion(activity, serie, fichero.getName(), informe, registros, null);
                String ruta = "Descargas/Syncro/Reports/IEC/" + fichero.getName();

                // Configuración STG de IEC: qué hacer al generar y tras enviar
                IecStgActivity.Config stg = IecStgActivity.cargar(activity);
                String afterGenerate = stg.afterGenerate != null ? stg.afterGenerate : DEFECTO_AFTER_GENERATE;
                String afterSend = stg.afterSend != null ? stg.afterSend : DEFECTO_AFTER_SEND;

                AppLogger.i("IecExport", "Guardado " + ruta + " | afterGenerate='" + afterGenerate
                        + "' afterSend='" + afterSend + "'");

                if (SOLO_GUARDAR.equals(afterGenerate)) {
                    AppLogger.i("IecExport", "Solo guardar: no se envía por FTP");
                    activity.runOnUiThread(() -> Toast.makeText(activity,
                            "Informe guardado para envío posterior en " + ruta,
                            Toast.LENGTH_LONG).show());
                    return;
                }

                // Subida con la configuración FTP de IEC (no la de DLMS)
                IecFtpActivity.Config ftp = IecFtpActivity.cargar(activity);
                AppLogger.i("IecExport", "Enviando por FTP IEC: protocolo='" + ftp.protocolo
                        + "' host='" + ftp.dir + "' puerto=" + ftp.port + " usuario='" + ftp.user
                        + "' carpeta='" + ftp.folder + "'");
                UploadResult res = Utils.subirArchivoSegunProtocolo(
                        activity, fichero, ftp.protocolo, IecFtpActivity.PREFS_NAME);
                AppLogger.i("IecExport", res.success ? "Envío correcto"
                        : "Envío fallido: " + res.errorMessage);
                auditarEnvio(activity, serie, fichero.getName(), ftp.protocolo,
                        res.success ? afterSend : null,
                        res.success ? null : "UPLOAD_FAILED",
                        res.success ? null : res.errorMessage);
                if (res.success) {
                    Utils.gestionarArchivoTrasEnvio(fichero, afterSend, activity);
                }
                activity.runOnUiThread(() -> Toast.makeText(activity,
                        res.success
                                ? "Informe guardado y enviado correctamente (" + fichero.getName() + ")"
                                : "Informe guardado en " + ruta + ", pero falló el envío: " + res.errorMessage,
                        Toast.LENGTH_LONG).show());
            } catch (Exception e) {
                e.printStackTrace();
                if (!generado) {
                    auditarGeneracion(activity, serie, nombreArchivo, informe, registros, e);
                } else {
                    auditarEnvio(activity, serie, nombreArchivo, null, null, "UPLOAD_ERROR",
                            e.getClass().getSimpleName() + ": " + e.getMessage());
                }
                activity.runOnUiThread(() -> Toast.makeText(activity,
                        "Error al generar el Excel: " + e.getMessage(),
                        Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    /** Formato del fichero según su extensión (para la auditoría). */
    private static String formatoDe(String archivo) {
        String n = archivo != null ? archivo.toLowerCase(java.util.Locale.ROOT) : "";
        if (n.endsWith(".json")) return "JSON";
        if (n.endsWith(".xlsx")) return "EXCEL";
        return "OTRO";
    }

    /** Registra en la auditoría la generación del fichero del informe IEC-870 (correcta o fallida). */
    private static void auditarGeneracion(Activity activity, String serie, String archivo,
                                          String informe, int registros, Exception error) {
        AuditEvento ev = AuditLog.evento(activity, AuditTipo.REPORT_EXPORT)
                .descripcion("Generación de informe (IEC-870)")
                .contador(serie, "IEC-870")
                .detalle("formato", formatoDe(archivo));
        if (archivo != null) ev.detalle("archivo", archivo);
        if (informe != null) ev.detalle("informe", informe);
        if (registros >= 0) ev.detalle("registros", registros);
        if (error != null) {
            ev.fallo("WRITE_FAILED", error.getMessage());
        }
        ev.registrar();
    }

    /**
     * Registra en la auditoría el envío por FTP del informe IEC-870. errorCodigo == null significa
     * envío correcto (entonces afterSend es la acción posterior configurada).
     */
    private static void auditarEnvio(Activity activity, String serie, String archivo,
                                     String protocolo, String afterSend,
                                     String errorCodigo, String errorMensaje) {
        AuditEvento ev = AuditLog.evento(activity, AuditTipo.REPORT_SEND)
                .descripcion("Envío de reporte por " + (protocolo != null && !protocolo.isEmpty() ? protocolo : "FTP"))
                .contador(serie, "IEC-870")
                .detalle("origen", "IEC-870");
        if (archivo != null) ev.detalle("archivo", archivo);
        if (protocolo != null && !protocolo.isEmpty()) ev.detalle("protocolo_envio", protocolo);
        if (errorCodigo != null) {
            ev.fallo(errorCodigo, errorMensaje);
        } else if (afterSend != null) {
            ev.detalle("accion_posterior", afterSend);
        }
        ev.registrar();
    }

    /** Marca de fecha y hora para los nombres de fichero, igual que en los reportes DLMS (yyyyMMddHHmmss). */
    public static String fechaActual() {
        return new java.text.SimpleDateFormat("yyyyMMddHHmmss", java.util.Locale.getDefault())
                .format(new java.util.Date());
    }

    /** Texto apto para nombre de fichero. */
    public static String limpiar(String texto) {
        return texto.replaceAll("[^A-Za-z0-9ÁÉÍÓÚáéíóúÑñÜü\\-]+", "_");
    }

    /** "Mes_Año" si las dos fechas ("yyyy/MM/dd HH:mm...") caen en el mismo mes; si no, "dd-MM-yyyy_dd-MM-yyyy". */
    public static String periodo(String desde, String hasta) {
        int[] a = ymd(desde);
        int[] b = ymd(hasta);
        if (a[0] == b[0] && a[1] == b[1]) {
            return MESES[a[1] - 1] + "_" + a[0];
        }
        return String.format(java.util.Locale.US, "%02d-%02d-%04d_%02d-%02d-%04d",
                a[2], a[1], a[0], b[2], b[1], b[0]);
    }

    /** {año, mes, día} de "yyyy/MM/dd HH:mm:ss..." un minuto antes (el fin de un periodo pertenece al anterior). */
    public static int[] fechaMenosUnMinuto(String t) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(Integer.parseInt(t.substring(0, 4)), Integer.parseInt(t.substring(5, 7)) - 1,
                Integer.parseInt(t.substring(8, 10)), Integer.parseInt(t.substring(11, 13)),
                Integer.parseInt(t.substring(14, 16)), 0);
        c.add(Calendar.MINUTE, -1);
        return new int[]{c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH)};
    }

    private static int[] ymd(String t) {
        return new int[]{Integer.parseInt(t.substring(0, 4)), Integer.parseInt(t.substring(5, 7)),
                Integer.parseInt(t.substring(8, 10))};
    }
}