package com.wishkeep.app;

import android.app.job.JobParameters;
import android.app.job.JobService;
import org.json.JSONObject;

public final class SyncJobService extends JobService {
    private long wishToken;
    private volatile boolean stopped;
    private AccountController.Observer readyObserver;
    private long generation;
    @Override public boolean onStartJob(JobParameters parameters) {
        removeReadyObserver();
        stopped = false;
        final long run = ++generation;
        WishRepository repository = new WishRepository(getApplicationContext());
        if (!repository.autoSyncEnabled()) return false;
        AccountController account = AccountController.get(this);
        readyObserver = json -> {
            if (stopped || run != generation) return;
            try { if (!new JSONObject(json).optBoolean("loaded")) return; }
            catch (Exception ignored) { return; }
            removeReadyObserver();
            // This job can generate/renew authorization even when there is no usable saved history link.
            boolean reusable = repository.hasToken() && !"expired".equals(repository.connectionStatus());
            if (!repository.autoSyncEnabled() || !(reusable || account.canRenewWishHistory())) {
                jobFinished(parameters, false); return;
            }
            wishToken = account.refreshWishHistory(false, true, retry -> {
                if (run != generation) return;
                wishToken = 0;
                if (!stopped) jobFinished(parameters, retry);
            });
        };
        account.observe(readyObserver);
        return true;
    }
    @Override public boolean onStopJob(JobParameters parameters) {
        stopped = true; generation++; removeReadyObserver();
        if (wishToken != 0) { AccountController.get(this).cancelWishRefresh(wishToken); wishToken = 0; }
        return true;
    }
    private void removeReadyObserver() {
        if (readyObserver != null) AccountController.get(this).remove(readyObserver);
        readyObserver = null;
    }
    @Override public void onDestroy() {
        stopped = true; generation++; removeReadyObserver();
        if (wishToken != 0) { AccountController.get(this).cancelWishRefresh(wishToken); wishToken = 0; }
        super.onDestroy();
    }
}
