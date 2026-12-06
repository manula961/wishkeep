package com.wishkeep.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Explicit, non-exported acknowledgment action; never starts an activity or edits reminders. */
public final class DiagnosticsReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context,Intent intent) {
        if(intent==null||!DiagnosticsController.CONFIRM_ACTION.equals(intent.getAction()))return;
        DiagnosticsController.get(context).confirmFromNotification(intent.getStringExtra(DiagnosticsController.TOKEN_EXTRA));
    }
}
