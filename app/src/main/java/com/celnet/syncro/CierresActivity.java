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
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.celnet.syncro.audit.AuditEvento;
import com.celnet.syncro.audit.AuditLog;
import com.celnet.syncro.audit.AuditTipo;
import com.celnet.syncro.client.DLMSConnection;
import com.celnet.syncro.models.cierres.CierreEnCursoFila;
import com.celnet.syncro.models.cierres.CierreFila;
import com.celnet.syncro.models.cierres.CierreMensualFila;
import com.celnet.syncro.objects.pricing.CurrentBillingReader;
import com.celnet.syncro.objects.pricing.DailyBillingS05;
import com.celnet.syncro.objects.pricing.MonthlyBillingS04;
import com.celnet.syncro.session.ConnectionConfig;
import com.celnet.syncro.session.SessionManager;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.android.material.textfield.TextInputLayout;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

public class CierresActivity extends BaseActivity {

    // Posición de cada tipo en cierres_array (se compara por posición, no por texto, para que
    // no dependa del idioma de la app).
    private static final int TIPO_S05 = 0;   // Diarios
    private static final int TIPO_S04 = 1;   // Mensuales
    private static final int TIPO_S27 = 2;   // Actuales
    private static final int CONTRATO_TODOS = 3;

    // Texto fijo (siempre en español) para el registro de auditoría
    private static final String[] AUDIT_NOMBRES = {"Diarios (S05)", "Mensuales (S04)", "Actuales (S27)"};
    private static final String[] AUDIT_CODIGOS = {"S05", "S04", "S27"};

    private int tipoSeleccionado = TIPO_S05;
    private int contratoSeleccionado = 0;

    private void showDatePicker(EditText editText) {
        Calendar calendar = Calendar.getInstance();
        int year = calendar.get(Calendar.YEAR);
        int month = calendar.get(Calendar.MONTH);
        int day = calendar.get(Calendar.DAY_OF_MONTH);

        DatePickerDialog datePickerDialog = new DatePickerDialog(
                this,
                (view, selectedYear, selectedMonth, selectedDay) -> {
                    // Valor interno (el que esperan los métodos de lectura DLMS): sin tocar
                    String fechaInterna = selectedYear + "/" +
                            String.format(Locale.US, "%02d", selectedMonth + 1) + "/" +
                            String.format(Locale.US, "%02d", selectedDay);

                    // Valor mostrado en pantalla: dd/MM/yyyy
                    String fechaMostrada = String.format(Locale.US, "%02d/%02d/%04d",
                            selectedDay, selectedMonth + 1, selectedYear);

                    editText.setText(fechaMostrada);
                    editText.setTag(fechaInterna);
                },
                year, month, day);
        datePickerDialog.show();
    }

    /** Devuelve la fecha en formato interno yyyy/MM/dd guardada en el tag del EditText. */
    private String obtenerFechaInterna(EditText editText) {
        Object tag = editText.getTag();
        return tag != null ? tag.toString() : "";
    }

    private void actualizarVisibilidadFechas(int tipo,
                                             TextInputLayout layoutFechaInicio,
                                             TextInputLayout layoutFechaFin) {
        boolean esEnCurso = (tipo == TIPO_S27);
        layoutFechaInicio.setVisibility(esEnCurso ? View.GONE : View.VISIBLE);
        layoutFechaFin.setVisibility(esEnCurso ? View.GONE : View.VISIBLE);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_cierres);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        TextInputLayout layoutFechaInicio = findViewById(R.id.layoutFechaInicio);
        TextInputLayout layoutFechaFin = findViewById(R.id.layoutFechaFin);

