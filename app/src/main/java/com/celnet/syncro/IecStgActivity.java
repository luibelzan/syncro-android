package com.celnet.syncro;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.TextUtils;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.EditText;

import androidx.activity.EdgeToEdge;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.celnet.syncro.audit.AuditEvento;
import com.celnet.syncro.audit.AuditLog;
import com.celnet.syncro.audit.AuditTipo;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.List;

/**
 * Configuración del STG para IEC-870. Igual que StgActivity (DLMS), pero guarda sus datos en el
 * fichero de preferencias de IEC ("iec_ftp_config", el mismo de IecFtpActivity; las claves no
 * coinciden), de modo que no se mezcla con la configuración de DLMS.
 */
public class IecStgActivity extends BaseActivity {

    private static final int CNC_NAME_MAX_LENGTH = 13;

    /** Formatos de los reportes IEC-870 que se generan y envían. */
    public static final String FORMATO_EXCEL = "EXCEL (xlsx)";
    public static final String FORMATO_GISCE = "GISCE (json)";

    /**
     * Valores que se GUARDAN en las preferencias para "después de generar" y "después de enviar".
     * Son los textos históricos en español (no se traducen): los leen tal cual las pantallas de
     * resultados y Utils.gestionarArchivoTrasEnvio, y así las configuraciones ya guardadas siguen
     * siendo válidas. Mismo orden que stg_after_generate_ui_array / stg_after_send_ui_array, que son
     * los textos que ve el usuario (traducidos).
     */
    public static final String[] CLAVES_DESPUES_GENERAR = {
            "Guardar e intentar enviar al FTP inmediatamente",
            "Solo guardar para enviar al FTP mas tarde"};
    public static final String[] CLAVES_DESPUES_ENVIAR = {
            "Mover a la carpeta de backup del dispositivo",
            "Eliminar del dispositivo"};

    /** Valores guardados de la configuración STG de IEC (null = no guardado aún). */
    public static class Config {
        public String cncName = "Syncro";
        public String stgVersion = null;
        public String afterGenerate = null;
        public String afterSend = null;
        public String formato = FORMATO_EXCEL;

        /** true si los reportes deben generarse en JSON (GISCE). */
        public boolean esJson() {
            return FORMATO_GISCE.equals(formato);
        }
    }

    /** Lee la configuración STG de IEC. */
    public static Config cargar(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(IecFtpActivity.PREFS_NAME, MODE_PRIVATE);
        Config c = new Config();
        c.cncName = prefs.getString("cncName", "Syncro");
        c.stgVersion = prefs.getString("stgVersion", null);
        c.afterGenerate = prefs.getString("afterGenerate", null);
        c.afterSend = prefs.getString("afterSend", null);
        String f = prefs.getString("formato", FORMATO_EXCEL);
        c.formato = FORMATO_GISCE.equals(f) ? FORMATO_GISCE : FORMATO_EXCEL;
        return c;
    }

