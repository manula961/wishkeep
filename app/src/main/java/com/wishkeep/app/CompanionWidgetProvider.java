package com.wishkeep.app;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.text.format.DateFormat;
import android.widget.RemoteViews;
import org.json.JSONObject;
import java.util.Date;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/** Source-labeled home-screen view. Only the explicit refresh button requests account work. */
public final class CompanionWidgetProvider extends AppWidgetProvider {
    static final String REFRESH_TOKEN_EXTRA = "wishkeep_widget_refresh_token";
    private static final String WIDGET_PREFERENCES = "wishkeep_widget_intents";
    private static final String REFRESH_TOKEN_KEY = "refresh_token";
    private static final ExecutorService WORK = Executors.newSingleThreadExecutor(r -> new Thread(r, "wishkeep-widget"));
    private static final AtomicBoolean QUEUED = new AtomicBoolean(), DIRTY = new AtomicBoolean();

    public static void refreshAll(Context context) {
        final Context app = context.getApplicationContext();
        try {
            if (AppWidgetManager.getInstance(app).getAppWidgetIds(new ComponentName(app, CompanionWidgetProvider.class)).length == 0) return;
        } catch (RuntimeException unavailable) { return; }
        DIRTY.set(true);
        if (!QUEUED.compareAndSet(false, true)) return;
        WORK.execute(() -> {
            try { while (DIRTY.getAndSet(false)) drawAll(app); }
            finally {
                QUEUED.set(false);
                if (DIRTY.get()) refreshAll(app);
            }
        });
    }
    @Override public void onUpdate(Context context, AppWidgetManager manager, int[] appWidgetIds) {
        final Context app = context.getApplicationContext();
        final PendingResult pending = goAsync();
        WORK.execute(() -> { try { drawAll(app); } finally { if (pending != null) pending.finish(); } });
    }
    @Override public void onAppWidgetOptionsChanged(Context context, AppWidgetManager manager, int id, Bundle options) {
        refreshAll(context);
    }
    public static boolean requestPin(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        return manager.isRequestPinAppWidgetSupported()
            && manager.requestPinAppWidget(new ComponentName(context, CompanionWidgetProvider.class), null, null);
    }
    private static String refreshToken(Context context) {
        SharedPreferences preferences = context.getApplicationContext().getSharedPreferences(WIDGET_PREFERENCES, Context.MODE_PRIVATE);
        synchronized (preferences) {
            String saved = preferences.getString(REFRESH_TOKEN_KEY, "");
            if (saved.matches("[0-9a-f]{32}")) return saved;
            String created = java.util.UUID.randomUUID().toString().replace("-", "");
            if (!PreferenceWrites.commit(preferences, editor -> editor.putString(REFRESH_TOKEN_KEY, created), REFRESH_TOKEN_KEY))
                throw new IllegalStateException("The widget action could not be saved.");
            return created;
        }
    }
    static boolean authorizesRefresh(Context context, Intent intent) {
        if (intent == null) return false;
        SharedPreferences preferences = context.getApplicationContext().getSharedPreferences(WIDGET_PREFERENCES, Context.MODE_PRIVATE);
        return CompanionProtocol.widgetRefreshAuthorized(preferences.getString(REFRESH_TOKEN_KEY, null),
            intent.getStringExtra(REFRESH_TOKEN_EXTRA));
    }
    private static PendingIntent page(Context context, int widgetId, String page) {
        return page(context, widgetId, page, false);
    }
    private static PendingIntent page(Context context, int widgetId, String page, boolean refresh) {
        Intent intent = new Intent(context, MainActivity.class).setAction(Intent.ACTION_VIEW)
            .setData(Uri.parse("wishkeep://widget/" + widgetId + "/" + page + (refresh ? "/refresh" : "")))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra("wishkeep_page", page);
        if (refresh) intent.putExtra("wishkeep_widget_refresh", true)
            .putExtra(REFRESH_TOKEN_EXTRA, refreshToken(context));
        return PendingIntent.getActivity(context, widgetId, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
    private static void drawAll(Context context) {
        try {
            AppWidgetManager manager = AppWidgetManager.getInstance(context);
            int[] ids = manager.getAppWidgetIds(new ComponentName(context, CompanionWidgetProvider.class));
            if (ids.length == 0) return;
            long now = System.currentTimeMillis();
            JSONObject data = CompanionWidgetModel.render(new JSONObject(ReminderController.get(context).state()), now);
            String updated = context.getString(R.string.companion_widget_as_of, DateFormat.getTimeFormat(context).format(new Date(now)));
            if (data.optLong("sourceAt") > 0) {
                Date source = new Date(data.getLong("sourceAt"));
                String observed = DateFormat.getDateFormat(context).format(source) + " " + DateFormat.getTimeFormat(context).format(source);
                updated = context.getString(R.string.companion_widget_source_at, observed) + "\n" + updated;
            }
            for (int id : ids) {
                RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.companion_widget);
                views.setTextViewText(R.id.widget_resin, data.getString("resinText"));
                views.setTextViewText(R.id.widget_source, data.getString("sourceText"));
                views.setTextViewText(R.id.widget_farming, data.getString("farmingText"));
                views.setTextViewText(R.id.widget_reset, data.getString("resetText"));
                views.setTextViewText(R.id.widget_updated, updated);
                views.setOnClickPendingIntent(R.id.widget_root, page(context, id, "toolbox"));
                views.setOnClickPendingIntent(R.id.widget_resin, page(context, id, "overview"));
                views.setOnClickPendingIntent(R.id.widget_farming, page(context, id, "reminders"));
                views.setOnClickPendingIntent(R.id.widget_open, page(context, id, "overview"));
                views.setOnClickPendingIntent(R.id.widget_refresh, page(context, id, "overview", true));
                manager.updateAppWidget(id, views);
            }
        } catch (Exception unavailable) { /* No raw account data or errors are exposed through a widget. */ }
    }
}
