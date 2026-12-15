package com.celnet.syncro;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.TextUtils;
import android.text.TextUtils;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.EditText;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.celnet.syncro.audit.AuditEvento;
import com.celnet.syncro.audit.AuditLog;
import com.celnet.syncro.audit.AuditTipo;
//import com.celnet.syncro.audit.AuditEvento;
//import com.celnet.syncro.audit.AuditLog;
//import com.celnet.syncro.audit.AuditTipo;
import com.celnet.syncro.utils.FtpConfigInput;
import com.celnet.syncro.utils.Utils;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.List;

/**
 * Configuración del FTP/SFTP para IEC-870. Igual que FtpActivity (DLMS), pero guarda sus datos en
 * un fichero de preferencias propio ("iec_ftp_config"), para que ambas configuraciones sean
 * independientes. Quien suba ficheros por FTP en IEC debe leerlas con {@link #cargar(Context)}.
 */
public class IecFtpActivity extends BaseActivity {

    public static final String PREFS_NAME = "iec_ftp_config";

    /** Valores guardados de la configuración FTP de IEC. */
    public static class Config {
        public String protocolo = "";
        public String dir = "";
        public String port = "22";
        public String folder = "/";
        public String user = "";
        public String pass = "";
        /** Modo de la conexión de datos FTP/FTPS: PASIVO o ACTIVO (clave interna). */
        public String modo = Utils.FTP_MODO_PASIVO;
    }

    /** Lee la configuración FTP de IEC (con los mismos valores por defecto que la pantalla). */
    public static Config cargar(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        Config c = new Config();
        c.protocolo = prefs.getString("protocolo", "");
        c.dir = prefs.getString("dir", "");
        c.port = prefs.getString("port", "22");
        c.folder = prefs.getString("folder", "/");
        c.user = prefs.getString("user", "");
        c.pass = prefs.getString("pass", "");
        c.modo = prefs.getString(Utils.FTP_MODO_CLAVE, Utils.FTP_MODO_PASIVO);
        return c;
    }