    private AutoCompleteTextView spinnerAfterGenerate, spinnerAfterSend, spinnerStgVersion, spinnerFormato;
    private EditText editCncName;
    private TextInputLayout layoutCncName;
    // Posición elegida en cada desplegable (se guarda la clave, no el texto mostrado)
    private int generarSeleccion = 0;
    private int enviarSeleccion = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_iec_stg);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        spinnerAfterGenerate = findViewById(R.id.spinnerAfterGenerate);
        spinnerAfterSend = findViewById(R.id.spinnerAfterSend);
        spinnerStgVersion = findViewById(R.id.spinnerStgVersion);
        spinnerFormato = findViewById(R.id.spinnerFormato);
        editCncName = findViewById(R.id.editCncName);
        layoutCncName = (TextInputLayout) editCncName.getParent().getParent();
        ExtendedFloatingActionButton btnNext = findViewById(R.id.btnNext);

        configurarDesplegable(spinnerAfterGenerate, R.array.stg_after_generate_ui_array);
        configurarDesplegable(spinnerAfterSend, R.array.stg_after_send_ui_array);
        configurarDesplegable(spinnerStgVersion, R.array.stgVersion_array);
        spinnerAfterGenerate.setOnItemClickListener((parent, view, position, id) -> generarSeleccion = position);
        spinnerAfterSend.setOnItemClickListener((parent, view, position, id) -> enviarSeleccion = position);
        spinnerFormato.setAdapter(new ArrayAdapter<>(this,
                android.R.layout.simple_dropdown_item_1line,
                new String[]{FORMATO_EXCEL, FORMATO_GISCE}));

        mostrarConfiguracion();

        btnNext.setOnClickListener(v -> {
            if (!validarFormulario()) {
                return;
            }
            guardarConfiguracion();
            finish();
        });
    }

    /** Asigna las opciones y deja seleccionada la primera. */
    private void configurarDesplegable(AutoCompleteTextView spinner, int arrayRes) {
        ArrayAdapter<CharSequence> adapter = ArrayAdapter.createFromResource(
                this, arrayRes, android.R.layout.simple_dropdown_item_1line);
        spinner.setAdapter(adapter);
        if (adapter.getCount() > 0) {
            spinner.setText(adapter.getItem(0).toString(), false);
        }
    }

    /** El nombre del concentrador no puede superar CNC_NAME_MAX_LENGTH caracteres. */
    private boolean validarFormulario() {
        String cncName = editCncName.getText() != null ? editCncName.getText().toString() : "";
        if (cncName.length() > CNC_NAME_MAX_LENGTH) {
            layoutCncName.setError(getString(R.string.stg_max_caracteres, CNC_NAME_MAX_LENGTH));
            editCncName.requestFocus();
            return false;
        }
        layoutCncName.setError(null);
        return true;
    }

    private void guardarConfiguracion() {
        Config ant = cargar(this);

        String cncNue = editCncName.getText().toString();
        String versionNue = spinnerStgVersion.getText().toString();
        String generarNue = CLAVES_DESPUES_GENERAR[generarSeleccion];
        String enviarNue = CLAVES_DESPUES_ENVIAR[enviarSeleccion];
        String formatoNue = FORMATO_GISCE.equals(spinnerFormato.getText().toString())
                ? FORMATO_GISCE : FORMATO_EXCEL;

        // Solo se audita si algo cambió (un valor aún no guardado cuenta como "")
        List<String> campos = new ArrayList<>();
        AuditEvento ev = AuditLog.evento(this, AuditTipo.STG_CONFIG_UPDATE)
                .descripcion("Cambio de la configuración STG de reportes (IEC-870)")
                .detalle("origen", "IEC-870");

        String cncAnt = ant.cncName != null ? ant.cncName : "";
        String versionAnt = ant.stgVersion != null ? ant.stgVersion : "";
        String generarAnt = ant.afterGenerate != null ? ant.afterGenerate : "";
        String enviarAnt = ant.afterSend != null ? ant.afterSend : "";

        if (!cncAnt.equals(cncNue)) {
            campos.add("nombre_cnc");
            ev.detalle("nombre_cnc_anterior", cncAnt).detalle("nombre_cnc_nuevo", cncNue);
        }
        if (!versionAnt.equals(versionNue)) {
            campos.add("version_stg");
            ev.detalle("version_stg_anterior", versionAnt).detalle("version_stg_nueva", versionNue);
        }
        if (!generarAnt.equals(generarNue)) {
            campos.add("despues_de_generar");
            ev.detalle("despues_de_generar_anterior", generarAnt)
                    .detalle("despues_de_generar_nuevo", generarNue);
        }
        if (!enviarAnt.equals(enviarNue)) {
            campos.add("despues_de_enviar");
            ev.detalle("despues_de_enviar_anterior", enviarAnt)
                    .detalle("despues_de_enviar_nuevo", enviarNue);
        }
        if (!ant.formato.equals(formatoNue)) {
            campos.add("formato");
            ev.detalle("formato_anterior", ant.formato).detalle("formato_nuevo", formatoNue);
        }
        if (!campos.isEmpty()) {
            ev.detalle("campos_modificados", TextUtils.join(",", campos)).registrar();
        }

        getSharedPreferences(IecFtpActivity.PREFS_NAME, MODE_PRIVATE).edit()
                .putString("cncName", cncNue)
                .putString("stgVersion", versionNue)
                .putString("afterGenerate", generarNue)
                .putString("afterSend", enviarNue)
                .putString("formato", formatoNue)
                .apply();
    }

    /** Posición de la clave en la lista; 0 (la opción por defecto) si no está guardada o no se reconoce. */
    private static int indiceDe(String[] claves, String valor) {
        for (int i = 0; i < claves.length; i++) {
            if (claves[i].equals(valor)) return i;
        }
        return 0;
    }

    private void mostrarConfiguracion() {
        Config c = cargar(this);
        editCncName.setText(c.cncName);
        if (c.stgVersion != null) {
            spinnerStgVersion.setText(c.stgVersion, false);
        }
        // La clave guardada se muestra con su texto en el idioma actual
        generarSeleccion = indiceDe(CLAVES_DESPUES_GENERAR, c.afterGenerate);
        enviarSeleccion = indiceDe(CLAVES_DESPUES_ENVIAR, c.afterSend);
        spinnerAfterGenerate.setText(
                getResources().getStringArray(R.array.stg_after_generate_ui_array)[generarSeleccion], false);
        spinnerAfterSend.setText(
                getResources().getStringArray(R.array.stg_after_send_ui_array)[enviarSeleccion], false);
        spinnerFormato.setText(c.formato, false);
    }
}