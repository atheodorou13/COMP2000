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
import androidx.appcompat.app.AlertDialog;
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
    private AlertDialog receipt;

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
        boolean saving = stage == Stage.SAVING || stage == Stage.CANCELLED || stage == Stage.SENT;
        waitForSave.setEnabled(saving);
        findViewById(R.id.btnKeepBooking).setEnabled(!saving);
        findViewById(R.id.btnBack6).setEnabled(!saving);
        findViewById(R.id.btnmybookings3).setEnabled(!saving);
        findViewById(R.id.btnReturntoHome5).setEnabled(!saving);
        confirmButton.setEnabled(stage == Stage.READY);
        boolean withdraw = "Pending".equals(model.originalStatus);
        TextView heading = findViewById(R.id.txtCancelBooking);
        heading.setText(withdraw ? "Withdraw this request?" : "Request cancellation?");
        TextView explanation = findViewById(R.id.txtCancelExplanation);
        explanation.setText(withdraw ? "Withdrawing releases the room immediately."
                : "A manager must approve cancellation. The room stays booked until then.");
        confirmButton.setText(saving ? "Saving…" : withdraw ? "Withdraw request" : "Send request");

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
            case SENT:
            case CANCELLED:
                if (receipt != null && receipt.isShowing()) return;
                boolean sent = stage == Stage.SENT;
                receipt = new AlertDialog.Builder(this)
                        .setTitle(sent ? "Cancellation requested" : "Request withdrawn")
                        .setMessage(model.name + " · #" + model.bookingId
                                + (sent ? "\n\nYour booking remains approved until a manager accepts the request."
                                : "\n\nThe room has been released."))
                        .setCancelable(false)
                        .setPositiveButton("Done", (d, which) -> {
                            if (hasAccess()) openMyBookings();
                        }).show();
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

    @Override
    protected void onDestroy() {
        if (receipt != null) receipt.dismiss();
        super.onDestroy();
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
        LOADING, READY, SAVING, SENT, CANCELLED, UNAVAILABLE, INACTIVE, LOAD_FAILED, SAVE_FAILED
    }

    // Keep the selected booking and any in-progress write across screen rotations.
    public static class CancellationModel extends ViewModel {
        private final MutableLiveData<Stage> stage = new MutableLiveData<>();
        private UserSession owner;
        private int bookingId;
        private String name, originalStatus, previous;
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

                    originalStatus = status;
                    previous = cursor.getString(cursor.getColumnIndexOrThrow("cancellation"));
                    name = cursor.getString(cursor.getColumnIndexOrThrow("room_name"));
                    start = cursor.getLong(cursor.getColumnIndexOrThrow("start_time"));
                    end = cursor.getLong(cursor.getColumnIndexOrThrow("end_time"));
                    stage.postValue(end <= System.currentTimeMillis() || "Requested".equals(previous)
                            ? Stage.INACTIVE : Stage.READY);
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
                    boolean ok = db.requestCancellation(owner, bookingId, originalStatus, previous, start, end);
                    stage.postValue(!ok ? Stage.UNAVAILABLE :
                            "Pending".equals(originalStatus) ? Stage.CANCELLED : Stage.SENT);
                } catch (RuntimeException error) {
                    Log.e("BookingDB", "Unable to cancel booking", error);
                    stage.postValue(Stage.SAVE_FAILED);
                }
            }).start();
        }
    }
}
