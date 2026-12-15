package com.celnet.syncro.utils;

import static android.content.ContentValues.TAG;
import static gurux.dlms.objects.enums.ControlState.CONNECTED;
import static gurux.dlms.objects.enums.ControlState.DISCONNECTED;
import static gurux.dlms.objects.enums.ControlState.READY_FOR_RECONNECTION;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Environment;
import android.util.Log;
import android.widget.Toast;

import com.celnet.syncro.client.DLMSConnection;
import com.celnet.syncro.client.GXDLMSReader;
import com.celnet.syncro.client.GXDLMSSecureClient2;
import com.celnet.syncro.models.UploadResult;
import com.jcraft.jsch.Channel;
import com.jcraft.jsch.ChannelSftp;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.Session;

import org.apache.commons.net.ftp.FTP;
import org.apache.commons.net.ftp.FTPClient;
import org.apache.commons.net.ftp.FTPSClient;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;


import gurux.dlms.GXArray;
import gurux.dlms.GXDLMSAccessItem;
import gurux.dlms.GXDLMSClient;
import gurux.dlms.GXDateTime;
import gurux.dlms.GXReplyData;
import gurux.dlms.GXStructure;
import gurux.dlms.GXUInt32;
import gurux.dlms.enums.DataType;
import gurux.dlms.objects.GXDLMSCaptureObject;
import gurux.dlms.objects.GXDLMSClock;
import gurux.dlms.objects.GXDLMSData;
import gurux.dlms.objects.GXDLMSDisconnectControl;
import gurux.dlms.objects.GXDLMSObject;
import gurux.dlms.objects.GXDLMSProfileGeneric;
import gurux.dlms.objects.enums.ControlState;
import gurux.dlms.secure.GXDLMSSecureClient;

public class Utils {

    /** Fichero de preferencias de la configuración FTP de DLMS. */
    public static final String PREFS_DLMS = "ftp_config";

    /**
     * Modo de la conexión de datos en FTP/FTPS (clave "modo" de las preferencias).
     * PASIVO: el móvil abre también la conexión de datos (lo habitual, funciona tras NAT/4G).
     * ACTIVO: el servidor conecta de vuelta con el móvil (solo para servidores que lo exigen).
     */
    public static final String FTP_MODO_CLAVE = "modo";
    public static final String FTP_MODO_PASIVO = "PASIVO";
    public static final String FTP_MODO_ACTIVO = "ACTIVO";

    private static boolean ftpModoActivo(SharedPreferences prefs) {
        return FTP_MODO_ACTIVO.equals(prefs.getString(FTP_MODO_CLAVE, FTP_MODO_PASIVO));
    }

    /**
     * Sube el fichero con el protocolo ("FTP", "FTPS" o "SFTP"; otro valor = FTP) y la
     * configuración del fichero de preferencias indicado.
     */
    public static UploadResult subirArchivoSegunProtocolo(Context context, File file,
                                                          String protocolo, String prefsName) {
        if ("SFTP".equalsIgnoreCase(protocolo)) {
            return subirArchivoSFTPConDetalle(context, file, prefsName);
        } else if ("FTPS".equalsIgnoreCase(protocolo)) {
            return subirArchivoFTPSConDetalle(context, file, prefsName);
        }
        return subirArchivoFTPConDetalle(context, file, prefsName);
    }

    public static void moverABackup(File file, Context context) {

        File downloadsFolder =
                Environment.getExternalStoragePublicDirectory(
                        Environment.DIRECTORY_DOWNLOADS);

        File backupFolder =
                new File(downloadsFolder, "Syncro/Backup");

        if (!backupFolder.exists()) {
            boolean created = backupFolder.mkdirs();

            if (created) {
                AppLogger.i("Syncro", "Carpeta Backup creada correctamente");
            } else {
                AppLogger.e("Syncro", "No se pudo crear la carpeta Backup");
            }
        }

        File destino = new File(backupFolder, file.getName());

        try (
                FileInputStream in = new FileInputStream(file);
                FileOutputStream out = new FileOutputStream(destino)
        ) {

            byte[] buffer = new byte[4096];
            int length;

            while ((length = in.read(buffer)) > 0) {
                out.write(buffer, 0, length);
            }

            out.flush();

            boolean deleted = file.delete();

            if (deleted) {
                AppLogger.i("Syncro", "Archivo movido a Backup correctamente: " + file.getName());
            } else {
                AppLogger.e("Syncro", "Archivo copiado pero no se pudo eliminar el original: " + file.getName());
            }

        } catch (Exception e) {
            AppLogger.e("Syncro", "Error moviendo archivo a Backup: " + e.getMessage());
            e.printStackTrace();
        }
    }

