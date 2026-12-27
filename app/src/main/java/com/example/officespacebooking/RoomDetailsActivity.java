package com.example.officespacebooking;

import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.util.Log;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

public class RoomDetailsActivity extends AppCompatActivity {

    public static final String EXTRA_NOTES = "booking_notes";

    // This matches My Bookings until the app uses the signed-in employee.
    private static final String TEST_USERNAME = "test_employee";
    private RequestModel model;
    private final OnBackPressedCallback waitForSave = new OnBackPressedCallback(false) {
        @Override
        public void handleOnBackPressed() {
            status.setText("Saving request...");
        }
    };

    private int roomId;
    private String roomName;
    private String roomType;
    private long start;
    private long end;
    private TextView status;
    private TextView requestButton;
    private EditText notes;

    private final Runnable expireSelection = this::updateAvailability;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_room_details);

        Intent selection = getIntent();
        roomId = selection.getIntExtra(AvailableRoomsActivity.EXTRA_ROOM_ID, -1);
        roomName = selection.getStringExtra(AvailableRoomsActivity.EXTRA_ROOM_NAME);
        roomType = selection.getStringExtra(AvailableRoomsActivity.EXTRA_ROOM_TYPE);
        start = selection.getLongExtra(EmployeeHomeActivity.EXTRA_START_TIME, -1L);
        end = selection.getLongExtra(EmployeeHomeActivity.EXTRA_END_TIME, -1L);

        status = findViewById(R.id.txtAvailabilityStatus);
        requestButton = findViewById(R.id.btnRequestBooking);
        notes = findViewById(R.id.editTextTextMultiLine);

        findViewById(R.id.btnBack2).setOnClickListener(v -> finish());
        findViewById(R.id.btnReturntoHome2).setOnClickListener(v -> {
            Intent home = new Intent(this, EmployeeHomeActivity.class);
            home.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(home);
            finish();
        });

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        getOnBackPressedDispatcher().addCallback(this, waitForSave);
        model = new ViewModelProvider(this).get(RequestModel.class);
        if (hasSelection()) {
            displayRoom();
            requestButton.setOnClickListener(v -> {
                if (start <= System.currentTimeMillis()) {
                    updateAvailability();
                    return;
                }
                model.submit(getApplicationContext(), roomId, start, end,
                        notes.getText().toString().trim());
            });
        }
        model.stage.observe(this, stage -> updateAvailability());
    }

    private boolean hasSelection() {
        return roomId > 0 && roomName != null && !roomName.trim().isEmpty()
                && roomType != null && !roomType.trim().isEmpty() && start > 0 && end > start;
    }

    private void displayRoom() {
        TextView name = findViewById(R.id.txtRoomName);
        TextView date = findViewById(R.id.txtRoomDate);
        TextView time = findViewById(R.id.txtRoomTime);
        TextView duration = findViewById(R.id.txtRoomDuration);
        ImageView icon = findViewById(R.id.imageView9);

        icon.setImageResource("Seminar".equalsIgnoreCase(roomType)
                ? R.drawable.jamboard_kiosk_24dp_ffffff_fill0_wght400_grad0_opsz24
                : R.drawable.room);
        name.setText(roomName);
        SimpleDateFormat day = new SimpleDateFormat("dd MMM yyyy", Locale.UK);
        SimpleDateFormat clock = new SimpleDateFormat("HH:mm", Locale.UK);
        date.setText(day.format(new Date(start)));
        time.setText(clock.format(new Date(start)) + " – " + clock.format(new Date(end)));
        duration.setText(formatDuration(end - start));
    }

    private String formatDuration(long milliseconds) {
        long minutes = TimeUnit.MILLISECONDS.toMinutes(milliseconds);
        long hours = minutes / 60;
        long remaining = minutes % 60;
        String hoursText = hours + (hours == 1 ? " hour" : " hours");
        String minutesText = remaining + (remaining == 1 ? " minute" : " minutes");
        if (hours == 0) return minutesText;
        if (remaining == 0) return hoursText;
        return hoursText + " " + minutesText;
    }

    @Override
    protected void onStart() {
        super.onStart();
        updateAvailability();
    }

    @Override
    protected void onStop() {
        status.removeCallbacks(expireSelection);
        super.onStop();
    }

    private void updateAvailability() {
        if (isFinishing() || isDestroyed()) return;
        status.removeCallbacks(expireSelection);
        Stage stage = model.stage.getValue();
        if (stage == Stage.SUBMITTED) {
            showReceipt();
            return;
        }

        boolean saving = stage == Stage.SAVING;
        long remaining = start - System.currentTimeMillis();
        boolean canRequest = hasSelection() && remaining > 0 && !saving
                && stage != Stage.UNAVAILABLE && stage != Stage.EXPIRED;

        waitForSave.setEnabled(saving);
        findViewById(R.id.btnBack2).setEnabled(!saving);
        findViewById(R.id.btnReturntoHome2).setEnabled(!saving);
        requestButton.setEnabled(canRequest);
        requestButton.setAlpha(canRequest ? 1f : 0.5f);
        requestButton.setText(saving ? "Saving..." : "Request Booking");
        notes.setEnabled(canRequest);

        status.setTextColor(0xFF942435);
        if (!hasSelection()) {
            status.setText("Go back and select a room.");
        } else if (saving) {
            status.setTextColor(0xFF242631);
            status.setText("Saving request...");
        } else if (remaining <= 0 || stage == Stage.EXPIRED) {
            status.setText("This time has passed. Choose a later start time.");
        } else if (stage == Stage.UNAVAILABLE) {
            status.setText("Request not saved. Go back and check availability.");
        } else {
            if (stage == Stage.FAILED) {
                status.setText("Could not save this request. Please try again.");
            } else {
                status.setTextColor(0xFF15643A);
                status.setText("Available");
            }
            status.postDelayed(expireSelection, remaining);
        }
    }

    private void showReceipt() {
        Intent receipt = new Intent(this, RequestConfirmationActivity.class);
        receipt.putExtra("booking_id", model.bookingId);
        receipt.putExtra(AvailableRoomsActivity.EXTRA_ROOM_NAME, roomName);
        receipt.putExtra(EmployeeHomeActivity.EXTRA_START_TIME, start);
        receipt.putExtra(EmployeeHomeActivity.EXTRA_END_TIME, end);
        receipt.putExtra(EXTRA_NOTES, model.savedNotes);
        startActivity(receipt);
        // Back from the receipt goes to the refreshed list of available rooms.
        finish();
    }

    private enum Stage { SAVING, SUBMITTED, EXPIRED, UNAVAILABLE, FAILED }

    // A rotation reuses this model. Only a button press can start a write.
    public static class RequestModel extends ViewModel {
        private final MutableLiveData<Stage> stage = new MutableLiveData<>();
        private long bookingId;
        private String savedNotes;

        private void submit(Context app, int roomId, long start, long end, String text) {
            if (stage.getValue() != null && stage.getValue() != Stage.FAILED) return;
            stage.setValue(Stage.SAVING);
            new Thread(() -> {
                try (BookingDatabaseHelper helper = new BookingDatabaseHelper(app)) {
                    long result = saveRequest(helper, roomId, start, end, text);
                    if (result > 0) {
                        bookingId = result;
                        savedNotes = text;
                        stage.postValue(Stage.SUBMITTED);
                    } else {
                        stage.postValue(start <= System.currentTimeMillis()
                                ? Stage.EXPIRED : Stage.UNAVAILABLE);
                    }
                } catch (RuntimeException error) {
                    Log.e("BookingDB", "Unable to save booking request", error);
                    stage.postValue(Stage.FAILED);
                }
            }).start();
        }

        private static long saveRequest(BookingDatabaseHelper helper, int roomId,
                                        long start, long end, String text) {
            SQLiteDatabase db = helper.getWritableDatabase();
            // The same helper and thread let addBooking join this transaction.
            // If saving the note fails, SQLite rolls the booking back too.
            db.beginTransaction();
            try {
                if (roomId <= 0 || end <= start || start <= System.currentTimeMillis()) {
                    return -1;
                }
                try (Cursor room = db.rawQuery("SELECT room_id FROM rooms WHERE room_id = ?",
                        new String[]{String.valueOf(roomId)})) {
                    if (!room.moveToFirst()) return -1;
                }

                // The existing helper checks overlaps and inserts Pending bookings.
                long id = helper.addBooking(roomId, TEST_USERNAME, TEST_USERNAME, start, end);
                if (id <= 0) return -1;

                if (!text.isEmpty()) {
                    saveNotes(db, id, text);
                }
                db.setTransactionSuccessful();
                return id;
            } finally {
                db.endTransaction();
            }
        }

        private static void saveNotes(SQLiteDatabase db, long id, String text) {
            // Existing version 2 databases do not have a notes column.
            db.execSQL("CREATE TABLE IF NOT EXISTS booking_notes ("
                    + "booking_id INTEGER PRIMARY KEY REFERENCES bookings(booking_id) ON DELETE CASCADE, "
                    + "notes TEXT NOT NULL)");
            // Also remove notes when a booking is deleted with foreign keys disabled.
            db.execSQL("CREATE TRIGGER IF NOT EXISTS delete_booking_notes "
                    + "AFTER DELETE ON bookings BEGIN "
                    + "DELETE FROM booking_notes WHERE booking_id = OLD.booking_id; END");
            db.execSQL("INSERT INTO booking_notes (booking_id, notes) VALUES (?, ?)",
                    new Object[]{id, text});
        }
    }
}
