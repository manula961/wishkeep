package com.wishkeep.app;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

public final class SyncScheduler {
    private static final int JOB_ID = 71001;
    private static final String CHANNEL = "history_connection";
    private SyncScheduler() { }
    public static void update(Context context, WishRepository repository) {
        JobScheduler scheduler = (JobScheduler) context.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (scheduler == null) return;
        try {
            boolean reusable = repository.hasToken() && !"expired".equals(repository.connectionStatus());
            boolean renewable = AccountController.get(context).canRenewWishHistory();
            if (!repository.autoSyncEnabled() || !(reusable || renewable)) {
                scheduler.cancel(JOB_ID);
                return;
            }
            // Do not reschedule an unchanged job: doing so moves its next run repeatedly.
            JobInfo existing = scheduler.getPendingJob(JOB_ID);
            if (existing != null && existing.getIntervalMillis() == 15 * 60_000L && existing.getFlexMillis() == 5 * 60_000L) return;
            JobInfo job = new JobInfo.Builder(JOB_ID, new ComponentName(context, SyncJobService.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(15 * 60_000L, 5 * 60_000L)
                .setPersisted(true)
                .setBackoffCriteria(60_000L, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                .build();
            scheduler.schedule(job);
        } catch (RuntimeException ignored) { /* OEM scheduling policies can reject a job. Manual sync still works. */ }
    }
    public static void notifyExpired(Context context) {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
        NotificationManager notifications = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (notifications == null) return;
        NotificationChannel channel = new NotificationChannel(CHANNEL, "History connection", NotificationManager.IMPORTANCE_DEFAULT);
        channel.setDescription("A reminder when your Genshin wish-history link needs renewing.");
        notifications.createNotificationChannel(channel);
        PendingIntent open = PendingIntent.getActivity(context, 0, new Intent(context, MainActivity.class), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification notice = new Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Reconnect your wish history")
            .setContentText("Open Wishkeep to renew wish access. Your saved wishes are still here.")
            .setContentIntent(open).setAutoCancel(true).setOnlyAlertOnce(true).build();
        notifications.notify(JOB_ID, notice);
    }
    public static void clearNotice(Context context) {
        NotificationManager notifications = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (notifications != null) notifications.cancel(JOB_ID);
    }
}
