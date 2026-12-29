package com.example.officespacebooking;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.RadioGroup;
import android.widget.LinearLayout;
import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

public class ManagerCreateBookingActivity extends AppCompatActivity {
    private UserSession manager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        manager = UserSession.current();
        if (!checkAccess()) return;

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_manager_create_booking);
        RadioGroup bookingFor = findViewById(R.id.rgBookingFor);
        LinearLayout employeeSelection =
                findViewById(R.id.layoutEmployeeSelection);

        bookingFor.setOnCheckedChangeListener((group, checkedId) -> {
            if (checkedId == R.id.rbEmployee) {
                employeeSelection.setVisibility(View.VISIBLE);
            } else {
                employeeSelection.setVisibility(View.GONE);
            }
        });

        findViewById(R.id.btnManagerBookingBack)
                .setOnClickListener(v -> finish());
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        checkAccess();
    }

    private boolean checkAccess() {
        if (isFinishing() || isDestroyed()) return false;
        if (manager != null && manager.isActiveManager()) return true;
        if (UserSession.current() == null) {
            Intent login = new Intent(this, MainActivity.class);
            login.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(login);
        }
        finish();
        return false;
    }
}
