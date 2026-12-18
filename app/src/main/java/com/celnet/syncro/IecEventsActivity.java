package com.celnet.syncro;

import android.app.DatePickerDialog;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.celnet.syncro.audit.AuditEvento;
import com.celnet.syncro.audit.AuditLog;
import com.celnet.syncro.audit.AuditTipo;
import com.celnet.syncro.models.iec870.eventos.Iec870Events;
import com.celnet.syncro.objects.iec870.events.Iec870EventsReader;
import com.celnet.syncro.session.ConnectionConfig;
import com.celnet.syncro.session.SessionManager;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.android.material.textfield.TextInputLayout;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** Lectura de eventos por IEC-870. Opción "Todos los eventos": lee todos los registros en el rango. Registros: 52 (arranques y tensión bajo límites), 53 (sincronización y cambio de hora) 54 (cambio de parámetros), 55 (errores internos), 128 (intrusismo), 129 (comunicaciones), 130 (clave privada), 131 (contrato I), 132 (contrato II) y 133 (contrato III). */
public class IecEventsActivity extends BaseActivity {

    // Nombres fijos en español para la auditoría (no se traducen). Mismo orden que iec_eventos_tipo_array y REGISTROS.
    private static final String[] AUDIT_TIPOS = {
            "Todos los eventos",
            "Arranques y tensión bajo límites",
            "Sincronización y cambio de hora",
            "Cambio de parámetros",
            "Errores internos",
            "Intrusismo",
            "Comunicaciones",
            "Clave privada",
            "Contrato I",
            "Contrato II",
            "Contrato III"
    };
    private static final int[] REGISTROS = {
            Iec870Events.REG_TODOS,
            Iec870Events.REG_ARRANQUES_TENSION,
            Iec870Events.REG_SINCRONIZACION_HORA,
            Iec870Events.REG_CAMBIO_PARAMETROS,
            Iec870Events.REG_ERRORES_INTERNOS,
            Iec870Events.REG_INTRUSISMO,
            Iec870Events.REG_COMUNICACIONES,
            Iec870Events.REG_CLAVE_PRIVADA,
            Iec870Events.REG_CONTRATO_1,
            Iec870Events.REG_CONTRATO_2,
            Iec870Events.REG_CONTRATO_3
    };

    private int tipoSeleccionado = 0;

