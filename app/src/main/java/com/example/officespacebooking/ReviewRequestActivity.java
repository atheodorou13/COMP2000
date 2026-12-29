package com.example.officespacebooking;

import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Objects;

public class ReviewRequestActivity extends AppCompatActivity {
    private UserSession manager;
    private int bookingId;
    private int generation;
    private RequestDetails selected;
    private DecisionModel decision;
    private View approve, reject, back;
    private AlertDialog prompt;

    private final OnBackPressedCallback waitForSave = new OnBackPressedCallback(false) {
        @Override
        public void handleOnBackPressed() {
            Toast.makeText(ReviewRequestActivity.this, "Saving decision…", Toast.LENGTH_SHORT).show();
        }
    };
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

        approve = findViewById(R.id.btnApproveRequest);
        reject = findViewById(R.id.btnRejectRequest);
        back = findViewById(R.id.btnReviewBack);
        enableDecisions(false);
        getOnBackPressedDispatcher().addCallback(this, waitForSave);
        decision = new ViewModelProvider(this).get(DecisionModel.class);
        decision.result.observe(this, this::showResult);

        back.setOnClickListener(v -> finish());
        approve.setOnClickListener(v -> confirm(Decision.APPROVE));
        reject.setOnClickListener(v -> confirm(Decision.REJECT));
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (!checkAccess()) return;
        // A retained save operation owns the screen until its result arrives.
        if (decision.result.getValue() != null) return;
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
        if (prompt != null) {
            prompt.dismiss();
            prompt = null;
        }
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

    private void enableDecisions(boolean enabled) {
        approve.setEnabled(enabled);
        reject.setEnabled(enabled);
    }

    private enum Decision {
        APPROVE("Approve", "Approved"), REJECT("Reject", "Rejected");

        final String action;
        final String newStatus;

        Decision(String action, String newStatus) {
            this.action = action;
            this.newStatus = newStatus;
        }
    }

    private void confirm(Decision choice) {
        if (!checkAccess() || selected == null || decision.result.getValue() != null) return;
        if (prompt != null && prompt.isShowing()) return;
        RequestDetails shown = selected;
        if (shown.end <= System.currentTimeMillis()) {
            showMessage("This booking has ended. Go back to refresh the list.");
            return;
        }
        String message = shown.employee + "\n" + shown.room + "\n"
                + date.getText() + "  " + time.getText();
        prompt = new AlertDialog.Builder(this)
                .setTitle(choice.action + " this request?")
                .setMessage(message)
                .setNegativeButton("Cancel", null)
                .setPositiveButton(choice.action, (dialog, which) -> {
                    if (!checkAccess() || selected != shown) return;
                    decision.save(getApplicationContext(), manager, bookingId, shown, choice);
                })
                .show();
    }

    private enum Result { SAVING, APPROVED, REJECTED, STALE, CONFLICT, ERROR }

    private void showResult(Result result) {
        if (!checkAccess()) return;
        boolean saving = result == Result.SAVING;
        enableDecisions(false);
        back.setEnabled(!saving);
        waitForSave.setEnabled(saving);
        switch (result) {
            case SAVING:
                status.setText("Saving decision…");
                break;
            case APPROVED:
            case REJECTED:
                String message = result == Result.APPROVED ? "Booking approved" : "Booking rejected";
                Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
                finish(); // Manager Home refreshes its pending list in onStart().
                break;
            case STALE:
                showMessage("The request changed or ended. Go back to refresh the list.");
                break;
            case CONFLICT:
                showMessage("Another booking overlaps this slot. Approval was not saved. Go back to review.");
                break;
            case ERROR:
                showMessage("Could not confirm the decision. Go back and check the request again.");
                break;
        }
    }

    // The model survives rotation and records only the first confirmed decision.
    public static final class DecisionModel extends ViewModel {
        private final MutableLiveData<Result> result = new MutableLiveData<>();

        private void save(Context app, UserSession manager, int id,
                          RequestDetails shown, Decision choice) {
            if (result.getValue() != null || !manager.isActiveManager()) return;
            result.setValue(Result.SAVING);
            new Thread(() -> {
                Result outcome;
                try (BookingDatabaseHelper helper = new BookingDatabaseHelper(app)) {
                    outcome = decide(helper.getWritableDatabase(), manager, id, shown, choice);
                } catch (RuntimeException error) {
                    outcome = Result.ERROR;
                }
                result.postValue(outcome);
            }).start();
        }
    }

    // Recheck the exact request and room inside the same transaction as the update.
    private static Result decide(SQLiteDatabase db, UserSession manager, int id,
                                 RequestDetails shown, Decision choice) {
        if (!manager.isActiveManager() || id <= 0) return Result.STALE;
        db.beginTransaction();
        try {
            RequestDetails current = readRequest(db, id);
            if (!shown.matches(current)) return Result.STALE;
            if (choice == Decision.APPROVE && overlaps(db, id, current)) return Result.CONFLICT;
            if (!manager.isActiveManager()) return Result.STALE;

            ContentValues changes = new ContentValues();
            changes.put("status", choice.newStatus);
            int changed = db.update("bookings", changes,
                    "booking_id = ? AND status = 'Pending' AND end_time > ?",
                    new String[]{String.valueOf(id), String.valueOf(System.currentTimeMillis())});
            if (changed != 1 || !manager.isActiveManager()) return Result.STALE;
            db.setTransactionSuccessful();
            return choice == Decision.APPROVE ? Result.APPROVED : Result.REJECTED;
        } finally {
            db.endTransaction();
        }
    }

    private static boolean overlaps(SQLiteDatabase db, int id, RequestDetails current) {
        String sql = "SELECT 1 FROM bookings WHERE room_id = ? AND booking_id <> ? "
                + "AND status IN ('Pending', 'Approved') AND start_time < ? AND end_time > ? LIMIT 1";
        String[] args = {String.valueOf(current.roomId), String.valueOf(id),
                String.valueOf(current.end), String.valueOf(current.start)};
        try (Cursor row = db.rawQuery(sql, args)) {
            return row.moveToFirst();
        }
    }

    private static RequestDetails readRequest(SQLiteDatabase db, int id) {
        // RoomDetailsActivity creates booking_notes only when someone saves a note.
        boolean hasNotes;
        try (Cursor tables = db.rawQuery(
                "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = 'booking_notes'",
                null)) {
            hasNotes = tables.moveToFirst();
        }

        String sql = "SELECT b.booked_for, r.room_name, b.start_time, b.end_time, b.room_id, "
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
        selected = request;
        enableDecisions(true);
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
        selected = null;
        enableDecisions(false);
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
        final int roomId;
        final String notes;

        RequestDetails(Cursor row) {
            employee = row.getString(0);
            room = row.getString(1);
            start = row.getLong(2);
            end = row.getLong(3);
            roomId = row.getInt(4);
            notes = row.getString(5);
        }

        boolean matches(RequestDetails other) {
            return other != null && roomId == other.roomId && start == other.start && end == other.end
                    && Objects.equals(employee, other.employee) && Objects.equals(room, other.room)
                    && Objects.equals(notes, other.notes);
        }
    }
}
