package com.celnet.syncro;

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
import com.celnet.syncro.utils.FtpConfigInput;
import com.celnet.syncro.utils.Utils;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.List;

public class FtpActivity extends BaseActivity {

    private AutoCompleteTextView spinnerProtocolo;
    private AutoCompleteTextView spinnerModo;
    private TextInputLayout layoutModo;
    // Posición elegida en el desplegable de modo: 0 = Pasivo, 1 = Activo (no se compara por texto)
    private int modoSeleccionado = 0;
    private EditText editDirFtp, editPortFtp, editFolderFtp, editUserFtp, editPassFtp;
    private ExtendedFloatingActionButton btnNext;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_ftp);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        // Referencias UI
        spinnerProtocolo = findViewById(R.id.spinnerProtocolo);
        editDirFtp = findViewById(R.id.editDirFtp);
        editPortFtp = findViewById(R.id.editPortFtp);
        editFolderFtp = findViewById(R.id.editFolderFtp);
        editUserFtp = findViewById(R.id.editUserFtp);
        editPassFtp = findViewById(R.id.editPassFtp);
        btnNext = findViewById(R.id.btnNext);
        spinnerModo = findViewById(R.id.spinnerModoFtp);
        layoutModo = findViewById(R.id.layoutModoFtp);

        // Desplegable de modo de conexión (solo FTP/FTPS)
        String[] modos = getResources().getStringArray(R.array.modo_ftp_array);
        spinnerModo.setAdapter(new ArrayAdapter<>(
                this, android.R.layout.simple_dropdown_item_1line, modos));
        spinnerModo.setOnItemClickListener((parent, view, position, id) -> modoSeleccionado = position);

        // Configurar desplegable de protocolo
        ArrayAdapter<CharSequence> adapter = ArrayAdapter.createFromResource(
                this,
                R.array.protocolo_array,
                android.R.layout.simple_dropdown_item_1line
        );
        spinnerProtocolo.setAdapter(adapter);
        // El modo activo/pasivo no aplica a SFTP: se oculta si el protocolo es SFTP.
        spinnerProtocolo.setOnItemClickListener((parent, view, position, id) -> actualizarVisibilidadModo());

        // Filtros ANTES de cargar: así también se limpia una configuración antigua defectuosa.
        FtpConfigInput.aplicarFiltros(editDirFtp, editPortFtp, editFolderFtp, editUserFtp, editPassFtp);

        // 🔹 Cargar datos guardados
        cargarConfiguracion();
        actualizarVisibilidadModo();

        // 🔹 Guardar datos al pulsar botón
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
        SharedPreferences prefs = getSharedPreferences("ftp_config", MODE_PRIVATE);

        // Valores guardados hasta ahora (mismos valores por defecto que cargarConfiguracion()).
        String protocoloAnt = prefs.getString("protocolo", "");
        String dirAnt       = prefs.getString("dir", "");
        String portAnt      = prefs.getString("port", "22");
        String folderAnt    = prefs.getString("folder", "/");
        String userAnt      = prefs.getString("user", "");
        String passAnt      = prefs.getString("pass", "");

        String protocoloNue = spinnerProtocolo.getText().toString();
        String dirNue       = editDirFtp.getText().toString();
        String portNue      = editPortFtp.getText().toString();
        String folderNue    = editFolderFtp.getText().toString();
        String userNue      = editUserFtp.getText().toString();
        String passNue      = editPassFtp.getText().toString();

        // Solo se audita si algo cambió. Se anota qué cambió, pero nunca el valor de la contraseña.
        List<String> campos = new ArrayList<>();
        AuditEvento ev = AuditLog.evento(this, AuditTipo.FTP_CONFIG_UPDATE)
                .descripcion("Cambio de la configuración FTP de envío de reportes (DLMS)")
                .detalle("origen", "DLMS");

        if (!protocoloAnt.equals(protocoloNue)) {
            campos.add("protocolo");
            ev.detalle("protocolo_anterior", protocoloAnt).detalle("protocolo_nuevo", protocoloNue);
        }
        if (!dirAnt.equals(dirNue)) {
            campos.add("servidor");
            ev.detalle("servidor_anterior", dirAnt).detalle("servidor_nuevo", dirNue);
        }
        if (!portAnt.equals(portNue)) {
            campos.add("puerto");
            ev.detalle("puerto_anterior", portAnt).detalle("puerto_nuevo", portNue);
        }
        if (!folderAnt.equals(folderNue)) {
            campos.add("carpeta");
            ev.detalle("carpeta_anterior", folderAnt).detalle("carpeta_nueva", folderNue);
        }
        if (!userAnt.equals(userNue)) {
            campos.add("usuario");
            ev.detalle("usuario_anterior", userAnt).detalle("usuario_nuevo", userNue);
        }
        if (!passAnt.equals(passNue)) {
            campos.add("contrasena");
            ev.detalle("contrasena_modificada", true);
        }
        if (!campos.isEmpty()) {
            ev.detalle("campos_modificados", TextUtils.join(",", campos)).registrar();
        }

        // Valores guardados hasta ahora (mismos valores por defecto que cargarConfiguracion()).
        String protocoloAnt = prefs.getString("protocolo", "");
        String dirAnt       = prefs.getString("dir", "");
        String portAnt      = prefs.getString("port", "22");
        String folderAnt    = prefs.getString("folder", "/");
        String userAnt      = prefs.getString("user", "");
        String passAnt      = prefs.getString("pass", "");
        String modoAnt      = prefs.getString(Utils.FTP_MODO_CLAVE, Utils.FTP_MODO_PASIVO);

        String protocoloNue = spinnerProtocolo.getText().toString();
        String dirNue       = editDirFtp.getText().toString();
        String portNue      = editPortFtp.getText().toString();
        String folderNue    = editFolderFtp.getText().toString();
        String userNue      = editUserFtp.getText().toString();
        String passNue      = editPassFtp.getText().toString();
        String modoNue      = (modoSeleccionado == 1) ? Utils.FTP_MODO_ACTIVO : Utils.FTP_MODO_PASIVO;

        // Solo se audita si algo cambió. Se anota qué cambió, pero nunca el valor de la contraseña.
        List<String> campos = new ArrayList<>();
        //AuditEvento ev = AuditLog.evento(this, AuditTipo.FTP_CONFIG_UPDATE)
          //      .descripcion("Cambio de la configuración FTP de envío de reportes (DLMS)")
            //    .detalle("origen", "DLMS");
