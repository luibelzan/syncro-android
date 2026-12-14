package com.celnet.syncro.utils;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.Arrays;
import java.util.Locale;

/**
 * Idioma de la aplicación (español, portugués, inglés) con el mecanismo oficial de AndroidX
 * ({@link AppCompatDelegate#setApplicationLocales}): al cambiarlo, las pantallas abiertas se
 * recrean solas en el idioma nuevo y no hace falta tocar cada actividad.
 *
 * Requisitos: androidx.appcompat 1.6.0 o superior y, para Android 12 o anterior, el servicio
 * AppLocalesMetadataHolderService con autoStoreLocales en el AndroidManifest (ver las notas).
 *
 * Uso:
 *  - Pantalla de arranque:   AppLanguage.mostrarSiPrimeraVez(this);
 *  - Ajustes de la app:      AppLanguage.mostrarSelector(this, true);
 *  - Texto del idioma actual en Ajustes: AppLanguage.nombre(AppLanguage.actual(this));
 */
public final class AppLanguage {

    /** Idiomas soportados; el primero (español) es el de los recursos por defecto. */
    public static final String[] CODIGOS = {"es", "pt", "en"};

    /** Cada idioma se muestra con su propio nombre, así se reconoce sea cual sea el actual. */
    private static final String[] NOMBRES = {"Español", "Português", "English"};

    private static final String PREFS = "app_language";
    private static final String KEY_ELEGIDO = "elegido";
    private static final String KEY_CODIGO = "codigo";

    private AppLanguage() {
    }

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static boolean soportado(String codigo) {
        return codigo != null && Arrays.asList(CODIGOS).contains(codigo);
    }

    /** true si el usuario ya eligió idioma alguna vez (en el arranque o en Ajustes). */
    public static boolean yaElegido(Context c) {
        return prefs(c).getBoolean(KEY_ELEGIDO, false);
    }

    /** Código del idioma en uso: el aplicado a la app, si no el guardado, si no el del móvil. */
    public static String actual(Context c) {
        LocaleListCompat aplicados = AppCompatDelegate.getApplicationLocales();
        if (!aplicados.isEmpty() && aplicados.get(0) != null) {
            String idioma = aplicados.get(0).getLanguage();
            if (soportado(idioma)) return idioma;
        }
        String guardado = prefs(c).getString(KEY_CODIGO, null);
        if (soportado(guardado)) return guardado;
        String sistema = Locale.getDefault().getLanguage();
        return soportado(sistema) ? sistema : CODIGOS[0];
    }

    /** Nombre del idioma en su propio idioma ("Español", "Português", "English"). */
    public static String nombre(String codigo) {
        int i = Arrays.asList(CODIGOS).indexOf(codigo);
        return NOMBRES[i >= 0 ? i : 0];
    }

    /** Guarda el idioma y lo aplica; las actividades abiertas se recrean en el idioma nuevo. */
    public static void establecer(Context c, String codigo) {
        if (!soportado(codigo)) codigo = CODIGOS[0];
        prefs(c).edit().putBoolean(KEY_ELEGIDO, true).putString(KEY_CODIGO, codigo).apply();
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(codigo));
    }

    /**
     * Reaplica el idioma guardado si el sistema lo ha perdido (p. ej. Android 12 o anterior sin el
     * servicio del manifest). Llamar al arrancar (Application.onCreate o la pantalla de inicio).
     */
    public static void aplicarGuardado(Context c) {
        if (!yaElegido(c)) return;
        String guardado = prefs(c).getString(KEY_CODIGO, null);
        if (soportado(guardado) && AppCompatDelegate.getApplicationLocales().isEmpty()) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(guardado));
        }
    }

    /** Pregunta el idioma solo la primera vez que se abre la app (no se puede cancelar). */
    public static void mostrarSiPrimeraVez(Activity activity) {
        if (!yaElegido(activity)) {
            mostrarSelector(activity, false);
        }
    }

    /**
     * Diálogo de selección de idioma. Con cancelable = false (primer arranque) hay que elegir uno;
     * en Ajustes se puede cancelar. El idioma preseleccionado es el actual (o el del móvil si es
     * uno de los tres).
     */
    public static void mostrarSelector(Activity activity, boolean cancelable) {
        final int[] elegido = {Math.max(0, Arrays.asList(CODIGOS).indexOf(actual(activity)))};

        MaterialAlertDialogBuilder b = new MaterialAlertDialogBuilder(activity)
                .setTitle("Idioma \u00b7 Language")
                .setSingleChoiceItems(NOMBRES, elegido[0], (d, which) -> elegido[0] = which)
                .setPositiveButton("OK", (d, w) -> {
                    String codigo = CODIGOS[elegido[0]];
                    boolean cambia = !codigo.equals(actual(activity)) || !yaElegido(activity);
                    if (cambia) establecer(activity, codigo);
                })
                .setCancelable(cancelable);
        if (cancelable) {
            b.setNegativeButton(android.R.string.cancel, null);
        }
        b.show();
    }
}