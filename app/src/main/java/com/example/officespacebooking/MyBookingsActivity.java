package com.example.officespacebooking;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MyBookingsActivity extends EmployeeActivity {

    private static final String SHOW_PAST = "show_past";

    private LinearLayout container;
    private TextView upcomingButton;
    private TextView pastButton;
    private boolean showPast;
    private List<Booking> bookings;
    private int loadNumber;
    private final Runnable refreshAtEnd = this::displayBookings;

    private final SimpleDateFormat dateFormat = new SimpleDateFormat("dd MMM yyyy", Locale.UK);
    private final SimpleDateFormat timeFormat = new SimpleDateFormat("HH:mm", Locale.UK);

    @Override
    protected void onEmployeeCreate(Bundle savedInstanceState) {
        BookingSystemBars.enable(this);
        setContentView(R.layout.activity_my_bookings);

        container = findViewById(R.id.bookingsContainer);
        upcomingButton = findViewById(R.id.btnUpcoming);
        pastButton = findViewById(R.id.btnPast);

        showPast = savedInstanceState != null && savedInstanceState.getBoolean(SHOW_PAST);
        upcomingButton.setOnClickListener(v -> selectFilter(false));
        pastButton.setOnClickListener(v -> selectFilter(true));
        selectFilter(showPast);

        findViewById(R.id.btnBack4).setOnClickListener(v -> finish());
        findViewById(R.id.btnReturntoHome3).setOnClickListener(v ->
                startActivity(new Intent(this, EmployeeHomeActivity.class)));

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            // Leave space for the camera cutout on either side of the screen.
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        outState.putBoolean(SHOW_PAST, showPast);
        super.onSaveInstanceState(outState);
    }

    @Override
    protected void onEmployeeStart() {
        // Read again after leaving the screen so changes to a booking are reflected.
        bookings = null;
        container.removeAllViews();
        addMessage("Loading bookings...");
        int currentLoad = ++loadNumber;
        new Thread(() -> loadBookings(currentLoad)).start();
    }

    @Override
    protected void onStop() {
        loadNumber++;
        if (container != null) container.removeCallbacks(refreshAtEnd);
        super.onStop();
    }

    private void loadBookings(int currentLoad) {
        List<Booking> rows = new ArrayList<>();
        try (BookingDatabaseHelper db = new BookingDatabaseHelper(getApplicationContext());
             Cursor cursor = db.getBookingsForUser(employee().username)) {
            while (cursor.moveToNext()) {
                rows.add(new Booking(cursor));
            }
        } catch (RuntimeException error) {
            Log.e("BookingDB", "Unable to read bookings", error);
            runOnUiThread(() -> {
                if (!hasAccess() || currentLoad != loadNumber) return;
                container.removeAllViews();
                addMessage("Unable to load bookings. Please reopen My Bookings.");
            });
            return;
        }

        rows.sort((a, b) -> Long.compare(a.start, b.start));
        runOnUiThread(() -> {
            if (!hasAccess() || currentLoad != loadNumber) return;
            bookings = rows;
            displayBookings();
        });
    }

    private void selectFilter(boolean past) {
        showPast = past;
        styleFilter(upcomingButton, !past);
        styleFilter(pastButton, past);
        displayBookings();
    }

    private void styleFilter(TextView button, boolean selected) {
        button.setSelected(selected);
        button.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
        button.setBackgroundTintList(ColorStateList.valueOf(selected ? 0xFF00B8C4 : 0xFF545569));
        button.setTextColor(selected ? 0xFF002F33 : 0xFFFFFFFF);
    }

    private void displayBookings() {
        if (!hasAccess()) return;
        if (bookings == null) return;
        container.removeCallbacks(refreshAtEnd);
        container.removeAllViews();

        long now = System.currentTimeMillis();
        long nextEnd = Long.MAX_VALUE;
        int visibleCount = 0;
        boolean hasClosedBookings = false;

        // Upcoming starts with the earliest booking. Past starts with the latest.
        for (int i = 0; i < bookings.size(); i++) {
            int index = showPast ? bookings.size() - 1 - i : i;
            Booking booking = bookings.get(index);
            boolean closed = booking.isClosed();
            boolean inHistory = closed || booking.end <= now;
            if (closed) hasClosedBookings = true;
            if (!inHistory) nextEnd = Math.min(nextEnd, booking.end);

            if (inHistory == showPast) {
                addBookingCard(booking);
                visibleCount++;
            }
        }

        if (visibleCount == 0) {
            addMessage(showPast ? "No past bookings" : "No upcoming bookings");
        }
        if (hasClosedBookings && (showPast || visibleCount == 0)) {
            addMessage("Cancelled and rejected bookings are listed under Past.");
        }

        // Move a booking to Past when it ends, even if the screen stays open.
        if (nextEnd != Long.MAX_VALUE) {
            container.postDelayed(refreshAtEnd, Math.max(1L, nextEnd - System.currentTimeMillis()));
        }
    }

    private void addMessage(String message) {
        TextView label = new TextView(this);
        label.setText(message);
        label.setTextSize(16);
        label.setTextColor(0xFF34304B);
        label.setPadding(16, 24, 16, 24);
        container.addView(label);
    }

    private void addBookingCard(Booking booking) {
        View card = getLayoutInflater().inflate(R.layout.item_booking, container, false);
        TextView room = card.findViewById(R.id.txtItemRoom);
        TextView date = card.findViewById(R.id.txtItemDate);
        TextView time = card.findViewById(R.id.txtItemTime);
        TextView status = card.findViewById(R.id.txtItemStatus);

        room.setText(booking.room);
        date.setText(dateFormat.format(new Date(booking.start)));
        time.setText(timeFormat.format(new Date(booking.start)) + " – "
                + timeFormat.format(new Date(booking.end)));
        status.setText("Status: " + BookingDatabaseHelper.label(booking.status, booking.cancellation, booking.end));
        status.setTextColor(booking.statusColour());

        TextView details = card.findViewById(R.id.btnItemViewDetails);
        details.setContentDescription(getString(R.string.booking_action_description,
                details.getText(), booking.room, date.getText(), time.getText()));
        details.setVisibility(View.VISIBLE);
        details.setOnClickListener(v -> {
            Intent intent = new Intent(this, BookingDetailsActivity.class);
            intent.putExtra("booking_id", booking.id);
            startActivity(intent);
        });
        container.addView(card);
    }

    private static class Booking {
        final int id;
        final String room;
        final long start;
        final long end;
        final String status, cancellation;

        Booking(Cursor cursor) {
            id = cursor.getInt(cursor.getColumnIndexOrThrow("booking_id"));
            room = cursor.getString(cursor.getColumnIndexOrThrow("room_name"));
            start = cursor.getLong(cursor.getColumnIndexOrThrow("start_time"));
            end = cursor.getLong(cursor.getColumnIndexOrThrow("end_time"));
            cancellation = cursor.getString(cursor.getColumnIndexOrThrow("cancellation"));
            status = cursor.getString(cursor.getColumnIndexOrThrow("status"));
        }

        boolean isClosed() {
            return "Cancelled".equals(status) || "Rejected".equals(status);
        }

        int statusColour() {
            if ("Approved".equals(status)) return 0xFF166334;
            if ("Pending".equals(status)) return 0xFF805500;
            if ("Rejected".equals(status)) return 0xFF9B1930;
            return 0xFF555555;
        }
    }
}