    public static void gestionarArchivoTrasEnvio(File file, String afterSend, Context context) {

        if ("Eliminar del dispositivo".equals(afterSend)) {

            boolean deleted = file.delete();

            if (deleted) {
                AppLogger.i("Syncro", "Archivo eliminado: " + file.getName());
            } else {
                AppLogger.e("Syncro", "No se pudo eliminar: " + file.getName());
            }
        }
    }

    public static String bytesToHex(byte[] bytes) {
        if (bytes == null)
            return "null";
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02X ", b));
        }
        return sb.toString();
    }

    // =========================
    // PARSEAR FECHAS XML
    // =========================
    private static final java.time.ZoneId ZONA_CONTADOR = java.time.ZoneId.of("Europe/Madrid");

    private static final DateTimeFormatter SALIDA_FECHA =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");

    private static final DateTimeFormatter[] FORMATOS_FECHA = new DateTimeFormatter[] {
            // 2026/01/03 00:00:00.000W
            DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm:ss.SSS'W'", Locale.ENGLISH),
            // 2026/08/24 14:00:00.000S
            DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm:ss.SSS'S'", Locale.ENGLISH),
            // 2026/03/11 04:30:00
            DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm:ss", Locale.ENGLISH),
            // 4/27/26 12:00:00 AM
            DateTimeFormatter.ofPattern("M/d/yy h:mm:ss a", Locale.ENGLISH),
            // 18/5/26 0:00:00
            DateTimeFormatter.ofPattern("d/M/yy H:mm:ss", Locale.ENGLISH),
            // 2026/18/05 00:00:00.000W
            DateTimeFormatter.ofPattern("yyyy/dd/MM HH:mm:ss.SSS'W'", Locale.ENGLISH)
    };

    public static String convertirFecha(String fechaEntrada) {

        if (fechaEntrada == null || fechaEntrada.isEmpty()) {
            return "";
        }

        if (fechaEntrada.equals("FFFFFFFFFFFFFFFFFW")) {
            return fechaEntrada;
        }

        // Si la fecha ya trae la estación (W/S) se respeta tal cual.
        char ultimo = fechaEntrada.charAt(fechaEntrada.length() - 1);
        boolean traeEstacion = (ultimo == 'W' || ultimo == 'S');

        for (DateTimeFormatter formatter : FORMATOS_FECHA) {
            try {
                LocalDateTime fecha = LocalDateTime.parse(fechaEntrada, formatter);

                // Sin sufijo: se deduce de si esa fecha está en horario de verano.
                char estacion = traeEstacion
                        ? ultimo
                        : (ZONA_CONTADOR.getRules()
                        .isDaylightSavings(fecha.atZone(ZONA_CONTADOR).toInstant())
                        ? 'S' : 'W');

                return fecha.format(SALIDA_FECHA) + estacion;

            } catch (DateTimeParseException e) {
                // probar siguiente formato
            }
        }

        throw new IllegalArgumentException(
                "Formato de fecha no soportado: " + fechaEntrada);
    }

    /** 'S' si el estado del reloj del propio dato indica horario de verano activo; si no, 'W'. */
    public static char estacionDeReloj(GXDateTime dt) {
        return (dt != null
                && dt.getStatus() != null
                && dt.getStatus().contains(gurux.dlms.enums.ClockStatus.DAYLIGHT_SAVE_ACTIVE))
                ? 'S' : 'W';
    }

    /**
     * Fecha de una columna de reloj de un perfil de carga como "yyyy/MM/dd HH:mm:ss.000S|W".
     * La letra sale del estado del reloj del propio dato, sin calcularla.
     */
    public static String formatearFechaDlms(Object valor) {
        if (valor == null) return "-";
        if (!(valor instanceof GXDateTime)) return valor.toString();

        final String VACIA = "FFFFFFFFFFFFFFFFFW";
        GXDateTime dt = (GXDateTime) valor;

        java.util.Set<gurux.dlms.enums.DateTimeSkips> skips = dt.getSkip();
        if (skips != null
                && skips.contains(gurux.dlms.enums.DateTimeSkips.YEAR)
                && skips.contains(gurux.dlms.enums.DateTimeSkips.MONTH)
                && skips.contains(gurux.dlms.enums.DateTimeSkips.DAY)
                && skips.contains(gurux.dlms.enums.DateTimeSkips.HOUR)
                && skips.contains(gurux.dlms.enums.DateTimeSkips.MINUTE)
                && skips.contains(gurux.dlms.enums.DateTimeSkips.SECOND)) {
            return VACIA;
        }

        java.util.Calendar c = dt.getMeterCalendar();
        if (c == null) return VACIA;

        return String.format(java.util.Locale.US, "%04d/%02d/%02d %02d:%02d:%02d.000%c",
                c.get(java.util.Calendar.YEAR),
                c.get(java.util.Calendar.MONTH) + 1,
                c.get(java.util.Calendar.DAY_OF_MONTH),
                c.get(java.util.Calendar.HOUR_OF_DAY),
                c.get(java.util.Calendar.MINUTE),
                c.get(java.util.Calendar.SECOND),
                estacionDeReloj(dt));
    }


    // =========================
