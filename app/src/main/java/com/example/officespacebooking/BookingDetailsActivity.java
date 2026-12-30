package com.example.officespacebooking;

import android.content.Intent;
import android.database.Cursor;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AlertDialog;
import android.widget.Toast;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class BookingDetailsActivity extends EmployeeActivity {


    private TextView room;
    private TextView date;
    private TextView time;
    private TextView status;
    private TextView cancelButton;
    private View deleteButton;
    private AlertDialog prompt;
    private int bookingId;
    private int loadNumber;

    @Override
    protected void onEmployeeCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_booking_details);

        bookingId = getIntent().getIntExtra("booking_id", -1);

        room = findViewById(R.id.txtBookingRoom2);
        date = findViewById(R.id.txtBookingDate2);
        time = findViewById(R.id.txtBookingTime2);
        status = findViewById(R.id.txtBookingStatus2);
        cancelButton = findViewById(R.id.btnCancelBooking1);

        deleteButton = findViewById(R.id.btnDeleteHistory);
        deleteButton.setOnClickListener(v -> confirmDelete());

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
    protected void onEmployeeStart() {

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
             Cursor cursor = db.getBookingForUser(bookingId, employee().username)) {

            if (!cursor.moveToFirst()) {
                displayResult(currentLoad, () -> showMessage("Booking unavailable"));
                return;
            }

            String name = cursor.getString(cursor.getColumnIndexOrThrow("room_name"));
            long start = cursor.getLong(cursor.getColumnIndexOrThrow("start_time"));
            long end = cursor.getLong(cursor.getColumnIndexOrThrow("end_time"));
            String state = cursor.getString(cursor.getColumnIndexOrThrow("status"));

            String cancellation = cursor.getString(cursor.getColumnIndexOrThrow("cancellation"));
            displayResult(currentLoad, () -> showBooking(name, start, end, state, cancellation));
        } catch (RuntimeException error) {
            Log.e("BookingDB", "Unable to read booking details", error);
            displayResult(currentLoad, () -> showMessage("Unable to load booking"));
        }
    }

    private void displayResult(int currentLoad, Runnable update) {
        runOnUiThread(() -> {
            // Ignore a result if the screen has closed or a newer read has started.
            if (hasAccess() && currentLoad == loadNumber && !isFinishing() && !isDestroyed()) {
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
        deleteButton.setVisibility(View.GONE);
    }

    private void showBooking(String name, long start, long end, String state, String cancellation) {
        SimpleDateFormat dateFormat = new SimpleDateFormat("dd MMM yyyy", Locale.UK);
        SimpleDateFormat timeFormat = new SimpleDateFormat("HH:mm", Locale.UK);

        room.setText(name);
        date.setText(dateFormat.format(new Date(start)));
        time.setText(timeFormat.format(new Date(start)) + " - " + timeFormat.format(new Date(end)));
        status.setText("Status: " + BookingDatabaseHelper.label(state, cancellation, end));
        boolean pending = "Pending".equals(state);
        boolean waiting = "Requested".equals(cancellation);
        cancelButton.setText(waiting ? "Cancellation requested"
                : pending ? "Withdraw request" : "Request cancellation");
        cancelButton.setEnabled(!waiting && end > System.currentTimeMillis()
                && (pending || "Approved".equals(state)));
        boolean closed = "Cancelled".equals(state) || "Rejected".equals(state);
        deleteButton.setVisibility(closed ? View.VISIBLE : View.GONE);
        deleteButton.setEnabled(closed);
    }

    private void confirmDelete() {
        if (!hasAccess() || (prompt != null && prompt.isShowing())) return;
        prompt = new AlertDialog.Builder(this)
                .setTitle("Delete from history?")
                .setMessage("This permanently deletes booking #" + bookingId
                        + " and its notes from this device.")
                .setNegativeButton("Keep", null)
                .setPositiveButton("Delete", (dialog, which) -> {
                    if (!hasAccess()) return;
                    deleteButton.setEnabled(false);
                    UserSession owner = employee();
                    int current = ++loadNumber;
                    new Thread(() -> {
                        boolean deleted;
                        try (BookingDatabaseHelper helper = new BookingDatabaseHelper(getApplicationContext())) {
                            deleted = helper.deleteHistory(owner, bookingId);
                        } catch (RuntimeException problem) {
                            deleted = false;
                        }
                        boolean success = deleted;
                        displayResult(current, () -> {
                            if (success) {
                                Toast.makeText(this, "Booking removed from history.", Toast.LENGTH_SHORT).show();
                                finish();
                            } else {
                                showMessage("Unable to delete. Reopen My Bookings.");
                            }
                        });
                    }, "DeleteBookingHistory").start();
                }).show();
    }

    @Override
    protected void onStop() {
        loadNumber++;
        if (prompt != null) prompt.dismiss();
        super.onStop();
    }
}
