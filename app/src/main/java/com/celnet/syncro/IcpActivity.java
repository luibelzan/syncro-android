package com.celnet.syncro;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.celnet.syncro.audit.AuditEvento;
import com.celnet.syncro.audit.AuditLog;
import com.celnet.syncro.audit.AuditTipo;
import com.celnet.syncro.client.DLMSConnection;
import com.celnet.syncro.models.parameters.ControlModeResult;
import com.celnet.syncro.objects.params.ControlDisconnectMode;
import com.celnet.syncro.session.ConnectionConfig;
import com.celnet.syncro.session.SessionManager;

public class IcpActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_icp);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        LinearLayout btnIcpStatus = findViewById(R.id.btnIcpStatus);
        LinearLayout btnIcpExecute = findViewById(R.id.btnIcpExecute);
        LinearLayout progressBar = findViewById(R.id.progressContainer);

        btnIcpStatus.setOnClickListener(v -> {
            ConnectionConfig config = SessionManager.getInstance().getConnectionConfig();

            // Bloquear interacción mientras carga
            btnIcpStatus.setEnabled(false);
            progressBar.setVisibility(View.VISIBLE);

            new Thread(() -> {
                DLMSConnection conn = (config.getType() == ConnectionConfig.ConnectionType.BLUETOOTH)
                        ? new DLMSConnection(config.getBluetoothDeviceName())
                        : new DLMSConnection(config.getIp(), config.getPort());

                String serie = null;
                try {
                    DLMSConnection.ConnectionResult res = conn.connectWithAutoDetect(IcpActivity.this);
                    serie = res.serialNumber;

                    ControlModeResult result = ControlDisconnectMode.readControlDisconnectMode(res.reader, conn.getClient());

                    // readControlDisconnectMode no lanza: devuelve success=false si falla la lectura.
                    auditarLectura(serie, result, null);

                    runOnUiThread(() -> {
                        progressBar.setVisibility(View.GONE);
                        btnIcpStatus.setEnabled(true);

                        Intent intent = new Intent(IcpActivity.this, ResultadosIcpActivity.class);

                        intent.putExtra("success", result.success);
                        intent.putExtra("estadoInicial", result.estadoInicial);
                        intent.putExtra("estadoFinal", result.estadoFinal);
                        intent.putExtra("modoControl", result.modoControl);
                        intent.putExtra("mensaje", result.mensaje);

                        startActivity(intent);
                    });
                } catch (Exception e) {
                    e.printStackTrace();
                    auditarLectura(serie, null, e);
                    runOnUiThread(() -> {
                        progressBar.setVisibility(View.GONE);
                        btnIcpStatus.setEnabled(true);
                        Toast.makeText(IcpActivity.this,
                                getString(R.string.error_conexion_detalle,
                                        e.getClass().getSimpleName(), e.getMessage()),
                                Toast.LENGTH_LONG).show();
                    });
                } finally {
                    conn.close();
                }
            }).start();
        });

        btnIcpExecute.setOnClickListener(v -> {
            Intent intent = new Intent(IcpActivity.this, IcpExecuteActivity.class);
            startActivity(intent);
        });
    }

    /**
     * Auditoría de la lectura del estado del ICP (relé de corte). Distingue tres casos:
     * éxito, lectura fallida (el lector devuelve success=false) y fallo de conexión (excepción).
     */
    private void auditarLectura(String serie, ControlModeResult result, Exception error) {
        AuditEvento ev = AuditLog.evento(this, AuditTipo.ICP_STATE_READ)
                .descripcion("Lectura del estado del ICP")
                .contador(serie, "DLMS");
        if (error != null) {
            ev.fallo("CONNECTION_FAILED", error.getMessage());
        } else if (result == null || !result.success) {
            ev.fallo("READ_FAILED", result != null ? result.mensaje : null);
        } else {
            ev.detalle("estado_rele", result.estadoFinal)
                    .detalle("modo_control", result.modoControl);
        }
        ev.registrar();
    }
}