        // Desplegable de tipo de cierre
        AutoCompleteTextView spinnerTipoCierre = findViewById(R.id.spinnerTipoCierre);
        String[] tiposCierre = getResources().getStringArray(R.array.cierres_array);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this, android.R.layout.simple_dropdown_item_1line, tiposCierre);
        spinnerTipoCierre.setAdapter(adapter);

        // Selección por defecto (equivalente al comportamiento del Spinner original)
        if (tiposCierre.length > 0) {
            spinnerTipoCierre.setText(tiposCierre[0], false);
            actualizarVisibilidadFechas(TIPO_S05, layoutFechaInicio, layoutFechaFin);
        }

        spinnerTipoCierre.setOnItemClickListener((parent, view, position, id) -> {
            tipoSeleccionado = position;
            actualizarVisibilidadFechas(position, layoutFechaInicio, layoutFechaFin);
        });

        // Desplegable de contratos
        AutoCompleteTextView spinnerContrato = findViewById(R.id.spinnerContrato);
        String[] contratosArray = getResources().getStringArray(R.array.contratos_array);
        ArrayAdapter<String> adapter2 = new ArrayAdapter<>(
                this, android.R.layout.simple_dropdown_item_1line, contratosArray);
        spinnerContrato.setAdapter(adapter2);
        if (contratosArray.length > 0) {
            spinnerContrato.setText(contratosArray[0], false);
        }
        spinnerContrato.setOnItemClickListener((parent, view, position, id) -> contratoSeleccionado = position);

        EditText editFechaInicio = findViewById(R.id.editFechaInicio);
        EditText editFechaFin = findViewById(R.id.editFechaFin);
        editFechaInicio.setOnClickListener(v -> showDatePicker(editFechaInicio));
        editFechaFin.setOnClickListener(v -> showDatePicker(editFechaFin));

        LinearLayout progressBar = findViewById(R.id.progressContainer);

        ExtendedFloatingActionButton btnNext = findViewById(R.id.btnNext);

        btnNext.setOnClickListener(v -> {

            final int tipoCierre = tipoSeleccionado;

            if (!validarFechasCierre(
                    tipoCierre == TIPO_S27,
                    editFechaInicio,
                    editFechaFin)) {

                return;
            }

            String fechaInicio = obtenerFechaInterna(editFechaInicio);
            String fechaFin = obtenerFechaInterna(editFechaFin);

            int posicionContrato = contratoSeleccionado;
            int contrato = posicionContrato + 1;

            ConnectionConfig config = SessionManager.getInstance().getConnectionConfig();

            // Bloquear interacción mientras carga
            btnNext.setEnabled(false);
            spinnerTipoCierre.setEnabled(false);
            spinnerContrato.setEnabled(false);
            editFechaInicio.setEnabled(false);
            editFechaFin.setEnabled(false);
            progressBar.setVisibility(View.VISIBLE);

            int contratoFinal = contrato;
            int posicionContratoFinal = posicionContrato;

            // 🔹 Hilo secundario para evitar NetworkOnMainThreadException
            new Thread(() -> {
                String serie = null;
                int registros = 0;
                DLMSConnection conn = (config.getType() == ConnectionConfig.ConnectionType.BLUETOOTH)
                        ? new DLMSConnection(config.getBluetoothDeviceName())
                        : new DLMSConnection(config.getIp(), config.getPort());

                try {
                    DLMSConnection.ConnectionResult res = conn.connectWithAutoDetect(CierresActivity.this);
                    serie = res.serialNumber;

                    // Leer curvas
                    if (tipoCierre == TIPO_S05) {
                        ArrayList<CierreFila> datos;

                        if (posicionContratoFinal == CONTRATO_TODOS) {
                            datos = DailyBillingS05.leerS05Todos(res.reader, fechaInicio, fechaFin);
                        } else {
                            datos = DailyBillingS05.leerS05(res.reader, fechaInicio, fechaFin, contratoFinal);
                        }
                        registros = datos.size();

                        runOnUiThread(() -> {
                            progressBar.setVisibility(View.GONE);
                            reactivarControles(btnNext, spinnerTipoCierre, spinnerContrato, editFechaInicio, editFechaFin);
                            Intent intent = new Intent(CierresActivity.this,
                                    ResultadosCierresActivity.class);
                            intent.putParcelableArrayListExtra("datos_cierres_tabla", datos);
                            intent.putExtra("cntId", res.serialNumber);
                            startActivity(intent);
                        });
                    } else if (tipoCierre == TIPO_S04) {
                        ArrayList<CierreMensualFila> datos;

                        if (posicionContratoFinal == CONTRATO_TODOS) {
                            datos = MonthlyBillingS04.leerS04Todos(res.reader, fechaInicio, fechaFin);
                        } else {
                            datos = MonthlyBillingS04.leerS04(res.reader, fechaInicio, fechaFin, contratoFinal);
                        }
                        registros = datos.size();

                        runOnUiThread(() -> {
                            progressBar.setVisibility(View.GONE);
                            reactivarControles(btnNext, spinnerTipoCierre, spinnerContrato, editFechaInicio, editFechaFin);
                            Intent intent = new Intent(CierresActivity.this,
                                    ResultadosCierresMensualesActivity.class);
                            intent.putParcelableArrayListExtra("datos_cierres_tabla", datos);
                            intent.putExtra("cntId", res.serialNumber);
                            startActivity(intent);
                        });
                    } else if (tipoCierre == TIPO_S27) {
                        ArrayList<CierreEnCursoFila> datos;

                        if (posicionContratoFinal == CONTRATO_TODOS) {
                            datos = CurrentBillingReader.readCurrentBilling(res.reader);
                        } else {
                            datos = CurrentBillingReader.readCurrentBilling(res.reader, contratoFinal);
                        }
                        registros = datos.size();

                        runOnUiThread(() -> {
                            progressBar.setVisibility(View.GONE);
                            reactivarControles(btnNext, spinnerTipoCierre, spinnerContrato, editFechaInicio, editFechaFin);
                            Intent intent = new Intent(CierresActivity.this, ResultadosCierresEnCursoActivity.class);
                            intent.putParcelableArrayListExtra("datos_cierres_tabla", datos);
                            intent.putExtra("cntId", res.serialNumber);
                            startActivity(intent);
                        });
                    }

                    auditarLectura(tipoCierre, posicionContratoFinal == CONTRATO_TODOS ? "TODOS" : String.valueOf(contratoFinal),
                            fechaInicio, fechaFin, serie, registros, null);
                } catch (Exception e) {
                    e.printStackTrace();
                    auditarLectura(tipoCierre, posicionContratoFinal == CONTRATO_TODOS ? "TODOS" : String.valueOf(contratoFinal),
                            fechaInicio, fechaFin, serie, 0, e);
                    runOnUiThread(() -> {
                        progressBar.setVisibility(View.GONE);
                        reactivarControles(btnNext, spinnerTipoCierre, spinnerContrato, editFechaInicio, editFechaFin);

                        new androidx.appcompat.app.AlertDialog.Builder(CierresActivity.this)
                                .setTitle(R.string.error_lectura_titulo)
                                .setMessage(getString(R.string.cierres_error_lectura, e.getMessage()))
                                .setPositiveButton(R.string.aceptar, null)
                                .setCancelable(true)
                                .show();
                    });
                } finally {
                    conn.close();
                }
            }).start();
        });
    }

    /**
     * Auditoría de la lectura de cierres (éxito o fallo). tipoCierre se anota como S05, S04 o S27;
     * las fechas (no aplican a S27) como yyyy-MM-dd.
     */
    private void auditarLectura(int tipoCierre, String contrato, String fechaInicio,
                                String fechaFin, String serie, int registros, Exception error) {
        String codigo = AUDIT_CODIGOS[tipoCierre];

        AuditEvento ev = AuditLog.evento(this, AuditTipo.BILLING_READ)
                .descripcion("Lectura de cierres " + AUDIT_NOMBRES[tipoCierre])
                .contador(serie, "DLMS")
                .detalle("tipo_cierre", codigo)
                .detalle("contrato", contrato);
        if (!codigo.equals("S27")) {
            ev.detalle("fecha_inicio", fechaInicio.replace('/', '-'))
                    .detalle("fecha_fin", fechaFin.replace('/', '-'));
        }
        if (error == null) {
            ev.detalle("registros", registros);
        } else {
            ev.fallo("READ_FAILED", error.getMessage());
        }
        ev.registrar();
    }

    private void reactivarControles(ExtendedFloatingActionButton btnNext,
                                    AutoCompleteTextView spinnerTipoCierre,
                                    AutoCompleteTextView spinnerContrato,
                                    EditText editFechaInicio,
                                    EditText editFechaFin) {
        btnNext.setEnabled(true);
        spinnerTipoCierre.setEnabled(true);
        spinnerContrato.setEnabled(true);
        editFechaInicio.setEnabled(true);
        editFechaFin.setEnabled(true);
    }

    private boolean validarFechasCierre(boolean esEnCurso,
                                        EditText editFechaInicio,
                                        EditText editFechaFin) {

        // S27 no necesita fechas
        if (esEnCurso) {
            return true;
        }

        String fechaInicio = obtenerFechaInterna(editFechaInicio);
        String fechaFin = obtenerFechaInterna(editFechaFin);

        if (fechaInicio.isEmpty()) {
            Toast.makeText(
                    this,
                    R.string.err_fecha_inicio_vacia,
                    Toast.LENGTH_SHORT
            ).show();
            return false;
        }

        if (fechaFin.isEmpty()) {
            Toast.makeText(
                    this,
                    R.string.err_fecha_fin_vacia,
                    Toast.LENGTH_SHORT
            ).show();
            return false;
        }

        try {

            SimpleDateFormat sdf =
                    new SimpleDateFormat("yyyy/MM/dd", Locale.US);

            sdf.setLenient(false);

            Date inicio = sdf.parse(fechaInicio);
            Date fin = sdf.parse(fechaFin);

            if (inicio.after(fin)) {

                Toast.makeText(
                        this,
                        R.string.err_fecha_inicio_posterior,
                        Toast.LENGTH_LONG
                ).show();

                return false;
            }

        } catch (Exception e) {

            Toast.makeText(
                    this,
                    R.string.err_fecha_formato,
                    Toast.LENGTH_SHORT
            ).show();

            return false;
        }

        return true;
    }
}