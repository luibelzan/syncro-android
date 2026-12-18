package com.celnet.syncro;

import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.CheckBox;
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
import com.celnet.syncro.models.iec870.params.Iec870DeviceInfo;
import com.celnet.syncro.objects.iec870.params.Iec870InfoReader;
import com.celnet.syncro.models.iec870.params.Iec870PortConfig;
import com.celnet.syncro.session.ConnectionConfig;
import com.celnet.syncro.session.SessionManager;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;

/**
 * Configuración de puertos por IEC-870 (serie 1, serie 2 y óptico): casilla "modificar" por puerto,
 * velocidad y bits datos/paridad/stop (con "No Modificar"), y modo del puerto serie 1.
 * - "Leer": rellena el formulario con la configuración actual de los puertos (la información del
 *   equipo, solo lectura, se muestra ahora en IecIdsActivity).
 * - "Programar": escribe (ASDU 143) los puertos marcados; verificado con log solo para el serie 1.
 */
public class IecInfoActivity extends BaseActivity {

    /** Controles de un puerto. */
    private static class PuertoUi {
        CheckBox modificar;
        AutoCompleteTextView velocidad, params;
    }

    private PuertoUi puerto1, puerto2, optico;
    private EditText editModo;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_iec_info);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        puerto1 = crearPuerto(R.id.checkPort1, R.id.spinnerPort1Speed, R.id.spinnerPort1Params);
        puerto2 = crearPuerto(R.id.checkPort2, R.id.spinnerPort2Speed, R.id.spinnerPort2Params);
        optico = crearPuerto(R.id.checkOptical, R.id.spinnerOpticalSpeed, R.id.spinnerOpticalParams);
        editModo = findViewById(R.id.editPort1Mode);

        ExtendedFloatingActionButton btnRead = findViewById(R.id.btnRead);
        ExtendedFloatingActionButton btnNext = findViewById(R.id.btnNext);
        LinearLayout progressBar = findViewById(R.id.progressContainer);

        ConnectionConfig config = SessionManager.getInstance().getConnectionConfig();

        // ---------------- Leer ----------------
        btnRead.setOnClickListener(v -> {
            bloquear(true, btnRead, btnNext, progressBar);

            new Thread(() -> {
                try {
                    Iec870DeviceInfo info = Iec870InfoReader.leer(IecInfoActivity.this, config);
                    AuditLog.evento(IecInfoActivity.this, AuditTipo.PORT_CONFIG_READ)
                            .descripcion("Lectura de la configuración de puertos del contador")
                            .contador(info.serie, "IEC-870")
                            .registrar();

                    runOnUiThread(() -> {
                        bloquear(false, btnRead, btnNext, progressBar);
                        mostrarPuerto(puerto1, info.puerto1);
                        mostrarPuerto(puerto2, info.puerto2);
                        mostrarPuerto(optico, info.puertoOptico);
                        editModo.setText(String.valueOf(info.puerto1.modo));
                    });
                } catch (Exception e) {
                    e.printStackTrace();
                    AuditLog.evento(IecInfoActivity.this, AuditTipo.PORT_CONFIG_READ)
                            .descripcion("Lectura de la configuración de puertos del contador")
                            .contador(null, "IEC-870")
                            .fallo("READ_FAILED", e.getMessage())
                            .registrar();
                    runOnUiThread(() -> {
                        bloquear(false, btnRead, btnNext, progressBar);
                        mostrarError(R.string.iecinfo_error_leer, e);
                    });
                }
            }).start();
        });

        // ---------------- Programar ----------------
        btnNext.setOnClickListener(v -> {
            Iec870PortConfig p1 = leerPuerto(puerto1);
            Iec870PortConfig p2 = leerPuerto(puerto2);
            Iec870PortConfig po = leerPuerto(optico);
            if (p1 == null && p2 == null && po == null) {
                Toast.makeText(this, R.string.iecinfo_marcar_puerto, Toast.LENGTH_SHORT).show();
                return;
            }
            Integer modo = null;
            if (p1 != null && !editModo.getText().toString().trim().isEmpty()) {
                try {
                    modo = Integer.parseInt(editModo.getText().toString().trim());
                    if (modo < 0 || modo > 255) throw new NumberFormatException();
                } catch (NumberFormatException e) {
                    editModo.setError(getString(R.string.iecinfo_modo_rango));
                    editModo.requestFocus();
                    return;
                }
            }

            if (p1 != null) {
                p1.modo = modo != null ? modo : 0;
            }
            final Iec870PortConfig fp1 = p1, fp2 = p2, fpo = po;

            new AlertDialog.Builder(this)
                    .setTitle(R.string.iecinfo_programar_titulo)
                    .setMessage(getString(R.string.iecinfo_confirma,
                            resumenUi(p1) + (p1 != null
                                    ? getString(R.string.iecinfo_modo_n, String.valueOf(p1.modo)) : ""),
                            resumenUi(p2),
                            resumenUi(po)))
                    .setNegativeButton(R.string.cancelar, null)
                    .setPositiveButton(R.string.programar, (d, w) -> {
                        bloquear(true, btnRead, btnNext, progressBar);
                        new Thread(() -> {
                            try {
                                String serie = Iec870InfoReader.programar(IecInfoActivity.this, config,
                                        fp1, fp2, fpo);
                                auditarProgramacion(serie, fp1, fp2, fpo, null);
                                runOnUiThread(() -> {
                                    bloquear(false, btnRead, btnNext, progressBar);
                                    Toast.makeText(IecInfoActivity.this,
                                            R.string.iecinfo_programada,
                                            Toast.LENGTH_LONG).show();
                                });
                            } catch (Exception e) {
                                e.printStackTrace();
                                auditarProgramacion(null, fp1, fp2, fpo, e);
                                runOnUiThread(() -> {
                                    bloquear(false, btnRead, btnNext, progressBar);
                                    mostrarError(R.string.iecinfo_error_programar, e);
                                });
                            }
                        }).start();
                    })
                    .show();
        });
    }

    private PuertoUi crearPuerto(int idCheck, int idVel, int idParams) {
        // Texto del desplegable para "sin cambios" (en el idioma de la app). No se compara por texto:
        // leerPuerto() trata cualquier valor no numérico / no reconocido como "no modificar".
        final String NO_MODIFICAR = getString(R.string.iecinfo_no_modificar);
        PuertoUi p = new PuertoUi();
        p.modificar = findViewById(idCheck);
        p.velocidad = findViewById(idVel);
        p.params = findViewById(idParams);

        // Velocidad: "No Modificar" + 300..115200
        String[] bauds = new String[Iec870PortConfig.BAUDS.length + 1];
        bauds[0] = NO_MODIFICAR;
        for (int i = 0; i < Iec870PortConfig.BAUDS.length; i++) {
            bauds[i + 1] = String.valueOf(Iec870PortConfig.BAUDS[i]);
        }
        p.velocidad.setAdapter(adaptador(bauds));

        // Bits datos, paridad, stop: "No Modificar" + 7 No 1 ... 8 Impar 2 (índice = código 1..12)
        String[] params = new String[13];
        params[0] = NO_MODIFICAR;
        for (int c = 1; c <= 12; c++) {
            params[c] = new Iec870PortConfig(0, c).textoParams();
        }
        p.params.setAdapter(adaptador(params));

        p.velocidad.setText(NO_MODIFICAR, false);
        p.params.setText(NO_MODIFICAR, false);
        return p;
    }

    private ArrayAdapter<String> adaptador(String[] valores) {
        return new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, valores);
    }

    /** Vuelca en el formulario lo leído del contador. */
    private void mostrarPuerto(PuertoUi ui, Iec870PortConfig cfg) {
        if (cfg.baudios() > 0) ui.velocidad.setText(String.valueOf(cfg.baudios()), false);
        if (cfg.bitsDatos() > 0) ui.params.setText(cfg.textoParams(), false);
    }

    /**
     * Configuración a programar: null si el puerto no está marcado para modificar; con códigos 0 los
     * campos en "No Modificar".
     */
    private Iec870PortConfig leerPuerto(PuertoUi ui) {
        if (!ui.modificar.isChecked()) return null;
        int codVel = 0;
        try {
            codVel = Iec870PortConfig.codigoVelocidad(
                    Integer.parseInt(ui.velocidad.getText().toString().trim()));
        } catch (NumberFormatException ignored) {
            // "No Modificar"
        }
        int codParams = 0;
        String t = ui.params.getText().toString().trim();
        for (int c = 1; c <= 12; c++) {
            if (new Iec870PortConfig(0, c).textoParams().equals(t)) codParams = c;
        }
        return new Iec870PortConfig(codVel, codParams);
    }

    /** Resumen para mostrar al usuario (idioma de la app). */
    private String resumenUi(Iec870PortConfig c) {
        if (c == null) return getString(R.string.iecinfo_sin_cambios);
        return (c.baudios() > 0 ? getString(R.string.iecinfo_baudios, String.valueOf(c.baudios()))
                : getString(R.string.iecinfo_vel_sin_cambios)) + ", "
                + (c.bitsDatos() > 0 ? c.textoParams() : getString(R.string.iecinfo_params_sin_cambios));
    }

    /** Resumen para la auditoría: texto fijo en español, no se traduce. */
    private String resumen(Iec870PortConfig c) {
        if (c == null) return "sin cambios";
        return (c.baudios() > 0 ? c.baudios() + " baudios" : "velocidad sin cambios") + ", "
                + (c.bitsDatos() > 0 ? c.textoParams() : "bits/paridad/stop sin cambios");
    }

    /** Registra en la auditoría la programación (ASDU 143) de los puertos del contador. */
    private void auditarProgramacion(String serie, Iec870PortConfig p1, Iec870PortConfig p2,
                                     Iec870PortConfig po, Exception error) {
        AuditEvento ev = AuditLog.evento(this, AuditTipo.PORT_CONFIG_PROGRAM)
                .descripcion("Programación de la configuración de puertos del contador")
                .contador(serie, "IEC-870")
                .detalle("serie1", resumen(p1))
                .detalle("serie2", resumen(p2))
                .detalle("optico", resumen(po));
        if (p1 != null) {
            ev.detalle("modo_serie1", p1.modo);
        }
        if (error != null) {
            ev.fallo("PROGRAM_FAILED", error.getMessage());
        }
        ev.registrar();
    }

    private void bloquear(boolean leyendo, ExtendedFloatingActionButton btnRead,
                          ExtendedFloatingActionButton btnNext, LinearLayout progress) {
        btnRead.setEnabled(!leyendo);
        btnNext.setEnabled(!leyendo);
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