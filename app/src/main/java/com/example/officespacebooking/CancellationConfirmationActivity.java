package com.example.officespacebooking;

import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class CancellationConfirmationActivity extends EmployeeActivity {


    private TextView room;
    private TextView date;
    private TextView time;
    private TextView confirmButton;
    private CancellationModel model;

    // Once the user confirms, let the database finish before leaving the screen.
    private final OnBackPressedCallback waitForSave = new OnBackPressedCallback(false) {
        @Override
        public void handleOnBackPressed() {
            Toast.makeText(CancellationConfirmationActivity.this,
                    "Saving cancellation...", Toast.LENGTH_SHORT).show();
        }
    };

    @Override
    protected void onEmployeeCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_cancellation_confirmation);

        room = findViewById(R.id.txtBookingRoom2);
        date = findViewById(R.id.txtBookingDate2);
        time = findViewById(R.id.txtBookingTime2);
        confirmButton = findViewById(R.id.btnCancelBooking);
        confirmButton.setEnabled(false);
        showMessage("Loading booking...");

        getOnBackPressedDispatcher().addCallback(this, waitForSave);
        model = new ViewModelProvider(this).get(CancellationModel.class);

        confirmButton.setOnClickListener(v -> model.confirm(getApplicationContext()));
        findViewById(R.id.btnKeepBooking).setOnClickListener(v -> finish());
        findViewById(R.id.btnBack6).setOnClickListener(v -> finish());
        findViewById(R.id.btnmybookings3).setOnClickListener(v -> openMyBookings());
        findViewById(R.id.btnReturntoHome5).setOnClickListener(v ->
                startActivity(new Intent(this, EmployeeHomeActivity.class)));

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        model.stage.observe(this, this::render);
        model.load(getApplicationContext(), employee(), getIntent().getIntExtra("booking_id", -1));
    }

    private void render(Stage stage) {
        if (!hasAccess()) return;
        boolean saving = stage == Stage.SAVING || stage == Stage.CANCELLED;
        waitForSave.setEnabled(saving);
        findViewById(R.id.btnKeepBooking).setEnabled(!saving);
        findViewById(R.id.btnBack6).setEnabled(!saving);
        findViewById(R.id.btnmybookings3).setEnabled(!saving);
        findViewById(R.id.btnReturntoHome5).setEnabled(!saving);
        confirmButton.setEnabled(stage == Stage.READY);
        confirmButton.setText(saving ? "Cancelling..." : "Confirm Cancellation");

        switch (stage) {
            case READY:
            case SAVING:
                SimpleDateFormat dateFormat = new SimpleDateFormat("dd MMM yyyy", Locale.UK);
                SimpleDateFormat timeFormat = new SimpleDateFormat("HH:mm", Locale.UK);
                room.setText(model.name);
                date.setText(dateFormat.format(new Date(model.start)));
                time.setText(timeFormat.format(new Date(model.start)) + " - "
                        + timeFormat.format(new Date(model.end)));
                break;
            case CANCELLED:
                Toast.makeText(this, "Booking cancelled", Toast.LENGTH_SHORT).show();
                openMyBookings();
                break;
            case UNAVAILABLE:
                showMessage("Booking unavailable");
                break;
            case INACTIVE:
                showMessage("This booking cannot be cancelled");
                break;
            case LOAD_FAILED:
                showMessage("Unable to load booking");
                break;
            case SAVE_FAILED:
                showMessage("Could not confirm cancellation. Check My Bookings.");
                break;
            case LOADING:
                showMessage("Loading booking...");
                break;
        }
    }

    private void showMessage(String message) {
        room.setText(message);
        date.setText("");
        time.setText("");
    }

    private void openMyBookings() {
        // Recreate the standard My Bookings activity so onCreate reads the latest rows.
        Intent intent = new Intent(this, MyBookingsActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        startActivity(intent);
        finish();
    }

    private enum Stage {
        LOADING, READY, SAVING, CANCELLED, UNAVAILABLE, INACTIVE, LOAD_FAILED, SAVE_FAILED
    }

    // Keep the selected booking and any in-progress write across screen rotations.
    public static class CancellationModel extends ViewModel {
        private final MutableLiveData<Stage> stage = new MutableLiveData<>();
        private UserSession owner;
        private int bookingId;
        private String name;
        private long start;
        private long end;

        private void load(Context app, UserSession account, int id) {
            if (stage.getValue() != null) {
                return;
            }
            if (id <= 0) {
                stage.setValue(Stage.UNAVAILABLE);
                return;
            }

            owner = account;
            bookingId = id;
            stage.setValue(Stage.LOADING);
            new Thread(() -> {
                try (BookingDatabaseHelper db = new BookingDatabaseHelper(app);
                     Cursor cursor = db.getBookingForUser(bookingId, owner.username)) {
                    if (!cursor.moveToFirst()) {
                        stage.postValue(Stage.UNAVAILABLE);
                        return;
                    }

                    String status = cursor.getString(cursor.getColumnIndexOrThrow("status"));
                    if (!"Pending".equals(status) && !"Approved".equals(status)) {
                        stage.postValue(Stage.INACTIVE);
                        return;
                    }

                    name = cursor.getString(cursor.getColumnIndexOrThrow("room_name"));
                    start = cursor.getLong(cursor.getColumnIndexOrThrow("start_time"));
                    end = cursor.getLong(cursor.getColumnIndexOrThrow("end_time"));
                    stage.postValue(Stage.READY);
                } catch (RuntimeException error) {
                    Log.e("BookingDB", "Unable to load booking for cancellation", error);
                    stage.postValue(Stage.LOAD_FAILED);
                }
            }).start();
        }

        private void confirm(Context app) {
            // Change state before starting the worker so a second tap cannot submit again.
            if (stage.getValue() != Stage.READY || !owner.isActiveEmployee()) {
                return;
            }
            stage.setValue(Stage.SAVING);
            new Thread(() -> {
                try (BookingDatabaseHelper db = new BookingDatabaseHelper(app)) {
                    // The helper checks the owner and status again inside the UPDATE.
                    if (!owner.isActiveEmployee()) return;
                    int updated = db.cancelBooking(bookingId, owner.username);
                    stage.postValue(updated == 1 ? Stage.CANCELLED : Stage.UNAVAILABLE);
                } catch (RuntimeException error) {
                    Log.e("BookingDB", "Unable to cancel booking", error);
                    stage.postValue(Stage.SAVE_FAILED);
                }
            }).start();
        }
    }
}
