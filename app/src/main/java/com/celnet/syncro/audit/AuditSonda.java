package com.celnet.syncro.audit;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.content.pm.PackageManager;

import androidx.core.app.ActivityCompat;

import java.util.Set;

/**
 * Localiza la sonda Bluetooth que se va a usar (nombre real y MAC) para anotarla en la sesión
 * de auditoría. Usa la misma búsqueda que DLMSConnection e Iec870Connection: el primer
 * dispositivo emparejado cuyo nombre contiene la marca elegida, así que es la misma sonda
 * a la que luego se conectará la app.
 */
public final class AuditSonda {

    private AuditSonda() { }

    /** @return {nombre, mac}, o {marca, null} si no se puede determinar (permiso, BT apagado, no emparejada). */
    public static String[] resolver(Context contexto, String marcaInterna) {
        String[] vacio = {marcaInterna, null};
        if (marcaInterna == null) return vacio;
        try {
            if (ActivityCompat.checkSelfPermission(contexto, Manifest.permission.BLUETOOTH_CONNECT)
                    != PackageManager.PERMISSION_GRANTED) {
                return vacio;
            }
            BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
            if (adapter == null) return vacio;
            Set<BluetoothDevice> emparejados = adapter.getBondedDevices();
            if (emparejados == null) return vacio;
            for (BluetoothDevice d : emparejados) {
                String nombre = d.getName();
                if (nombre != null && nombre.toLowerCase().contains(marcaInterna.toLowerCase())) {
                    return new String[]{nombre, d.getAddress()};
                }
            }
        } catch (Exception ignorada) {
            // la auditoría nunca debe romper la conexión
        }
        return vacio;
    }
}