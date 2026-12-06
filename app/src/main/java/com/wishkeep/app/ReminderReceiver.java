package com.wishkeep.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Explicit, non-exported receiver for the two immutable local alarm intents. */
public final class ReminderReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (!ReminderScheduler.FARM_ACTION.equals(action) && !ReminderScheduler.RESIN_ACTION.equals(action)) return;
        ReminderController.get(context).onAlarm(action, intent.getLongExtra(ReminderScheduler.TOKEN_EXTRA, -1));
    }
}