// SUBIDA SFTP
// =========================
    public static UploadResult subirArchivoSFTPConDetalle(Context context, File file) {
        return subirArchivoSFTPConDetalle(context, file, PREFS_DLMS);
    }

    /** Igual, leyendo la configuración del fichero de preferencias indicado (DLMS o IEC). */
    public static UploadResult subirArchivoSFTPConDetalle(Context context, File file, String prefsName) {

        Session session = null;
        ChannelSftp sftp = null;

        try {
            SharedPreferences prefs = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE);

            String host = prefs.getString("dir", "").trim();
            int port = Integer.parseInt(prefs.getString("port", "22"));
            String user = prefs.getString("user", "").trim();
            String pass = prefs.getString("pass", "");
            String folder = prefs.getString("folder", "/").trim();

            if (host.isEmpty() || user.isEmpty()) {
                return UploadResult.error("Host o usuario SFTP vacío");
            }

            if (port < 1 || port > 65535) {
                return UploadResult.error("Puerto SFTP no válido: " + port);
            }

            if (file == null || !file.isFile() || !file.canRead()) {
                return UploadResult.error("El archivo no existe o no se puede leer");
            }

            AppLogger.i("Utils", "SFTP: conectando a " + host + ":" + port
                    + " usuario=" + user + " carpeta=" + folder);

            JSch jsch = new JSch();

            session = jsch.getSession(user, host, port);
            session.setPassword(pass);

            Properties config = new Properties();
            config.put("StrictHostKeyChecking", "no");

            session.setConfig(config);
            session.setTimeout(15000);

            session.connect(10000);

            Channel channel = session.openChannel("sftp");
            channel.connect(10000);

            sftp = (ChannelSftp) channel;

            sftp.cd(folder);

            try (FileInputStream fis = new FileInputStream(file)) {
                sftp.put(fis, file.getName());
            }

            AppLogger.i("Utils", "SFTP: archivo subido correctamente: "
                    + file.getName());

            return UploadResult.ok();

        } catch (Exception e) {

            String msg = e.getClass().getSimpleName() + ": " + e.getMessage();

            AppLogger.e("Utils", "SFTP: error al subir "
                    + (file != null ? file.getName() : "archivo nulo")
                    + " -> " + msg);

            e.printStackTrace();

            return UploadResult.error(msg);

        } finally {

            if (sftp != null && sftp.isConnected()) {
                sftp.disconnect();
            }

            if (session != null && session.isConnected()) {
                session.disconnect();
            }
        }
    }

    public static boolean subirArchivoSFTP(Context context, File file) {
        return subirArchivoSFTPConDetalle(context, file).success;
    }



    // =========================
