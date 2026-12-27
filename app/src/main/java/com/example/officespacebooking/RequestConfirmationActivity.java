package com.example.officespacebooking;

import android.content.Intent;
import android.os.Bundle;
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

// This screen only displays the saved request. Reopening it never inserts a row.
public class RequestConfirmationActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Intent receipt = getIntent();
        long id = receipt.getLongExtra("booking_id", -1L);
        String name = receipt.getStringExtra(AvailableRoomsActivity.EXTRA_ROOM_NAME);
        long start = receipt.getLongExtra(EmployeeHomeActivity.EXTRA_START_TIME, -1L);
        long end = receipt.getLongExtra(EmployeeHomeActivity.EXTRA_END_TIME, -1L);
        String notes = receipt.getStringExtra(RoomDetailsActivity.EXTRA_NOTES);
        if (id <= 0 || name == null || name.trim().isEmpty() || start <= 0 || end <= start) {
            finish();
            return;
        }

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_request_confirmation);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        TextView room = findViewById(R.id.txtRoomName2);
        TextView date = findViewById(R.id.txtRoomDate2);
        TextView time = findViewById(R.id.txtRoomTime2);
        TextView note = findViewById(R.id.txtRequestNotes);
        TextView reference = findViewById(R.id.txtRequestReference);

        SimpleDateFormat day = new SimpleDateFormat("dd MMM yyyy", Locale.UK);
        SimpleDateFormat clock = new SimpleDateFormat("HH:mm", Locale.UK);
        room.setText(name);
        date.setText(day.format(new Date(start)));
        time.setText(clock.format(new Date(start)) + " – " + clock.format(new Date(end)));
        reference.setText("Request #" + id);
        if (notes == null || notes.isEmpty()) {
            note.setVisibility(View.GONE);
        } else {
            note.setText(notes);
        }

        findViewById(R.id.btnMyBookings2).setOnClickListener(v -> {
            Intent bookings = new Intent(this, MyBookingsActivity.class);
            bookings.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(bookings);
            finish();
        });
        findViewById(R.id.btnBack3).setOnClickListener(v -> finish());
        findViewById(R.id.btnReturntoHome).setOnClickListener(v -> {
            Intent home = new Intent(this, EmployeeHomeActivity.class);
            home.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(home);
            finish();
        });
    }
}
