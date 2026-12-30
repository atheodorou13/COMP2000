package com.example.officespacebooking;

import android.app.DatePickerDialog;
import android.app.Dialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

public class EmployeeHomeActivity extends EmployeeActivity {

    // The next screen receives the same millisecond units used by SQLite.
    public static final String EXTRA_START_TIME = "start_time";
    public static final String EXTRA_END_TIME = "end_time";

    private TextView dateButton;
    private TextView startButton;
    private TextView endButton;
    private Dialog picker;

    // Both times belong to the selected local date. Zero is a valid time (midnight).
    private Calendar selectedDate;
    private int startMinutes = -1;
    private int endMinutes = -1;

    @Override
    protected void onEmployeeCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_employee_home);

        TextView welcome = findViewById(R.id.txtWelcome);
        welcome.setText(getString(R.string.welcome_employee, employee().displayName));
        findViewById(R.id.btnEmployeeSignOut).setOnClickListener(v -> signOut());

        dateButton = findViewById(R.id.btnSelectDate);
        startButton = findViewById(R.id.btnStartTime);
        endButton = findViewById(R.id.btnEndTime);

        if (savedInstanceState != null) {
            if (savedInstanceState.containsKey("date")) {
                selectedDate = Calendar.getInstance();
                selectedDate.setTimeInMillis(savedInstanceState.getLong("date"));
            }
            startMinutes = savedInstanceState.getInt("start_minutes", -1);
            endMinutes = savedInstanceState.getInt("end_minutes", -1);
        }
        displaySelections();

        dateButton.setOnClickListener(v -> chooseDate());
        startButton.setOnClickListener(v -> chooseTime(true));
        endButton.setOnClickListener(v -> chooseTime(false));
        findViewById(R.id.btnFindRooms).setOnClickListener(v -> findRooms());
        findViewById(R.id.btnMybookings).setOnClickListener(v ->
                startActivity(new Intent(this, MyBookingsActivity.class)));

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
    }

    private void chooseDate() {
        Calendar today = Calendar.getInstance();
        today.set(Calendar.HOUR_OF_DAY, 0);
        today.set(Calendar.MINUTE, 0);
        today.set(Calendar.SECOND, 0);
        today.set(Calendar.MILLISECOND, 0);

        Calendar initial = selectedDate == null || selectedDate.before(today) ? today : selectedDate;
        DatePickerDialog dialog = new DatePickerDialog(this, (view, year, month, day) -> {
            selectedDate = Calendar.getInstance();
            selectedDate.clear();
            selectedDate.set(year, month, day, 12, 0);
            displaySelections();
        }, initial.get(Calendar.YEAR), initial.get(Calendar.MONTH), initial.get(Calendar.DAY_OF_MONTH));

        dialog.getDatePicker().setMinDate(today.getTimeInMillis());
        picker = dialog;
        dialog.show();
    }

    private void chooseTime(boolean choosingStart) {
        int initial = choosingStart ? startMinutes : endMinutes;
        if (initial < 0) {
            // Suggest a one-hour slot. The employee must still confirm both times.
            int suggestedStart = startMinutes >= 0 ? startMinutes : 10 * 60;
            initial = choosingStart ? suggestedStart : Math.min(suggestedStart + 60, 1439);
        }

        picker = new TimePickerDialog(this, (view, hour, minute) -> {
            int minutes = hour * 60 + minute;
            if (choosingStart) {
                startMinutes = minutes;
            } else {
                endMinutes = minutes;
            }
            displaySelections();
        }, initial / 60, initial % 60, true);
        picker.show();
    }

    private void displaySelections() {
        if (selectedDate != null) {
            SimpleDateFormat format = new SimpleDateFormat("dd MMM yyyy", Locale.UK);
            dateButton.setText(format.format(selectedDate.getTime()));
        }
        if (startMinutes >= 0) startButton.setText("Start " + formatTime(startMinutes));
        if (endMinutes >= 0) endButton.setText("End " + formatTime(endMinutes));
    }

    private String formatTime(int minutes) {
        return String.format(Locale.UK, "%02d:%02d", minutes / 60, minutes % 60);
    }

    private long timeOnSelectedDate(int minutes) {
        Calendar time = (Calendar) selectedDate.clone();
        // Reject a local time skipped by a daylight-saving clock change.
        time.setLenient(false);
        time.set(Calendar.HOUR_OF_DAY, minutes / 60);
        time.set(Calendar.MINUTE, minutes % 60);
        return time.getTimeInMillis();
    }

    private void findRooms() {
        if (selectedDate == null || startMinutes < 0 || endMinutes < 0) {
            showMessage("Choose a date, start time and end time.");
            return;
        }
        if (endMinutes <= startMinutes) {
            showMessage("Choose an end time after the start time on the same day.");
            return;
        }

        long start;
        long end;
        try {
            start = timeOnSelectedDate(startMinutes);
            end = timeOnSelectedDate(endMinutes);
        } catch (IllegalArgumentException e) {
            showMessage("The clocks change on this date. Choose a different time.");
            return;
        }
        if (start <= System.currentTimeMillis()) {
            showMessage("Choose a start time in the future.");
            return;
        }

        Intent intent = new Intent(this, AvailableRoomsActivity.class);
        intent.putExtra(EXTRA_START_TIME, start);
        intent.putExtra(EXTRA_END_TIME, end);
        startActivity(intent);
    }

    private void showMessage(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        if (selectedDate != null) outState.putLong("date", selectedDate.getTimeInMillis());
        outState.putInt("start_minutes", startMinutes);
        outState.putInt("end_minutes", endMinutes);
        super.onSaveInstanceState(outState);
    }

    @Override
    protected void onDestroy() {
        if (picker != null && picker.isShowing()) picker.dismiss();
        super.onDestroy();
    }
}
