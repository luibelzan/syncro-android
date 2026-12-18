package com.celnet.syncro;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.EditText;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.android.material.textfield.TextInputLayout;

public class StgActivity extends AppCompatActivity {

    private static final int CNC_NAME_MAX_LENGTH = 13;

    private AutoCompleteTextView spinnerAfterGenerate, spinnerAfterSend, spinnerStgVersion;

    private EditText editCncName;
    private TextInputLayout layoutCncName;

    private ExtendedFloatingActionButton btnNext;

    /**
     * Posición elegida en los desplegables "Tras generar" / "Tras enviar". Lo que se guarda en las
     * preferencias son las claves históricas en español de IecStgActivity (las leen tal cual los
     * Resultados* y Utils.gestionarArchivoTrasEnvio); lo que se muestra son los textos traducidos.
     */
    private int generarSeleccion = 0;
    private int enviarSeleccion = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_stg);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        spinnerAfterGenerate = findViewById(R.id.spinnerAfterGenerate);
        spinnerAfterSend = findViewById(R.id.spinnerAfterSend);
        spinnerStgVersion = findViewById(R.id.spinnerStgVersion);
        editCncName = findViewById(R.id.editCncName);
        layoutCncName = (TextInputLayout) editCncName.getParent().getParent();
        btnNext = findViewById(R.id.btnNext);

        // Configurar desplegable 1 (textos traducidos; se guarda la clave por posición)
        ArrayAdapter<CharSequence> adapter = ArrayAdapter.createFromResource(
                this,
                R.array.stg_after_generate_ui_array,
                android.R.layout.simple_dropdown_item_1line
        );
        spinnerAfterGenerate.setAdapter(adapter);
        if (adapter.getCount() > 0) {
            spinnerAfterGenerate.setText(adapter.getItem(0).toString(), false);
        }
        spinnerAfterGenerate.setOnItemClickListener(
                (parent, view, position, id) -> generarSeleccion = position);

        // Configurar desplegable 2
        ArrayAdapter<CharSequence> adapter2 = ArrayAdapter.createFromResource(
                this,
                R.array.stg_after_send_ui_array,
                android.R.layout.simple_dropdown_item_1line
        );
        spinnerAfterSend.setAdapter(adapter2);
        if (adapter2.getCount() > 0) {
            spinnerAfterSend.setText(adapter2.getItem(0).toString(), false);
        }
        spinnerAfterSend.setOnItemClickListener(
                (parent, view, position, id) -> enviarSeleccion = position);

        // Configurar desplegable de versión STG
        ArrayAdapter<CharSequence> adapter3 = ArrayAdapter.createFromResource(
                this,
                R.array.stgVersion_array,
                android.R.layout.simple_dropdown_item_1line
        );
        spinnerStgVersion.setAdapter(adapter3);
        if (adapter3.getCount() > 0) {
            spinnerStgVersion.setText(adapter3.getItem(0).toString(), false);
        }

        // 🔹 Cargar datos guardados
        cargarConfiguracion();

        // 🔹 Guardar datos al pulsar botón
        btnNext.setOnClickListener(v -> {
            if (!validarFormulario()) {
                return;
            }
            guardarConfiguracion();
            finish();
        });
    }

    /**
     * Valida que el nombre del concentrador no supere CNC_NAME_MAX_LENGTH
     * caracteres. El XML ya limita la escritura con android:maxLength, pero
     * se revalida aquí por si el valor llega de otra fuente (p.ej. una
     * preferencia guardada previamente con un valor más largo).
     */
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
        SharedPreferences prefs = getSharedPreferences("ftp_config", MODE_PRIVATE);
        SharedPreferences.Editor editor = prefs.edit();

        editor.putString("cncName", editCncName.getText().toString());
        editor.putString("stgVersion", spinnerStgVersion.getText().toString());
        editor.putString("afterGenerate", IecStgActivity.CLAVES_DESPUES_GENERAR[generarSeleccion]);
        editor.putString("afterSend", IecStgActivity.CLAVES_DESPUES_ENVIAR[enviarSeleccion]);

        editor.apply();
    }

    private void cargarConfiguracion() {
        SharedPreferences prefs = getSharedPreferences("ftp_config", MODE_PRIVATE);

        String cncName = prefs.getString("cncName", "Syncro");
        String stgVersion = prefs.getString("stgVersion", null);
        String afterGenerate = prefs.getString("afterGenerate", null);
        String afterSend = prefs.getString("afterSend", null);

        editCncName.setText(cncName);

        // Restaurar spinnerStgVersion
        if (stgVersion != null) {
            spinnerStgVersion.setText(stgVersion, false);
        }

        // Restaurar los desplegables: la clave guardada se muestra en el idioma actual
        generarSeleccion = indiceDe(IecStgActivity.CLAVES_DESPUES_GENERAR, afterGenerate);
        enviarSeleccion = indiceDe(IecStgActivity.CLAVES_DESPUES_ENVIAR, afterSend);
        spinnerAfterGenerate.setText(
                getResources().getStringArray(R.array.stg_after_generate_ui_array)[generarSeleccion],
                false);
        spinnerAfterSend.setText(
                getResources().getStringArray(R.array.stg_after_send_ui_array)[enviarSeleccion],
                false);
    }

    /** Posición de la clave en la lista; 0 (la opción por defecto) si no está guardada o no se reconoce. */
    private static int indiceDe(String[] claves, String valor) {
        for (int i = 0; i < claves.length; i++) {
            if (claves[i].equals(valor)) return i;
        }
        return 0;
    }
}