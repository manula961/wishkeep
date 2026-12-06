package com.wishkeep.app;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class WishStore extends SQLiteOpenHelper {
    WishStore(Context context) { super(context, "wishkeep.db", null, 1); }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE wishes (uid TEXT NOT NULL, id TEXT NOT NULL, name TEXT NOT NULL," +
                "item_id TEXT NOT NULL, item_type TEXT NOT NULL, gacha_type TEXT NOT NULL," +
                "wish_time TEXT NOT NULL, rank INTEGER NOT NULL, lang TEXT NOT NULL," +
                "PRIMARY KEY(uid,id))");
        db.execSQL("CREATE TABLE metadata (key TEXT PRIMARY KEY, value TEXT NOT NULL)");
        db.execSQL("CREATE TABLE checkpoints (banner TEXT PRIMARY KEY, id TEXT NOT NULL)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // No destructive fallback; future schema versions must supply explicit migrations.
        throw new IllegalStateException("An explicit data migration is required.");
    }

    String meta(String key, String fallback) {
        try (Cursor c = getReadableDatabase().query("metadata", new String[]{"value"},
                "key=?", new String[]{key}, null, null, null)) {
            return c.moveToFirst() ? c.getString(0) : fallback;
        }
    }

    void putMeta(String key, String value) {
        putMeta(getWritableDatabase(), key, value);
    }

    private static void putMeta(SQLiteDatabase db, String key, String value) {
        db.execSQL("INSERT OR REPLACE INTO metadata(key,value) VALUES(?,?)", new Object[]{key, value});
    }

    boolean hasRecords() {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT 1 FROM wishes LIMIT 1", null)) {
            return c.moveToFirst();
        }
    }

    List<WishRecord> all() {
        List<WishRecord> output = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query("wishes", null, null, null,
                null, null, "LENGTH(id) DESC,id DESC")) {
            int uid=c.getColumnIndexOrThrow("uid"), id=c.getColumnIndexOrThrow("id"),
                name=c.getColumnIndexOrThrow("name"), item=c.getColumnIndexOrThrow("item_id"),
                type=c.getColumnIndexOrThrow("item_type"), gacha=c.getColumnIndexOrThrow("gacha_type"),
                time=c.getColumnIndexOrThrow("wish_time"), rank=c.getColumnIndexOrThrow("rank"),
                lang=c.getColumnIndexOrThrow("lang");
            while (c.moveToNext()) output.add(new WishRecord(c.getString(uid), c.getString(id),
                    c.getString(name), c.getString(item), c.getString(type), c.getString(gacha),
                    c.getString(time), c.getInt(rank), c.getString(lang)));
        }
        return output;
    }

    Map<String, String> checkpoints() {
        Map<String, String> values = new HashMap<>();
        try (Cursor c = getReadableDatabase().query("checkpoints", null, null, null, null, null, null)) {
            int banner = c.getColumnIndexOrThrow("banner"), id = c.getColumnIndexOrThrow("id");
            while (c.moveToNext()) values.put(c.getString(banner), c.getString(id));
        }
        return values;
    }

    void merge(List<WishRecord> records, String uid, Integer timezone, String lang,
               Map<String, String> checkpoints, Long syncTime, boolean sourceGap) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            for (WishRecord record : records) {
                db.execSQL("INSERT OR IGNORE INTO wishes(uid,id,name,item_id,item_type,gacha_type,wish_time,rank,lang) VALUES(?,?,?,?,?,?,?,?,?)",
                        new Object[]{record.uid, record.id, record.name, record.itemId,
                                record.itemType, record.gachaType, record.time, record.rank, record.lang});
            }
            if (uid != null && !uid.isEmpty()) putMeta(db, "uid", uid);
            if (timezone != null) putMeta(db, "timezone", timezone.toString());
            if (lang != null) putMeta(db, "lang", lang);
            if (syncTime != null) putMeta(db, "last_sync", Long.toString(syncTime));
            if (sourceGap) putMeta(db, "source_gap", "true");
            if (checkpoints != null) for (Map.Entry<String, String> entry : checkpoints.entrySet()) {
                db.execSQL("INSERT OR REPLACE INTO checkpoints(banner,id) VALUES(?,?)",
                        new Object[]{entry.getKey(), entry.getValue()});
            }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    void clearAll() {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete("wishes", null, null); db.delete("metadata", null, null);
            db.delete("checkpoints", null, null); db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }
}
