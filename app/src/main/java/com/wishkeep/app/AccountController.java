package com.wishkeep.app;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** Explicit account linking, private snapshots, bounded refreshes and account-scoped calculation. */
public final class AccountController {
    public interface Observer { void onAccountState(String json); }
    public interface Completion { void done(boolean retry); }
    private interface Work { void run(long generation, AccountClient client) throws Exception; }
    private static final long NOTES_INTERVAL = 15 * 60000L, DEEP_INTERVAL = 60 * 60000L;
    private static AccountController instance;
    private final Context context;
    private final AccountVault vault;
    private final Object lock = new Object();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor();
    private final Set<Observer> observers = new CopyOnWriteArraySet<>();
    private String cookies = "", pendingCookies = "", error = "", status = "disconnected", ownedWishHash = "", pendingWishHash = "";
    private JSONObject role, notes, accountPlan, characterDetail, sections, chronicle = ChronicleProtocol.empty();
    private JSONArray roles = new JSONArray(), offeredRoles = new JSONArray(), characters = new JSONArray(), calculator = new JSONArray();
    private boolean loaded, busy, refreshOnLoad, autoSync = true;
    private long generation, wishGeneration, wishStartedByGeneration, lastAttempt, lastSync, lastDeep, lastPlanAttempt, lastDetailAttempt, lastChronicleAttempt;
    private AccountClient activeClient;
    private Future<?> activeFuture;
    private SyncCoordinator.Task wishTask;

    public static synchronized AccountController get(Context context) {
        if (instance == null) instance = new AccountController(context.getApplicationContext());
        return instance;
    }
    private AccountController(Context context) {
        this.context = context; vault = new AccountVault(context); sections = emptySections();
        worker.execute(() -> {
            final long loadGeneration; synchronized (lock) { loadGeneration = generation; }
            WishRepository repository = new WishRepository(context);
            WishRepository.AccountBinding binding = null; boolean bindingCommitted = false;
            try {
                String stored = vault.read();
                JSONObject data = stored == null ? null : new JSONObject(stored);
                if (data != null) {
                    if (data.optInt("version") != 1) throw AccountProtocol.invalid();
                    JSONObject incomingRole = data.getJSONObject("role");
                    AccountProtocol.uid(incomingRole.get("uid"));
                    if (!AccountProtocol.validRegion(incomingRole.getString("region"))) throw AccountProtocol.invalid();
                    // Wait for the archive lock without holding the account/UI state lock.
                    binding = repository.bindLinkedAccount(incomingRole.getString("uid"));
                }
                synchronized (lock) {
                    if (loadGeneration != generation) throw new InterruptedException();
                    if (data != null) {
                        cookies = AccountProtocol.cookies(data.getString("cookies"));
                        role = data.getJSONObject("role"); AccountProtocol.uid(role.get("uid"));
                        if (!AccountProtocol.validRegion(role.getString("region"))) throw AccountProtocol.invalid();
                        roles = data.getJSONArray("roles"); if (roles.length() > 50) throw AccountProtocol.invalid();
                        AccountProtocol.findRole(roles, role.getString("uid"), role.getString("region"));
                        characters = data.optJSONArray("characters"); if (characters == null) characters = new JSONArray();
                        if (characters.length() > 400) throw AccountProtocol.invalid();
                        calculator = data.optJSONArray("calculator"); if (calculator == null) calculator = new JSONArray();
                        if (calculator.length() > 400) throw AccountProtocol.invalid();
                        notes = data.optJSONObject("notes"); sections = data.optJSONObject("sections"); if (sections == null) sections = emptySections();
                        try { chronicle = ChronicleProtocol.restore(data.optJSONObject("chronicle")); }
                        catch (Exception unsupportedCache) { chronicle = ChronicleProtocol.empty(); }
                        lastSync = Math.max(0, data.optLong("lastSync")); lastDeep = Math.max(0, data.optLong("lastDeep"));
                        lastAttempt = Math.max(0, data.optLong("lastAttempt")); autoSync = data.optBoolean("autoSync", true);
                        ownedWishHash = hashOrEmpty(data.optString("ownedWishHash")); pendingWishHash = hashOrEmpty(data.optString("pendingWishHash"));
                        status = "ready";
                        if (data.has("status") && "expired".equals(data.getString("status"))) status = "expired";
                    }
                    bindingCommitted = true;
                }
            } catch (Exception failure) {
                synchronized (lock) { if (loadGeneration == generation) {
                    cookies = ""; role = null; roles = new JSONArray(); characters = new JSONArray(); calculator = new JSONArray(); notes = null; chronicle = ChronicleProtocol.empty();
                    status = "error"; error = "Saved account data could not be restored or does not match the wish archive. Reconnect HoYoLAB to continue.";
                } }
            } finally {
                if (binding != null && !bindingCommitted) repository.restoreLinkedAccount(binding);
                synchronized (lock) { if (loadGeneration == generation) loaded = true; }
            }
            publish(); effects(); updateSchedule();
            boolean requested; synchronized (lock) { requested = refreshOnLoad; refreshOnLoad = false; }
            if (requested) refreshIfDue();
        });
    }
    private static String hashOrEmpty(String value) { return value.matches("[a-f0-9]{64}") ? value : ""; }
    private static JSONObject emptySections() {
        JSONObject result = new JSONObject();
        try {
            for (String name : new String[]{"notes", "characters", "calculator", "wishes"}) result.put(name, AccountProtocol.section("not_synced", 0, "Connect your account to check this data."));
            result.put("inventory", AccountProtocol.section("unavailable", 0, "HoYoLAB can report shortages for a selected plan. A complete exact inventory and spendable Primogem/Fate balance are not exposed by this integration."));
        } catch (Exception ignored) { }
        return result;
    }
    public String state() {
        synchronized (lock) {
            try {
                return new JSONObject().put("version", 1).put("loaded", loaded).put("configured", configuredLocked())
                    .put("busy", busy || !loaded).put("status", status).put("error", error).put("autoSync", autoSync)
                    .put("roles", pendingCookies.isEmpty() ? roles : offeredRoles).put("role", role == null ? JSONObject.NULL : role)
                    .put("lastAttempt", lastAttempt).put("lastSync", lastSync).put("hasWishAccess", AccountProtocol.hasWishAccess(cookies))
                    .put("wishBusy", wishTask != null).put("sections", sections).put("notes", notes == null ? JSONObject.NULL : notes)
                    .put("characters", characters).put("chronicle", chronicle).put("inventory", JSONObject.NULL)
                    .put("accountPlan", accountPlan == null ? JSONObject.NULL : accountPlan)
                    .put("characterDetail", characterDetail == null ? JSONObject.NULL : characterDetail).toString();
            } catch (Exception ignored) { return "{\"configured\":false,\"busy\":false,\"status\":\"error\",\"error\":\"Account data is unavailable.\",\"roles\":[],\"characters\":[]}"; }
        }
    }
    public void observe(Observer observer) { observers.add(observer); main.post(() -> { if (observers.contains(observer)) notifyObserver(observer, state()); }); }
    public void remove(Observer observer) { observers.remove(observer); }
    private static void notifyObserver(Observer observer, String json) { try { observer.onAccountState(json); } catch (RuntimeException ignored) { } }
    private void publish() { main.post(() -> { String json = state(); for (Observer observer : observers) notifyObserver(observer, json); }); }
    private boolean configuredLocked() { return !cookies.isEmpty() && role != null; }
    /** History mutations wait until the saved linked-UID boundary has been restored or released. */
    public boolean isReadyForHistory() { synchronized (lock) { return loaded; } }
    public boolean shouldSchedule() { synchronized (lock) { return loaded && configuredLocked() && autoSync && !"expired".equals(status); } }
    private void updateSchedule() { AccountScheduler.update(context, shouldSchedule()); }
    private void effects() {
        try { AccountEffects.apply(context, new JSONObject(state())); } catch (Exception ignored) { /* A companion view must not undo a saved account snapshot. */ }
    }
    private void fail(Exception failure, String fallback) {
        synchronized (lock) { error = safe(failure, fallback); }
        publish();
    }
    private static String safe(Exception failure, String fallback) {
        return failure instanceof AccountProtocol.Problem ? failure.getMessage() : fallback;
    }
    private void current(long token) throws InterruptedException { synchronized (lock) { if (token != generation) throw new InterruptedException(); } }

