package com.celnet.syncro;

import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AlertDialog;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.celnet.syncro.audit.AuditLog;
import com.celnet.syncro.audit.AuditTipo;
import com.celnet.syncro.models.iec870.params.Iec870DeviceInfo;
import com.celnet.syncro.objects.iec870.params.Iec870InfoReader;
import com.celnet.syncro.session.ConnectionConfig;
import com.celnet.syncro.session.SessionManager;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;

/**
 * Información del equipo por IEC-870 (solo lectura): nº de serie, fabricante, modelo, firmware,
 * fechas, batería, relaciones de transformación, periodos de integración y contratos activos.
 * Antes se mostraba en IecInfoActivity (configuración de puertos).
 */
public class IecIdsActivity extends BaseActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_iec_ids);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        ExtendedFloatingActionButton btnRead = findViewById(R.id.btnRead);
        LinearLayout progressBar = findViewById(R.id.progressContainer);
        MaterialCardView cardInfo = findViewById(R.id.cardInfo);
        TextView tvInfo = findViewById(R.id.tvInfoEquipo);
        TextView tvAvisoLectura = findViewById(R.id.tvAvisoLectura);

        ConnectionConfig config = SessionManager.getInstance().getConnectionConfig();

        btnRead.setOnClickListener(v -> {
            bloquear(true, btnRead, progressBar);

            new Thread(() -> {
                try {
                    Iec870DeviceInfo info = Iec870InfoReader.leer(IecIdsActivity.this, config);

                    AuditLog.evento(IecIdsActivity.this, AuditTipo.METER_INFO_READ)
                            .descripcion("Lectura de identificadores del contador")
                            .contador(info.serie, "IEC-870")
                            .detalle("codigo_fabricante", String.valueOf(info.codigoFabricante))
                            .detalle("modelo", String.valueOf(info.modelo))
                            .detalle("firmware", String.valueOf(info.firmware))
                            .registrar();

                    runOnUiThread(() -> {
                        bloquear(false, btnRead, progressBar);
                        tvInfo.setText(textoInfo(info));
                        cardInfo.setVisibility(View.VISIBLE);
                        tvAvisoLectura.setVisibility(View.GONE);
                    });
                } catch (Exception e) {
                    e.printStackTrace();
                    AuditLog.evento(IecIdsActivity.this, AuditTipo.METER_INFO_READ)
                            .descripcion("Lectura de identificadores del contador")
                            .contador(null, "IEC-870")
                            .fallo("READ_FAILED", e.getMessage())
                            .registrar();
                    runOnUiThread(() -> {
                        bloquear(false, btnRead, progressBar);
                        mostrarError(R.string.iecids_error_leer, e);
                    });
                }
            }).start();
        });
    }

    private String textoInfo(Iec870DeviceInfo i) {
        StringBuilder sb = new StringBuilder();
        sb.append(getString(R.string.iecids_serie, i.serie)).append('\n');
        sb.append(getString(R.string.iecids_cod_fab, String.valueOf(i.codigoFabricante))).append('\n');
        sb.append(getString(R.string.iecids_modelo, String.valueOf(i.modelo))).append('\n');
        sb.append(getString(R.string.iecids_firmware, String.valueOf(i.firmware))).append('\n');
        sb.append(getString(R.string.iecids_fecha_protocolo, String.valueOf(i.fechaProtocolo))).append('\n');
        sb.append(getString(R.string.iecids_fecha_version, String.valueOf(i.fechaVersion))).append('\n');
        sb.append(getString(R.string.iecids_bateria, String.valueOf(i.bateria))).append('\n');
        if (!i.puerto1.cadena.isEmpty()) {
            sb.append(getString(R.string.iecids_modem, i.puerto1.cadena)).append('\n');
        }
        sb.append(getString(R.string.iecids_rel_tension,
                i.trafo.tensionPrimariaDv, i.trafo.tensionSecundariaDv)).append('\n');
        sb.append(getString(R.string.iecids_rel_corriente,
                i.trafo.corrientePrimariaDa, i.trafo.corrienteSecundariaDa)).append('\n');
        for (int k = 0; k < 3; k++) {
            sb.append(getString(R.string.iecids_periodo, k + 1, String.valueOf(i.periodoIntegracion[k]))).append('\n');
        }
        for (int k = 0; k < 3; k++) {
            sb.append(getString(i.contratoActivo[k]
                    ? R.string.iecids_contrato_activo : R.string.iecids_contrato_inactivo, k + 1));
            if (k < 2) sb.append('\n');
        }
        return sb.toString();
    }

    private void bloquear(boolean leyendo, ExtendedFloatingActionButton btnRead,
                          LinearLayout progress) {
        btnRead.setEnabled(!leyendo);
        progress.setVisibility(leyendo ? View.VISIBLE : View.GONE);
    }

    private void mostrarError(int mensajeRes, Exception e) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.iecd_error_titulo)
                .setMessage(getString(mensajeRes) + "\n\n" + e.getMessage())
                .setPositiveButton(R.string.aceptar, null)
                .show();
    }
}