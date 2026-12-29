package com.example.officespacebooking;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.RadioGroup;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

public class ManagerCreateBookingActivity extends AppCompatActivity {
    private UserSession manager;
    private BookingTimePicker times;
    private AlertDialog preview;
    private final EmployeeDirectory directory = new EmployeeDirectory();
    private RadioGroup bookingFor;
    private View employeeSection, retry;
    private TextView status;
    private Spinner employeeSpinner;
    private int generation;
    private String restoreEmployee;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        manager = UserSession.current();
        if (!checkAccess()) return;

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_manager_create_booking);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        times = new BookingTimePicker(this, savedInstanceState);
        TextView checkButton = findViewById(R.id.btnFindRooms);
        checkButton.setText("Check booking details");
        checkButton.setOnClickListener(v -> checkDetails());

        bookingFor = findViewById(R.id.rgBookingFor);
        employeeSection = findViewById(R.id.layoutEmployeeSelection);
        employeeSpinner = findViewById(R.id.spinnerEmployee);
        status = findViewById(R.id.txtEmployeeListStatus);
        retry = findViewById(R.id.btnRetryEmployees);
        retry.setOnClickListener(v -> loadEmployees());
        findViewById(R.id.btnManagerBookingBack).setOnClickListener(v -> finish());

        if (savedInstanceState != null && savedInstanceState.getBoolean("for_employee")) {
            restoreEmployee = savedInstanceState.getString("selected_employee");
            bookingFor.check(R.id.rbEmployee);
        }
        bookingFor.setOnCheckedChangeListener((group, id) -> showBookingOptions());
        showBookingOptions();
    }

    private void checkDetails() {
        if (!checkAccess()) return;
        String bookedFor = manager.username;
        if (forEmployee()) {
            // Index zero is the prompt. A loading or unavailable list has no selection.
            if (employeeSpinner.getSelectedItemPosition() <= 0
                    || employeeSpinner.getSelectedItem() == null) {
                Toast.makeText(this, "Choose an employee first.", Toast.LENGTH_LONG).show();
                return;
            }
            bookedFor = (String) employeeSpinner.getSelectedItem();
        }

        BookingTimePicker.Slot slot = times.validatedSlot();
        if (slot == null) return;

        // Checking the form does not reserve a room or change SQLite.
        preview = new AlertDialog.Builder(this)
                .setTitle("Booking details")
                .setMessage("Booking for " + bookedFor + "\n" + slot.description()
                        + "\n\nNo room has been booked.")
                .setPositiveButton("OK", null)
                .show();
    }

    private boolean forEmployee() {
        return bookingFor.getCheckedRadioButtonId() == R.id.rbEmployee;
    }

    private void showBookingOptions() {
        if (forEmployee()) {
            employeeSection.setVisibility(View.VISIBLE);
            loadEmployees();
        } else {
            // Discard a previous choice and ignore any lookup still in flight.
            generation++;
            restoreEmployee = null;
            employeeSpinner.setAdapter(null);
            employeeSection.setVisibility(View.GONE);
        }
    }

    private void loadEmployees() {
        if (!checkAccess() || !forEmployee()) return;
        int request = ++generation;
        employeeSpinner.setAdapter(null);
        showStatus("Loading employees…", false);
        String database = getSharedPreferences("office_setup", MODE_PRIVATE)
                .getString("coursework_database", null);
        directory.load(database, manager, names -> {
            if (request != generation || !checkAccess() || !forEmployee()) return;
            if (names == null) {
                showStatus("Could not load employees. Check your university connection.", true);
            } else if (names.isEmpty()) {
                showStatus("No employee accounts found.", true);
            } else {
                showEmployees(names);
            }
        });
    }

    private void showStatus(String message, boolean allowRetry) {
        employeeSpinner.setVisibility(View.GONE);
        status.setText(message);
        status.setVisibility(View.VISIBLE);
        retry.setVisibility(allowRetry ? View.VISIBLE : View.GONE);
    }

    private void showEmployees(List<String> names) {
        List<String> choices = new ArrayList<>();
        choices.add("Choose an employee");
        choices.addAll(names);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(employeeSpinner.getContext(),
                android.R.layout.simple_spinner_item, choices);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        employeeSpinner.setAdapter(adapter);
        // Restore by name only if the account is still in the fresh employee list.
        int position = restoreEmployee == null ? 0 : names.indexOf(restoreEmployee) + 1;
        employeeSpinner.setSelection(position);
        restoreEmployee = null;
        status.setVisibility(View.GONE);
        retry.setVisibility(View.GONE);
        employeeSpinner.setVisibility(View.VISIBLE);
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if (times == null || !manager.isActiveManager()) return;
        times.saveState(state);
        if (!forEmployee()) return;
        state.putBoolean("for_employee", true);
        String selected = employeeSpinner.getSelectedItemPosition() > 0
                ? (String) employeeSpinner.getSelectedItem() : restoreEmployee;
        state.putString("selected_employee", selected);
    }

    @Override
    protected void onDestroy() {
        generation++;
        if (times != null) times.dismiss();
        if (preview != null && preview.isShowing()) preview.dismiss();
        super.onDestroy();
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
