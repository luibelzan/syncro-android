package com.celnet.syncro;

import android.app.DatePickerDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AlertDialog;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.celnet.syncro.audit.AuditEvento;
import com.celnet.syncro.audit.AuditLog;
import com.celnet.syncro.audit.AuditTipo;
import com.celnet.syncro.objects.iec870.cierres.Iec870BillingReader;
import com.celnet.syncro.session.ConnectionConfig;
import com.celnet.syncro.session.SessionManager;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.android.material.textfield.TextInputLayout;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * Tarificación por IEC-870 (cierres). Tipos: Memorizados (contrato y fechas) y En
 * curso (solo contrato, sin fechas). Contratos: los mismos desplegables que en DLMS (contratos 1..3 y
 * "todos", este último en la posición 3 de {@code contratos_array}).
 */
public class IecCierresActivity extends BaseActivity {

    // Posiciones en iec_cierres_tipo_array (no se compara por texto, para que funcione en cualquier idioma)
    private static final int TIPO_MEMORIZADOS = 0;
    private static final int TIPO_EN_CURSO = 1;
    // Posición 3 de contratos_array = todos los contratos
    private static final int CONTRATO_TODOS = 3;

    private int tipoSeleccionado = TIPO_MEMORIZADOS;
    private int contratoSeleccionado = 0;