    private long launch(String session, Work work, Completion completion) {
        final long token;
        synchronized (lock) {
            if (!loaded || busy) {
                error = "Wait for the current account operation to finish.";
                if (completion != null) main.post(() -> completion.done(false)); publish(); return 0;
            }
            busy = true; error = ""; token = ++generation;
        }
        AtomicBoolean completed = new AtomicBoolean();
        Runnable finishCompletion = () -> {
            if (completion != null && completed.compareAndSet(false, true)) {
                boolean retry; synchronized (lock) { retry = "error".equals(status) && configuredLocked(); }
                main.post(() -> completion.done(retry));
            }
        };
        ScheduledFuture<?> deadline = timer.schedule(() -> {
            AccountClient client; Future<?> future;
            synchronized (lock) {
                if (token != generation || !busy) return;
                generation++; busy = false; status = configuredLocked() ? "partial" : "error";
                error = "The account check took too long. Previously saved data remains available.";
                client = activeClient; future = activeFuture; activeClient = null; activeFuture = null;
                clearChronicleBusyLocked();
                if (accountPlan != null && accountPlan.optBoolean("busy")) try {
                    accountPlan.put("busy", false).put("status", "error").put("error", error);
                } catch (Exception ignored) { }
                if (characterDetail != null && characterDetail.optBoolean("busy")) try {
                    characterDetail.put("busy", false).put("status", "error").put("error", error);
                } catch (Exception ignored) { }
            }
            if (client != null) client.cancel(); if (future != null) future.cancel(true);
            publish(); finishCompletion.run();
        }, 145, TimeUnit.SECONDS);
        publish();
        Future<?> future = worker.submit(() -> {
            AccountClient client = null;
            try {
                current(token); client = new AccountClient(session);
                synchronized (lock) { if (token != generation) return; activeClient = client; }
                work.run(token, client);
            } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
            catch (Exception failure) {
                synchronized (lock) {
                    if (token == generation) {
                        error = safe(failure, "The account request could not finish. Check your connection and try again.");
                        status = failure instanceof AccountProtocol.Problem && "expired".equals(((AccountProtocol.Problem) failure).status)
                            ? "expired" : configuredLocked() ? "partial" : "error";
                        if (accountPlan != null && accountPlan.optBoolean("busy")) try {
                            accountPlan.put("busy", false).put("status", failure instanceof AccountProtocol.Problem ? ((AccountProtocol.Problem) failure).status : "error").put("error", error);
                        } catch (Exception ignored) { }
                        if (characterDetail != null && characterDetail.optBoolean("busy")) try {
                            characterDetail.put("busy", false).put("status", failure instanceof AccountProtocol.Problem ? ((AccountProtocol.Problem) failure).status : "error").put("error", error);
                        } catch (Exception ignored) { }
                        try { if (configuredLocked()) persistLocked(); } catch (Exception ignored) { }
                    }
                }
            } finally {
                deadline.cancel(false); if (client != null) client.cancel();
                synchronized (lock) { if (token == generation) { busy = false; activeClient = null; activeFuture = null; clearChronicleBusyLocked(); } }
                Thread.interrupted(); publish(); effects(); updateSchedule(); finishCompletion.run();
            }
        });
        synchronized (lock) { if (token == generation) activeFuture = future; else future.cancel(true); }
        return token;
    }

