package com.wishkeep.app;

import android.content.Context;

/** Counts requested refreshes without creating or updating an Android widget. */
public final class CompanionWidgetProvider {
    static int refreshes;
    public static void refreshAll(Context context) { refreshes++; }
}
