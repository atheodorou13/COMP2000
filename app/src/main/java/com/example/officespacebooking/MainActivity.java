package com.example.officespacebooking;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

public class MainActivity extends AppCompatActivity {

    private static final String DATABASE_KEY = "coursework_database";
    // Existing SQLite screens still use this account. Remove when those screens use a session.
    private static final String LEGACY_BOOKING_OWNER = "test_employee";

    private final UserApiClient api = new UserApiClient();
    private SharedPreferences settings;
    private EditText databaseField, usernameField, passwordField;
    private TextView login, message;
    private int attempt;
    private boolean busy;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        settings = getSharedPreferences("office_setup", MODE_PRIVATE);
        databaseField = findViewById(R.id.courseworkId);
        usernameField = findViewById(R.id.loginUsername);
        passwordField = findViewById(R.id.loginPassword);
        login = findViewById(R.id.btnLogin);
        message = findViewById(R.id.loginMessage);
        login.setOnClickListener(v -> signIn());
        findViewById(R.id.btnSignOut).setOnClickListener(v -> showLogin());
        showLogin();
    }

    private void showLogin() {
        findViewById(R.id.accountPanel).setVisibility(View.GONE);
        findViewById(R.id.loginForm).setVisibility(View.VISIBLE);
        findViewById(R.id.setupPanel).setVisibility(
                settings.contains(DATABASE_KEY) ? View.GONE : View.VISIBLE);
        usernameField.setText("");
        passwordField.setText("");
        message.setText("");
        setBusy(false);
    }

    private void signIn() {
        if (busy) return;
        String id = settings.getString(DATABASE_KEY, databaseField.getText().toString().trim());
        String username = usernameField.getText().toString().trim();
        String password = passwordField.getText().toString();
        if (id == null || !id.matches("student_[a-zA-Z0-9_-]+")) {
            message.setText("Enter the full coursework ID, including student_");
            return;
        }
        if (username.isEmpty() || password.trim().isEmpty()) {
            message.setText("Enter your username and password.");
            return;
        }

        setBusy(true);
        message.setText("");
        passwordField.setText("");
        int currentAttempt = ++attempt;
        api.authenticate(id, username, password, new UserApiClient.Callback() {
            @Override
            public void onSuccess(String name, UserApiClient.Role role) {
                if (ignore(currentAttempt)) return;
                setBusy(false);
                if (role != UserApiClient.Role.EMPLOYEE && role != UserApiClient.Role.MANAGER) {
                    message.setText("This account has no supported role.");
                    return;
                }
                // Remember only the coursework database identifier after a successful check.
                if (!settings.contains(DATABASE_KEY)) {
                    settings.edit().putString(DATABASE_KEY, id).apply();
                }
                databaseField.setText("");
                showLogin();
                if (role == UserApiClient.Role.EMPLOYEE && LEGACY_BOOKING_OWNER.equals(name)) {
                    startActivity(new Intent(MainActivity.this, EmployeeHomeActivity.class));
                } else {
                    showAccount(name, role);
                }
            }

            @Override
            public void onError(UserApiClient.Error error) {
                if (ignore(currentAttempt)) return;
                setBusy(false);
                message.setText(explain(error));
            }
        });
    }

    private boolean ignore(int currentAttempt) {
        return currentAttempt != attempt || isFinishing() || isDestroyed();
    }

    private void setBusy(boolean value) {
        busy = value;
        databaseField.setEnabled(!value);
        usernameField.setEnabled(!value);
        passwordField.setEnabled(!value);
        login.setEnabled(!value);
        login.setText(value ? "Signing in…" : "Log in");
    }

    // Temporary destination until the manager dashboard and per-user booking screens are ready.
    private void showAccount(String name, UserApiClient.Role role) {
        findViewById(R.id.loginForm).setVisibility(View.GONE);
        TextView title = findViewById(R.id.accountTitle);
        TextView account = findViewById(R.id.accountName);
        title.setText(role == UserApiClient.Role.MANAGER ? "Manager" : "Employee");
        account.setText("Signed in as " + name);
        findViewById(R.id.accountPanel).setVisibility(View.VISIBLE);
    }

    private String explain(UserApiClient.Error error) {
        switch (error) {
            case NOT_FOUND:
            case ACCESS_DENIED:
            case INVALID_CREDENTIALS:
                return "Incorrect username or password.";
            case INVALID_INPUT:
                return "Check your coursework ID and username.";
            case UNSUPPORTED_ROLE:
                return "This account has no supported role.";
            case NETWORK:
            case TIMEOUT:
                return "Cannot reach the service. Check the university network or VPN and try again.";
            default:
                return "The service could not verify your account. Please try again.";
        }
    }

    @Override
    protected void onStop() {
        // A response to an old request must not launch a screen after the user leaves.
        attempt++;
        if (busy) {
            setBusy(false);
            message.setText("Sign-in interrupted. Please try again.");
        }
        super.onStop();
    }
}
