package com.wishkeep.app;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;

/** Android decides actual timing; this is not a real-time game connection. */
public final class AccountScheduler {
    private static final int JOB_ID = 71003;
    private AccountScheduler() { }
    public static void restore(Context context) { AccountController.get(context); }
    static void update(Context context, boolean enabled) {
        try {
            JobScheduler scheduler = (JobScheduler) context.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (scheduler == null) return;
            if (!enabled) { scheduler.cancel(JOB_ID); return; }
            if (scheduler.getPendingJob(JOB_ID) != null) return;
            scheduler.schedule(new JobInfo.Builder(JOB_ID, new ComponentName(context, AccountJobService.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPeriodic(15 * 60000L, 5 * 60000L)
                .setPersisted(true).setBackoffCriteria(5 * 60000L, JobInfo.BACKOFF_POLICY_EXPONENTIAL).build());
        } catch (RuntimeException ignored) { /* Foreground refresh remains available on restrictive devices. */ }
    }
}
