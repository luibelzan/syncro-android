package com.celnet.syncro;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.celnet.syncro.audit.AuditEvento;
import com.celnet.syncro.audit.AuditLog;
import com.celnet.syncro.audit.AuditTipo;
import com.celnet.syncro.client.DLMSConnection;
import com.celnet.syncro.models.prime.ConstellationCoding;
import com.celnet.syncro.models.prime.PrimeSecurityInfo;
import com.celnet.syncro.objects.prime.PrimeSecurityReader;
import com.celnet.syncro.objects.prime.PrimeSecurityWriter;
import com.celnet.syncro.session.ConnectionConfig;
import com.celnet.syncro.session.SessionManager;
import com.celnet.syncro.utils.AppLogger;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.android.material.textfield.TextInputEditText;

import java.util.Arrays;
import java.util.List;

public class PrimeSeguridadActivity extends BaseActivity {

    private MaterialCheckBox cbMaster;
    private List<MaterialCheckBox> bitCheckBoxes;

    private final CompoundButton.OnCheckedChangeListener listenerMaster =
            (buttonView, isChecked) -> actualizarHabilitacionHijos(isChecked);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_prime_seguridad);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        cbMaster = findViewById(R.id.cbConstellationMaster);

        bitCheckBoxes = Arrays.asList(
                (MaterialCheckBox) findViewById(R.id.cbBit0),
                (MaterialCheckBox) findViewById(R.id.cbBit1),
                (MaterialCheckBox) findViewById(R.id.cbBit2),
                (MaterialCheckBox) findViewById(R.id.cbBit3),
                (MaterialCheckBox) findViewById(R.id.cbBit4),
                (MaterialCheckBox) findViewById(R.id.cbBit5),
                (MaterialCheckBox) findViewById(R.id.cbBit6),
                (MaterialCheckBox) findViewById(R.id.cbBit7),
                (MaterialCheckBox) findViewById(R.id.cbBit8),
                (MaterialCheckBox) findViewById(R.id.cbBit9),
                (MaterialCheckBox) findViewById(R.id.cbBit10),
                (MaterialCheckBox) findViewById(R.id.cbBit11),
                (MaterialCheckBox) findViewById(R.id.cbBit12),
                (MaterialCheckBox) findViewById(R.id.cbBit13),
                (MaterialCheckBox) findViewById(R.id.cbBit14),
                (MaterialCheckBox) findViewById(R.id.cbBit15)
        );

        // Bits marcados por defecto: 0,1,2,4,5,6,12,13
        int[] bitsPorDefecto = {0, 1, 2, 4, 5, 6, 12, 13};
        boolean[] estadoInicial = new boolean[bitCheckBoxes.size()];
        for (int bit : bitsPorDefecto) {
            estadoInicial[bit] = true;
        }
        for (int i = 0; i < bitCheckBoxes.size(); i++) {
            bitCheckBoxes.get(i).setChecked(estadoInicial[i]);
        }

        cbMaster.setChecked(false);
        actualizarHabilitacionHijos(false);
        cbMaster.setOnCheckedChangeListener(listenerMaster);

        // ===== macMaxBandSearchTime / macMinBandSearchTime (movidas desde Canal PRIME) =====
        MaterialCheckBox checkBoxMacMax = findViewById(R.id.checkBoxMacMax);
        TextInputEditText editMacMaxBandSearchTime = findViewById(R.id.editMacMaxBandSearchTime);
        checkBoxMacMax.setOnCheckedChangeListener((buttonView, isChecked) ->
                editMacMaxBandSearchTime.setEnabled(isChecked));

        MaterialCheckBox checkBoxMacMin = findViewById(R.id.checkBoxMacMin);
        TextInputEditText editMacMinBandSearchTime = findViewById(R.id.editMacMinBandSearchTime);
        checkBoxMacMin.setOnCheckedChangeListener((buttonView, isChecked) ->
                editMacMinBandSearchTime.setEnabled(isChecked));

        LinearLayout progressBar = findViewById(R.id.progressContainer);
        ExtendedFloatingActionButton btnLeerActual = findViewById(R.id.btnLeerActual);
        ExtendedFloatingActionButton btnProgramar = findViewById(R.id.btnProgramar);

        btnLeerActual.setOnClickListener(v -> leerActual(progressBar, btnLeerActual, btnProgramar));

        btnProgramar.setOnClickListener(v -> programar(progressBar, btnLeerActual, btnProgramar,
                checkBoxMacMin, editMacMinBandSearchTime,
                checkBoxMacMax, editMacMaxBandSearchTime));
    }

    private void leerActual(LinearLayout progressBar,
                            ExtendedFloatingActionButton btnLeerActual,
                            ExtendedFloatingActionButton btnProgramar) {

        progressBar.setVisibility(View.VISIBLE);
        btnLeerActual.setEnabled(false);
        btnProgramar.setEnabled(false);

        ConnectionConfig config = SessionManager.getInstance().getConnectionConfig();

        new Thread(() -> {
            String serie = null;
            DLMSConnection conn = null;
            try {
                conn = (config.getType() == ConnectionConfig.ConnectionType.BLUETOOTH)
                        ? new DLMSConnection(config.getBluetoothDeviceName())
                        : new DLMSConnection(config.getIp(), config.getPort());

                DLMSConnection.ConnectionResult res = conn.connectWithAutoDetect(this);
                serie = res.serialNumber;
                PrimeSecurityInfo datos = PrimeSecurityReader.leerSeguridadPrime(res.reader);

                AppLogger.i("PrimeSeguridad", "Resultado lectura seguridad PRIME:\n" + datos.toString());
                AuditLog.evento(PrimeSeguridadActivity.this, AuditTipo.PRIME_SECURITY_READ)
                        .descripcion("Lectura de la seguridad PRIME")
                        .contador(serie, "DLMS")
                        .registrar();

                runOnUiThread(() -> {
                    progressBar.setVisibility(View.GONE);
                    btnLeerActual.setEnabled(true);
                    btnProgramar.setEnabled(true);

                    Intent intent = new Intent(PrimeSeguridadActivity.this,
                            ResultadosPrimeSeguridadActivity.class);
                    intent.putExtra(ResultadosPrimeSeguridadActivity.EXTRA_INFO, datos);
                    startActivity(intent);
                });

            } catch (Exception e) {
                e.printStackTrace();
                AuditLog.evento(PrimeSeguridadActivity.this, AuditTipo.PRIME_SECURITY_READ)
                        .descripcion("Lectura de la seguridad PRIME")
                        .contador(serie, "DLMS")
                        .fallo(serie == null ? "CONNECTION_FAILED" : "READ_FAILED", e.getMessage())
                        .registrar();
                runOnUiThread(() -> {
                    progressBar.setVisibility(View.GONE);
                    btnLeerActual.setEnabled(true);
                    btnProgramar.setEnabled(true);
                    mostrarError(R.string.primeseg_error_leer, e);
                });
            } finally {
                if (conn != null) conn.close();
            }
        }).start();
    }

    private void programar(LinearLayout progressBar,
                           ExtendedFloatingActionButton btnLeerActual,
                           ExtendedFloatingActionButton btnProgramar,
                           MaterialCheckBox checkBoxMacMin, TextInputEditText editMacMin,
                           MaterialCheckBox checkBoxMacMax, TextInputEditText editMacMax) {

        boolean enviarConstellationCoding = cbMaster.isChecked();

        boolean[] bits = new boolean[bitCheckBoxes.size()];
        for (int i = 0; i < bitCheckBoxes.size(); i++) {
            bits[i] = bitCheckBoxes.get(i).isChecked();
        }
        ConstellationCoding constellation = ConstellationCoding.fromBitArray(bits);

        boolean escribirMacMin = checkBoxMacMin.isChecked();
        int macMin = 0;
        if (escribirMacMin) {
            try {
                macMin = Integer.parseInt(editMacMin.getText().toString().trim());
            } catch (Exception e) {
                editMacMin.setError(getString(R.string.primeseg_valor_invalido));
                editMacMin.requestFocus();
                return;
            }
        }

        boolean escribirMacMax = checkBoxMacMax.isChecked();
        int macMax = 0;
        if (escribirMacMax) {
            try {
                macMax = Integer.parseInt(editMacMax.getText().toString().trim());
            } catch (Exception e) {
                editMacMax.setError(getString(R.string.primeseg_valor_invalido));
                editMacMax.requestFocus();
                return;
            }
        }

        if (!enviarConstellationCoding && !escribirMacMin && !escribirMacMax) {
            Toast.makeText(this, R.string.prime_marcar_una, Toast.LENGTH_SHORT).show();
            return;
        }

        boolean escribirMacMinFinal = escribirMacMin;
        int macMinFinal = macMin;
        boolean escribirMacMaxFinal = escribirMacMax;
        int macMaxFinal = macMax;

        ConnectionConfig config = SessionManager.getInstance().getConnectionConfig();

        progressBar.setVisibility(View.VISIBLE);
        btnLeerActual.setEnabled(false);
        btnProgramar.setEnabled(false);

        new Thread(() -> {
            String serie = null;
            DLMSConnection conn = null;
            try {
                conn = (config.getType() == ConnectionConfig.ConnectionType.BLUETOOTH)
                        ? new DLMSConnection(config.getBluetoothDeviceName())
                        : new DLMSConnection(config.getIp(), config.getPort());

                DLMSConnection.ConnectionResult res = conn.connectWithAutoDetect(this);
                serie = res.serialNumber;

                PrimeSecurityWriter.programarSeguridadPrime(
                        res.reader, constellation, enviarConstellationCoding,
                        escribirMacMinFinal, macMinFinal,
                        escribirMacMaxFinal, macMaxFinal);

                auditarProgramacion(serie, enviarConstellationCoding, bits,
                        escribirMacMinFinal, macMinFinal, escribirMacMaxFinal, macMaxFinal, null);

                runOnUiThread(() -> {
                    progressBar.setVisibility(View.GONE);
                    btnLeerActual.setEnabled(true);
                    btnProgramar.setEnabled(true);
                    Toast.makeText(this, R.string.primeseg_ok, Toast.LENGTH_SHORT).show();
                });

            } catch (Exception e) {
                e.printStackTrace();
                auditarProgramacion(serie, enviarConstellationCoding, bits,
                        escribirMacMinFinal, macMinFinal, escribirMacMaxFinal, macMaxFinal, e);
                runOnUiThread(() -> {
                    progressBar.setVisibility(View.GONE);
                    btnLeerActual.setEnabled(true);
                    btnProgramar.setEnabled(true);
                    mostrarError(R.string.primeseg_error_programar, e);
                });
            } finally {
                if (conn != null) conn.close();
            }
        }).start();
    }

    /**
     * Registra en la auditoría la programación de la seguridad PRIME. Solo se anota lo que se
     * intentó escribir. Excepción: sin serie = fallo de conexión.
     */
    private void auditarProgramacion(String serie, boolean constellation, boolean[] bits,
                                     boolean escribirMacMin, int macMin,
                                     boolean escribirMacMax, int macMax, Exception error) {
        AuditEvento ev = AuditLog.evento(this, AuditTipo.PRIME_SECURITY_PROGRAM)
                .descripcion("Programación de la seguridad PRIME")
                .contador(serie, "DLMS")
                .detalle("programa_constellation", constellation)
                .detalle("programa_mac_min", escribirMacMin)
                .detalle("programa_mac_max", escribirMacMax);
        if (constellation) {
            StringBuilder sel = new StringBuilder();
            for (int i = 0; i < bits.length; i++) {
                if (bits[i]) {
                    if (sel.length() > 0) sel.append(',');
                    sel.append(i);
                }
            }
            ev.detalle("constellation_bits", sel.length() > 0 ? sel.toString() : "NINGUNO");
        }
        if (escribirMacMin) ev.detalle("mac_min_band_search_time", macMin);
        if (escribirMacMax) ev.detalle("mac_max_band_search_time", macMax);
        if (error != null) {
            ev.fallo(serie == null ? "CONNECTION_FAILED" : "EXECUTION_FAILED", error.getMessage());
        }
        ev.registrar();
    }

    private void mostrarError(int mensajeRes, Exception e) {
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(R.string.error_titulo)
                .setMessage(getString(mensajeRes) + "\n\n" + e.getMessage())
                .setPositiveButton(R.string.aceptar, null)
                .setCancelable(true)
                .show();
    }

    private void actualizarHabilitacionHijos(boolean habilitados) {
        for (MaterialCheckBox cb : bitCheckBoxes) {
            cb.setEnabled(habilitados);
        }
    }
}