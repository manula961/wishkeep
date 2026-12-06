package com.wishkeep.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public final class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        SyncScheduler.update(context, new WishRepository(context.getApplicationContext()));
        ReminderScheduler.restore(context);
        AccountController.get(context.getApplicationContext());
        CompanionWidgetProvider.refreshAll(context);
    }
}
