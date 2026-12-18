package com.celnet.syncro;

import android.os.Bundle;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.celnet.syncro.objects.params.ScreenParams;

public class ResultadosPantallaActivity extends AppCompatActivity {

    public static final String EXTRA_TIEMPO      = "extra_tiempo";
    public static final String EXTRA_MODO        = "extra_modo";
    public static final String EXTRA_OUTPUT_LED  = "extra_output_led";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_resultados_pantalla);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        TextView tvTiempo    = findViewById(R.id.tvTiempoResult);
        TextView tvModo      = findViewById(R.id.tvModoResult);
        TextView tvOutputLed = findViewById(R.id.tvOutputLedResult);

        int tiempo      = getIntent().getIntExtra(EXTRA_TIEMPO, -1);
        String modo     = getIntent().getStringExtra(EXTRA_MODO);
        int outputLed   = getIntent().getIntExtra(EXTRA_OUTPUT_LED, -1);

        // Las etiquetas ("Tiempo de desplazamiento", etc.) están en el layout: aquí solo el valor
        tvTiempo.setText(tiempo >= 0 ? tiempo + " s" : "N/A");
        tvModo.setText(modo != null ? modo : "N/A");
        tvOutputLed.setText(outputLed >= 0
                ? outputLed + " - " + descripcionLed(outputLed)
                : "N/A");
    }

    /**
     * Descripción del LED en el idioma de la app: se toma de output_led_array (formato
     * "N: texto"). Si no hay opción para ese valor, se usa la descripción del modelo.
     */
    private String descripcionLed(int codigo) {
        String prefijo = codigo + ":";
        for (String opcion : getResources().getStringArray(R.array.output_led_array)) {
            String o = opcion.trim();
            if (o.startsWith(prefijo)) {
                return o.substring(prefijo.length()).trim();
            }
        }
        return ScreenParams.descripcionOutputLed(codigo);
    }
}