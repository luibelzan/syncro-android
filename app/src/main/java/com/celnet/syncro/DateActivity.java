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
import com.celnet.syncro.client.GXDLMSReader;
import com.celnet.syncro.objects.params.DateReader;
import com.celnet.syncro.session.ConnectionConfig;
import com.celnet.syncro.session.SessionManager;

public class DateActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_date);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        LinearLayout btnReadDate = findViewById(R.id.btnReadDate);
        LinearLayout btnSyncDate = findViewById(R.id.btnSyncDate);
        LinearLayout progressBar = findViewById(R.id.progressContainer);

        btnSyncDate.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent intent = new Intent(DateActivity.this, SyncDateActivity.class);
                startActivity(intent);
            }
        });

        btnReadDate.setOnClickListener(v -> {
            ConnectionConfig config = SessionManager.getInstance().getConnectionConfig();

            // Bloquear interacción mientras carga
            btnReadDate.setEnabled(false);
            btnSyncDate.setEnabled(false);
            progressBar.setVisibility(View.VISIBLE);

            new Thread(() -> {
                String serie = null;
                DLMSConnection conn = (config.getType() == ConnectionConfig.ConnectionType.BLUETOOTH)
                        ? new DLMSConnection(config.getBluetoothDeviceName())
                        : new DLMSConnection(config.getIp(), config.getPort());

                try {
                    DLMSConnection.ConnectionResult res = conn.connectWithAutoDetect(DateActivity.this);
                    serie = res.serialNumber;

                    String date = DateReader.readDate(res.reader);

                    auditarLectura(serie, date, null);

                    runOnUiThread(() -> {
                        progressBar.setVisibility(View.GONE);
                        btnReadDate.setEnabled(true);
                        btnSyncDate.setEnabled(true);

                        Intent intent = new Intent(DateActivity.this, ResultadosDateActivity.class);
                        intent.putExtra("date", date);
                        startActivity(intent);
                    });
                } catch (Exception e) {
                    e.printStackTrace();
                    auditarLectura(serie, null, e);
                    runOnUiThread(() -> {
                        progressBar.setVisibility(View.GONE);
                        btnReadDate.setEnabled(true);
                        btnSyncDate.setEnabled(true);
                        Toast.makeText(DateActivity.this,
                                getString(R.string.error_conexion_detalle,
                                        e.getClass().getSimpleName(), e.getMessage()),
                                Toast.LENGTH_LONG).show();
                    });
                } finally {
                    conn.close();
                }
            }).start();
        });

    }

    /** Auditoría de la lectura de fecha y hora (éxito o fallo). Anota la hora que tenía el contador. */
    private void auditarLectura(String serie, String fechaContador, Exception error) {
        AuditEvento ev = AuditLog.evento(this, AuditTipo.CLOCK_READ)
                .descripcion("Lectura de fecha y hora del contador")
                .contador(serie, "DLMS");
        if (error == null) {
            ev.detalle("fecha_contador", fechaContador);
        } else {
            ev.fallo("READ_FAILED", error.getMessage());
        }
        ev.registrar();
    }
}