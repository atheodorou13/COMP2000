
package com.example.officespacebooking;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

public class BookingDatabaseHelper extends SQLiteOpenHelper {

    private static final String DATABASE_NAME = "office_bookings.db";
    private static final int DATABASE_VERSION = 2;

    public BookingDatabaseHelper(Context context) {
        super(context, DATABASE_NAME, null, DATABASE_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL(
                "CREATE TABLE rooms (" +
                        "room_id INTEGER PRIMARY KEY, " +
                        "room_name TEXT NOT NULL, " +
                        "room_type TEXT NOT NULL)"
        );

        db.execSQL(
                "INSERT INTO rooms (room_id, room_name, room_type) VALUES " +
                        "(1, 'Meeting Room 1', 'Meeting'), " +
                        "(2, 'Meeting Room 2', 'Meeting'), " +
                        "(3, 'Meeting Room 3', 'Meeting'), " +
                        "(4, 'Meeting Room 4', 'Meeting'), " +
                        "(5, 'Meeting Room 5', 'Meeting'), " +
                        "(6, 'Seminar Room 1', 'Seminar'), " +
                        "(7, 'Seminar Room 2', 'Seminar')"
        );

        createBookingsTable(db);
    }

    private void createBookingsTable(SQLiteDatabase db) {
        db.execSQL(
                "CREATE TABLE IF NOT EXISTS bookings (" +
                        "booking_id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        "room_id INTEGER NOT NULL, " +
                        "created_by TEXT NOT NULL, " +
                        "booked_for TEXT NOT NULL, " +
                        "start_time INTEGER NOT NULL, " +
                        "end_time INTEGER NOT NULL, " +
                        "status TEXT NOT NULL DEFAULT 'Pending', " +
                        "FOREIGN KEY(room_id) REFERENCES rooms(room_id), " +
                        "CHECK(end_time > start_time))"
        );
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            createBookingsTable(db);
        }
    }
}
