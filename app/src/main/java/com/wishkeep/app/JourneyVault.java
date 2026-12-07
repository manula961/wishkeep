package com.wishkeep.app;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONObject;

/** Private device-only manual wallet. Contains no account identifier or credential. */
public final class JourneyVault {
    private static JourneyVault instance;
    private final SharedPreferences prefs;
    private JSONObject wallet;
    private long updatedAt;
    private String error = "";

    public static synchronized JourneyVault get(Context context) {
        if (instance == null) instance = new JourneyVault(context.getApplicationContext());
        return instance;
    }
    private JourneyVault(Context context) {
        this(context.getSharedPreferences("wishkeep_journey", Context.MODE_PRIVATE));
    }
    JourneyVault(SharedPreferences preferences) {
        prefs = preferences;
        try {
            wallet = validate(prefs.getString("wallet", "{\"primogems\":0,\"intertwined\":0,\"acquaint\":0,\"banner\":\"301\"}"));
            updatedAt = Math.max(0, prefs.getLong("updated_at", 0));
        } catch (Exception invalid) {
            try { wallet = validate("{\"primogems\":0,\"intertwined\":0,\"acquaint\":0,\"banner\":\"301\"}"); } catch (Exception impossible) { wallet = new JSONObject(); }
            error = "The saved wallet could not be read. Enter and save your balances again.";
        }
    }
    /** Strict numeric boundary shared with host tests; unknown properties are discarded. */
    public static JSONObject validate(String json) throws Exception {
        if (json == null || json.length() > 2048) throw new IllegalArgumentException("The wallet data is too large.");
        JSONObject input;
        try { input = new JSONObject(json); } catch (Exception invalid) { throw new IllegalArgumentException("Enter valid wallet balances."); }
        JSONObject clean = new JSONObject();
        for (String key : new String[]{"primogems", "intertwined", "acquaint"}) {
            Object value = input.opt(key);
            if (!(value instanceof Number)) throw new IllegalArgumentException("Enter whole, non-negative wallet balances.");
            double number = ((Number)value).doubleValue();
            long maximum = "primogems".equals(key) ? 999999999L : 999999L;
            if (Double.isNaN(number) || Double.isInfinite(number) || number < 0 || number > maximum || number != Math.floor(number))
                throw new IllegalArgumentException("Use at most 999,999,999 Primogems and 999,999 of either Fate.");
            clean.put(key, ((Number)value).longValue());
        }
        Object banner = input.opt("banner");
        if (!(banner instanceof String) || !("301".equals(banner) || "302".equals(banner) || "200".equals(banner) || "500".equals(banner)))
            throw new IllegalArgumentException("Choose Character Event, Weapon Event, Standard, or Chronicled Wish.");
        return clean.put("banner", banner);
    }
    public synchronized String state() {
        try { return new JSONObject().put("wallet", wallet).put("updatedAt", updatedAt).put("error", error).toString(); }
        catch (Exception ignored) { return "{\"wallet\":{\"primogems\":0,\"intertwined\":0,\"acquaint\":0,\"banner\":\"301\"},\"updatedAt\":0,\"error\":\"Wallet state is unavailable.\"}"; }
    }
    public synchronized String save(String json) {
        try {
            JSONObject clean = validate(json);
            long now = System.currentTimeMillis();
            if (!PreferenceWrites.commit(prefs, editor -> editor.putString("wallet", clean.toString())
                    .putLong("updated_at", now), "wallet", "updated_at"))
                throw new IllegalStateException("Save failed");
            wallet = clean; updatedAt = now; error = "";
        } catch (IllegalArgumentException invalid) { error = invalid.getMessage(); }
        catch (Exception failure) { error = "The wallet could not be saved. Please try again."; }
        return state();
    }
}