/*
        if (!protocoloAnt.equals(protocoloNue)) {
            campos.add("protocolo");
            ev.detalle("protocolo_anterior", protocoloAnt).detalle("protocolo_nuevo", protocoloNue);
        }
        if (!dirAnt.equals(dirNue)) {
            campos.add("servidor");
            ev.detalle("servidor_anterior", dirAnt).detalle("servidor_nuevo", dirNue);
        }
        if (!portAnt.equals(portNue)) {
            campos.add("puerto");
            ev.detalle("puerto_anterior", portAnt).detalle("puerto_nuevo", portNue);
        }
        if (!folderAnt.equals(folderNue)) {
            campos.add("carpeta");
            ev.detalle("carpeta_anterior", folderAnt).detalle("carpeta_nueva", folderNue);
        }
        if (!userAnt.equals(userNue)) {
            campos.add("usuario");
            ev.detalle("usuario_anterior", userAnt).detalle("usuario_nuevo", userNue);
        }
        if (!modoAnt.equals(modoNue)) {
            campos.add("modo");
            ev.detalle("modo_anterior", modoAnt).detalle("modo_nuevo", modoNue);
        }
        if (!passAnt.equals(passNue)) {
            campos.add("contrasena");
            ev.detalle("contrasena_modificada", true);
        }
        if (!campos.isEmpty()) {
            ev.detalle("campos_modificados", TextUtils.join(",", campos)).registrar();
        }
*/
        SharedPreferences.Editor editor = prefs.edit();

        editor.putString("protocolo", protocoloNue);
        editor.putString("dir", dirNue);
        editor.putString("port", portNue);
        editor.putString("folder", folderNue);
        editor.putString("user", userNue);
        editor.putString("pass", passNue);
        editor.putString(Utils.FTP_MODO_CLAVE, modoNue);

        editor.apply();
    }

    private void cargarConfiguracion() {
        SharedPreferences prefs = getSharedPreferences("ftp_config", MODE_PRIVATE);

        String protocolo = prefs.getString("protocolo", "");
        String dir = prefs.getString("dir", "");
        String port = prefs.getString("port", "22");
        String folder = prefs.getString("folder", "/");
        String user = prefs.getString("user", "");
        String pass = prefs.getString("pass", "");
        String modo = prefs.getString(Utils.FTP_MODO_CLAVE, Utils.FTP_MODO_PASIVO);

        editDirFtp.setText(dir);
        editPortFtp.setText(port);
        editFolderFtp.setText(folder);
        editUserFtp.setText(user);
        editPassFtp.setText(pass);

        // Seleccionar modo (la clave guardada se muestra con su texto en el idioma actual)
        modoSeleccionado = Utils.FTP_MODO_ACTIVO.equals(modo) ? 1 : 0;
        String[] modos = getResources().getStringArray(R.array.modo_ftp_array);
        spinnerModo.setText(modos[modoSeleccionado], false);

        // Seleccionar protocolo en el desplegable
        if (!protocolo.isEmpty()) {
            spinnerProtocolo.setText(protocolo, false);
        }
    }
}