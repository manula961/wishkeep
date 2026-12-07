package com.wishkeep.app;

import android.app.job.JobParameters;
import android.app.job.JobService;
import org.json.JSONObject;

public final class AccountJobService extends JobService {
    private boolean stopped;
    private long token;
    private AccountController.Observer readyObserver;
    private long generation;
    @Override public boolean onStartJob(JobParameters parameters) {
        removeReadyObserver();
        stopped = false;
        final long run = ++generation;
        AccountController controller = AccountController.get(this);
        readyObserver = json -> {
            if (stopped || run != generation) return;
            try { if (!new JSONObject(json).optBoolean("loaded")) return; }
            catch (Exception ignored) { return; }
            if (readyObserver != null) controller.remove(readyObserver); readyObserver = null;
            if (!stopped) token = controller.refreshBackground(retry -> {
                if (!stopped && run == generation) jobFinished(parameters, retry);
            });
        };
        controller.observe(readyObserver);
        return true;
    }
    @Override public boolean onStopJob(JobParameters parameters) {
        stopped = true; generation++; removeReadyObserver();
        // The generation token cancels only work actually started by this job, never a later foreground action.
        AccountController.get(this).cancelBackground(token); token = 0; return false;
    }
    @Override public void onDestroy() {
        stopped = true; generation++; removeReadyObserver();
        super.onDestroy();
    }
    private void removeReadyObserver() {
        if (readyObserver != null) AccountController.get(this).remove(readyObserver);
        readyObserver = null;
    }
}
