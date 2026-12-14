package com.celnet.syncro;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.celnet.syncro.auth.UsuariosActivity;
import com.celnet.syncro.utils.AppLanguage;

public class ConfigActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_config);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        LinearLayout btnFtpStg = findViewById(R.id.btnFtpStg);
        LinearLayout btnStg = findViewById(R.id.btnStg);
        LinearLayout btnContador = findViewById(R.id.btnContador);
        LinearLayout btnAppLog = findViewById(R.id.btnAppLog);
        LinearLayout btnCambioPassword = findViewById(R.id.btnCambioPassword);
        LinearLayout btnUsers = findViewById(R.id.btnUsers);
        LinearLayout btnIdioma = findViewById(R.id.btnIdioma);

        btnFtpStg.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent intent = new Intent(ConfigActivity.this, FtpActivity.class);
                startActivity(intent);
            }
        });

        btnStg.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent intent = new Intent(ConfigActivity.this, StgActivity.class);
                startActivity(intent);
            }
        });

        btnContador.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent intent = new Intent(ConfigActivity.this, ConfigContadorActivity.class);
                startActivity(intent);
            }
        });

        btnAppLog.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent intent = new Intent(ConfigActivity.this, AppLogActivity.class);
                startActivity(intent);
            }
        });

        btnCambioPassword.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent intent = new Intent(ConfigActivity.this, CambioPasswordActivity.class);
                startActivity(intent);
            }
        });

        btnUsers.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent intent = new Intent(ConfigActivity.this, UsuariosActivity.class);
                startActivity(intent);
            }
        });

        btnIdioma.setOnClickListener(v -> AppLanguage.mostrarSelector(ConfigActivity.this, true));
    }
}