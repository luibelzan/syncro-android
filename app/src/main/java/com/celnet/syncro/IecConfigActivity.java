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

import com.celnet.syncro.utils.AppLanguage;

public class IecConfigActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_iec_config);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        LinearLayout btnFtpStg = findViewById(R.id.btnFtpStg);
        LinearLayout btnStg = findViewById(R.id.btnStg);
        LinearLayout btnContador = findViewById(R.id.btnContador);
        LinearLayout btnAppLog = findViewById(R.id.btnAppLog);
        LinearLayout btnIdioma = findViewById(R.id.btnIdioma);

        btnFtpStg.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent intent = new Intent(IecConfigActivity.this, IecFtpActivity.class);
                startActivity(intent);
            }
        });

        btnStg.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent intent = new Intent(IecConfigActivity.this, IecStgActivity.class);
                startActivity(intent);
            }
        });

        btnContador.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent intent = new Intent(IecConfigActivity.this, IecConfigContadorActivity.class);
                startActivity(intent);
            }
        });

        btnAppLog.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent intent = new Intent(IecConfigActivity.this, AppLogActivity.class);
                startActivity(intent);
            }
        });

        btnIdioma.setOnClickListener(v -> AppLanguage.mostrarSelector(IecConfigActivity.this, true));
    }
}