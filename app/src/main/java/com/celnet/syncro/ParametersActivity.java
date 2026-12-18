package com.celnet.syncro;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Environment;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.celnet.syncro.audit.AuditLog;
import com.celnet.syncro.audit.AuditTipo;
import com.celnet.syncro.client.DLMSConnection;
import com.celnet.syncro.models.parameters.ParametrosS06;
import com.celnet.syncro.objects.instantValues.ParametersReader;
import com.celnet.syncro.session.ConnectionConfig;
import com.celnet.syncro.session.SessionManager;
import com.celnet.syncro.utils.Utils;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Date;
import java.util.Locale;

public class ParametersActivity extends BaseActivity {

    private ParametrosS06 lastParametros;
    private String        lastCntId;

    // ── XML generation ───────────────────────────────────────────────────────

    private String generateXml(ParametrosS06 p, String cncId, String cntId, String stgVersion) {
        String fh = "";
        if (p.fecha != null && !p.fecha.equals("N/A")) {
            try {
                LocalDateTime ldt = LocalDateTime.parse(p.fecha,
                        DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm:ss"));
                fh = ldt.format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) + "000S";
            } catch (Exception e) {
                fh = "";
            }
        }

        String fab = p.unesaManufacturer != null && !p.unesaManufacturer.equals("N/A")
                ? " " + p.unesaManufacturer
                : "";

        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" +
                "<Report IdRpt=\"S06\" IdPet=\"0\" Version=\"" + stgVersion + "\">\n" +
                "\t<Cnc Id=\"" + cncId + "\">\n" +
                "\t\t<Cnt Id=\"" + cntId + "\">\n" +
                "\t\t\t<S06" +
                " Fh=\""             + fh                                                   + "\"" +
                " NS=\""             + nvl(p.serialNumber)                                  + "\"" +
                " Fab=\""            + fab                                                  + "\"" +
                " Mod=\""            + nvl(p.unesaModelType)                               + "\"" +
                " Af=\""             + nvl(p.manufacturingYear)                            + "\"" +
                " Te=\""             + nvl(p.typeOfEquipment)                              + "\"" +
                " Vf=\""             + nvl(p.firmwareVersion)                              + "\"" +
                " VPrime=\""         + nvl(p.primeFirmwareVersion)                         + "\"" +
                " Pro=\""            + nvl(p.protocol)                                     + "\"" +
                " Idm=\""            + nvl(p.idComunicMulticast)                           + "\"" +
                " Mac=\""            + nvl(p.primeMacAddress)                              + "\"" +
                " Tp=\"\""  +
                " Ts=\"\""  +
                " Ip=\"\""  +
                " Is=\"\""  +
                " Usag=\""           + p.thresholdVoltageSags                              + "\"" +
                " Uswell=\""         + p.thresholdVoltageSwells                            + "\"" +
                " Per=\""            + p.loadProfilePeriod1                                + "\"" +
                " Dctcp=\""          + String.format("%.0f", p.demandCloseContractedPower) + "\"" +
                " Vr=\""             + p.referenceVoltage                                  + "\"" +
                " Ut=\""             + p.longPowerFailureThreshold                         + "\"" +
                " UsubT=\""          + String.format("%.0f", p.voltageSagThreshold)        + "\"" +
                " UsobT=\""          + String.format("%.0f", p.voltageSwellThreshold)      + "\"" +
                " UcorteT=\""        + String.format("%.0f", p.voltageCutOffThreshold)     + "\"" +
                " AutMothBill=\""    + nvl(p.automaticMonthlyBilling)                      + "\"" +
                " ScrollDispMode=\"" + nvl(p.scrollDisplayMode)                            + "\"" +
                " ScrollDispTime=\"" + p.timeForScrollDisplay                              + "\"" +
                "/>\n" +
                "\t\t</Cnt>\n" +
                "\t</Cnc>\n" +
                "</Report>";
    }

    private String nvl(String s) {
        return (s == null || s.equals("N/A")) ? "" : s;
    }

    // ── Export ───────────────────────────────────────────────────────────────

    private void exportar(ParametrosS06 p, String cntId) {

        SharedPreferences prefs = getSharedPreferences("ftp_config", MODE_PRIVATE);
        String cncName = prefs.getString("cncName", "Syncro");
        String stgVersion = prefs.getString("stgVersion", "3.1.c");

        String xml = generateXml(p, cncName, cntId, stgVersion);

        String cncNameClean = cncName.replaceAll("\\s+", "_");
        String fechaActual  = new SimpleDateFormat("yyyyMMddHHmmss", Locale.getDefault())
                .format(new Date());
        String nombreFichero = cncNameClean + "_0_S06_0_" + fechaActual;

        File syncroFolder = new File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "Syncro/Reports/DLMS"
        );
        if (!syncroFolder.exists()) syncroFolder.mkdirs();

