package com.celnet.syncro;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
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
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

public class IcpExecuteActivity extends AppCompatActivity {

    // Posición de "Automático" en tipo_operaciones_array (0 = Manual, 1 = Automático).
    // Se compara por posición y no por texto, para que no dependa del idioma.
    private static final int TIPO_OPERACION_AUTOMATICO = 1;

    private static final SimpleDateFormat FORMATO_VISUAL =
            new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault());

    // Formato estable para el registro de auditoría (no depende del idioma del teléfono)
    private static final SimpleDateFormat FORMATO_AUDITORIA =
            new SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.ROOT);

    // Calendar con la fecha/hora elegida por el usuario en modo automático.
    // Null mientras no se haya seleccionado nada.
    private Calendar fechaActivacionSeleccionada = null;

    // Posición elegida en el desplegable de tipo de operación (0 = Manual por defecto)
    private int tipoOperacionSeleccionado = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_icp_execute);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        TextInputLayout layoutFechaActivacion = findViewById(R.id.layoutFechaActivacion);
        TextInputEditText etFechaActivacion = findViewById(R.id.etFechaActivacion);

        // Desplegable Tipo Operación
        AutoCompleteTextView spinnerTipoOperacion = findViewById(R.id.spinnerTipoOperacion);
        String[] tiposOperacion = getResources().getStringArray(R.array.tipo_operaciones_array);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this, android.R.layout.simple_dropdown_item_1line, tiposOperacion);
        spinnerTipoOperacion.setAdapter(adapter);
        if (tiposOperacion.length > 0) {
            spinnerTipoOperacion.setText(tiposOperacion[0], false);
        }

        // Muestra/oculta el campo de fecha/hora según el tipo de operación elegido.
        spinnerTipoOperacion.setOnItemClickListener((parent, view, position, id) -> {
            tipoOperacionSeleccionado = position;
            boolean esAutomatico = (position == TIPO_OPERACION_AUTOMATICO);
            layoutFechaActivacion.setVisibility(esAutomatico ? View.VISIBLE : View.GONE);
            if (!esAutomatico) {
                fechaActivacionSeleccionada = null;
                etFechaActivacion.setText("");
            }
        });

        // Abre el selector de fecha y, tras elegirla, el selector de hora.
        View.OnClickListener abrirSelectorFechaHora = v -> mostrarSelectorFechaHora(etFechaActivacion);
        etFechaActivacion.setOnClickListener(abrirSelectorFechaHora);
        layoutFechaActivacion.setEndIconOnClickListener(v -> mostrarSelectorFechaHora(etFechaActivacion));

        // Desplegable Operación
        AutoCompleteTextView spinnerOperacion = findViewById(R.id.spinnerOperacion);
        String[] operaciones = getResources().getStringArray(R.array.operaciones_array);
        ArrayAdapter<String> adapter2 = new ArrayAdapter<>(
                this, android.R.layout.simple_dropdown_item_1line, operaciones);
        spinnerOperacion.setAdapter(adapter2);
        if (operaciones.length > 0) {
            spinnerOperacion.setText(operaciones[0], false);
        }

        LinearLayout progressBar = findViewById(R.id.progressContainer);
        ExtendedFloatingActionButton btnNext = findViewById(R.id.btnNext);

        btnNext.setOnClickListener(v -> {
            String operacion = spinnerOperacion.getText().toString();
            boolean esAutomatico = (tipoOperacionSeleccionado == TIPO_OPERACION_AUTOMATICO);
            boolean connect = operacion.equals("Connect");

            if (esAutomatico && fechaActivacionSeleccionada == null) {
                Toast.makeText(this, R.string.icp_seleccionar_fecha, Toast.LENGTH_SHORT).show();
                return;
            }

            ConnectionConfig config = SessionManager.getInstance().getConnectionConfig();

            final String fechaProgramada = esAutomatico
                    ? FORMATO_AUDITORIA.format(fechaActivacionSeleccionada.getTime())
                    : null;

            Toast.makeText(IcpExecuteActivity.this,
                    getString(R.string.conexion_tipo, config.getType()),
                    Toast.LENGTH_LONG).show();

            // Bloquear interacción mientras carga
            btnNext.setEnabled(false);
            spinnerTipoOperacion.setEnabled(false);
            spinnerOperacion.setEnabled(false);
            etFechaActivacion.setEnabled(false);
            progressBar.setVisibility(View.VISIBLE);

            new Thread(() -> {
                String serie = null;
                DLMSConnection conn = (config.getType() == ConnectionConfig.ConnectionType.BLUETOOTH)
                        ? new DLMSConnection(config.getBluetoothDeviceName())
                        : new DLMSConnection(config.getIp(), config.getPort());

                try {
                    DLMSConnection.ConnectionResult res = conn.connectWithAutoDetect(IcpExecuteActivity.this);
                    serie = res.serialNumber;

                    ControlModeResult result;

                    if (esAutomatico) {
                        result = ControlDisconnectMode.programarDesconexionAutomatica(
                                res.reader, connect, fechaActivacionSeleccionada);
                    } else {
                        result = ControlDisconnectMode.setControlDisconnectMode(
                                res.reader, conn.getClient(), connect);
                    }

                    auditarControl(serie, connect, fechaProgramada, result, null);

                    runOnUiThread(() -> {
                        progressBar.setVisibility(View.GONE);
                        btnNext.setEnabled(true);
                        spinnerTipoOperacion.setEnabled(true);
                        spinnerOperacion.setEnabled(true);
                        etFechaActivacion.setEnabled(true);

                        Intent intent = new Intent(IcpExecuteActivity.this, ResultadosIcpActivity.class);
                        intent.putExtra("success", result.success);
                        intent.putExtra("estadoInicial", result.estadoInicial);
                        intent.putExtra("estadoFinal", result.estadoFinal);
                        intent.putExtra("modoControl", result.modoControl);
                        intent.putExtra("mensaje", result.mensaje);

                        startActivity(intent);
                    });

                } catch (Exception e) {
                    e.printStackTrace();
                    auditarControl(serie, connect, fechaProgramada, null, e);
                    runOnUiThread(() -> {
                        progressBar.setVisibility(View.GONE);
                        btnNext.setEnabled(true);
                        spinnerTipoOperacion.setEnabled(true);
                        spinnerOperacion.setEnabled(true);
                        etFechaActivacion.setEnabled(true);
                        Toast.makeText(IcpExecuteActivity.this,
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

    /**
     * Registra en la auditoría el intento de conectar/cortar el ICP, con su resultado.
     * Si hubo excepción: sin serie = fallo de conexión; con serie = fallo durante la operación.
     */
    private void auditarControl(String serie, boolean connect, String fechaProgramada,
                                ControlModeResult result, Exception error) {
        AuditEvento ev = AuditLog.evento(this, AuditTipo.ICP_CONTROL)
                .descripcion(connect ? "Conexión del ICP" : "Corte del ICP")
                .contador(serie, "DLMS")
                .detalle("operacion", connect ? "CONNECT" : "DISCONNECT")
                .detalle("modo", fechaProgramada != null ? "AUTOMATICO" : "INMEDIATO");
        if (fechaProgramada != null) {
            ev.detalle("fecha_programada", fechaProgramada);
        }
        if (error != null) {
            ev.fallo(serie == null ? "CONNECTION_FAILED" : "EXECUTION_FAILED", error.getMessage());
        } else if (result == null || !result.success) {
            if (result != null) {
                ev.detalle("estado_inicial", result.estadoInicial)
                        .detalle("estado_final", result.estadoFinal);
            }
            ev.fallo("CONTROL_FAILED", result != null ? result.mensaje : null);
        } else {
            ev.detalle("estado_inicial", result.estadoInicial)
                    .detalle("estado_final", result.estadoFinal)
                    .detalle("modo_control", result.modoControl);
        }
        ev.registrar();
    }

    /**
     * Encadena DatePickerDialog + TimePickerDialog. Al confirmar ambos,
     * guarda el resultado en fechaActivacionSeleccionada y lo refleja
     * en el campo de texto.
     */
    private void mostrarSelectorFechaHora(TextInputEditText etFechaActivacion) {
        Calendar base = (fechaActivacionSeleccionada != null)
                ? (Calendar) fechaActivacionSeleccionada.clone()
                : Calendar.getInstance();

        new DatePickerDialog(this, (viewFecha, year, month, dayOfMonth) -> {
            Calendar conFecha = (Calendar) base.clone();
            conFecha.set(Calendar.YEAR, year);
            conFecha.set(Calendar.MONTH, month);
            conFecha.set(Calendar.DAY_OF_MONTH, dayOfMonth);

            new TimePickerDialog(this, (viewHora, hourOfDay, minute) -> {
                Calendar conFechaYHora = (Calendar) conFecha.clone();
                conFechaYHora.set(Calendar.HOUR_OF_DAY, hourOfDay);
                conFechaYHora.set(Calendar.MINUTE, minute);
                conFechaYHora.set(Calendar.SECOND, 0);
                conFechaYHora.set(Calendar.MILLISECOND, 0);

                fechaActivacionSeleccionada = conFechaYHora;
                etFechaActivacion.setText(FORMATO_VISUAL.format(conFechaYHora.getTime()));

            }, base.get(Calendar.HOUR_OF_DAY), base.get(Calendar.MINUTE), true).show();

        }, base.get(Calendar.YEAR), base.get(Calendar.MONTH), base.get(Calendar.DAY_OF_MONTH)).show();
    }
}