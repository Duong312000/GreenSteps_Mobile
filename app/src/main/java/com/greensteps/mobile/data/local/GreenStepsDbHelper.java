package com.greensteps.mobile.data.local;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

public class GreenStepsDbHelper extends SQLiteOpenHelper {
    private static final String DB_NAME = "greensteps_cache.db";
    private static final int DB_VERSION = 1;
    private static final String TABLE_CACHE = "api_cache";

    public static final String KEY_TOURS = "tours_list";
    public static final String KEY_SERVICES = "services_list";
    public static final String KEY_ITINERARIES = "itineraries_list";

    public GreenStepsDbHelper(Context context) {
        super(context.getApplicationContext(), DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_CACHE + " ("
                + "cache_key TEXT PRIMARY KEY, "
                + "payload TEXT NOT NULL, "
                + "updated_at INTEGER NOT NULL)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_CACHE);
        onCreate(db);
    }

    public void putJson(String key, String jsonPayload) {
        if (key == null || jsonPayload == null) return;
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("cache_key", key);
        cv.put("payload", jsonPayload);
        cv.put("updated_at", System.currentTimeMillis());
        db.insertWithOnConflict(TABLE_CACHE, null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public String getJson(String key) {
        if (key == null) return null;
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT payload FROM " + TABLE_CACHE + " WHERE cache_key = ?", new String[]{key})) {
            if (c.moveToFirst()) {
                return c.getString(0);
            }
        }
        return null;
    }
}
