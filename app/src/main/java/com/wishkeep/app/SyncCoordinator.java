package com.wishkeep.app;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import org.json.JSONObject;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** One operation at a time across the screen and Android's scheduled job. */
public final class SyncCoordinator {
    public interface Observer {
        void onState(String state);
        void onError(String message);
    }
    public interface Operation { void run(WishRepository repository) throws Exception; }
    public interface Completion { void done(boolean retry); }
    public static final class Task {
        volatile boolean cancelled;
        volatile Thread thread;
        final boolean background;
        Task(boolean background) { this.background = background; }
        public void cancel() {
            cancelled = true;
            Thread current = thread;
            if (current != null) current.interrupt();
        }
    }

    private static SyncCoordinator instance;
    private final Context context;
    private final WishRepository repository;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Set<Observer> observers = new CopyOnWriteArraySet<>();
    private volatile String state = "{}";
    private volatile String progress = "";
    private volatile Task active;
    private volatile long lastAttempt;
    private AccountController.Observer awaitingAccount;

    public static synchronized SyncCoordinator get(Context context) {
        if (instance == null) instance = new SyncCoordinator(context.getApplicationContext());
        return instance;
    }
    private SyncCoordinator(Context context) {
        this.context = context;
        repository = new WishRepository(context);
        executor.execute(() -> { reload(); SyncScheduler.update(context, repository); publish(); });
    }
    public String state() {
        try {
            JSONObject result = new JSONObject(state);
            result.put("busy", active != null);
            result.put("progress", progress);
            return result.toString();
        } catch (Exception ignored) { return "{}"; }
    }
    public void observe(Observer observer) { observers.add(observer); observer.onState(state()); }
    public void remove(Observer observer) { observers.remove(observer); }
    private void reload() {
        try { state = repository.snapshot().toString(); }
        catch (Exception ignored) { /* Retain the last successfully loaded screen. */ }
    }
    private void publish() {
        final String json = state();
        main.post(() -> { for (Observer observer : observers) observer.onState(json); });
    }
    private void error(String message) {
        main.post(() -> { for (Observer observer : observers) observer.onError(message); });
    }
    public synchronized Task run(String description, boolean background, Operation operation, Completion completion) {
        if (!AccountController.get(context).isReadyForHistory()) {
            if (!background) error("Wait for the account connection check to finish, then try again.");
            return null;
        }
        if (active != null) {
            if (!background) error("A refresh or file operation is already in progress.");
            return null;
        }
        Task task = new Task(background);
        active = task;
        progress = description;
        publish();
        executor.execute(() -> {
            task.thread = Thread.currentThread();
            boolean retry = false;
            try {
                if (task.cancelled) throw new InterruptedException();
                if (!AccountController.get(context).isReadyForHistory())
                    throw new IllegalStateException("Wait for the account connection check to finish, then try again.");
                operation.run(repository);
            } catch (InterruptedException ignored) {
                retry = true;
            } catch (Exception failure) {
                retry = true;
                if (!task.cancelled && !background) {
                    String message = failure.getMessage();
                    if (message == null || message.trim().isEmpty() || message.contains("authkey=") || message.contains("https://") || message.length() > 600)
                        message = "The operation could not finish. Check your connection and try again.";
                    error(message);
                }
            } finally {
                task.thread = null;
                Thread.interrupted();
                reload();
                synchronized (SyncCoordinator.this) {
                    if (active == task) { active = null; progress = ""; }
                }
                SyncScheduler.update(context, repository);
                try {
                    JSONObject snapshot = new JSONObject(state);
                    if ("expired".equals(snapshot.optString("connectionStatus"))) {
                        SyncScheduler.notifyExpired(context);
                        if (background) retry = false;
                    }
                } catch (Exception ignored) { }
                publish();
                final boolean shouldRetry = retry;
                if (completion != null) main.post(() -> completion.done(shouldRetry));
            }
        });
        return task;
    }
    public Task sync(String replacementUrl, boolean background, Completion completion) {
        lastAttempt = System.currentTimeMillis();
        return run("Connecting to wish history…", background, repo -> {
            repo.sync(replacementUrl, message -> {
                progress = message;
                publish();
            });
        }, completion);
    }
    public Task syncForAccount(String replacementUrl, String expectedUid, boolean background, Completion completion) {
        lastAttempt = System.currentTimeMillis();
        return run("Refreshing account wish history…", background, repo -> {
            if (background && !repo.autoSyncEnabled()) return;
            repo.syncForAccount(replacementUrl, expectedUid, message -> {
                progress = message;
                publish();
            });
        }, completion);
    }
    public void foregroundRefresh() {
        if (!AccountController.get(context).isReadyForHistory()) { awaitAccountForRefresh(); return; }
        long now = System.currentTimeMillis();
        if (active != null || !AccountProtocol.intervalElapsed(now, lastAttempt, 15 * 60_000L)) return;
        try {
            JSONObject data = new JSONObject(state);
            if (data.optBoolean("autoSync", true) && data.optBoolean("hasConnection")
                && !"expired".equals(data.optString("connectionStatus"))
                && AccountProtocol.intervalElapsed(now, data.optLong("lastSync"), 15 * 60_000L)) {
                sync(null, true, null);
            }
        } catch (Exception ignored) { }
    }
    private synchronized void awaitAccountForRefresh() {
        if (awaitingAccount != null) return;
        AccountController account = AccountController.get(context);
        awaitingAccount = json -> {
            if (!account.isReadyForHistory()) return;
            AccountController.Observer observer;
            synchronized (SyncCoordinator.this) { observer = awaitingAccount; awaitingAccount = null; }
            if (observer != null) account.remove(observer);
            foregroundRefresh();
        };
        account.observe(awaitingAccount);
    }
    public void refresh() {
        if (active != null) { publish(); return; }
        executor.execute(() -> { reload(); publish(); main.post(this::foregroundRefresh); });
    }
}
