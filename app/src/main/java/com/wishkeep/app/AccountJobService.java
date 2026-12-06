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
            if (!stopped) token = controller.refreshBackground(retry -> finishAfterWishes(parameters, retry, run));
        };
        controller.observe(readyObserver);
        return true;
    }
    private void finishAfterWishes(JobParameters parameters, boolean retry, long run) {
        if (stopped || run != generation) return;
        AccountController controller = AccountController.get(this);
        try {
            if (!new JSONObject(controller.state()).optBoolean("wishBusy")) { jobFinished(parameters, retry); return; }
        } catch (Exception ignored) { jobFinished(parameters, retry); return; }
        // Keep Android's job allowance while the account-owned import continues on SyncCoordinator.
        readyObserver = json -> {
            if (stopped || run != generation) return;
            try { if (new JSONObject(json).optBoolean("wishBusy")) return; }
            catch (Exception ignored) { }
            if (readyObserver != null) controller.remove(readyObserver); readyObserver = null;
            if (!stopped) jobFinished(parameters, retry);
        };
        controller.observe(readyObserver);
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
