package com.celnet.syncro.audit;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.os.Build;

import java.util.UUID;

/** Datos de la aplicación y del equipo que se anotan en la cabecera de cada sesión. */
final class AuditMeta {

    final String aplicacion;
    final String version;
    final String instalacion;
    final String fabricante;
    final String modelo;
    final String android;

    AuditMeta(String aplicacion, String version, String instalacion,
              String fabricante, String modelo, String android) {
        this.aplicacion = aplicacion;
        this.version = version;
        this.instalacion = instalacion;
        this.fabricante = fabricante;
        this.modelo = modelo;
        this.android = android;
    }

    static AuditMeta porDefecto() {
        return new AuditMeta("Syncro", "", UUID.randomUUID().toString(), "", "", "");
    }

    /** Lee versión de la app, id de instalación (aleatorio, no es el IMEI) y datos del equipo. */
    static AuditMeta deContexto(Context c) {
        String version = "";
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            long code = pi.getLongVersionCode();
            version = (pi.versionName == null ? "" : pi.versionName) + " (" + code + ")";
        } catch (Exception ignorada) { }

        String inst;
        try {
            SharedPreferences sp = c.getSharedPreferences("audit_meta", Context.MODE_PRIVATE);
            inst = sp.getString("instalacion", null);
            if (inst == null) {
                inst = UUID.randomUUID().toString();
                sp.edit().putString("instalacion", inst).apply();
            }
        } catch (Exception e) {
            inst = UUID.randomUUID().toString();
        }
        return new AuditMeta("Syncro", version, inst,
                Build.MANUFACTURER == null ? "" : Build.MANUFACTURER,
                Build.MODEL == null ? "" : Build.MODEL,
                Build.VERSION.RELEASE == null ? "" : Build.VERSION.RELEASE);
    }
}