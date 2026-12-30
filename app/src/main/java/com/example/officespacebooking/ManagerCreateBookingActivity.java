package com.example.officespacebooking;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.button.MaterialButton;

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
    private AlertDialog results;
    private AlertDialog preview;
    private int searchNumber;
    private String reopenFor;
    private boolean resumed;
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
        findViewById(R.id.btnFindRooms).setOnClickListener(v -> findRooms());
        if (savedInstanceState != null) {
            reopenFor = savedInstanceState.getString("search_recipient");
        }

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
        bookingFor.setOnCheckedChangeListener((group, id) -> {
            reopenFor = null;
            showBookingOptions();
        });
        showBookingOptions();
    }

    private void findRooms() {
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

        showRooms(bookedFor, slot);
    }

    private void showRooms(String bookedFor, BookingTimePicker.Slot slot) {
        if (results != null && results.isShowing()) return;
        View panel = getLayoutInflater().inflate(R.layout.dialog_manager_rooms, null, false);
        TextView details = panel.findViewById(R.id.txtManagerSearchDetails);
        details.setText("Booking for " + bookedFor + "\n" + slot.description());
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(panel)
                .setNegativeButton("Back", null)
                .show();
        results = dialog;
        reopenFor = bookedFor;
        dialog.setOnDismissListener(ignored -> {
            if (results == dialog) {
                results = null;
                reopenFor = null;
                searchNumber++;
            }
        });
        panel.findViewById(R.id.btnManagerRoomRetry).setOnClickListener(v ->
                loadRooms(dialog, panel, bookedFor, slot));
        loadRooms(dialog, panel, bookedFor, slot);
    }

    private void loadRooms(AlertDialog dialog, View panel, String bookedFor,
                           BookingTimePicker.Slot slot) {
        if (!checkAccess() || !dialog.isShowing()) return;
        TextView count = panel.findViewById(R.id.txtManagerAvailability);
        LinearLayout choices = panel.findViewById(R.id.managerRoomChoices);
        View retrySearch = panel.findViewById(R.id.btnManagerRoomRetry);
        choices.removeAllViews();
        retrySearch.setVisibility(View.GONE);
        if (hasExpired(slot, count, choices)) return;
        count.setText("Checking availability…");
        int request = ++searchNumber;
        new Thread(() -> {
            List<ManagerRoomSearch.Room> found;
            try {
                found = ManagerRoomSearch.find(getApplicationContext(), manager, slot.start, slot.end);
            } catch (RuntimeException error) {
                found = null;
            }
            List<ManagerRoomSearch.Room> rooms = found;
            runOnUiThread(() -> {
                if (request != searchNumber || results != dialog || !dialog.isShowing()
                        || !checkAccess() || hasExpired(slot, count, choices)) return;
                if (rooms == null) {
                    count.setText("Could not check availability. Please try again.");
                    retrySearch.setVisibility(View.VISIBLE);
                } else if (rooms.isEmpty()) {
                    count.setText("No rooms available. Go back and choose another time.");
                } else {
                    count.setText(rooms.size() == 1 ? "1 room available"
                            : rooms.size() + " rooms available");
                    for (ManagerRoomSearch.Room room : rooms) {
                        MaterialButton button = roomButton(room);
                        button.setOnClickListener(v -> {
                            if (request != searchNumber || !dialog.isShowing() || !checkAccess()
                                    || hasExpired(slot, count, choices)) return;
                            previewRoom(room, bookedFor, slot);
                        });
                        choices.addView(button);
                    }
                }
            });
        }).start();
    }

    private boolean hasExpired(BookingTimePicker.Slot slot, TextView count, LinearLayout choices) {
        if (slot.start > System.currentTimeMillis()) return false;
        choices.removeAllViews();
        count.setText("This start time has passed. Go back and choose a later time.");
        return true;
    }

    private MaterialButton roomButton(ManagerRoomSearch.Room room) {
        MaterialButton button = new MaterialButton(this);
        button.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        button.setMinHeight(Math.round(54 * getResources().getDisplayMetrics().density));
        button.setText(room.name);
        button.setAllCaps(false);
        button.setTextSize(16);
        button.setBackgroundTintList(ColorStateList.valueOf(0xFF00B8C4));
        button.setTextColor(0xFF002F33);
        button.setIconResource("Seminar".equalsIgnoreCase(room.type)
                ? R.drawable.jamboard_kiosk_24dp_ffffff_fill0_wght400_grad0_opsz24
                : R.drawable.room);
        button.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
        button.setIconTint(ColorStateList.valueOf(0xFF002F33));
        return button;
    }

    private void previewRoom(ManagerRoomSearch.Room room, String bookedFor,
                             BookingTimePicker.Slot slot) {
        if (preview != null && preview.isShowing()) return;

        preview = new AlertDialog.Builder(this)
                .setTitle("Confirm Booking")
                .setMessage(room.name + "\nBooking for " + bookedFor + "\n"
                        + slot.description()
                        + "\n\nThis booking will be approved immediately upon confirmation.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Confirm Booking", null)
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
        restoreSearchIfReady();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if (times == null || !manager.isActiveManager()) return;
        times.saveState(state);
        if (reopenFor != null) state.putString("search_recipient", reopenFor);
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
        closeSearch();
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        if (checkAccess()) restoreSearchIfReady();
    }

    private void restoreSearchIfReady() {
        if (!resumed || reopenFor == null || (results != null && results.isShowing())) return;
        if (forEmployee() && employeeSpinner.getAdapter() == null) return;
        String name = forEmployee() ? (String) employeeSpinner.getSelectedItem() : manager.username;
        boolean sameRecipient = reopenFor.equals(name);
        reopenFor = null;
        if (sameRecipient) findRooms();
    }

    @Override
    protected void onStop() {
        resumed = false;
        closeSearch();
        super.onStop();
    }

    private void closeSearch() {
        searchNumber++;
        if (preview != null) preview.dismiss();
        preview = null;
        if (results != null) {
            results.setOnDismissListener(null);
            results.dismiss();
            results = null;
        }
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