    private void showDatePicker(EditText editText) {
        Calendar calendar = Calendar.getInstance();
        DatePickerDialog dialog = new DatePickerDialog(
                this,
                (view, y, m, d) -> {
                    // Interno (yyyy/MM/dd) en el tag; visible dd/MM/yyyy
                    editText.setText(String.format(Locale.US, "%02d/%02d/%04d", d, m + 1, y));
                    editText.setTag(String.format(Locale.US, "%04d/%02d/%02d", y, m + 1, d));
                },
                calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH),
                calendar.get(Calendar.DAY_OF_MONTH));
        dialog.show();
    }

    private String obtenerFechaInterna(EditText editText) {
        Object tag = editText.getTag();
        return tag != null ? tag.toString() : "";
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_iec_cierres);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        TextInputLayout layoutFechaInicio = findViewById(R.id.layoutFechaInicio);
        TextInputLayout layoutFechaFin = findViewById(R.id.layoutFechaFin);

        // Tipo de cierre
        AutoCompleteTextView spinnerTipoCierre = findViewById(R.id.spinnerTipoCierre);
        String[] tipos = getResources().getStringArray(R.array.iec_cierres_tipo_array);
        spinnerTipoCierre.setAdapter(new ArrayAdapter<>(
                this, android.R.layout.simple_dropdown_item_1line, tipos));
        spinnerTipoCierre.setText(tipos[0], false);
        spinnerTipoCierre.setOnItemClickListener((parent, view, position, id) -> {
            tipoSeleccionado = position;
            actualizarVisibilidadFechas(position == TIPO_EN_CURSO, layoutFechaInicio, layoutFechaFin);
        });

        // Contrato
        AutoCompleteTextView spinnerContrato = findViewById(R.id.spinnerContrato);
        String[] contratosArray = getResources().getStringArray(R.array.contratos_array);
        spinnerContrato.setAdapter(new ArrayAdapter<>(
                this, android.R.layout.simple_dropdown_item_1line, contratosArray));
        if (contratosArray.length > 0) {
            spinnerContrato.setText(contratosArray[0], false);
        }
        spinnerContrato.setOnItemClickListener((parent, view, position, id) ->
                contratoSeleccionado = position);

        EditText editFechaInicio = findViewById(R.id.editFechaInicio);
        EditText editFechaFin = findViewById(R.id.editFechaFin);
        editFechaInicio.setOnClickListener(v -> showDatePicker(editFechaInicio));
        editFechaFin.setOnClickListener(v -> showDatePicker(editFechaFin));

        LinearLayout progressBar = findViewById(R.id.progressContainer);
        ExtendedFloatingActionButton btnNext = findViewById(R.id.btnNext);

        btnNext.setOnClickListener(v -> {
            boolean enCurso = (tipoSeleccionado == TIPO_EN_CURSO);
            if (!enCurso && !validarFechas(editFechaInicio, editFechaFin)) {
                return;
            }

            String fechaInicio = obtenerFechaInterna(editFechaInicio);
            String fechaFin = obtenerFechaInterna(editFechaFin);

            int posicion = contratoSeleccionado;
            // Posición 3 = todos los contratos (misma convención que en DLMS)
            int[] contratos = (posicion == CONTRATO_TODOS) ? new int[]{1, 2, 3} : new int[]{posicion + 1};

            ConnectionConfig config = SessionManager.getInstance().getConnectionConfig();

            bloquear(true, btnNext, spinnerTipoCierre, spinnerContrato,
                    editFechaInicio, editFechaFin, progressBar);

            new Thread(() -> {
                try {
                    Iec870BillingReader.Resultado res = enCurso
                            ? Iec870BillingReader.leerEnCurso(
                            IecCierresActivity.this, config, contratos)
                            : Iec870BillingReader.leerMemorizados(
                            IecCierresActivity.this, config, contratos,
                            fechaInicio, fechaFin);

                    auditarLectura(res.serie, enCurso, contratos, fechaInicio, fechaFin,
                            res.registros.size(), null);

                    runOnUiThread(() -> {
                        bloquear(false, btnNext, spinnerTipoCierre, spinnerContrato,
                                editFechaInicio, editFechaFin, progressBar);
                        if (res.registros.isEmpty()) {
                            new AlertDialog.Builder(IecCierresActivity.this)
                                    .setTitle(R.string.iec_cierres_sin_titulo)
                                    .setMessage(enCurso
                                            ? getString(R.string.iec_cierres_sin_en_curso)
                                            : getString(R.string.iec_cierres_sin_memorizados,
                                            editFechaInicio.getText(), editFechaFin.getText()))
                                    .setPositiveButton(R.string.aceptar, null)
                                    .show();
                            return;
                        }
                        Intent intent = new Intent(IecCierresActivity.this,
                                ResultadosIecCierresActivity.class);
                        intent.putExtra(ResultadosIecCierresActivity.EXTRA_REGISTROS, res.registros);
                        intent.putExtra("cntId", res.serie);
                        intent.putExtra(ResultadosIecCierresActivity.EXTRA_TITULO,
                                enCurso ? getString(R.string.iec_cierres_titulo_en_curso)
                                        : getString(R.string.iec_cierres_titulo_memorizados));
                        intent.putExtra(ResultadosIecCierresActivity.EXTRA_EN_CURSO, enCurso);
                        startActivity(intent);
                    });
                } catch (Exception e) {
                    e.printStackTrace();
                    auditarLectura(null, enCurso, contratos, fechaInicio, fechaFin, 0, e);
                    runOnUiThread(() -> {
                        bloquear(false, btnNext, spinnerTipoCierre, spinnerContrato,
                                editFechaInicio, editFechaFin, progressBar);
                        new AlertDialog.Builder(IecCierresActivity.this)
                                .setTitle(R.string.error_lectura_iec_titulo)
                                .setMessage(getString(R.string.cierres_error_lectura, e.getMessage()))
                                .setPositiveButton(R.string.aceptar, null)
                                .show();
                    });
                }
            }).start();
        });
    }

    /**
     * Registra en la auditoría la lectura de cierres por IEC-870 (correcta o fallida).
     * Un resultado sin registros no es un fallo: se anota con registros = 0.
     */
    private void auditarLectura(String serie, boolean enCurso, int[] contratos,
                                String fechaInicio, String fechaFin, int registros,
                                Exception error) {
        StringBuilder lista = new StringBuilder();
        for (int c : contratos) {
            if (lista.length() > 0) lista.append(',');
            lista.append(c);
        }
        AuditEvento ev = AuditLog.evento(this, AuditTipo.BILLING_READ)
                .descripcion(enCurso ? "Lectura de cierres en curso" : "Lectura de cierres memorizados")
                .contador(serie, "IEC-870")
                .detalle("tipo_cierre", enCurso ? "EN_CURSO" : "MEMORIZADOS")
                .detalle("contratos", lista.toString());
        if (!enCurso) {
            ev.detalle("fecha_inicio", fechaInicio.replace('/', '-'))
                    .detalle("fecha_fin", fechaFin.replace('/', '-'));
        }
        if (error != null) {
            ev.fallo("READ_FAILED", error.getMessage());
        } else {
            ev.detalle("registros", registros);
        }
        ev.registrar();
    }

    private void actualizarVisibilidadFechas(boolean enCurso, TextInputLayout inicio, TextInputLayout fin) {
        int vis = enCurso ? View.GONE : View.VISIBLE;
        inicio.setVisibility(vis);
        fin.setVisibility(vis);
    }

    private void bloquear(boolean leyendo, ExtendedFloatingActionButton btnNext,
                          AutoCompleteTextView tipo, AutoCompleteTextView contrato,
                          EditText inicio, EditText fin, LinearLayout progress) {
        btnNext.setEnabled(!leyendo);
        tipo.setEnabled(!leyendo);
        contrato.setEnabled(!leyendo);
        inicio.setEnabled(!leyendo);
        fin.setEnabled(!leyendo);
        progress.setVisibility(leyendo ? View.VISIBLE : View.GONE);
    }

    private boolean validarFechas(EditText editFechaInicio, EditText editFechaFin) {
        String fechaInicio = obtenerFechaInterna(editFechaInicio);
        String fechaFin = obtenerFechaInterna(editFechaFin);

        if (fechaInicio.isEmpty()) {
            Toast.makeText(this, R.string.err_fecha_inicio_vacia, Toast.LENGTH_SHORT).show();
            return false;
        }
        if (fechaFin.isEmpty()) {
            Toast.makeText(this, R.string.err_fecha_fin_vacia, Toast.LENGTH_SHORT).show();
            return false;
        }
        try {
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy/MM/dd", Locale.US);
            sdf.setLenient(false);
            Date inicio = sdf.parse(fechaInicio);
            Date fin = sdf.parse(fechaFin);
            if (inicio.after(fin)) {
                Toast.makeText(this, R.string.err_fecha_inicio_posterior, Toast.LENGTH_LONG).show();
                return false;
            }
        } catch (Exception e) {
            Toast.makeText(this, R.string.err_fecha_formato, Toast.LENGTH_SHORT).show();
            return false;
        }
        return true;
    }
}