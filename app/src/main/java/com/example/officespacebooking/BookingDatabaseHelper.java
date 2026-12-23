
package com.example.officespacebooking;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

public class BookingDatabaseHelper extends SQLiteOpenHelper {

    private static final String DATABASE_NAME = "office_bookings.db";
    private static final int DATABASE_VERSION = 1;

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
    }


    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // We will handle database upgrades later.
    }
}
