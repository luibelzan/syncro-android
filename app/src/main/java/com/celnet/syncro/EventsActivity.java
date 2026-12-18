package com.celnet.syncro;

import android.app.DatePickerDialog;
import android.content.Intent;
import android.os.Bundle;
import android.transition.AutoTransition;
import android.transition.TransitionManager;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageButton;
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
import com.celnet.syncro.models.events.EventFila;
import com.celnet.syncro.objects.events.CommonEventLog;
import com.celnet.syncro.objects.events.CorrectSecurityOpsEventLog;
import com.celnet.syncro.objects.events.DemandMgmntEventLog;
import com.celnet.syncro.objects.events.DisconnectEventLog;
import com.celnet.syncro.objects.events.ExpPowContractEventLog;
import com.celnet.syncro.objects.events.FailedSecurityOpsEventLog;
import com.celnet.syncro.objects.events.FinishedPQEventLog;
import com.celnet.syncro.objects.events.FirmwareEventLog;
import com.celnet.syncro.objects.events.FraudEventLog;
import com.celnet.syncro.objects.events.PowContractEventLog;
import com.celnet.syncro.objects.events.PowerQualityEventLog;
import com.celnet.syncro.objects.events.StandarEventLogReader;
import com.celnet.syncro.objects.events.SyncEventLog;
import com.celnet.syncro.session.ConnectionConfig;
import com.celnet.syncro.session.SessionManager;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class EventsActivity extends BaseActivity {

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

    /**
     * Alterna la visibilidad de un grupo desplegable con una animación sencilla
     * y rota la flecha del botón que lo controla.
     */
    private void alternarDespliegue(ViewGroup contenedorAnimado, View grupo, ImageButton flecha) {
        boolean expandiendo = grupo.getVisibility() != View.VISIBLE;
        TransitionManager.beginDelayedTransition(contenedorAnimado, new AutoTransition());
        grupo.setVisibility(expandiendo ? View.VISIBLE : View.GONE);
        flecha.animate().rotation(expandiendo ? 180f : 0f).setDuration(200).start();
    }

    /**
     * Sincroniza un checkbox "maestro" de categoría con sus checkboxes hijos:
     * marcar/desmarcar el maestro marca/desmarca todos los hijos, y marcar/desmarcar
     * cualquier hijo recalcula el estado del maestro (marcado solo si están todos).
     */
    private void sincronizarGrupo(MaterialCheckBox master, List<MaterialCheckBox> hijos) {
        final boolean[] actualizandoDesdeMaster = {false};

        CompoundButton.OnCheckedChangeListener listenerMaster = (buttonView, isChecked) -> {
            actualizandoDesdeMaster[0] = true;
            for (MaterialCheckBox cb : hijos) {
                cb.setChecked(isChecked);
            }
            actualizandoDesdeMaster[0] = false;
        };
        master.setOnCheckedChangeListener(listenerMaster);

        CompoundButton.OnCheckedChangeListener listenerHijo = (buttonView, isChecked) -> {
            if (actualizandoDesdeMaster[0]) return;
            boolean todosMarcados = true;
            for (MaterialCheckBox cb : hijos) {
                if (!cb.isChecked()) {
                    todosMarcados = false;
                    break;
                }
            }
            master.setOnCheckedChangeListener(null);
            master.setChecked(todosMarcados);
            master.setOnCheckedChangeListener(listenerMaster);
        };
        for (MaterialCheckBox cb : hijos) {
            cb.setOnCheckedChangeListener(listenerHijo);
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_events);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        // ===== Estándar (desplegable) =====
        ViewGroup wrapperEstandar = findViewById(R.id.wrapperEstandar);
        MaterialCheckBox cbEstandar = findViewById(R.id.cbEstandar);
        View groupEstandar = findViewById(R.id.groupEstandar);
        ImageButton btnExpandEstandar = findViewById(R.id.btnExpandEstandar);
        MaterialCheckBox cbStandard = findViewById(R.id.cbStandard);
        MaterialCheckBox cbImpPowContract = findViewById(R.id.cbImpPowContract);
        MaterialCheckBox cbFirmware = findViewById(R.id.cbFirmware);
        MaterialCheckBox cbSync = findViewById(R.id.cbSync);
        MaterialCheckBox cbExpPowContract = findViewById(R.id.cbExpPowContract);

        btnExpandEstandar.setOnClickListener(v ->
                alternarDespliegue(wrapperEstandar, groupEstandar, btnExpandEstandar));
        sincronizarGrupo(cbEstandar, Arrays.asList(
                cbStandard, cbImpPowContract, cbFirmware, cbSync, cbExpPowContract));

        // ===== Calidad (desplegable) =====
        ViewGroup wrapperCalidad = findViewById(R.id.wrapperCalidad);
        MaterialCheckBox cbCalidad = findViewById(R.id.cbCalidad);
        View groupCalidad = findViewById(R.id.groupCalidad);
        ImageButton btnExpandCalidad = findViewById(R.id.btnExpandCalidad);
        MaterialCheckBox cbPowerQuality = findViewById(R.id.cbPowerQuality);
        MaterialCheckBox cbFinishedPQ = findViewById(R.id.cbFinishedPQ);

        btnExpandCalidad.setOnClickListener(v ->
                alternarDespliegue(wrapperCalidad, groupCalidad, btnExpandCalidad));
        sincronizarGrupo(cbCalidad, Arrays.asList(cbPowerQuality, cbFinishedPQ));

        // ===== Seguridad (desplegable) =====
        ViewGroup wrapperSeguridad = findViewById(R.id.wrapperSeguridad);
        MaterialCheckBox cbSeguridad = findViewById(R.id.cbSeguridad);
        View groupSeguridad = findViewById(R.id.groupSeguridad);
        ImageButton btnExpandSeguridad = findViewById(R.id.btnExpandSeguridad);
        MaterialCheckBox cbSecurityCorrect = findViewById(R.id.cbSecurityCorrect);
        MaterialCheckBox cbSecurityFailed = findViewById(R.id.cbSecurityFailed);

        btnExpandSeguridad.setOnClickListener(v ->
                alternarDespliegue(wrapperSeguridad, groupSeguridad, btnExpandSeguridad));
        sincronizarGrupo(cbSeguridad, Arrays.asList(cbSecurityCorrect, cbSecurityFailed));

        // ===== Categorías simples (1 subgrupo = la propia categoría) =====
        MaterialCheckBox cbIcp = findViewById(R.id.cbIcp);
        MaterialCheckBox cbFraude = findViewById(R.id.cbFraude);
        MaterialCheckBox cbDemanda = findViewById(R.id.cbDemanda);
        MaterialCheckBox cbComunicaciones = findViewById(R.id.cbComunicaciones);

        EditText editFechaInicio = findViewById(R.id.editFechaInicio);
        EditText editFechaFin = findViewById(R.id.editFechaFin);
        editFechaInicio.setOnClickListener(v -> showDatePicker(editFechaInicio));
        editFechaFin.setOnClickListener(v -> showDatePicker(editFechaFin));

        LinearLayout progressBar = findViewById(R.id.progressContainer);

        ExtendedFloatingActionButton btnNext = findViewById(R.id.btnNext);

        // Todos los checkboxes hoja (13), para validar que al menos uno esté marcado
        List<MaterialCheckBox> checkboxesHoja = Arrays.asList(
                cbStandard, cbFraude, cbIcp, cbImpPowContract, cbFirmware,
                cbPowerQuality, cbDemanda, cbComunicaciones, cbSync, cbFinishedPQ, cbExpPowContract,
                cbSecurityCorrect, cbSecurityFailed);

        btnNext.setOnClickListener(v -> {

            if (!validarFormulario(editFechaInicio, editFechaFin, checkboxesHoja)) {
                return;
            }

            String fechaInicio = obtenerFechaInterna(editFechaInicio);
            String fechaFin = obtenerFechaInterna(editFechaFin);
            ConnectionConfig config = SessionManager.getInstance().getConnectionConfig();

            // Bloquear interacción mientras carga
            btnNext.setEnabled(false);
            progressBar.setVisibility(View.VISIBLE);

            // Cada checkbox hoja marcado añade su índice original, con flexibilidad total
            List<Integer> eventosSeleccionados = new ArrayList<>();
            if (cbStandard.isChecked()) eventosSeleccionados.add(0);
            if (cbFraude.isChecked()) eventosSeleccionados.add(1);
            if (cbIcp.isChecked()) eventosSeleccionados.add(2);
            if (cbImpPowContract.isChecked()) eventosSeleccionados.add(3);
            if (cbFirmware.isChecked()) eventosSeleccionados.add(4);
            if (cbPowerQuality.isChecked()) eventosSeleccionados.add(5);
            if (cbDemanda.isChecked()) eventosSeleccionados.add(6);
            if (cbComunicaciones.isChecked()) eventosSeleccionados.add(7);
            if (cbSync.isChecked()) eventosSeleccionados.add(8);
            if (cbFinishedPQ.isChecked()) eventosSeleccionados.add(9);
            if (cbExpPowContract.isChecked()) eventosSeleccionados.add(10);
            if (cbSecurityCorrect.isChecked()) eventosSeleccionados.add(11);
            if (cbSecurityFailed.isChecked()) eventosSeleccionados.add(12);

            new Thread(() -> {
                String serie = null;
                DLMSConnection conn = (config.getType() == ConnectionConfig.ConnectionType.BLUETOOTH)
                        ? new DLMSConnection(config.getBluetoothDeviceName())
                        : new DLMSConnection(config.getIp(), config.getPort());

                try {
                    DLMSConnection.ConnectionResult res = conn.connectWithAutoDetect(EventsActivity.this);
                    serie = res.serialNumber;

                    ArrayList<EventFila> datos = new ArrayList<>();
                    List<String> tiposConError = new ArrayList<>();      // para la auditoría (fijo en español)
                    List<String> tiposConErrorUi = new ArrayList<>();    // para mostrar en pantalla (idioma de la app)

                    for (Integer event : eventosSeleccionados) {
                        try {
                            switch (event) {
                                case 0: datos.addAll(StandarEventLogReader.readStandardEventLog(this, res.reader, fechaInicio, fechaFin)); break;
                                case 1: datos.addAll(FraudEventLog.readFraudEventLog(this, res.reader, fechaInicio, fechaFin)); break;
                                case 2: datos.addAll(DisconnectEventLog.readDisconnectEventLog(this, res.reader, fechaInicio, fechaFin)); break;
                                case 3: datos.addAll(PowContractEventLog.readImpPowContractEventLog(this, res.reader, fechaInicio, fechaFin)); break;
                                case 4: datos.addAll(FirmwareEventLog.leerFirmwareEventLog(this, res.reader, fechaInicio, fechaFin)); break;
                                case 5: datos.addAll(PowerQualityEventLog.readPowerQualityEventLog(this, res.reader, fechaInicio, fechaFin)); break;
                                case 6: datos.addAll(DemandMgmntEventLog.readDemandMgmntEventLog(this, res.reader, fechaInicio, fechaFin)); break;
                                case 7: datos.addAll(CommonEventLog.leerCommonEventLog(this, res.reader, fechaInicio, fechaFin)); break;
                                case 8: datos.addAll(SyncEventLog.readSyncEventLog(this, res.reader, fechaInicio, fechaFin)); break;
                                case 9: datos.addAll(FinishedPQEventLog.readFinishedPQEventLog(this, res.reader, fechaInicio, fechaFin)); break;
                                case 10: datos.addAll(ExpPowContractEventLog.readExpPowContractEventLog(this, res.reader, fechaInicio, fechaFin)); break;
                                case 11: datos.addAll(CorrectSecurityOpsEventLog.readCorrectSecurityEventLog(this, res.reader, fechaInicio, fechaFin)); break;
                                case 12: datos.addAll(FailedSecurityOpsEventLog.readFailedSecurityEventLog(this, res.reader, fechaInicio, fechaFin)); break;
                            }
                        } catch (Exception e) {
                            e.printStackTrace();
                            tiposConError.add(nombreTipoEvento(event) + ": " + e.getMessage());
                            tiposConErrorUi.add(nombreTipoEventoUi(event) + ": " + e.getMessage());
                        }
                    }

                    auditarLectura(serie, eventosSeleccionados, tiposConError,
                            fechaInicio, fechaFin, datos.size(), null);

                    runOnUiThread(() -> {
                        progressBar.setVisibility(View.GONE);
                        btnNext.setEnabled(true);

                        if (!tiposConError.isEmpty()) {
                            Toast.makeText(EventsActivity.this,
                                    getString(R.string.evt_algunos_error,
                                            String.join("\n", tiposConErrorUi)),
                                    Toast.LENGTH_LONG).show();
                        }

                        Intent intent = new Intent(EventsActivity.this, ResultadosEventsActivity.class);
                        intent.putParcelableArrayListExtra("datos_event_tabla", datos);
                        intent.putExtra("cntId", res.serialNumber);
                        startActivity(intent);
                    });

                } catch (Exception e) {
                    e.printStackTrace();
                    auditarLectura(serie, eventosSeleccionados, null,
                            fechaInicio, fechaFin, 0, e);
                    runOnUiThread(() -> {
                        progressBar.setVisibility(View.GONE);
                        btnNext.setEnabled(true);

                        new androidx.appcompat.app.AlertDialog.Builder(EventsActivity.this)
                                .setTitle(R.string.error_lectura_titulo)
                                .setMessage(getString(R.string.evt_error_lectura_msg, e.getMessage()))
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
     * Auditoría de la lectura de eventos. Resultado: SUCCESS si se leyeron todos los tipos
     * pedidos, PARTIAL si alguno falló, FAILURE si no hubo conexión. Fechas como yyyy-MM-dd.
     */
    private void auditarLectura(String serie, List<Integer> tipos, List<String> tiposConError,
                                String fechaInicio, String fechaFin, int registros, Exception error) {
        StringBuilder pedidos = new StringBuilder();
        for (Integer t : tipos) {
            if (pedidos.length() > 0) pedidos.append(", ");
            pedidos.append(nombreTipoEvento(t));
        }
        AuditEvento ev = AuditLog.evento(this, AuditTipo.EVENT_LOG_READ)
                .descripcion("Lectura de registros de eventos")
                .contador(serie, "DLMS")
                .detalle("tipos_solicitados", pedidos.toString())
                .detalle("fecha_inicio", fechaInicio.replace('/', '-'))
                .detalle("fecha_fin", fechaFin.replace('/', '-'));
        if (error != null) {
            ev.fallo("READ_FAILED", error.getMessage());
        } else {
            ev.detalle("registros", registros);
            if (tiposConError != null && !tiposConError.isEmpty()) {
                ev.detalle("tipos_con_error", tiposConError.size());
                ev.parcial("EVENT_TYPE_READ_FAILED", String.join("; ", tiposConError));
            }
        }
        ev.registrar();
    }

    /** Nombre del tipo de evento para mostrar al usuario (idioma de la app). */
    private String nombreTipoEventoUi(int index) {
        switch (index) {
            case 0: return getString(R.string.evt_estandar);
            case 1: return getString(R.string.evt_fraude);
            case 2: return getString(R.string.icp);
            case 3: return getString(R.string.evt_contrato_imp);
            case 4: return getString(R.string.firmware);
            case 5: return getString(R.string.evt_calidad_suministro);
            case 6: return getString(R.string.evt_demanda);
            case 7: return getString(R.string.evt_comunicaciones);
            case 8: return getString(R.string.evt_sincronizacion);
            case 9: return getString(R.string.evt_fin_calidad);
            case 10: return getString(R.string.evt_contrato_exp);
            case 11: return getString(R.string.evt_seg_correctas);
            case 12: return getString(R.string.evt_seg_fallidas);
            default: return getString(R.string.evt_tipo_n, index);
        }
    }

    /** Nombre fijo en español: se usa solo en la auditoría, nunca se muestra ni se traduce. */
    private String nombreTipoEvento(int index) {
        switch (index) {
            case 0: return "Estándar";
            case 1: return "Fraude";
            case 2: return "ICP";
            case 3: return "Contrato de potencia (importación)";
            case 4: return "Firmware";
            case 5: return "Calidad de suministro";
            case 6: return "Demanda";
            case 7: return "Comunicaciones";
            case 8: return "Sincronización";
            case 9: return "Fin de evento de calidad";
            case 10: return "Contrato de potencia (exportación)";
            case 11: return "Operaciones de seguridad correctas";
            case 12: return "Operaciones de seguridad fallidas";
            default: return "Tipo de evento " + index;
        }
    }

    private boolean validarFormulario(EditText editFechaInicio,
                                      EditText editFechaFin,
                                      List<MaterialCheckBox> checkboxesHoja) {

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

        boolean algunaSeleccionada = false;
        for (MaterialCheckBox cb : checkboxesHoja) {
            if (cb.isChecked()) {
                algunaSeleccionada = true;
                break;
            }
        }

        if (!algunaSeleccionada) {
            Toast.makeText(this, R.string.evt_seleccione_tipo, Toast.LENGTH_LONG).show();
            return false;
        }

        return true;
    }
}