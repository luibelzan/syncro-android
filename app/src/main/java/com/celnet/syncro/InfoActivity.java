package com.celnet.syncro;

import android.os.Bundle;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.celnet.syncro.licenses.LicenseManager;

public class InfoActivity extends BaseActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_info);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        fillLicenseInfo();
    }

    private void fillLicenseInfo() {
        TextView tvLicenseCode = findViewById(R.id.tvLicenseCode);
        TextView tvLicenseType = findViewById(R.id.tvLicenseType);
        TextView tvExpires     = findViewById(R.id.tvExpires);
        TextView tvCustomer    = findViewById(R.id.tvCustomer);

        String code     = LicenseManager.getCachedCode(this);
        String expires  = LicenseManager.getCachedExpires(this);
        String customer = LicenseManager.getCachedCustomer(this);

        tvLicenseCode.setText(getString(R.string.info_codigo,
                code != null ? code : getString(R.string.info_sin_licencia)));

        // Tipo: DLMS, IEC-870 o DLMS + IEC-870 (sin licencia guardada no se muestra tipo)
        tvLicenseType.setText(getString(R.string.info_tipo,
                code != null ? LicenseManager.getCachedType(this).label() : "—"));

        tvExpires.setText(getString(R.string.info_valida,
                expires != null && !expires.isEmpty() ? expires : "—"));

        tvCustomer.setText(getString(R.string.info_usuario,
                customer != null && !customer.isEmpty() ? customer : "—"));
    }
}