// SUBIDA FTP
// =========================
    public static UploadResult subirArchivoFTPConDetalle(Context context, File file) {
        return subirArchivoFTPConDetalle(context, file, PREFS_DLMS);
    }

    /** Igual, leyendo la configuración del fichero de preferencias indicado (DLMS o IEC). */
    public static UploadResult subirArchivoFTPConDetalle(Context context, File file, String prefsName) {

        FTPClient ftp = new FTPClient();

        try {
            SharedPreferences prefs =
                    context.getSharedPreferences(prefsName, Context.MODE_PRIVATE);

            String host = prefs.getString("dir", "").trim();
            int port = Integer.parseInt(prefs.getString("port", "21"));
            String user = prefs.getString("user", "").trim();
            String pass = prefs.getString("pass", "");
            String folder = prefs.getString("folder", "/folder");

            if (host.isEmpty() || user.isEmpty()) {
                return UploadResult.error("Host o usuario FTP vacío");
            }

            if (port < 1 || port > 65535) {
                return UploadResult.error("Puerto FTP no válido: " + port);
            }

            if (file == null || !file.isFile() || !file.canRead()) {
                return UploadResult.error("El archivo no existe o no se puede leer");
            }

            final boolean modoActivo = ftpModoActivo(prefs);

            AppLogger.i("Utils", "FTP: conectando a " + host + ":" + port
                    + " usuario=" + user + " carpeta=" + folder
                    + " modo=" + (modoActivo ? FTP_MODO_ACTIVO : FTP_MODO_PASIVO));

            ftp.setConnectTimeout(10000);
            ftp.setDefaultTimeout(15000);
            ftp.setDataTimeout(java.time.Duration.ofSeconds(30));

            java.io.Writer logWriter = new java.io.Writer() {

                private final StringBuilder buffer = new StringBuilder();

                @Override
                public void write(char[] cbuf, int off, int len) {
                    buffer.append(cbuf, off, len);

                    int idx;
                    while ((idx = buffer.indexOf("\n")) >= 0) {
                        String line = buffer.substring(0, idx).trim();
                        buffer.delete(0, idx + 1);

                        if (!line.isEmpty()) {
                            AppLogger.i("Utils-FTP-RAW", line);
                        }
                    }
                }

                @Override
                public void flush() {}

                @Override
                public void close() {}
            };

            ftp.addProtocolCommandListener(
                    new org.apache.commons.net.PrintCommandListener(
                            new java.io.PrintWriter(logWriter), true
                    )
            );

            ftp.connect(host, port);

            int replyCode = ftp.getReplyCode();

            AppLogger.i("Utils", "FTP: connect reply="
                    + replyCode + " " + ftp.getReplyString());

            if (!org.apache.commons.net.ftp.FTPReply.isPositiveCompletion(replyCode)) {
                return UploadResult.error(
                        "Conexión FTP rechazada: " + ftp.getReplyString()
                );
            }

            if (!ftp.login(user, pass)) {
                String msg = "Login rechazado (código "
                        + ftp.getReplyCode() + "): " + ftp.getReplyString();

                AppLogger.e("Utils", "FTP: " + msg);
                return UploadResult.error(msg);
            }

            if (modoActivo) {
                ftp.enterLocalActiveMode();
            } else {
                ftp.enterLocalPassiveMode();
            }
            ftp.setFileType(FTP.BINARY_FILE_TYPE);

            if (!ftp.changeWorkingDirectory(folder)) {
                String msg = "No se pudo acceder a la carpeta '" + folder
                        + "' (código " + ftp.getReplyCode()
                        + "): " + ftp.getReplyString();

                AppLogger.e("Utils", "FTP: " + msg);
                return UploadResult.error(msg);
            }

            boolean success;

            try (FileInputStream fis = new FileInputStream(file)) {
                success = ftp.storeFile(file.getName(), fis);
            }

            String replyMsg = ftp.getReplyString();
            int finalReplyCode = ftp.getReplyCode();

            if (success) {
                AppLogger.i("Utils", "FTP: archivo subido correctamente: "
                        + file.getName());

                return UploadResult.ok();

            } else {
                String msg = "storeFile falló (código "
                        + finalReplyCode + "): " + replyMsg;

                AppLogger.e("Utils", "FTP: " + msg);
                return UploadResult.error(msg);
            }

        } catch (Exception e) {

            String msg = e.getClass().getSimpleName() + ": " + e.getMessage();

            AppLogger.e("Utils", "FTP: error al subir "
                    + (file != null ? file.getName() : "archivo nulo")
                    + " -> " + msg);

            e.printStackTrace();

            return UploadResult.error(msg);

        } finally {

            if (ftp.isConnected()) {
                try {
                    if (ftp.isAvailable()) {
                        ftp.logout();
                    }
                } catch (Exception e) {
                    AppLogger.e("Utils", "FTP: error en logout: " + e.getMessage());
                }

                try {
                    ftp.disconnect();
                } catch (Exception e) {
                    AppLogger.e("Utils", "FTP: error desconectando: " + e.getMessage());
                }
            }
        }
    }

    public static boolean subirArchivoFTP(Context context, File file) {
        return subirArchivoFTPConDetalle(context, file).success;
    }



    // =========================
