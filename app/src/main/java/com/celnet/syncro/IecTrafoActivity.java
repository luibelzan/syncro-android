package com.celnet.syncro;

import android.os.Bundle;
import android.view.View;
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
import com.celnet.syncro.models.iec870.params.Iec870TrafoRatio;
import com.celnet.syncro.objects.iec870.params.Iec870TrafoReader;
import com.celnet.syncro.session.ConnectionConfig;
import com.celnet.syncro.session.SessionManager;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;

/**
 * Relación de transformación por IEC-870: tensión (deciVolts) e intensidad
 * (deciAmps), primario / secundario.
 * - "Leer": lee los cuatro valores del contador y los vuelca en el formulario.
 * - "Programar": valida y escribe los cuatro valores (ASDU 158); el contador exige el modo de
 *   escritura activado en el CN.
 */
public class IecTrafoActivity extends BaseActivity {

    private static final long MAX_UINT32 = 4294967295L;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_iec_trafo);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        EditText editVPrim = findViewById(R.id.editVoltagePrimary);
        EditText editVSec = findViewById(R.id.editVoltageSecondary);
        EditText editIPrim = findViewById(R.id.editCurrentPrimary);
        EditText editISec = findViewById(R.id.editCurrentSecondary);
        ExtendedFloatingActionButton btnRead = findViewById(R.id.btnRead);
        ExtendedFloatingActionButton btnNext = findViewById(R.id.btnNext);
        LinearLayout progressBar = findViewById(R.id.progressContainer);

        ConnectionConfig config = SessionManager.getInstance().getConnectionConfig();

        // ---------------- Leer ----------------
        btnRead.setOnClickListener(v -> {
            bloquear(true, btnRead, btnNext, progressBar);

            new Thread(() -> {
                try {
                    Iec870TrafoRatio rt = Iec870TrafoReader.leer(IecTrafoActivity.this, config);
                    auditar(AuditTipo.TRAFO_RATIO_READ, "Lectura de la relación de transformación", rt, null);

                    runOnUiThread(() -> {
                        bloquear(false, btnRead, btnNext, progressBar);
                        editVPrim.setText(String.valueOf(rt.tensionPrimariaDv));
                        editVSec.setText(String.valueOf(rt.tensionSecundariaDv));
                        editIPrim.setText(String.valueOf(rt.corrientePrimariaDa));
                        editISec.setText(String.valueOf(rt.corrienteSecundariaDa));
                    });
                } catch (Exception e) {
                    e.printStackTrace();
                    auditar(AuditTipo.TRAFO_RATIO_READ, "Lectura de la relación de transformación", null, e);
                    runOnUiThread(() -> {
                        bloquear(false, btnRead, btnNext, progressBar);
                        mostrarError(R.string.iectrafo_error_leer, e);
                    });
                }
            }).start();
        });

        // ---------------- Programar ----------------
        btnNext.setOnClickListener(v -> {
            Long vPrim = leerValor(editVPrim);
            Long vSec = leerValor(editVSec);
            Long iPrim = leerValor(editIPrim);
            Long iSec = leerValor(editISec);
            if (vPrim == null || vSec == null || iPrim == null || iSec == null) {
                return;
            }

            Iec870TrafoRatio rt = new Iec870TrafoRatio(vPrim, vSec, iPrim, iSec);

            new AlertDialog.Builder(this)
                    .setTitle(R.string.iectrafo_programar_titulo)
                    .setMessage(getString(R.string.iectrafo_confirma,
                            String.valueOf(vPrim), String.valueOf(vSec),
                            String.valueOf(iPrim), String.valueOf(iSec)))
                    .setNegativeButton(R.string.cancelar, null)
                    .setPositiveButton(R.string.programar, (d, w) -> {
                        bloquear(true, btnRead, btnNext, progressBar);
                        new Thread(() -> {
                            try {
                                Iec870TrafoReader.programar(IecTrafoActivity.this, config, rt);
                                auditar(AuditTipo.TRAFO_RATIO_PROGRAM,
                                        "Programación de la relación de transformación", rt, null);
                                runOnUiThread(() -> {
                                    bloquear(false, btnRead, btnNext, progressBar);
                                    Toast.makeText(IecTrafoActivity.this,
                                            R.string.iectrafo_programada,
                                            Toast.LENGTH_LONG).show();
                                });
                            } catch (Exception e) {
                                e.printStackTrace();
                                auditar(AuditTipo.TRAFO_RATIO_PROGRAM,
                                        "Programación de la relación de transformación", rt, e);
                                runOnUiThread(() -> {
                                    bloquear(false, btnRead, btnNext, progressBar);
                                    mostrarError(R.string.iectrafo_error_programar, e);
                                });
                            }
                        }).start();
                    })
                    .show();
        });
    }

    /**
     * Registra en la auditoría la lectura o programación de la relación de transformación.
     * rt es el valor leído o el que se intentó programar (null si la lectura falló).
     */
    private void auditar(AuditTipo tipo, String descripcion, Iec870TrafoRatio rt, Exception error) {
        AuditEvento ev = AuditLog.evento(this, tipo)
                .descripcion(descripcion)
                .contador(null, "IEC-870");
        if (rt != null) {
            ev.detalle("tension_primaria_dv", rt.tensionPrimariaDv)
                    .detalle("tension_secundaria_dv", rt.tensionSecundariaDv)
                    .detalle("corriente_primaria_da", rt.corrientePrimariaDa)
                    .detalle("corriente_secundaria_da", rt.corrienteSecundariaDa);
        }
        if (error != null) {
            ev.fallo(tipo == AuditTipo.TRAFO_RATIO_READ ? "READ_FAILED" : "PROGRAM_FAILED",
                    error.getMessage());
        }
        ev.registrar();
    }

    /** Valor entero positivo (uint32) del campo; null y error en el campo si no es válido. */
    private Long leerValor(EditText campo) {
        String texto = campo.getText().toString().trim();
        if (texto.isEmpty()) {
            campo.setError(getString(R.string.campo_obligatorio));
            campo.requestFocus();
            return null;
        }
        long valor;
        try {
            valor = Long.parseLong(texto);
        } catch (NumberFormatException e) {
            campo.setError(getString(R.string.numero_invalido));
            campo.requestFocus();
            return null;
        }
        if (valor <= 0 || valor > MAX_UINT32) {
            campo.setError(getString(R.string.iectrafo_rango, String.valueOf(MAX_UINT32)));
            campo.requestFocus();
            return null;
        }
        return valor;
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