package com.example.officespacebooking;

import android.content.Intent;
import android.database.Cursor;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class BookingDetailsActivity extends AppCompatActivity {

    // Use the same temporary account as MyBookingsActivity until login is connected.
    private static final String TEST_USERNAME = "test_employee";

    private TextView room;
    private TextView date;
    private TextView time;
    private TextView status;
    private View cancelButton;
    private int bookingId;
    private int loadNumber;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_booking_details);

        bookingId = getIntent().getIntExtra("booking_id", -1);

        room = findViewById(R.id.txtBookingRoom2);
        date = findViewById(R.id.txtBookingDate2);
        time = findViewById(R.id.txtBookingTime2);
        status = findViewById(R.id.txtBookingStatus2);
        cancelButton = findViewById(R.id.btnCancelBooking1);

        cancelButton.setOnClickListener(v -> {
            Intent intent = new Intent(this, CancellationConfirmationActivity.class);
            intent.putExtra("booking_id", bookingId);
            startActivity(intent);
        });

        findViewById(R.id.btnmybookings2).setOnClickListener(v ->
                startActivity(new Intent(this, MyBookingsActivity.class)));

        findViewById(R.id.btnBack5).setOnClickListener(v -> finish());

        findViewById(R.id.btnReturntoHome4).setOnClickListener(v ->
                startActivity(new Intent(this, EmployeeHomeActivity.class)));

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
    }

    @Override
    protected void onStart() {
        super.onStart();

        if (bookingId <= 0) {
            showMessage("No booking selected");
            return;
        }

        // Reload when returning from the cancellation screen.
        showMessage("Loading booking...");
        int currentLoad = ++loadNumber;
        new Thread(() -> loadBooking(currentLoad)).start();
    }

    private void loadBooking(int currentLoad) {
        try (BookingDatabaseHelper db = new BookingDatabaseHelper(getApplicationContext());
             Cursor cursor = db.getBookingForUser(bookingId, TEST_USERNAME)) {

            if (!cursor.moveToFirst()) {
                displayResult(currentLoad, () -> showMessage("Booking unavailable"));
                return;
            }

            String name = cursor.getString(cursor.getColumnIndexOrThrow("room_name"));
            long start = cursor.getLong(cursor.getColumnIndexOrThrow("start_time"));
            long end = cursor.getLong(cursor.getColumnIndexOrThrow("end_time"));
            String state = cursor.getString(cursor.getColumnIndexOrThrow("status"));

            displayResult(currentLoad, () -> showBooking(name, start, end, state));
        } catch (RuntimeException error) {
            Log.e("BookingDB", "Unable to read booking details", error);
            displayResult(currentLoad, () -> showMessage("Unable to load booking"));
        }
    }

    private void displayResult(int currentLoad, Runnable update) {
        runOnUiThread(() -> {
            // Ignore a result if the screen has closed or a newer read has started.
            if (currentLoad == loadNumber && !isFinishing() && !isDestroyed()) {
                update.run();
            }
        });
    }

    private void showMessage(String message) {
        room.setText(message);
        date.setText("");
        time.setText("");
        status.setText("");
        cancelButton.setEnabled(false);
    }

    private void showBooking(String name, long start, long end, String state) {
        SimpleDateFormat dateFormat = new SimpleDateFormat("dd MMM yyyy", Locale.UK);
        SimpleDateFormat timeFormat = new SimpleDateFormat("HH:mm", Locale.UK);

        room.setText(name);
        date.setText(dateFormat.format(new Date(start)));
        time.setText(timeFormat.format(new Date(start)) + " - " + timeFormat.format(new Date(end)));
        status.setText("Status: " + state);
        cancelButton.setEnabled("Pending".equals(state) || "Approved".equals(state));
    }
}