    public void acceptCookies(String raw) {
        final String candidate;
        try { candidate = AccountProtocol.cookies(raw); } catch (Exception failure) { fail(failure, "Sign in again to connect this account."); return; }
        launch(candidate, (token, client) -> {
            JSONArray found = client.roles(); current(token);
            if (found.length() == 0) throw new AccountProtocol.Problem("unavailable", "This signed-in account has no supported Genshin Global game role.");
            String archive = new WishRepository(context).accountUid(); JSONObject chosen = null;
            if (!archive.isEmpty()) for (int i = 0; i < found.length(); i++) if (archive.equals(found.getJSONObject(i).getString("uid"))) chosen = found.getJSONObject(i);
            if (!archive.isEmpty() && chosen == null) throw new AccountProtocol.Problem("blocked", "This sign-in has a different UID from your saved wish archive. Export the archive before deliberately switching accounts.");
            synchronized (lock) {
                if (token != generation) return;
                if (chosen == null && role != null) for (int i = 0; i < found.length(); i++)
                    if (role.getString("uid").equals(found.getJSONObject(i).getString("uid"))) chosen = found.getJSONObject(i);
            }
            if (chosen == null && found.length() == 1) chosen = found.getJSONObject(0);
            if (chosen == null) {
                synchronized (lock) { if (token != generation) return; pendingCookies = candidate; offeredRoles = found; status = "choosing_role"; error = ""; }
                return;
            }
            commitSession(token, candidate, found, chosen); refreshData(token, client, true, false);
        }, null);
    }
    public void selectRole(String uid, String region) {
        final String candidate; final JSONArray choices; final JSONObject chosen;
        try {
            synchronized (lock) {
                if (pendingCookies.isEmpty()) throw new AccountProtocol.Problem("blocked", "Reconnect the account before choosing a different game role.");
                candidate = pendingCookies; choices = new JSONArray(offeredRoles.toString()); chosen = AccountProtocol.findRole(choices, uid, region);
            }
        } catch (Exception failure) { fail(failure, "This game role could not be selected."); return; }
        launch(candidate, (token, client) -> {
            // Reconfirm ownership rather than trusting a stale selection screen.
            JSONArray fresh = client.roles(); JSONObject verified = AccountProtocol.findRole(fresh, chosen.getString("uid"), chosen.getString("region"));
            commitSession(token, candidate, fresh, verified); refreshData(token, client, true, false);
        }, null);
    }
    private void commitSession(long token, String candidate, JSONArray found, JSONObject chosen) throws Exception {
        WishRepository repository = new WishRepository(context);
        AccountProtocol.checkArchive(repository.accountUid(), chosen.getString("uid"));
        WishRepository.AccountBinding binding;
        try { binding = repository.bindLinkedAccount(chosen.getString("uid")); }
        catch (IllegalArgumentException mismatch) {
            throw new AccountProtocol.Problem("blocked", "Disconnect the current HoYoLAB account before changing game accounts, and keep the wish archive UID consistent.");
        }
        boolean bindingCommitted = false;
        try {
            synchronized (lock) {
                if (token != generation) throw new InterruptedException();
                boolean same = role != null && role.optString("uid").equals(chosen.getString("uid")) && role.optString("region").equals(chosen.getString("region"));
                JSONObject record = storedLocked();
                record.put("cookies", candidate).put("role", chosen).put("roles", found).put("status", "ready");
                if (!same) record.put("notes", JSONObject.NULL).put("characters", new JSONArray()).put("calculator", new JSONArray())
                    .put("sections", emptySections()).put("chronicle", ChronicleProtocol.empty()).put("lastSync", 0).put("lastDeep", 0).put("ownedWishHash", "").put("pendingWishHash", "");
                vault.write(record.toString());
                if (!same) { notes = null; characters = new JSONArray(); calculator = new JSONArray(); sections = emptySections(); chronicle = ChronicleProtocol.empty(); lastSync = 0; lastDeep = 0; lastChronicleAttempt = 0; ownedWishHash = ""; pendingWishHash = ""; }
                cookies = candidate; role = new JSONObject(chosen.toString()); roles = new JSONArray(found.toString());
                pendingCookies = ""; offeredRoles = new JSONArray(); status = "ready"; error = ""; accountPlan = null; characterDetail = null;
                bindingCommitted = true;
            }
        } finally {
            if (!bindingCommitted) repository.restoreLinkedAccount(binding);
        }
        publish(); effects(); updateSchedule();
    }
    public void refresh() { refreshInternal(true, false, null); }
    public void refreshIfDue() {
        synchronized (lock) { if (!loaded) { refreshOnLoad = true; return; } }
        refreshInternal(false, true, null);
    }
    public long refreshBackground(Completion completion) { return refreshInternal(false, true, completion); }
    private long refreshInternal(boolean force, boolean background, Completion completion) {
        final String session; final boolean deep;
        synchronized (lock) {
            long now = System.currentTimeMillis();
            if (!loaded || busy || !configuredLocked() || (!force && (!autoSync || "expired".equals(status) || !AccountProtocol.intervalElapsed(now, lastAttempt, NOTES_INTERVAL)))) {
                if (completion != null) main.post(() -> completion.done(false)); return 0;
            }
            if (force && !AccountProtocol.intervalElapsed(now, lastAttempt, 30000)) { error = "Wait a few seconds before refreshing again."; publish(); if (completion != null) main.post(() -> completion.done(false)); return 0; }
            session = cookies; deep = force || AccountProtocol.intervalElapsed(now, lastDeep, DEEP_INTERVAL) || characters.length() == 0;
        }
        return launch(session, (token, client) -> refreshData(token, client, deep, background), completion);
    }
    private void refreshData(long token, AccountClient client, boolean deep, boolean background) throws Exception {
        final JSONObject selected;
        synchronized (lock) { if (token != generation) return; selected = new JSONObject(role.toString()); lastAttempt = System.currentTimeMillis(); }
        AccountProtocol.checkArchive(new WishRepository(context).accountUid(), selected.getString("uid"));
        boolean any = false, failed = false, expired = false, optionalExpired = false;
        try {
            JSONObject fresh = client.notes(selected); current(token);
            synchronized (lock) { if (token != generation) return; notes = fresh; sectionLocked("notes", "available", System.currentTimeMillis(), "Resin and daily activity returned by HoYoLAB."); lastSync = System.currentTimeMillis(); persistLocked(); }
            any = true; publish(); effects();
        } catch (InterruptedException interrupted) { throw interrupted; }
        catch (Exception failure) { failed = true; expired |= stageFailure(token, "notes", failure); }
        if (deep && !expired) {
            JSONArray freshCharacters = null;
            try {
                freshCharacters = client.characters(selected); current(token);
                synchronized (lock) { if (token != generation) return; characters = freshCharacters; sectionLocked("characters", "available", System.currentTimeMillis(), "Owned characters and their equipped items; unequipped items are outside this view."); persistLocked(); }
                any = true; publish();
            } catch (InterruptedException interrupted) { throw interrupted; }
            catch (Exception failure) { failed = true; expired |= stageFailure(token, "characters", failure); }
            if (!expired) try {
                JSONArray fresh = AccountProtocol.calculatorCharacters(client.calculatorRoster(selected)); current(token);
                synchronized (lock) {
                    if (token != generation) return; calculator = fresh; characterDetail = null;
                    characters = AccountProtocol.enrichCharacters(freshCharacters == null ? new JSONArray() : freshCharacters, fresh, System.currentTimeMillis());
                    sectionLocked("calculator", "available", System.currentTimeMillis(), "Owned calculator levels are available for account material checks.");
                    if (freshCharacters == null) sectionLocked("characters", "available", System.currentTimeMillis(), "Owned character levels from the calculator. Detailed equipment was unavailable.");
                    lastDeep = System.currentTimeMillis(); persistLocked();
                }
                any = true; publish();
            } catch (InterruptedException interrupted) { throw interrupted; }
            catch (Exception failure) { failed = true; expired |= stageFailure(token, "calculator", failure); }
        }
        // Existing wish access gets an opportunity before optional companion sources consume the bounded request budget.
        if (!expired) refreshWishes(token, client, selected, background);
        // Each companion source has its own hourly clock: a roster refresh must not postpone a later source
        // just because its last attempt happened a few seconds after the previous roster refresh.
        if (!expired) {
            for (String source : ChronicleProtocol.SOURCES) {
                current(token);
                synchronized (lock) {
                    JSONObject previous = chronicle.optJSONObject(source);
                    if (background && previous != null && !AccountProtocol.intervalElapsed(System.currentTimeMillis(), previous.optLong("attemptedAt"), DEEP_INTERVAL)) continue;
                }
                optionalExpired |= refreshChronicleSource(token, client, selected, source, AccountClient.serverMonth(selected));
                synchronized (lock) {
                    JSONObject result = chronicle.optJSONObject(source);
                    boolean available = result != null && "available".equals(result.optString("status"));
                    any |= available; failed |= !available;
                }
            }
        }
        current(token);
        synchronized (lock) {
            if (token != generation) return;
            for (String name : new String[]{"notes", "characters", "calculator"}) {
                JSONObject previous = sections.optJSONObject(name);
                if (previous == null || !"available".equals(previous.optString("status"))) failed = true;
            }
            for (String name : ChronicleProtocol.SOURCES) {
                JSONObject previous = chronicle.optJSONObject(name);
                if (previous != null && previous.optLong("attemptedAt") > 0 && !"available".equals(previous.optString("status"))) failed = true;
                if (previous != null && "expired".equals(previous.optString("status"))) optionalExpired = true;
            }
            status = expired ? "expired" : failed ? "partial" : "ready";
            error = expired ? "Your account session needs a new sign-in. Saved data is retained with its original timestamp."
                : optionalExpired ? "Some HoYoLAB sources rejected this sign-in. Other account readings can still refresh. Reconnect if those sources remain unavailable."
                : failed ? "Some account data could not be refreshed. Check the individual source statuses." : "";
            if (any) lastSync = System.currentTimeMillis(); persistLocked();
        }
        publish(); effects();
    }
    private void clearChronicleBusyLocked() {
        try { for (String key : ChronicleProtocol.SOURCES) { JSONObject source = chronicle.optJSONObject(key); if (source != null) source.put("busy", false); } }
        catch (Exception ignored) { }
    }
    /** Refresh one fixed read source; the caller cannot replace the linked UID or supply an endpoint. */
    public void refreshChronicle(String source, int month) {
        final String session; final JSONObject selected; final int chosenMonth;
        try {
            if (!ChronicleProtocol.validSource(source) || month < 0 || month > 12 || (!"diary".equals(source) && month != 0)) throw AccountProtocol.invalid();
            synchronized (lock) {
                if (!configuredLocked()) throw new AccountProtocol.Problem("blocked", "Connect HoYoLAB to read this account source.");
                if (!loaded || busy) throw new AccountProtocol.Problem("blocked", "Wait for the account refresh to finish.");
                long now = System.currentTimeMillis(); JSONObject previous = chronicle.optJSONObject(source);
                if (!AccountProtocol.intervalElapsed(now, lastChronicleAttempt, 5000)
                    || (previous != null && !AccountProtocol.intervalElapsed(now, previous.optLong("attemptedAt"), 30000)))
                    throw new AccountProtocol.Problem("blocked", "Wait a few seconds before refreshing this source again.");
                session = cookies; selected = new JSONObject(role.toString()); lastChronicleAttempt = now;
                chosenMonth = month == 0 ? AccountClient.serverMonth(selected) : month;
            }
        } catch (Exception failure) { fail(failure, "This account source could not be selected."); return; }
        launch(session, (token, client) -> {
            AccountProtocol.checkArchive(new WishRepository(context).accountUid(), selected.getString("uid"));
            boolean expired = refreshChronicleSource(token, client, selected, source, chosenMonth);
            synchronized (lock) {
                if (token != generation) return;
                JSONObject result = chronicle.getJSONObject(source);
                status = ChronicleProtocol.optionalAccountStatus(status, result.optString("status"));
                if (expired) error = "This source rejected the HoYoLAB sign-in. Other account readings can still refresh. Reconnect if it remains unavailable.";
                else if (!"available".equals(result.optString("status"))) error = result.optString("message");
                persistLocked();
            }
        }, null);
    }
    private boolean refreshChronicleSource(long token, AccountClient client, JSONObject selected, String source, int month) throws Exception {
        synchronized (lock) {
            if (token != generation) throw new InterruptedException();
            JSONObject previous = chronicle.getJSONObject(source);
            previous.put("busy", true).put("attemptedAt", System.currentTimeMillis());
        }
        publish();
        try {
            JSONObject fresh = client.chronicle(selected, source, month); current(token);
            synchronized (lock) {
                if (token != generation) throw new InterruptedException();
                long now = System.currentTimeMillis();
                JSONObject updated = new JSONObject(chronicle.toString()).put(source,
                    ChronicleProtocol.source("available", now, "Read from the official HoYoLAB service.", fresh).put("attemptedAt", now));
                String record = storedLocked().put("chronicle", updated).toString();
                if (record.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 4 * 1024 * 1024)
                    throw new AccountProtocol.Problem("error", "This source does not fit in the private account snapshot. Its previous reading has been retained.");
                // Persist the complete candidate before committing new account data in memory.
                // AccountVault has the same byte ceiling and performs one atomic encrypted write.
                vault.write(record); chronicle = updated;
            }
            publish(); return false;
        } catch (InterruptedException interrupted) { throw interrupted; }
        catch (Exception failure) {
            String code = failure instanceof AccountProtocol.Problem ? ((AccountProtocol.Problem)failure).status : "error";
            synchronized (lock) {
                if (token != generation) throw new InterruptedException();
                JSONObject previous = chronicle.getJSONObject(source);
                chronicle.put(source, ChronicleProtocol.retainedFailure(previous, code,
                    "expired".equals(code) ? "HoYoLAB rejected the sign-in for this source. Other account readings can still refresh. Reconnect if this source remains unavailable."
                    : safe(failure, "This source could not be refreshed. Any previous reading is retained with its original timestamp."), System.currentTimeMillis()));
                persistLocked();
            }
            publish(); return "expired".equals(code);
        }
    }
    private boolean stageFailure(long token, String name, Exception failure) throws Exception {
        String code = failure instanceof AccountProtocol.Problem ? ((AccountProtocol.Problem) failure).status : "error";
        synchronized (lock) {
            if (token != generation) throw new InterruptedException();
            JSONObject previous = sections.optJSONObject(name); long at = previous == null ? 0 : previous.optLong("updatedAt");
            sectionLocked(name, code, at, safe(failure, "This source could not be refreshed. Its previous timestamp has been retained."));
            persistLocked();
        }
        publish(); return "expired".equals(code);
    }
    private void sectionLocked(String name, String state, long at, String message) throws Exception { sections.put(name, AccountProtocol.section(state, at, message)); }
    private void refreshWishes(long token, AccountClient client, JSONObject selected, boolean background) throws Exception {
        synchronized (lock) {
            if (token != generation || wishTask != null) return;
            JSONObject previous = sections.optJSONObject("wishes");
            if (background && !new WishRepository(context).autoSyncEnabled()) {
                sectionLocked("wishes", "not_synced", previous == null ? 0 : previous.optLong("updatedAt"),
                    "Automatic wish refresh is paused in Sync. HoYoLAB readings can still update.");
                persistLocked(); return;
            }
            if (background && previous != null && !AccountProtocol.intervalElapsed(System.currentTimeMillis(), previous.optLong("updatedAt"), DEEP_INTERVAL)) return;
            if (!AccountProtocol.hasWishAccess(cookies)) {
                sectionLocked("wishes", "unavailable", 0, "This session has no wish-history credential. Complete the additional official sign-in or connect a game history link."); persistLocked(); return;
            }
        }
        final String url, hash; final long wishToken;
        try { url = client.wishUrl(selected); hash = AccountProtocol.fingerprint(HistoryLink.parse(url).canonicalSecret()); }
        catch (Exception failure) { if (failure instanceof InterruptedException) throw failure; stageFailure(token, "wishes", failure); return; }
        current(token);
        synchronized (lock) {
            if (token != generation) return;
            if (background && !new WishRepository(context).autoSyncEnabled()) {
                sectionLocked("wishes", "not_synced", sections.optJSONObject("wishes").optLong("updatedAt"),
                    "Automatic wish refresh is paused in Sync. HoYoLAB readings can still update.");
                persistLocked(); return;
            }
            pendingWishHash = hash; wishToken = ++wishGeneration; wishStartedByGeneration = token;
            sectionLocked("wishes", "not_synced", sections.optJSONObject("wishes").optLong("updatedAt"), "Refreshing the game-published wish archive…"); persistLocked();
        }
        final String selectedUid = selected.getString("uid");
        SyncCoordinator.Task task = SyncCoordinator.get(context).syncForAccount(url, selectedUid, background, retry -> {
            worker.execute(() -> {
                try {
                    String stored = new TokenVault(context).read(); String actualHash = stored == null ? "" : AccountProtocol.fingerprint(stored);
                    JSONObject snapshot = new WishRepository(context).snapshot();
                    synchronized (lock) {
                        if (wishToken != wishGeneration) return;
                        wishTask = null;
                        if (!configuredLocked() || !selectedUid.equals(role.optString("uid"))) return;
                        if (hash.equals(actualHash)) ownedWishHash = hash; pendingWishHash = "";
                        if (background && !snapshot.optBoolean("autoSync", true))
                            sectionLocked("wishes", "not_synced", sections.optJSONObject("wishes").optLong("updatedAt"),
                                "Automatic wish refresh is paused in Sync. HoYoLAB readings can still update.");
                        else if (!retry && hash.equals(actualHash) && "ready".equals(snapshot.optString("connectionStatus")) && (snapshot.optString("uid").isEmpty() || selectedUid.equals(snapshot.optString("uid")))) {
                            sectionLocked("wishes", "available", snapshot.optLong("lastSync"), "Wish archive refreshed using this account's temporary game authorization."); SyncScheduler.clearNotice(context);
                        } else sectionLocked("wishes", "error", sections.optJSONObject("wishes").optLong("updatedAt"), "The wish import did not finish. Check Sync for details; saved records remain intact.");
                        persistLocked();
                    }
                } catch (Exception ignored) { }
                publish(); updateSchedule();
            });
        });
        synchronized (lock) {
            if (token != generation) { if (task != null) task.cancel(); return; }
            wishTask = task;
            if (task == null) { pendingWishHash = ""; sectionLocked("wishes", "not_synced", sections.optJSONObject("wishes").optLong("updatedAt"), "Another wish or file operation is running. Account wish refresh will retry later."); persistLocked(); }
        }
        publish();
    }
    public void calculatePlan(String raw) {
        final JSONObject input; final String session; final JSONObject selected;
        try {
            input = AccountProtocol.planInput(raw);
            synchronized (lock) {
                if (!configuredLocked()) throw new AccountProtocol.Problem("blocked", "Connect your HoYoLAB account to check its material shortages.");
                if (busy) throw new AccountProtocol.Problem("blocked", "Wait for the account refresh to finish before checking this plan.");
                if (!AccountProtocol.intervalElapsed(System.currentTimeMillis(), lastPlanAttempt, 5000)) throw new AccountProtocol.Problem("blocked", "Wait a few seconds before checking another plan.");
                session = cookies; selected = new JSONObject(role.toString()); lastPlanAttempt = System.currentTimeMillis();
                accountPlan = new JSONObject().put("requestKey", input.getString("requestKey")).put("busy", true).put("status", "not_synced")
                    .put("updatedAt", 0).put("materials", new JSONArray()).put("error", "");
            }
        } catch (Exception failure) { fail(failure, "This account plan is not supported."); return; }
        long started = launch(session, (token, client) -> {
            AccountProtocol.checkArchive(new WishRepository(context).accountUid(), selected.getString("uid"));
            JSONArray current = AccountProtocol.calculatorCharacters(client.calculatorRoster(selected));
            JSONObject detail = "character".equals(input.getString("kind")) ? null : client.calculatorDetail(selected, input.getString("avatarId"));
            long detailObservedAt = System.currentTimeMillis();
            JSONObject item = AccountProtocol.planItem(input, current, detail);
            JSONObject result = AccountProtocol.planResult(client.calculate(selected, item), input, System.currentTimeMillis()); current(token);
            JSONObject latestDetail = null;
            if (detail != null) try { latestDetail = AccountProtocol.characterDetail(detail, input.getString("avatarId"), detailObservedAt); }
            catch (Exception ignored) { /* Optional detail enrichment must not invalidate a successfully checked plan. */ }
            synchronized (lock) {
                if (token != generation) return;
                accountPlan = result; calculator = current; error = "";
                if (latestDetail != null) characterDetail = latestDetail;
            }
        }, null);
        if (started == 0) {
            synchronized (lock) {
                try { if (accountPlan != null && input.getString("requestKey").equals(accountPlan.optString("requestKey")))
                    accountPlan.put("busy", false).put("status", "not_synced").put("error", "Wait for the current account operation, then check this plan again."); }
                catch (Exception ignored) { }
            }
            publish();
        }
    }
    public void calculateAccountPlan(String raw) { calculatePlan(raw); }
    public void loadCharacter(String avatarId) {
        final String id, session; final JSONObject selected;
        try {
            id = AccountProtocol.id(avatarId);
            synchronized (lock) {
                if (!configuredLocked() || busy) return;
                if (characterDetail != null && id.equals(characterDetail.optString("avatarId"))
                    && "available".equals(characterDetail.optString("status"))
                    && !AccountProtocol.intervalElapsed(System.currentTimeMillis(), characterDetail.optLong("updatedAt"), NOTES_INTERVAL)) return;
                if (!AccountProtocol.intervalElapsed(System.currentTimeMillis(), lastDetailAttempt, 2000)) return;
                boolean owned = false;
                for (int i = 0; i < characters.length(); i++) if (id.equals(characters.getJSONObject(i).optString("id"))) owned = true;
                for (int i = 0; i < calculator.length(); i++) if (id.equals(calculator.getJSONObject(i).optString("id"))) owned = true;
                if (!owned) throw new AccountProtocol.Problem("blocked", "Choose a character returned by your linked account.");
                session = cookies; selected = new JSONObject(role.toString()); lastDetailAttempt = System.currentTimeMillis();
                characterDetail = new JSONObject().put("avatarId", id).put("status", "not_synced").put("busy", true)
                    .put("updatedAt", 0).put("talents", new JSONArray()).put("error", "");
            }
        } catch (Exception failure) { fail(failure, "This character's account details could not be loaded."); return; }
        long started = launch(session, (token, client) -> {
            AccountProtocol.checkArchive(new WishRepository(context).accountUid(), selected.getString("uid"));
            JSONObject result = AccountProtocol.characterDetail(client.calculatorDetail(selected, id), id, System.currentTimeMillis());
            current(token);
            synchronized (lock) { if (token != generation) return; characterDetail = result; error = ""; }
        }, null);
        if (started == 0) {
            synchronized (lock) {
                try { if (characterDetail != null && id.equals(characterDetail.optString("avatarId")))
                    characterDetail.put("busy", false).put("status", "not_synced").put("error", "Wait for the current account operation, then load this character again."); }
                catch (Exception ignored) { }
            }
            publish();
        }
    }
    public void setAutoSync(boolean enabled) {
        try {
            synchronized (lock) {
                if (!loaded || busy) throw new AccountProtocol.Problem("blocked", "Wait for the account operation to finish.");
                boolean before = autoSync; autoSync = enabled;
                try { if (configuredLocked()) persistLocked(); } catch (Exception failure) { autoSync = before; throw failure; }
            }
            publish(); updateSchedule(); if (enabled) refreshIfDue();
        } catch (Exception failure) { fail(failure, "The automatic refresh setting could not be saved."); }
    }
    public void cancel() { cancelInternal(0, false); }
    public void cancelBackground(long token) {
        if (token <= 0) return;
        SyncCoordinator.Task own = null; boolean current;
        synchronized (lock) {
            current = token == generation;
            if (!current && wishStartedByGeneration == token) { own = wishTask; wishTask = null; wishGeneration++; }
        }
        if (current) cancelInternal(token, true);
        else if (own != null) { own.cancel(); publish(); }
    }
    private void cancelInternal(long expected, boolean background) {
        AccountClient client; Future<?> future; SyncCoordinator.Task own;
        synchronized (lock) {
            if (!loaded) return;
            if (expected > 0 && expected != generation) return;
            generation++; busy = false; client = activeClient; activeClient = null; future = activeFuture; activeFuture = null;
            own = expected == 0 || wishStartedByGeneration == expected ? wishTask : null;
            if (own != null || expected == 0) { wishTask = null; wishGeneration++; }
            pendingCookies = ""; offeredRoles = new JSONArray(); status = configuredLocked() ? "ready" : "disconnected";
            error = background ? "" : "Account operation canceled. Completed snapshots remain saved.";
            clearChronicleBusyLocked();
            if (accountPlan != null && accountPlan.optBoolean("busy")) try { accountPlan.put("busy", false).put("status", "not_synced").put("error", "Account material check canceled."); } catch (Exception ignored) { }
            if (characterDetail != null && characterDetail.optBoolean("busy")) try { characterDetail.put("busy", false).put("status", "not_synced").put("error", "Account detail check canceled."); } catch (Exception ignored) { }
        }
        if (client != null) client.cancel(); if (future != null) future.cancel(true); if (own != null) own.cancel(); publish();
    }
    public void disconnect() {
        final String previousHash, candidateHash, linkedUid; final long disconnectGeneration;
        AccountClient client; Future<?> future; SyncCoordinator.Task own;
        try {
            synchronized (lock) {
                vault.clear(); previousHash = ownedWishHash; candidateHash = pendingWishHash;
                linkedUid = role == null ? "" : role.optString("uid"); disconnectGeneration = ++generation;
                client = activeClient; activeClient = null; future = activeFuture; activeFuture = null; own = wishTask; wishTask = null; wishGeneration++;
                cookies = ""; pendingCookies = ""; role = null; roles = new JSONArray(); offeredRoles = new JSONArray(); notes = null;
                characters = new JSONArray(); calculator = new JSONArray(); accountPlan = null; characterDetail = null; sections = emptySections(); chronicle = ChronicleProtocol.empty();
                ownedWishHash = ""; pendingWishHash = ""; lastAttempt = 0; lastSync = 0; lastDeep = 0; lastChronicleAttempt = 0; error = ""; status = "disconnected"; busy = false;
                // Gate manual history actions until the linked-identity lock has been released.
                loaded = false;
            }
            if (client != null) client.cancel(); if (future != null) future.cancel(true); if (own != null) own.cancel();
            publish(); effects(); updateSchedule();
            worker.execute(() -> {
                try {
                    WishRepository repository = new WishRepository(context);
                    repository.clearLinkedAccount(linkedUid);
                    if (!previousHash.isEmpty()) repository.disconnectIfCredentialMatches(previousHash);
                    if (!candidateHash.isEmpty()) repository.disconnectIfCredentialMatches(candidateHash);
                    SyncCoordinator.get(context).refresh(); SyncScheduler.update(context, repository);
                } catch (Exception ignored) { synchronized (lock) { if (!configuredLocked()) error = "Account disconnected, but its saved wish connection could not be removed. Restart Wishkeep and check Sync before changing accounts."; } }
                finally {
                    synchronized (lock) { if (disconnectGeneration == generation) loaded = true; }
                    publish(); updateSchedule();
                }
            });
        } catch (Exception failure) { fail(failure, "Android could not remove the linked account. Restart Wishkeep and try again."); }
    }
    private JSONObject storedLocked() throws Exception {
        return new JSONObject().put("version", 1).put("cookies", cookies).put("role", role == null ? JSONObject.NULL : role).put("roles", roles)
            .put("notes", notes == null ? JSONObject.NULL : notes).put("characters", characters).put("calculator", calculator).put("sections", sections).put("chronicle", chronicle)
            .put("lastSync", lastSync).put("lastDeep", lastDeep).put("lastAttempt", lastAttempt).put("autoSync", autoSync).put("status", status)
            .put("ownedWishHash", ownedWishHash).put("pendingWishHash", pendingWishHash);
    }
    private void persistLocked() throws Exception { if (configuredLocked()) vault.write(storedLocked().toString()); }
}
