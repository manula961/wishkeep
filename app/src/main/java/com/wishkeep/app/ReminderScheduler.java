package com.wishkeep.app;

import android.Manifest;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import java.util.List;

/** Local inexact alarms; no network, exact-alarm permission, or background service. */
public final class ReminderScheduler {
    static final String FARM_ACTION = "com.wishkeep.app.REMIND_FARM";
    static final String RESIN_ACTION = "com.wishkeep.app.REMIND_RESIN";
    static final String TOKEN_EXTRA = "reminder_generation";
    static final String FARM_CHANNEL = "farming_reminders";
    static final String RESIN_CHANNEL = "resin_reminders";
    private static final int FARM_ID = 71021;
    private static final int RESIN_ID = 71022;
    private ReminderScheduler() { }

    /** Call after boot, app replacement, clock/timezone changes, and reopening the app. */
    public static void restore(Context context) {
        ReminderController.get(context).refresh();
    }

    static void createChannels(Context context) {
        NotificationManager manager = notificationManager(context);
        if (manager == null) return;
        NotificationChannel farming = new NotificationChannel(FARM_CHANNEL, "Farming materials", NotificationManager.IMPORTANCE_DEFAULT);
        farming.setDescription("Selected talent and weapon materials available after the server's daily reset.");
        NotificationChannel resin = new NotificationChannel(RESIN_CHANNEL, "Original Resin", NotificationManager.IMPORTANCE_DEFAULT);
        resin.setDescription("Reminders estimated from your synced account reading or a manual resin reading.");
        manager.createNotificationChannel(farming);
        manager.createNotificationChannel(resin);
    }

    static boolean notificationPermission(Context context) {
        try {
            if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) return false;
            NotificationManager manager = notificationManager(context);
            return manager != null && manager.areNotificationsEnabled();
        } catch (RuntimeException unavailable) { return false; }
    }

    static boolean canNotify(Context context, String channelId) {
        if (!notificationPermission(context)) return false;
        NotificationManager manager = notificationManager(context);
        NotificationChannel channel = manager.getNotificationChannel(channelId);
        return channel == null || channel.getImportance() != NotificationManager.IMPORTANCE_NONE;
    }

    static void schedule(Context context, long farmAt, long farmGeneration, long resinAt, long resinReading) {
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarms == null) throw new IllegalStateException("Android's reminder service is unavailable.");
        replace(alarms, context, FARM_ACTION, FARM_ID, farmAt, farmGeneration);
        replace(alarms, context, RESIN_ACTION, RESIN_ID, resinAt, resinReading);
    }

    private static void replace(AlarmManager alarms, Context context, String action, int id, long at, long token) {
        Intent intent = new Intent(context, ReminderReceiver.class).setAction(action).putExtra(TOKEN_EXTRA, token);
        PendingIntent pending = PendingIntent.getBroadcast(context, id, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        alarms.cancel(pending);
        if (at > 0) {
            // This API always permits batching, including on devices in Doze.
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, Math.max(at, System.currentTimeMillis() + 1_000L), pending);
        } else pending.cancel();
    }

    static boolean notifyFarm(Context context, String server, List<String> names) {
        if (names.isEmpty() || !canNotify(context, FARM_CHANNEL)) return false;
        StringBuilder body = new StringBuilder("Available today: ");
        int shown = Math.min(8, names.size());
        for (int i = 0; i < shown; i++) {
            if (i > 0) body.append(", ");
            body.append(names.get(i));
        }
        if (names.size() > shown) body.append(" and ").append(names.size() - shown).append(" more");
        body.append('.');
        return post(context, FARM_CHANNEL, FARM_ID, "Your farming materials are available", body.toString(),
                ReminderRules.serverName(server) + " server · 04:00 reset");
    }

    static boolean notifyResin(Context context, int estimated, int threshold, int capacity, boolean fromAccount) {
        if (!canNotify(context, RESIN_CHANNEL)) return false;
        return post(context, RESIN_CHANNEL, RESIN_ID, "Original Resin estimate: " + estimated + "/" + capacity,
                "Your " + threshold + " resin reminder is due. " + (fromAccount
                    ? "Based on the last HoYoLAB reading. Spending and refills appear after the next successful refresh."
                    : "Update your reading after spending or refilling in the game."),
                fromAccount ? "Estimate from synced account reading" : "Based on your manual reading");
    }

    private static boolean post(Context context, String channel, int id, String title, String body, String subtext) {
        try {
            NotificationManager manager = notificationManager(context);
            if (manager == null || !canNotify(context, channel)) return false;
            Intent open = new Intent(context, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    .putExtra("wishkeep_page", "reminders");
            PendingIntent tap = PendingIntent.getActivity(context, id, open,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification notification = new Notification.Builder(context, channel)
                    .setSmallIcon(R.drawable.ic_notification).setContentTitle(title).setContentText(body)
                    .setStyle(new Notification.BigTextStyle().bigText(body)).setSubText(subtext)
                    .setCategory(Notification.CATEGORY_REMINDER).setVisibility(Notification.VISIBILITY_PRIVATE)
                    .setContentIntent(tap).setAutoCancel(true).build();
            manager.notify(id, notification);
            return true;
        } catch (RuntimeException rejected) { return false; }
    }

    static void clearFarmNotice(Context context) { clear(context, FARM_ID); }
    static void clearResinNotice(Context context) { clear(context, RESIN_ID); }

    private static void clear(Context context, int id) {
        try {
            NotificationManager manager = notificationManager(context);
            if (manager != null) manager.cancel(id);
        } catch (RuntimeException ignored) { /* Clearing a notice must not prevent saving settings. */ }
    }

    private static NotificationManager notificationManager(Context context) {
        return (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
    }
}
