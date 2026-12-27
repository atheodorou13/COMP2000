package com.example.officespacebooking;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.os.Bundle;
import android.util.Log;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.button.MaterialButton;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class AvailableRoomsActivity extends AppCompatActivity {

    public static final String EXTRA_ROOM_ID = "room_id";
    public static final String EXTRA_ROOM_NAME = "room_name";
    public static final String EXTRA_ROOM_TYPE = "room_type";

    private TextView searchInfo;
    private TextView roomCount;
    private LinearLayout roomList;
    private long start;
    private long end;
    private int searchNumber;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_available_rooms);

        searchInfo = findViewById(R.id.txtAvailabilityInfo);
        roomCount = findViewById(R.id.txtRoomCount);
        roomList = findViewById(R.id.availableRoomsContainer);

        start = getIntent().getLongExtra(EmployeeHomeActivity.EXTRA_START_TIME, -1L);
        end = getIntent().getLongExtra(EmployeeHomeActivity.EXTRA_END_TIME, -1L);

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnMyBookings).setOnClickListener(v ->
                startActivity(new Intent(this, MyBookingsActivity.class)));

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
    }

    @Override
    protected void onStart() {
        super.onStart();
        // Read again when the employee returns from another screen.
        int currentSearch = ++searchNumber;
        roomList.removeAllViews();
        if (start <= 0 || end <= start) {
            searchInfo.setText("Select a date and time");
            roomCount.setText("Go back and choose a valid time slot.");
            return;
        }

        SimpleDateFormat day = new SimpleDateFormat("dd MMM yyyy", Locale.UK);
        SimpleDateFormat clock = new SimpleDateFormat("HH:mm", Locale.UK);
        searchInfo.setText(day.format(new Date(start)) + "   ·   "
                + clock.format(new Date(start)) + " – " + clock.format(new Date(end)));

        if (hasExpired()) return;
        roomCount.setText("Checking availability...");
        new Thread(() -> loadRooms(currentSearch)).start();
    }

    @Override
    protected void onStop() {
        // Ignore results from an earlier search after this screen closes.
        searchNumber++;
        super.onStop();
    }

    private boolean hasExpired() {
        if (start > System.currentTimeMillis()) return false;
        roomList.removeAllViews();
        roomCount.setText("This time has passed. Go back and choose a later start time.");
        return true;
    }

    private void loadRooms(int currentSearch) {
        List<Room> rooms;
        try (BookingDatabaseHelper helper = new BookingDatabaseHelper(getApplicationContext())) {
            rooms = Room.findAvailable(helper, start, end);
        } catch (RuntimeException error) {
            Log.e("BookingDB", "Unable to check room availability", error);
            runOnUiThread(() -> {
                if (currentSearch == searchNumber) {
                    roomCount.setText("Unable to check availability. Go back and try again.");
                }
            });
            return;
        }

        runOnUiThread(() -> {
            if (currentSearch != searchNumber || hasExpired()) return;
            if (rooms.isEmpty()) {
                roomCount.setText("No rooms are available. Go back and try another time.");
                return;
            }

            roomCount.setText(rooms.size() == 1 ? "1 room available"
                    : rooms.size() + " rooms available");
            for (Room room : rooms) {
                addRoomButton(room);
            }
        });
    }

    private void addRoomButton(Room room) {
        MaterialButton button = new MaterialButton(this);
        button.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        button.setMinHeight(Math.round(60 * getResources().getDisplayMetrics().density));
        button.setText(room.name);
        button.setAllCaps(false);
        button.setTextSize(16);
        button.setBackgroundTintList(ColorStateList.valueOf(0xFF00B8C4));
        button.setTextColor(0xFF002F33);
        button.setIconResource("Seminar".equalsIgnoreCase(room.type)
                ? R.drawable.jamboard_kiosk_24dp_ffffff_fill0_wght400_grad0_opsz24
                : R.drawable.room);
        button.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
        button.setIconTint(ColorStateList.valueOf(0xFF002F33));
        button.setOnClickListener(v -> openRoom(room));
        roomList.addView(button);
    }

    private void openRoom(Room room) {
        if (hasExpired()) return;
        Intent intent = new Intent(this, RoomDetailsActivity.class);
        intent.putExtra(EXTRA_ROOM_ID, room.id);
        intent.putExtra(EXTRA_ROOM_NAME, room.name);
        intent.putExtra(EXTRA_ROOM_TYPE, room.type);
        intent.putExtra(EmployeeHomeActivity.EXTRA_START_TIME, start);
        intent.putExtra(EmployeeHomeActivity.EXTRA_END_TIME, end);
        startActivity(intent);
    }

    private static class Room {
        final int id;
        final String name;
        final String type;

        Room(Cursor row) {
            id = row.getInt(row.getColumnIndexOrThrow("room_id"));
            name = row.getString(row.getColumnIndexOrThrow("room_name"));
            type = row.getString(row.getColumnIndexOrThrow("room_type"));
        }

        static List<Room> findAvailable(BookingDatabaseHelper helper, long start, long end) {
            // Check every user's bookings. A room can be reused as soon as a booking ends.
            String sql = "SELECT r.room_id, r.room_name, r.room_type FROM rooms r "
                    + "WHERE NOT EXISTS (SELECT 1 FROM bookings b "
                    + "WHERE b.room_id = r.room_id "
                    + "AND b.status IN ('Pending', 'Approved') "
                    + "AND b.start_time < ? AND b.end_time > ?) "
                    + "ORDER BY r.room_id";
            String[] times = {String.valueOf(end), String.valueOf(start)};

            List<Room> available = new ArrayList<>();
            try (Cursor rows = helper.getReadableDatabase().rawQuery(sql, times)) {
                while (rows.moveToNext()) {
                    available.add(new Room(rows));
                }
            }
            return available;
        }
    }
}