        File file = new File(syncroFolder, nombreFichero);

        try (FileOutputStream fos = new FileOutputStream(file)) {
            fos.write(xml.getBytes());
            fos.flush();

            String afterGenerate = prefs.getString(
                    "afterGenerate",
                    "Guardar e intentar enviar al FTP inmediatamente"
            );
            String afterSend = prefs.getString(
                    "afterSend",
                    "Mover a la carpeta de backup del dispositivo"
            );

            if (afterGenerate.equals("Solo guardar para enviar al FTP mas tarde")) {
                Toast.makeText(this, R.string.params_guardado_posterior, Toast.LENGTH_LONG).show();
                return;
            }

            new Thread(() -> {
                boolean subidaCorrecta = false;
                try {
                    String protocolo = prefs.getString("protocolo", "FTP");

                    if ("SFTP".equalsIgnoreCase(protocolo)) {
                        subidaCorrecta = Utils.subirArchivoSFTP(ParametersActivity.this, file);
                    } else if ("FTPS".equalsIgnoreCase(protocolo)) {
                        subidaCorrecta = Utils.subirArchivoFTPS(ParametersActivity.this, file);
                    } else {
                        subidaCorrecta = Utils.subirArchivoFTP(ParametersActivity.this, file);
                    }

                    if (subidaCorrecta) {
                        Utils.gestionarArchivoTrasEnvio(file, afterSend, ParametersActivity.this);
                    }
                } catch (Exception e) {
                    e.printStackTrace();
                }

                boolean resultado = subidaCorrecta;
                runOnUiThread(() -> Toast.makeText(
                        ParametersActivity.this,
                        resultado ? R.string.params_enviado_ok : R.string.params_enviado_error,
                        Toast.LENGTH_LONG
                ).show());
            }).start();

        } catch (IOException e) {
            e.printStackTrace();
            Toast.makeText(this, R.string.params_guardar_error, Toast.LENGTH_LONG).show();
        }
    }

    // ── Activity lifecycle ───────────────────────────────────────────────────

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_parameters);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        LinearLayout progressBar             = findViewById(R.id.progressContainer);
        MaterialCardView layoutResultados    = findViewById(R.id.layoutResultados);
        ExtendedFloatingActionButton btnExport = findViewById(R.id.btnExport);
        LinearLayout layoutCampos            = findViewById(R.id.layoutCampos);
        ConnectionConfig config              = SessionManager.getInstance().getConnectionConfig();

        progressBar.setVisibility(View.VISIBLE);
        layoutResultados.setVisibility(View.GONE);

        // El botón solo actúa si ya hay datos leídos
        btnExport.setOnClickListener(v -> {
            if (lastParametros != null) {
                exportar(lastParametros, lastCntId);
            } else {
                Toast.makeText(this, R.string.params_sin_datos, Toast.LENGTH_SHORT).show();
            }
        });

        new Thread(() -> {
            DLMSConnection conn = (config.getType() == ConnectionConfig.ConnectionType.BLUETOOTH)
                    ? new DLMSConnection(config.getBluetoothDeviceName())
                    : new DLMSConnection(config.getIp(), config.getPort());

            String serie = null;
            try {
                DLMSConnection.ConnectionResult res = conn.connectWithAutoDetect(ParametersActivity.this);
                String cntId = res.serialNumber;
                serie = cntId;

                ParametrosS06 p = ParametersReader.read(res.reader);
                conn.close();
                AuditLog.evento(ParametersActivity.this, AuditTipo.METER_PARAMS_READ)
                        .descripcion("Lectura de parámetros del contador")
                        .contador(cntId, "DLMS")
                        .detalle("fabricante", p.unesaManufacturer)
                        .detalle("modelo", p.unesaModelType)
                        .detalle("firmware", p.firmwareVersion)
                        .registrar();

                // Guardar para el botón de exportar
                lastParametros = p;
                lastCntId      = cntId;

                runOnUiThread(() -> {
                    progressBar.setVisibility(View.GONE);
                    layoutResultados.setVisibility(View.VISIBLE);
                    rellenarCampos(layoutCampos, p);
                });

            } catch (Exception e) {
                e.printStackTrace();
                AuditLog.evento(ParametersActivity.this, AuditTipo.METER_PARAMS_READ)
                        .descripcion("Lectura de parámetros del contador")
                        .contador(serie, "DLMS")
                        .fallo(serie == null ? "CONNECTION_FAILED" : "READ_FAILED", e.getMessage())
                        .registrar();
                runOnUiThread(() -> {
                    progressBar.setVisibility(View.GONE);
                    new androidx.appcompat.app.AlertDialog.Builder(ParametersActivity.this)
                            .setTitle(R.string.error_lectura_titulo)
                            .setMessage(getString(R.string.params_error_lectura, e.getMessage()))
                            .setPositiveButton(R.string.aceptar, null)
                            .setCancelable(true)
                            .show();
                });
            } finally {
                conn.close();
            }
        }).start();
    }

    // ── Format for screen display ────────────────────────────────────────────

    private void rellenarCampos(LinearLayout contenedor, ParametrosS06 p) {
        contenedor.removeAllViews();

        agregarFila(contenedor, getString(R.string.params_fecha), p.fecha);
        agregarFila(contenedor, getString(R.string.params_serie), p.serialNumber);
        agregarFila(contenedor, getString(R.string.params_fabricante), p.unesaManufacturer);
        agregarFila(contenedor, getString(R.string.params_modelo), p.unesaModelType);
        agregarFila(contenedor, getString(R.string.params_anio), p.manufacturingYear);
        agregarFila(contenedor, getString(R.string.params_tipo_equipo), p.typeOfEquipment);
        agregarFila(contenedor, getString(R.string.params_fw), p.firmwareVersion);
        agregarFila(contenedor, getString(R.string.params_fw_prime), p.primeFirmwareVersion);
        agregarFila(contenedor, getString(R.string.params_protocolo), p.protocol);
        agregarFila(contenedor, getString(R.string.params_multicast), p.idComunicMulticast);
        agregarFila(contenedor, getString(R.string.params_mac), p.primeMacAddress);
        agregarFila(contenedor, getString(R.string.params_tension_prim), String.format("%.1f", p.primaryVoltage));
        agregarFila(contenedor, getString(R.string.params_tension_sec), String.format("%.1f", p.secondaryVoltage));
        agregarFila(contenedor, getString(R.string.params_corriente_prim), String.format("%.1f", p.primaryCurrent));
        agregarFila(contenedor, getString(R.string.params_corriente_sec), String.format("%.1f", p.secondaryCurrent));
        agregarFila(contenedor, getString(R.string.params_umbral_huecos), String.valueOf(p.thresholdVoltageSags));
        agregarFila(contenedor, getString(R.string.params_umbral_sobret), String.valueOf(p.thresholdVoltageSwells));
        agregarFila(contenedor, getString(R.string.params_periodo1), String.valueOf(p.loadProfilePeriod1));
        agregarFila(contenedor, getString(R.string.params_cierre_demanda),
                String.format("%.2f", p.demandCloseContractedPower));
        agregarFila(contenedor, getString(R.string.params_tension_ref), String.valueOf(p.referenceVoltage));
        agregarFila(contenedor, getString(R.string.params_corte_largo), String.valueOf(p.longPowerFailureThreshold));
        agregarFila(contenedor, getString(R.string.params_umbral_hueco_pct), String.format("%.2f", p.voltageSagThreshold));
        agregarFila(contenedor, getString(R.string.params_umbral_sobret_pct), String.format("%.2f", p.voltageSwellThreshold));
        agregarFila(contenedor, getString(R.string.params_umbral_corte_pct), String.format("%.2f", p.voltageCutOffThreshold));
        agregarFila(contenedor, getString(R.string.params_fact_mensual), p.automaticMonthlyBilling);
        agregarFila(contenedor, getString(R.string.params_modo_rotativa), p.scrollDisplayMode);
        agregarFila(contenedor, getString(R.string.params_tiempo_rotativa), String.valueOf(p.timeForScrollDisplay));
    }

    private void agregarFila(LinearLayout contenedor, String etiqueta, String valor) {
        View fila = getLayoutInflater().inflate(R.layout.item_parametro_row, contenedor, false);
        TextView tvEtiqueta = fila.findViewById(R.id.tvEtiqueta);
        TextView tvValor = fila.findViewById(R.id.tvValor);
        tvEtiqueta.setText(etiqueta);
        tvValor.setText(valor != null ? valor : "-");
        contenedor.addView(fila);
    }
}