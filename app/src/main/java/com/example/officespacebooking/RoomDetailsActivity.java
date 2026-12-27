package com.example.officespacebooking;

import android.content.Intent;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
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

        if (hasSelection()) {
            displayRoom();
            requestButton.setOnClickListener(v -> openRequestConfirmation());
        }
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

    // The result comes from the availability search. An expired slot cannot be requested.
    private void updateAvailability() {
        status.removeCallbacks(expireSelection);
        long remaining = start - System.currentTimeMillis();
        boolean valid = hasSelection() && remaining > 0;
        requestButton.setEnabled(valid);
        requestButton.setAlpha(valid ? 1f : 0.5f);
        notes.setEnabled(valid);
        status.setTextColor(valid ? 0xFF15643A : 0xFF942435);

        if (!hasSelection()) {
            status.setText("Go back and select a room.");
        } else if (!valid) {
            status.setText("This time has passed. Choose a later start time.");
        } else {
            status.setText("Available");
            status.postDelayed(expireSelection, remaining);
        }
    }

    // Preserve the existing navigation. This hands over the selection without a database write.
    private void openRequestConfirmation() {
        if (!hasSelection() || start <= System.currentTimeMillis()) {
            updateAvailability();
            return;
        }
        Intent request = new Intent(this, RequestConfirmationActivity.class);
        request.putExtra(AvailableRoomsActivity.EXTRA_ROOM_ID, roomId);
        request.putExtra(AvailableRoomsActivity.EXTRA_ROOM_NAME, roomName);
        request.putExtra(AvailableRoomsActivity.EXTRA_ROOM_TYPE, roomType);
        request.putExtra(EmployeeHomeActivity.EXTRA_START_TIME, start);
        request.putExtra(EmployeeHomeActivity.EXTRA_END_TIME, end);
        request.putExtra(EXTRA_NOTES, notes.getText().toString().trim());
        startActivity(request);
    }
}
