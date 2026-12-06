package com.wishkeep.app;

import android.content.Context;
import org.json.JSONObject;

/** Applies verified account facts to local reminder estimates; preferences remain explicit. */
public final class AccountEffects {
    private AccountEffects() { }
    public static void apply(Context context, JSONObject safeSnapshot) {
        if (safeSnapshot == null) return;
        ReminderController.get(context.getApplicationContext()).applyAccountSnapshot(safeSnapshot);
    }
}
