package com.celnet.syncro;

import android.graphics.Typeface;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.celnet.syncro.models.iec870.instantValues.Iec870InstantValues;
import com.google.android.material.card.MaterialCardView;

import java.util.Locale;

/**
 * Resultados de los valores instantáneos leídos por IEC-870. Mismas secciones que
 * el informe del software funcional: tensión/corriente de secundario, relaciones
 * de transformación, valores de primario (calculados), potencias y energías.
 */
public class ResultadosIecValoresInstantaneosActivity extends BaseActivity {

    public static final String EXTRA_VALORES = "extra_iec_valores_instantaneos";

    private static final Locale ES = new Locale("es", "ES");
    private static final String INVALIDO = " *";

    private LinearLayout contenedor;
    private boolean hayInvalidos = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_resultados_iec_valores_instantaneos);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        contenedor = findViewById(R.id.contenedor);

        @SuppressWarnings("deprecation")
        Iec870InstantValues v = (Iec870InstantValues) getIntent().getSerializableExtra(EXTRA_VALORES);
        if (v == null) {
            addTexto(getString(R.string.riv_sin_valores), 15, false);
            return;
        }

        addTexto(getString(R.string.riv_titulo), 26, true);

        // --- Contador y fecha ---
        addTarjeta(getString(R.string.riv_contador), null, new String[][]{
                {getString(R.string.riv_contador), v.serie},
                {getString(R.string.riv_timestamp), v.fechaHora}
        });

        // --- Tensión / corriente de secundario ---
        String[][] sec = new String[3][];
        for (int f = 0; f < 3; f++) {
            sec[f] = new String[]{
                    getString(R.string.riv_fase, f + 1),
                    dec1(v.tensionSecundariaV(f)) + marca(v.ivInvalido[f]),
                    dec1(v.corrienteSecundariaA(f)) + marca(v.ivInvalido[f])
            };
        }
        addTarjeta(getString(R.string.riv_sec),
                new String[]{"", getString(R.string.riv_col_tension),
                        getString(R.string.riv_col_corriente)}, sec);

        // --- Relaciones de transformación ---
        addTarjeta(getString(R.string.riv_relacion_titulo),
                new String[]{"", getString(R.string.riv_col_primario),
                        getString(R.string.riv_col_secundario),
                        getString(R.string.riv_col_relacion)}, new String[][]{
                        {getString(R.string.riv_tension_dv), String.valueOf(v.tensionPrimariaDv),
                                String.valueOf(v.tensionSecundariaDv), dec3(v.relacionTension())},
                        {getString(R.string.riv_corriente_da), String.valueOf(v.corrientePrimariaDa),
                                String.valueOf(v.corrienteSecundariaDa), dec3(v.relacionCorriente())}
                });

        // --- Primario (calculado) ---
        String[][] prim = new String[3][];
        for (int f = 0; f < 3; f++) {
            prim[f] = new String[]{
                    getString(R.string.riv_fase, f + 1),
                    dec1(v.tensionPrimariaV(f)) + marca(v.ivInvalido[f]),
                    dec1(v.corrientePrimariaA(f)) + marca(v.ivInvalido[f])
            };
        }
        addTarjeta(getString(R.string.riv_primario_calc),
                new String[]{"", getString(R.string.riv_col_tension),
                        getString(R.string.riv_col_corriente)}, prim);

        // --- Potencias ---
        String[] nombres = {getString(R.string.riv_total),
                getString(R.string.riv_fase, 1), getString(R.string.riv_fase, 2),
                getString(R.string.riv_fase, 3)};
        String[][] pot = new String[4][];
        for (int k = 0; k < 4; k++) {
            String m = marca(v.potenciaInvalida[k]);
            pot[k] = new String[]{
                    nombres[k],
                    v.potenciaActivaConSigno(k) + m,
                    v.potenciaReactivaConSigno(k) + m,
                    dec3(v.factorPotencia(k))
            };
        }
        addTarjeta(getString(R.string.riv_potencias),
                new String[]{"", getString(R.string.riv_col_activa),
                        getString(R.string.riv_col_reactiva),
                        getString(R.string.riv_col_fp)}, pot);

        // --- Energías ---
        String[] etiquetas = {getString(R.string.riv_e_act_imp),
                getString(R.string.riv_e_act_exp),
                getString(R.string.riv_e_react_q, 1), getString(R.string.riv_e_react_q, 2),
                getString(R.string.riv_e_react_q, 3), getString(R.string.riv_e_react_q, 4)};
        String[][] ener = new String[6][];
        for (int k = 0; k < 6; k++) {
            ener[k] = new String[]{
                    etiquetas[k],
                    v.energia[k] + marca(v.energiaInvalida[k]) + (k < 2 ? " kWh" : " kVArh")
            };
        }
        addTarjeta(getString(R.string.riv_energias), null, ener);

        if (hayInvalidos) {
            addTexto(getString(R.string.riv_nota_invalido), 12, false);
        }
    }

    // ------------------------------------------------------------------
    // Construcción de la pantalla
    // ------------------------------------------------------------------

    /**
     * Tarjeta con título y una tabla. Primera columna alineada a la izquierda y el
     * resto a la derecha (monoespaciado). {@code cabeceras} puede ser null.
     */
    private void addTarjeta(String titulo, String[] cabeceras, String[][] filas) {
        MaterialCardView card = new MaterialCardView(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(16);
        card.setLayoutParams(lp);
        card.setRadius(dp(16));
        card.setCardElevation(dp(2));
        card.setCardBackgroundColor(ContextCompat.getColor(this, R.color.surface));
        card.setStrokeColor(ContextCompat.getColor(this, R.color.outline));
        card.setStrokeWidth(dp(1));

        LinearLayout cuerpo = new LinearLayout(this);
        cuerpo.setOrientation(LinearLayout.VERTICAL);
        cuerpo.setPadding(dp(16), dp(14), dp(16), dp(14));
        card.addView(cuerpo);

        TextView tvTitulo = new TextView(this);
        tvTitulo.setText(titulo);
        tvTitulo.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        tvTitulo.setTypeface(Typeface.DEFAULT_BOLD);
        tvTitulo.setTextColor(ContextCompat.getColor(this, R.color.primary));
        cuerpo.addView(tvTitulo);

        if (cabeceras != null) {
            cuerpo.addView(crearFila(cabeceras, true));
        }
        for (String[] fila : filas) {
            cuerpo.addView(crearFila(fila, false));
        }
        contenedor.addView(card);
    }

    private LinearLayout crearFila(String[] celdas, boolean cabecera) {
        LinearLayout fila = new LinearLayout(this);
        fila.setOrientation(LinearLayout.HORIZONTAL);
        fila.setPadding(0, dp(cabecera ? 10 : 6), 0, dp(2));

        for (int i = 0; i < celdas.length; i++) {
            TextView tv = new TextView(this);
            // La primera columna (etiqueta) es algo más ancha que las de datos
            tv.setLayoutParams(new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, i == 0 ? 1.3f : 1f));
            tv.setText(celdas[i]);
            tv.setGravity(i == 0 ? Gravity.START : Gravity.END);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, cabecera ? 12 : 14);
            if (i == 0 && !cabecera) {
                tv.setTextColor(ContextCompat.getColor(this, R.color.on_surface_variant));
            } else {
                tv.setTextColor(ContextCompat.getColor(this,
                        cabecera ? R.color.on_surface_variant : R.color.on_surface));
                tv.setTypeface(Typeface.MONOSPACE, cabecera ? Typeface.BOLD : Typeface.NORMAL);
            }
            fila.addView(tv);
        }
        return fila;
    }

    private void addTexto(String texto, int sp, boolean negrita) {
        TextView tv = new TextView(this);
        tv.setText(texto);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setTextColor(ContextCompat.getColor(this,
                negrita ? R.color.on_surface : R.color.on_surface_variant));
        if (negrita) tv.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(negrita ? 8 : 12);
        tv.setLayoutParams(lp);
        contenedor.addView(tv);
    }

    // ------------------------------------------------------------------
    // Formato (coma decimal, como el software funcional)
    // ------------------------------------------------------------------

    private String marca(boolean invalido) {
        if (invalido) hayInvalidos = true;
        return invalido ? INVALIDO : "";
    }

    private static String dec1(double v) {
        return String.format(ES, "%.1f", v);
    }

    private static String dec3(double v) {
        return String.format(ES, "%.3f", v);
    }

    private int dp(int valor) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, valor,
                getResources().getDisplayMetrics()));
    }
}