// SUBIDA FTPS
// =========================
    public static UploadResult subirArchivoFTPSConDetalle(Context context, File file) {
        return subirArchivoFTPSConDetalle(context, file, PREFS_DLMS);
    }

    /** Igual, leyendo la configuración del fichero de preferencias indicado (DLMS o IEC). */
    public static UploadResult subirArchivoFTPSConDetalle(Context context, File file, String prefsName) {

        FTPSClient ftps = new FTPSClient();

        try {
            SharedPreferences prefs =
                    context.getSharedPreferences(prefsName, Context.MODE_PRIVATE);

            String host = prefs.getString("dir", "").trim();
            int port = Integer.parseInt(prefs.getString("port", "21"));
            String user = prefs.getString("user", "").trim();
            String pass = prefs.getString("pass", "");
            String folder = prefs.getString("folder", "/folder");

            if (host.isEmpty() || user.isEmpty()) {
                return UploadResult.error("Host o usuario FTPS vacío");
            }

            if (port < 1 || port > 65535) {
                return UploadResult.error("Puerto FTPS no válido: " + port);
            }

            if (file == null || !file.isFile() || !file.canRead()) {
                return UploadResult.error("El archivo no existe o no se puede leer");
            }

            final boolean modoActivo = ftpModoActivo(prefs);

            AppLogger.i("Utils", "FTPS: conectando a " + host + ":" + port
                    + " usuario=" + user + " carpeta=" + folder
                    + " modo=" + (modoActivo ? FTP_MODO_ACTIVO : FTP_MODO_PASIVO));

            ftps.setConnectTimeout(10000);
            ftps.setDefaultTimeout(15000);
            ftps.setDataTimeout(java.time.Duration.ofSeconds(30));

            ftps.connect(host, port);

            int replyCode = ftps.getReplyCode();

            AppLogger.i("Utils", "FTPS: connect reply="
                    + replyCode + " " + ftps.getReplyString());

            if (!org.apache.commons.net.ftp.FTPReply.isPositiveCompletion(replyCode)) {
                return UploadResult.error(
                        "Conexión FTPS rechazada: " + ftps.getReplyString()
                );
            }

            if (!ftps.login(user, pass)) {
                String msg = "Login rechazado (código "
                        + ftps.getReplyCode() + "): " + ftps.getReplyString();

                AppLogger.e("Utils", "FTPS: " + msg);
                return UploadResult.error(msg);
            }

            ftps.execPBSZ(0);
            ftps.execPROT("P");

            if (modoActivo) {
                ftps.enterLocalActiveMode();
            } else {
                ftps.enterLocalPassiveMode();
            }
            ftps.setFileType(FTP.BINARY_FILE_TYPE);

            if (!ftps.changeWorkingDirectory(folder)) {
                String msg = "No se pudo acceder a la carpeta '" + folder
                        + "' (código " + ftps.getReplyCode()
                        + "): " + ftps.getReplyString();

                AppLogger.e("Utils", "FTPS: " + msg);
                return UploadResult.error(msg);
            }

            boolean success;

            try (FileInputStream fis = new FileInputStream(file)) {
                success = ftps.storeFile(file.getName(), fis);
            }

            String replyMsg = ftps.getReplyString();
            int finalReplyCode = ftps.getReplyCode();

            if (success) {
                AppLogger.i("Utils", "FTPS: archivo subido correctamente: "
                        + file.getName());

                return UploadResult.ok();

            } else {
                String msg = "storeFile falló (código "
                        + finalReplyCode + "): " + replyMsg;

                AppLogger.e("Utils", "FTPS: " + msg);
                return UploadResult.error(msg);
            }

        } catch (Exception e) {

            String msg = e.getClass().getSimpleName() + ": " + e.getMessage();

            AppLogger.e("Utils", "FTPS: error al subir "
                    + (file != null ? file.getName() : "archivo nulo")
                    + " -> " + msg);

            e.printStackTrace();

            return UploadResult.error(msg);

        } finally {

            if (ftps.isConnected()) {
                try {
                    if (ftps.isAvailable()) {
                        ftps.logout();
                    }
                } catch (Exception e) {
                    AppLogger.e("Utils", "FTPS: error en logout: " + e.getMessage());
                }

                try {
                    ftps.disconnect();
                } catch (Exception e) {
                    AppLogger.e("Utils", "FTPS: error desconectando: " + e.getMessage());
                }
            }
        }
    }

    public static boolean subirArchivoFTPS(Context context, File file) {
        return subirArchivoFTPSConDetalle(context, file).success;
    }


    private void guardarXML(Context context, String xmlContenido, String nombreArchivo) {
        try {
            File file = new File(context.getFilesDir(), nombreArchivo);
            FileOutputStream fos = new FileOutputStream(file);
            fos.write(xmlContenido.getBytes());
            fos.close();
            Toast.makeText(context, "Archivo guardado en: " + file.getAbsolutePath(), Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(context, "Error guardando el archivo: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

}