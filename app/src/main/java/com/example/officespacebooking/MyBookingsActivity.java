package com.example.officespacebooking;

import android.os.Bundle;
import android.content.Intent;
import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.view.View;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import android.content.ContentValues;
import java.util.ArrayList;


public class MyBookingsActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_my_bookings);

        LinearLayout bookingsContainer =
                findViewById(R.id.bookingsContainer);

        TextView emptyMessage = new TextView(this);
        emptyMessage.setText("No bookings to display");
        emptyMessage.setTextSize(16);
        emptyMessage.setPadding(16, 24, 16, 24);

        bookingsContainer.addView(emptyMessage);


        new Thread(() -> {

            BookingDatabaseHelper dbHelper =
                    new BookingDatabaseHelper(getApplicationContext());

            ArrayList<ContentValues> bookings = new ArrayList<>();

            try (android.database.Cursor cursor =
                         dbHelper.getBookingsForUser("test_employee")) {

                while (cursor.moveToNext()) {

                    ContentValues booking = new ContentValues();

                    booking.put("booking_id",
                            cursor.getInt(
                                    cursor.getColumnIndexOrThrow("booking_id")
                            ));


                    booking.put("room_name",
                            cursor.getString(cursor.getColumnIndexOrThrow("room_name")));

                    booking.put("start_time",
                            cursor.getLong(cursor.getColumnIndexOrThrow("start_time")));

                    booking.put("end_time",
                            cursor.getLong(cursor.getColumnIndexOrThrow("end_time")));

                    booking.put("status",
                            cursor.getString(cursor.getColumnIndexOrThrow("status")));

                    bookings.add(booking);
                }

                runOnUiThread(() -> {

                    bookingsContainer.removeAllViews();

                    if (bookings.isEmpty()) {
                        emptyMessage.setText("No bookings to display");
                        bookingsContainer.addView(emptyMessage);
                    } else {
                        for (ContentValues booking : bookings) {

                                addBookingCard(
                                    bookingsContainer,
                                    booking.getAsInteger("booking_id"),
                                    booking.getAsString("room_name"),
                                    booking.getAsLong("start_time"),
                                    booking.getAsLong("end_time"),
                                    booking.getAsString("status")
                            );
                        }
                    }
                });

            } catch (Exception e) {
                android.util.Log.e("BookingDB", "Read failed", e);

                runOnUiThread(() -> {
                    bookingsContainer.removeAllViews();
                    emptyMessage.setText("Unable to load bookings");
                    bookingsContainer.addView(emptyMessage);
                });

            } finally {
                dbHelper.close();
            }

        }).start();




        findViewById(R.id.btnBack4).setOnClickListener(v -> {
            finish();
        });

        findViewById(R.id.btnReturntoHome3).setOnClickListener(v -> {
            startActivity(new Intent(this, EmployeeHomeActivity.class));
        });
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });
    }

    private void addBookingCard(
            LinearLayout container,
            int bookingId,
            String roomName,
            long startTime,
            long endTime,
            String status) {

        View card = getLayoutInflater().inflate(
                R.layout.item_booking, container, false
        );

        TextView room = card.findViewById(R.id.txtItemRoom);
        TextView date = card.findViewById(R.id.txtItemDate);
        TextView time = card.findViewById(R.id.txtItemTime);
        TextView bookingStatus = card.findViewById(R.id.txtItemStatus);

        SimpleDateFormat dateFormat =
                new SimpleDateFormat("dd MMM yyyy", Locale.UK);

        SimpleDateFormat timeFormat =
                new SimpleDateFormat("HH:mm", Locale.UK);

        room.setText(roomName);
        date.setText(dateFormat.format(new Date(startTime)));

        time.setText(
                timeFormat.format(new Date(startTime)) + " - " +
                        timeFormat.format(new Date(endTime))
        );

        bookingStatus.setText("Status: " + status);

        View viewDetails = card.findViewById(R.id.btnItemViewDetails);

        viewDetails.setVisibility(View.VISIBLE);

        viewDetails.setOnClickListener(v -> {
            Intent intent = new Intent(
                    MyBookingsActivity.this,
                    BookingDetailsActivity.class
            );

            intent.putExtra("booking_id", bookingId);
            startActivity(intent);
        });
        container.addView(card);
    }

}