    private AutoCompleteTextView spinnerProtocolo;
    private AutoCompleteTextView spinnerModo;
    private TextInputLayout layoutModo;
    // Claves internas de modo, en el mismo orden que modo_ftp_array (no se compara por texto)
    private static final String[] MODOS = {
            Utils.FTP_MODO_PASIVO, Utils.FTP_MODO_ACTIVO};
    private int modoSeleccionado = 0;
    private EditText editDirFtp, editPortFtp, editFolderFtp, editUserFtp, editPassFtp;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_iec_ftp);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        spinnerProtocolo = findViewById(R.id.spinnerProtocolo);
        editDirFtp = findViewById(R.id.editDirFtp);
        editPortFtp = findViewById(R.id.editPortFtp);
        editFolderFtp = findViewById(R.id.editFolderFtp);
        editUserFtp = findViewById(R.id.editUserFtp);
        editPassFtp = findViewById(R.id.editPassFtp);
        ExtendedFloatingActionButton btnNext = findViewById(R.id.btnNext);
        spinnerModo = findViewById(R.id.spinnerModoFtp);
        layoutModo = findViewById(R.id.layoutModoFtp);

        // Desplegable de modo de conexión (solo FTP/FTPS)
        String[] modos = getResources().getStringArray(R.array.modo_ftp_array);
        spinnerModo.setAdapter(new ArrayAdapter<>(
                this, android.R.layout.simple_dropdown_item_1line, modos));
        spinnerModo.setOnItemClickListener((parent, view, position, id) -> modoSeleccionado = position);

        ArrayAdapter<CharSequence> adapter = ArrayAdapter.createFromResource(
                this, R.array.protocolo_array, android.R.layout.simple_dropdown_item_1line);
        spinnerProtocolo.setAdapter(adapter);
        // El modo activo/pasivo no aplica a SFTP: se oculta si el protocolo es SFTP.
        spinnerProtocolo.setOnItemClickListener((parent, view, position, id) -> actualizarVisibilidadModo());

        // Filtros ANTES de cargar: así también se limpia una configuración antigua defectuosa.
        FtpConfigInput.aplicarFiltros(editDirFtp, editPortFtp, editFolderFtp, editUserFtp, editPassFtp);
        mostrarConfiguracion();
        actualizarVisibilidadModo();

        btnNext.setOnClickListener(v -> {
            String error = FtpConfigInput.validar(
                    spinnerProtocolo.getText().toString(),
                    getResources().getStringArray(R.array.protocolo_array),
                    editDirFtp, editPortFtp, editFolderFtp, editUserFtp, editPassFtp);
            if (error != null) {
                Toast.makeText(this, error, Toast.LENGTH_LONG).show();
                return;
            }
            guardarConfiguracion();
            finish();
        });
    }

    private void actualizarVisibilidadModo() {
        boolean esSftp = "SFTP".equalsIgnoreCase(spinnerProtocolo.getText().toString().trim());
        layoutModo.setVisibility(esSftp ? View.GONE : View.VISIBLE);
    }

    private void guardarConfiguracion() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);

        // Valores guardados hasta ahora (mismos valores por defecto que cargar()).
        Config ant = cargar(this);

        String protocoloNue = spinnerProtocolo.getText().toString();
        String dirNue       = editDirFtp.getText().toString();
        String portNue      = editPortFtp.getText().toString();
        String folderNue    = editFolderFtp.getText().toString();
        String userNue      = editUserFtp.getText().toString();
        String passNue      = editPassFtp.getText().toString();

        // Solo se audita si algo cambió. Se anota qué cambió, pero nunca el valor de la contraseña.
        List<String> campos = new ArrayList<>();
        AuditEvento ev = AuditLog.evento(this, AuditTipo.FTP_CONFIG_UPDATE)
                .descripcion("Cambio de la configuración FTP de envío de reportes (IEC-870)")
                .detalle("origen", "IEC-870");

        if (!ant.protocolo.equals(protocoloNue)) {
            campos.add("protocolo");
            ev.detalle("protocolo_anterior", ant.protocolo).detalle("protocolo_nuevo", protocoloNue);
        }
        if (!ant.dir.equals(dirNue)) {
            campos.add("servidor");
            ev.detalle("servidor_anterior", ant.dir).detalle("servidor_nuevo", dirNue);
        }
        if (!ant.port.equals(portNue)) {
            campos.add("puerto");
            ev.detalle("puerto_anterior", ant.port).detalle("puerto_nuevo", portNue);
        }
        if (!ant.folder.equals(folderNue)) {
            campos.add("carpeta");
            ev.detalle("carpeta_anterior", ant.folder).detalle("carpeta_nueva", folderNue);
        }
        if (!ant.user.equals(userNue)) {
            campos.add("usuario");
            ev.detalle("usuario_anterior", ant.user).detalle("usuario_nuevo", userNue);
        }
        if (!ant.pass.equals(passNue)) {
            campos.add("contrasena");
            ev.detalle("contrasena_modificada", true);
        }
        if (!campos.isEmpty()) {
            ev.detalle("campos_modificados", TextUtils.join(",", campos)).registrar();
        }

        prefs.edit()
                .putString("protocolo", protocoloNue)
                .putString("dir", dirNue)
                .putString("port", portNue)
                .putString("folder", folderNue)
                .putString("user", userNue)
                .putString("pass", passNue)
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);

        // Valores guardados hasta ahora (mismos valores por defecto que cargar()).
        Config ant = cargar(this);

        String protocoloNue = spinnerProtocolo.getText().toString();
        String dirNue       = editDirFtp.getText().toString();
        String portNue      = editPortFtp.getText().toString();
        String folderNue    = editFolderFtp.getText().toString();
        String userNue      = editUserFtp.getText().toString();
        String passNue      = editPassFtp.getText().toString();
        String modoNue      = MODOS[modoSeleccionado];

        /*
        // Solo se audita si algo cambió. Se anota qué cambió, pero nunca el valor de la contraseña.
        List<String> campos = new ArrayList<>();
        AuditEvento ev = AuditLog.evento(this, AuditTipo.FTP_CONFIG_UPDATE)
                .descripcion("Cambio de la configuración FTP de envío de reportes (IEC-870)")
                .detalle("origen", "IEC-870");

        if (!ant.protocolo.equals(protocoloNue)) {
            campos.add("protocolo");
            ev.detalle("protocolo_anterior", ant.protocolo).detalle("protocolo_nuevo", protocoloNue);
        }
        if (!ant.dir.equals(dirNue)) {
            campos.add("servidor");
            ev.detalle("servidor_anterior", ant.dir).detalle("servidor_nuevo", dirNue);
        }
        if (!ant.port.equals(portNue)) {
            campos.add("puerto");
            ev.detalle("puerto_anterior", ant.port).detalle("puerto_nuevo", portNue);
        }
        if (!ant.folder.equals(folderNue)) {
            campos.add("carpeta");
            ev.detalle("carpeta_anterior", ant.folder).detalle("carpeta_nueva", folderNue);
        }
        if (!ant.user.equals(userNue)) {
            campos.add("usuario");
            ev.detalle("usuario_anterior", ant.user).detalle("usuario_nuevo", userNue);
        }
        if (!ant.modo.equals(modoNue)) {
            campos.add("modo");
            ev.detalle("modo_anterior", ant.modo).detalle("modo_nuevo", modoNue);
        }
        if (!ant.pass.equals(passNue)) {
            campos.add("contrasena");
            ev.detalle("contrasena_modificada", true);
        }
        if (!campos.isEmpty()) {
            ev.detalle("campos_modificados", TextUtils.join(",", campos)).registrar();
        }
         */

        prefs.edit()
                .putString("protocolo", protocoloNue)
                .putString("dir", dirNue)
                .putString("port", portNue)
                .putString("folder", folderNue)
                .putString("user", userNue)
                .putString("pass", passNue)
                .putString(Utils.FTP_MODO_CLAVE, modoNue)
                .apply();
    }

    private void mostrarConfiguracion() {
        Config c = cargar(this);
        editDirFtp.setText(c.dir);
        editPortFtp.setText(c.port);
        editFolderFtp.setText(c.folder);
        editUserFtp.setText(c.user);
        editPassFtp.setText(c.pass);
        // Modo: la clave guardada se muestra con su texto en el idioma actual
        modoSeleccionado = 0;
        for (int i = 0; i < MODOS.length; i++) {
            if (MODOS[i].equals(c.modo)) modoSeleccionado = i;
        }
        String[] modos = getResources().getStringArray(R.array.modo_ftp_array);
        spinnerModo.setText(modos[modoSeleccionado], false);

        if (!c.protocolo.isEmpty()) {
            spinnerProtocolo.setText(c.protocolo, false);
        }
    }
}