package com.example.officespacebooking;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

public class BookingDatabaseHelper extends SQLiteOpenHelper {
    private static final String DATABASE_NAME = "office_bookings.db";
    private static final int DATABASE_VERSION = 2;

    // Successful inserts return a positive booking ID.
    static final long SAVE_FAILED = -1L;
    static final long ROOM_UNAVAILABLE = -2L;
    static final long INVALID_TIME = -3L;

    public BookingDatabaseHelper(Context context) {
        super(context, DATABASE_NAME, null, DATABASE_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE rooms ("
                + "room_id INTEGER PRIMARY KEY, "
                + "room_name TEXT NOT NULL, "
                + "room_type TEXT NOT NULL)");

        db.execSQL("INSERT INTO rooms (room_id, room_name, room_type) VALUES "
                + "(1, 'Meeting Room 1', 'Meeting'), "
                + "(2, 'Meeting Room 2', 'Meeting'), "
                + "(3, 'Meeting Room 3', 'Meeting'), "
                + "(4, 'Meeting Room 4', 'Meeting'), "
                + "(5, 'Meeting Room 5', 'Meeting'), "
                + "(6, 'Seminar Room 1', 'Seminar'), "
                + "(7, 'Seminar Room 2', 'Seminar')");

        createBookingsTable(db);
    }

    private void createBookingsTable(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS bookings ("
                + "booking_id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "room_id INTEGER NOT NULL, "
                + "created_by TEXT NOT NULL, "
                + "booked_for TEXT NOT NULL, "
                + "start_time INTEGER NOT NULL, "
                + "end_time INTEGER NOT NULL, "
                + "status TEXT NOT NULL DEFAULT 'Pending', "
                + "FOREIGN KEY(room_id) REFERENCES rooms(room_id), "
                + "CHECK(end_time > start_time))");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) createBookingsTable(db);
    }

    public boolean hasOverlappingBooking(int roomId, long startTime, long endTime) {
        return hasOverlappingBooking(getReadableDatabase(), roomId, startTime, endTime);
    }

    private boolean hasOverlappingBooking(SQLiteDatabase db, int roomId,
                                          long startTime, long endTime) {
        // A room can be booked again at the exact time its previous booking ends.
        String query = "SELECT 1 FROM bookings WHERE room_id = ? "
                + "AND status IN ('Pending', 'Approved') "
                + "AND start_time < ? AND end_time > ? LIMIT 1";
        String[] args = {String.valueOf(roomId), String.valueOf(endTime), String.valueOf(startTime)};
        try (Cursor cursor = db.rawQuery(query, args)) {
            return cursor.moveToFirst();
        }
    }

    // Preserve the existing employee request API and its -1 failure result.
    public long addBooking(int roomId, String createdBy, String bookedFor,
                           long startTime, long endTime) {
        long id = insertBooking(roomId, createdBy, bookedFor, startTime, endTime, null);
        return id > 0 ? id : SAVE_FAILED;
    }

    // Only an active manager can create an immediately approved booking.
    long addManagerBooking(UserSession manager, int roomId, String bookedFor,
                           long startTime, long endTime) {
        if (manager == null || !manager.isActiveManager()) {
            throw new SecurityException("An active manager session is required.");
        }
        return insertBooking(roomId, manager.username, bookedFor, startTime, endTime, manager);
    }

    private long insertBooking(int roomId, String createdBy, String bookedFor,
                               long startTime, long endTime, UserSession manager) {
        if (endTime <= startTime) return INVALID_TIME;
        if (roomId <= 0 || createdBy == null || createdBy.trim().isEmpty()
                || bookedFor == null || bookedFor.trim().isEmpty()) return SAVE_FAILED;

        SQLiteDatabase db = getWritableDatabase();
        // Keep the final availability check and insert inside one write transaction.
        db.beginTransaction();
        try {
            if (manager != null && !manager.isActiveManager()) throw new SecurityException();
            try (Cursor room = db.rawQuery("SELECT 1 FROM rooms WHERE room_id = ?",
                    new String[]{String.valueOf(roomId)})) {
                if (!room.moveToFirst()) return ROOM_UNAVAILABLE;
            }
            if (hasOverlappingBooking(db, roomId, startTime, endTime)) {
                return ROOM_UNAVAILABLE;
            }
            if (manager != null && startTime <= System.currentTimeMillis()) return INVALID_TIME;

            ContentValues values = new ContentValues();
            values.put("room_id", roomId);
            values.put("created_by", createdBy);
            values.put("booked_for", bookedFor);
            values.put("start_time", startTime);
            values.put("end_time", endTime);
            values.put("status", manager == null ? "Pending" : "Approved");

            long bookingId = db.insert("bookings", null, values);
            if (bookingId <= 0) return SAVE_FAILED;
            // Roll back if the original manager signed out while the write was running.
            if (manager != null && !manager.isActiveManager()) throw new SecurityException();
            db.setTransactionSuccessful();
            return bookingId;
        } finally {
            db.endTransaction();
        }
    }

    public Cursor getBookingsForUser(String username) {
        SQLiteDatabase db = getReadableDatabase();
        return db.rawQuery(
                "SELECT bookings.booking_id, rooms.room_name, bookings.start_time, "
                        + "bookings.end_time, bookings.status "
                        + "FROM bookings INNER JOIN rooms ON bookings.room_id = rooms.room_id "
                        + "WHERE bookings.booked_for = ? ORDER BY bookings.start_time ASC",
                new String[]{username});
    }

    public int cancelBooking(int bookingId, String username) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put("status", "Cancelled");
        return db.update("bookings", values,
                "booking_id = ? AND booked_for = ? AND status IN ('Pending', 'Approved')",
                new String[]{String.valueOf(bookingId), username});
    }

    public int deleteCancelledBooking(int bookingId, String username) {
        SQLiteDatabase db = getWritableDatabase();
        return db.delete("bookings",
                "booking_id = ? AND booked_for = ? AND status IN ('Cancelled', 'Rejected')",
                new String[]{String.valueOf(bookingId), username});
    }

    public Cursor getBookingForUser(int bookingId, String username) {
        SQLiteDatabase db = getReadableDatabase();
        return db.rawQuery(
                "SELECT bookings.booking_id, rooms.room_name, bookings.start_time, "
                        + "bookings.end_time, bookings.status "
                        + "FROM bookings INNER JOIN rooms ON bookings.room_id = rooms.room_id "
                        + "WHERE bookings.booking_id = ? AND bookings.booked_for = ?",
                new String[]{String.valueOf(bookingId), username});
    }
}
