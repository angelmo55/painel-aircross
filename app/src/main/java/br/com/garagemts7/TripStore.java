package br.com.garagemts7;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

final class TripStore extends SQLiteOpenHelper {
    static final class Trip {
        final long id;
        final long started;
        final double metres;

        Trip(long id, long started, double metres) {
            this.id = id;
            this.started = started;
            this.metres = metres;
        }
    }

    static final class Fill {
        final long at;
        final double odometer;
        final double litres;
        final Double paid;

        Fill(long at, double odometer, double litres, Double paid) {
            this.at = at;
            this.odometer = odometer;
            this.litres = litres;
            this.paid = paid;
        }
    }

    private static TripStore instance;

    static synchronized TripStore get(Context context) {
        if (instance == null) instance = new TripStore(context.getApplicationContext());
        return instance;
    }

    private TripStore(Context context) {
        super(context, "viagens.db", null, 1);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE trips(id INTEGER PRIMARY KEY AUTOINCREMENT, started INTEGER NOT NULL, "
                + "finished INTEGER, active INTEGER UNIQUE DEFAULT 1, metres REAL NOT NULL DEFAULT 0)");
        db.execSQL("CREATE TABLE fills(id INTEGER PRIMARY KEY AUTOINCREMENT, at INTEGER NOT NULL, "
                + "odometer REAL NOT NULL, litres REAL NOT NULL, paid REAL)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        throw new IllegalStateException("Versão de histórico desconhecida");
    }

    Trip active() {
        try (Cursor row = getReadableDatabase().rawQuery(
                "SELECT id,started,metres FROM trips WHERE finished IS NULL", null)) {
            return row.moveToFirst() ? trip(row) : null;
        }
    }

    long start() {
        ContentValues values = new ContentValues();
        values.put("started", System.currentTimeMillis());
        return getWritableDatabase().insertOrThrow("trips", null, values);
    }

    void distance(long id, double metres) {
        ContentValues values = new ContentValues();
        values.put("metres", metres);
        getWritableDatabase().update("trips", values, "id=? AND finished IS NULL",
                new String[]{Long.toString(id)});
    }

    void finish(long id) {
        ContentValues values = new ContentValues();
        values.put("finished", System.currentTimeMillis());
        values.putNull("active");
        getWritableDatabase().update("trips", values, "id=? AND finished IS NULL",
                new String[]{Long.toString(id)});
    }

    void discard(long id) {
        getWritableDatabase().delete("trips", "id=? AND finished IS NULL", new String[]{Long.toString(id)});
    }

    List<Trip> history() {
        List<Trip> result = new ArrayList<>();
        try (Cursor rows = getReadableDatabase().rawQuery(
                "SELECT id,started,metres FROM trips WHERE finished IS NOT NULL ORDER BY id DESC LIMIT 20", null)) {
            while (rows.moveToNext()) result.add(trip(rows));
        }
        return result;
    }

    private Trip trip(Cursor row) {
        return new Trip(row.getLong(0), row.getLong(1), row.getDouble(2));
    }

    void addFill(double odometer, double litres, Double paid) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            List<Fill> fills = fills(1);
            if (!fills.isEmpty() && odometer <= fills.get(0).odometer) {
                throw new IllegalArgumentException("Informe um hodômetro maior que o do último abastecimento.");
            }
            ContentValues values = new ContentValues();
            values.put("at", System.currentTimeMillis());
            values.put("odometer", odometer);
            values.put("litres", litres);
            if (paid != null) values.put("paid", paid);
            db.insertOrThrow("fills", null, values);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    List<Fill> fills(int limit) {
        List<Fill> result = new ArrayList<>();
        try (Cursor rows = getReadableDatabase().rawQuery(
                "SELECT at,odometer,litres,paid FROM fills ORDER BY id DESC LIMIT ?",
                new String[]{Integer.toString(limit)})) {
            while (rows.moveToNext()) {
                result.add(new Fill(rows.getLong(0), rows.getDouble(1), rows.getDouble(2),
                        rows.isNull(3) ? null : rows.getDouble(3)));
            }
        }
        return result;
    }

    Double average() {
        List<Fill> fills = fills(2);
        if (fills.size() < 2) return null;
        return (fills.get(0).odometer - fills.get(1).odometer) / fills.get(0).litres;
    }
}
