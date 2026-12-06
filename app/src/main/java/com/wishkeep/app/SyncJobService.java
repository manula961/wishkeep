package com.wishkeep.app;

import android.app.job.JobParameters;
import android.app.job.JobService;
import org.json.JSONObject;

public final class SyncJobService extends JobService {
    private SyncCoordinator.Task task;
    private volatile boolean stopped;
    private AccountController.Observer readyObserver;
    private long generation;
    @Override public boolean onStartJob(JobParameters parameters) {
        removeReadyObserver();
        stopped = false;
        final long run = ++generation;
        WishRepository repository = new WishRepository(getApplicationContext());
        if (!repository.hasToken() || !repository.autoSyncEnabled() || "expired".equals(repository.connectionStatus())) return false;
        AccountController account = AccountController.get(this);
        readyObserver = json -> {
            if (stopped || run != generation) return;
            try { if (!new JSONObject(json).optBoolean("loaded")) return; }
            catch (Exception ignored) { return; }
            removeReadyObserver();
            // The switch or token may have changed while the sealed account was loading.
            if (!repository.hasToken() || !repository.autoSyncEnabled() || "expired".equals(repository.connectionStatus())) {
                jobFinished(parameters, false); return;
            }
            task = SyncCoordinator.get(this).sync(null, true, retry -> {
                if (run != generation) return;
                task = null;
                if (!stopped) jobFinished(parameters, retry);
            });
            if (task == null) jobFinished(parameters, false);
        };
        account.observe(readyObserver);
        return true;
    }
    @Override public boolean onStopJob(JobParameters parameters) {
        stopped = true; generation++; removeReadyObserver();
        if (task != null) { task.cancel(); task = null; }
        return true;
    }
    private void removeReadyObserver() {
        if (readyObserver != null) AccountController.get(this).remove(readyObserver);
        readyObserver = null;
    }
    @Override public void onDestroy() {
        stopped = true; generation++; removeReadyObserver();
        if (task != null) { task.cancel(); task = null; }
        super.onDestroy();
    }
}
