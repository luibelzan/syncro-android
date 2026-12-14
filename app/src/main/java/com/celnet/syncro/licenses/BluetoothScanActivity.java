package com.celnet.syncro.licenses;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;

import com.celnet.syncro.MainActivity;
import com.celnet.syncro.R;
import com.celnet.syncro.licenses.LicenseCheckActivity;
import com.celnet.syncro.licenses.LicenseManager;
import com.celnet.syncro.utils.AppLanguage;
import com.celnet.syncro.utils.ProbeBrands;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * BluetoothScanActivity
 *
 * Muestra los dispositivos Bluetooth vinculados cuyo nombre corresponde a
 * alguna de las marcas de sonda soportadas (ver ProbeBrands: TesPro, Bigrid).
 * Al seleccionar uno:
 *   - Si ya hay licencia guardada para esa MAC → va a MainActivity
 *   - Si no → va a LicenseCheckActivity pasando la MAC
 *
 * Esta actividad es el punto de entrada principal de la app.
 */
public class BluetoothScanActivity extends AppCompatActivity {

    private ListView   lvDevices;
    private Button     btnScan;
    private LinearLayout progressContainer;
    private TextView   tvEmpty;

    private final List<BluetoothDevice> foundDevices  = new ArrayList<>();
    private final List<String>          deviceLabels  = new ArrayList<>();
    private ArrayAdapter<String>        adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AppLanguage.aplicarGuardado(this);
        setContentView(R.layout.activity_bluetooth_scan);

        lvDevices        = findViewById(R.id.lvDevices);
        btnScan          = findViewById(R.id.btnScan);
        progressContainer = findViewById(R.id.progressContainer);
        tvEmpty          = findViewById(R.id.tvEmpty);

        adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, deviceLabels);
        lvDevices.setAdapter(adapter);

        btnScan.setOnClickListener(v -> scanDevices());

        lvDevices.setOnItemClickListener((parent, view, position, id) -> {
            BluetoothDevice device = foundDevices.get(position);
            String mac = device.getAddress();
            onDeviceSelected(mac);
        });

        // Primer arranque: pedir idioma. Al elegirlo la pantalla se recrea y escanea sola;
        // si el idioma elegido es el que ya tenía, se escanea con el botón.
        boolean primeraVez = !AppLanguage.yaElegido(this);
        AppLanguage.mostrarSiPrimeraVez(this);

        // Escanear automáticamente al abrir
        if (!primeraVez) scanDevices();
    }

    private void scanDevices() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.BLUETOOTH_CONNECT,
                            Manifest.permission.BLUETOOTH_SCAN}, 1);
            return;
        }

        BluetoothAdapter btAdapter = BluetoothAdapter.getDefaultAdapter();
        if (btAdapter == null || !btAdapter.isEnabled()) {
            Toast.makeText(this, R.string.activar_bluetooth, Toast.LENGTH_SHORT).show();
            return;
        }

        foundDevices.clear();
        deviceLabels.clear();
        adapter.notifyDataSetChanged();

        progressContainer.setVisibility(View.VISIBLE);
        tvEmpty.setVisibility(View.GONE);

        // Buscar entre dispositivos ya vinculados (paired) cuyo nombre
        // corresponda a alguna marca de sonda soportada (TesPro, Bigrid...)
        Set<BluetoothDevice> paired = btAdapter.getBondedDevices();
        for (BluetoothDevice device : paired) {
            String name = device.getName();
            if (ProbeBrands.coincideNombreSonda(name)) {
                foundDevices.add(device);
                deviceLabels.add(name + "\n" + device.getAddress());
            }
        }

        progressContainer.setVisibility(View.GONE);
        adapter.notifyDataSetChanged();

        if (foundDevices.isEmpty()) {
            tvEmpty.setText(R.string.sondas_no_encontradas);
            tvEmpty.setVisibility(View.VISIBLE);
        }
    }

    private void onDeviceSelected(String mac) {
        progressContainer.setVisibility(View.VISIBLE);
        btnScan.setEnabled(false);
        lvDevices.setEnabled(false);  // también deshabilitar la lista

        final boolean[] finished = {false};  // ← flag para evitar doble navegación

        LicenseManager.verifyAlways(this, mac, (status, customer) -> {
            runOnUiThread(() -> {

                if (finished[0]) return;  // ← segunda llamada ignorada si ya navegamos

                switch (status) {
                    case VALID:
                        finished[0] = true;  // ← marcar antes de navegar
                        progressContainer.setVisibility(View.GONE);
                        btnScan.setEnabled(true);
                        lvDevices.setEnabled(true);
                        startActivity(new Intent(this, MainActivity.class));
                        finish();
                        break;

                    case EXPIRED:
                        progressContainer.setVisibility(View.GONE);
                        btnScan.setEnabled(true);
                        lvDevices.setEnabled(true);
                        Toast.makeText(this,
                                R.string.licencia_caducada,
                                Toast.LENGTH_LONG).show();
                        break;

                    case DISABLED:
                        progressContainer.setVisibility(View.GONE);
                        btnScan.setEnabled(true);
                        lvDevices.setEnabled(true);
                        Toast.makeText(this,
                                R.string.licencia_desactivada,
                                Toast.LENGTH_LONG).show();
                        break;

                    case NETWORK_ERROR:
                        progressContainer.setVisibility(View.GONE);
                        btnScan.setEnabled(true);
                        lvDevices.setEnabled(true);
                        Toast.makeText(this,
                                R.string.sin_internet,
                                Toast.LENGTH_LONG).show();
                        break;

                    case INVALID_MAC:
                    case INVALID_CODE:
                    default:
                        progressContainer.setVisibility(View.GONE);
                        btnScan.setEnabled(true);
                        lvDevices.setEnabled(true);
                        goToLicenseCheck(mac);
                        break;
                }
            });
        });
    }

    private void goToLicenseCheck(String mac) {
        Intent intent = new Intent(this, LicenseCheckActivity.class);
        intent.putExtra("device_mac", mac);
        startActivity(intent);
    }
}