    private void showDatePicker(EditText editText) {
        Calendar c = Calendar.getInstance();
        new DatePickerDialog(this, (view, y, m, d) -> {
            editText.setText(String.format(Locale.US, "%02d/%02d/%04d", d, m + 1, y));
            editText.setTag(String.format(Locale.US, "%04d/%02d/%02d", y, m + 1, d));
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show();
    }

    private String obtenerFechaInterna(EditText editText) {
        Object tag = editText.getTag();
        return tag != null ? tag.toString() : "";
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        findViewById(R.id.main).requestApplyInsets();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_iec_events);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        EditText editFechaInicio = findViewById(R.id.editFechaInicio);
        EditText editFechaFin = findViewById(R.id.editFechaFin);
        editFechaInicio.setOnClickListener(v -> showDatePicker(editFechaInicio));
        editFechaFin.setOnClickListener(v -> showDatePicker(editFechaFin));

        LinearLayout progressBar = findViewById(R.id.progressContainer);
        ExtendedFloatingActionButton btnNext = findViewById(R.id.btnNext);

        TextInputLayout layoutTipo = findViewById(R.id.layoutTipoEvento);
        layoutTipo.setHint(R.string.iec_eventos_hint);

        AutoCompleteTextView spinnerTipo = findViewById(R.id.spinnerTipoEventoIec);
        String[] tiposUi = getResources().getStringArray(R.array.iec_eventos_tipo_array);
        spinnerTipo.setAdapter(new ArrayAdapter<>(
                this, android.R.layout.simple_dropdown_item_1line, tiposUi));
        spinnerTipo.setText(tiposUi[0], false);
        spinnerTipo.setOnItemClickListener((parent, view, position, id) -> tipoSeleccionado = position);

        btnNext.setOnClickListener(v -> {
            if (!validarFechas(editFechaInicio, editFechaFin)) return;

            final int registroFinal = REGISTROS[tipoSeleccionado];
            final String seleccion = AUDIT_TIPOS[tipoSeleccionado];

            String fechaInicio = obtenerFechaInterna(editFechaInicio);
            String fechaFin = obtenerFechaInterna(editFechaFin);
            ConnectionConfig config = SessionManager.getInstance().getConnectionConfig();

            btnNext.setEnabled(false);
            editFechaInicio.setEnabled(false);
            editFechaFin.setEnabled(false);
            progressBar.setVisibility(View.VISIBLE);

            new Thread(() -> {
                try {
                    Iec870EventsReader.Resultado res = Iec870EventsReader.leerEventos(
                            IecEventsActivity.this, config, registroFinal, fechaInicio, fechaFin);

                    auditarLectura(res.serie, seleccion, registroFinal, fechaInicio, fechaFin,
                            res.filas.size(), res.avisos, null);

                    if (res.filas.isEmpty()) {
                        runOnUiThread(() -> {
                            restaurarUi(progressBar, btnNext, editFechaInicio, editFechaFin);
                            new androidx.appcompat.app.AlertDialog.Builder(IecEventsActivity.this)
                                    .setTitle(R.string.iec_eventos_sin_titulo)
                                    .setMessage(registroFinal == Iec870Events.REG_TODOS
                                            ? R.string.iec_eventos_sin_todos
                                            : R.string.iec_eventos_sin_tipo)
                                    .setPositiveButton(R.string.aceptar, null)
                                    .show();
                        });
                        return;
                    }

                    Intent intent = new Intent(IecEventsActivity.this, ResultadosIecEventsActivity.class);
                    intent.putExtra(ResultadosIecEventsActivity.EXTRA_EVENTOS, res.filas);
                    intent.putExtra(ResultadosIecEventsActivity.EXTRA_CNT_ID, res.serie);

                    runOnUiThread(() -> {
                        restaurarUi(progressBar, btnNext, editFechaInicio, editFechaFin);
                        if (!res.avisos.isEmpty()) {
                            Toast.makeText(IecEventsActivity.this,
                                    getString(R.string.iec_eventos_avisos,
                                            android.text.TextUtils.join("\n", res.avisos)),
                                    Toast.LENGTH_LONG).show();
                        }
                        startActivity(intent);
                    });
                } catch (Exception e) {
                    e.printStackTrace();
                    auditarLectura(null, seleccion, registroFinal, fechaInicio, fechaFin,
                            0, null, e);
                    runOnUiThread(() -> {
                        restaurarUi(progressBar, btnNext, editFechaInicio, editFechaFin);
                        new androidx.appcompat.app.AlertDialog.Builder(IecEventsActivity.this)
                                .setTitle(R.string.error_lectura_iec_titulo)
                                .setMessage(getString(R.string.iec_eventos_error_lectura, e.getMessage()))
                                .setPositiveButton(R.string.aceptar, null)
                                .show();
                    });
                }
            }).start();
        });
    }

    /**
     * Registra en la auditoría la lectura de eventos por IEC-870.
     * Si el contador devolvió avisos (registros que no se pudieron leer) el resultado es parcial.
     */
    private void auditarLectura(String serie, String tipoEvento, int registro, String fechaInicio,
                                String fechaFin, int eventos, java.util.List<String> avisos,
                                Exception error) {
        AuditEvento ev = AuditLog.evento(this, AuditTipo.EVENT_LOG_READ)
                .descripcion("Lectura de eventos")
                .contador(serie, "IEC-870")
                .detalle("tipo_evento", tipoEvento)
                .detalle("registro", registro)
                .detalle("fecha_inicio", fechaInicio.replace('/', '-'))
                .detalle("fecha_fin", fechaFin.replace('/', '-'));
        if (error != null) {
            ev.fallo("READ_FAILED", error.getMessage());
        } else {
            ev.detalle("eventos", eventos);
            if (avisos != null && !avisos.isEmpty()) {
                ev.parcial("PARTIAL_READ", android.text.TextUtils.join("; ", avisos));
            }
        }
        ev.registrar();
    }

    private void restaurarUi(LinearLayout progressBar, ExtendedFloatingActionButton btnNext,
                             EditText ini, EditText fin) {
        progressBar.setVisibility(View.GONE);
        btnNext.setEnabled(true);
        ini.setEnabled(true);
        fin.setEnabled(true);
    }

    private boolean validarFechas(EditText editFechaInicio, EditText editFechaFin) {
        String fechaInicio = obtenerFechaInterna(editFechaInicio);
        String fechaFin = obtenerFechaInterna(editFechaFin);

        if (fechaInicio.isEmpty()) {
            editFechaInicio.setError(getString(R.string.sel_fecha_inicio));
            editFechaInicio.requestFocus();
            return false;
        }
        if (fechaFin.isEmpty()) {
            editFechaFin.setError(getString(R.string.sel_fecha_fin));
            editFechaFin.requestFocus();
            return false;
        }
        try {
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy/MM/dd", Locale.US);
            sdf.setLenient(false);
            Date inicio = sdf.parse(fechaInicio);
            Date fin = sdf.parse(fechaFin);
            if (inicio.after(fin)) {
                editFechaInicio.setError(getString(R.string.err_fecha_inicio_posterior));
                return false;
            }
        } catch (ParseException e) {
            Toast.makeText(this, R.string.err_fecha_formato, Toast.LENGTH_SHORT).show();
            return false;
        }
        return true;
    }
}