package com.example.officespacebooking;

import android.content.Intent;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.Bundle;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class ReviewRequestActivity extends AppCompatActivity {
    private UserSession manager;
    private int bookingId;
    private int generation;
    private TextView employee, room, date, time, notes, status;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        manager = UserSession.current();
        if (!checkAccess()) return;

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_review_request);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        bookingId = getIntent().getIntExtra("booking_id", -1);
        employee = findViewById(R.id.txtReviewEmployee);
        room = findViewById(R.id.txtReviewRoom);
        date = findViewById(R.id.txtReviewDate);
        time = findViewById(R.id.txtReviewTime);
        notes = findViewById(R.id.txtReviewNotes);
        status = findViewById(R.id.txtReviewStatus);

        findViewById(R.id.btnReviewBack).setOnClickListener(v -> finish());
        // This step only reads the selected request.
        findViewById(R.id.btnApproveRequest).setEnabled(false);
        findViewById(R.id.btnRejectRequest).setEnabled(false);
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (!checkAccess()) return;
        if (bookingId <= 0) {
            showMessage("No request selected. Go back and choose a request.");
            return;
        }

        showMessage("Loading request...");
        int load = ++generation;
        new Thread(() -> {
            if (!manager.isActiveManager()) return;
            try (BookingDatabaseHelper helper = new BookingDatabaseHelper(getApplicationContext())) {
                RequestDetails result = readRequest(helper.getReadableDatabase(), bookingId);
                runOnUiThread(() -> {
                    if (load != generation || !checkAccess()) return;
                    if (result == null || result.end <= System.currentTimeMillis()) {
                        showMessage("This request has ended or is no longer pending.");
                    } else {
                        showRequest(result);
                    }
                });
            } catch (RuntimeException error) {
                runOnUiThread(() -> {
                    if (load != generation || !checkAccess()) return;
                    showMessage("Unable to load this request. Go back and try again.");
                });
            }
        }).start();
    }

    @Override
    protected void onResume() {
        super.onResume();
        checkAccess();
    }

    @Override
    protected void onStop() {
        // Ignore late results when the manager leaves or rotates the screen.
        generation++;
        super.onStop();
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

    private static RequestDetails readRequest(SQLiteDatabase db, int id) {
        // RoomDetailsActivity creates booking_notes only when someone saves a note.
        boolean hasNotes;
        try (Cursor tables = db.rawQuery(
                "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = 'booking_notes'",
                null)) {
            hasNotes = tables.moveToFirst();
        }

        String sql = "SELECT b.booked_for, r.room_name, b.start_time, b.end_time, "
                + (hasNotes ? "n.notes " : "NULL ")
                + "FROM bookings b JOIN rooms r ON r.room_id = b.room_id "
                + (hasNotes ? "LEFT JOIN booking_notes n ON n.booking_id = b.booking_id " : "")
                + "WHERE b.booking_id = ? AND b.status = 'Pending' AND b.end_time > ?";

        String[] args = {String.valueOf(id), String.valueOf(System.currentTimeMillis())};
        try (Cursor row = db.rawQuery(sql, args)) {
            return row.moveToFirst() ? new RequestDetails(row) : null;
        }
    }

    private void showRequest(RequestDetails request) {
        SimpleDateFormat day = new SimpleDateFormat("dd MMM yyyy", Locale.UK);
        SimpleDateFormat clock = new SimpleDateFormat("HH:mm", Locale.UK);
        employee.setText("Employee: " + request.employee);
        room.setText(request.room);
        date.setText(day.format(new Date(request.start)));
        time.setText(clock.format(new Date(request.start)) + " – "
                + clock.format(new Date(request.end)));
        notes.setText(request.notes == null || request.notes.trim().isEmpty()
                ? "No additional notes" : request.notes);
        status.setText("Status: Pending");
    }

    private void showMessage(String message) {
        employee.setText("");
        room.setText("");
        date.setText("");
        time.setText("");
        notes.setText("");
        status.setText(message);
    }

    // Copy values out of the cursor before returning to the UI thread.
    private static final class RequestDetails {
        final String employee;
        final String room;
        final long start;
        final long end;
        final String notes;

        RequestDetails(Cursor row) {
            employee = row.getString(0);
            room = row.getString(1);
            start = row.getLong(2);
            end = row.getLong(3);
            notes = row.getString(4);
        }
    }
}
