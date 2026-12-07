package com.wishkeep.app;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.List;
import java.util.Map;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** App data boundary. All mutating operations share a lock across activity and background jobs. */
public final class WishRepository {
    public interface ProgressListener { void onProgress(String message); }
    interface CommitStep { void run() throws Exception; }
    static final class ConnectionRollbackFailure extends Exception {
        ConnectionRollbackFailure() {
            super("The wish archive could not be saved and its previous connection could not be restored. Saved wishes are retained; check device storage and reconnect before refreshing.");
        }
    }
    /** Compensates a caught archive failure; separate stores still have a process-stop window. */
    static void commitReplacement(CommitStep replacement, CommitStep archive, CommitStep restore) throws Exception {
        replacement.run();
        try { archive.run(); }
        catch (Exception failure) {
            try { restore.run(); }
            catch (Exception restorationFailed) { throw new ConnectionRollbackFailure(); }
            throw failure;
        }
    }
    /** Erasure may start only after its automatic-reimport preference was durably saved. */
    static void eraseAfterPause(CommitStep pause, CommitStep erase) throws Exception {
        pause.run();
        erase.run();
    }
    private static final Object MUTATION_LOCK = new Object();
    private static String linkedAccountUid = "";
    private static long accountBindingRevision;
    public static final class AccountBinding {
        final String uid, previousUid;
        final long revision;
        private AccountBinding(String uid, String previousUid, long revision) {
            this.uid = uid; this.previousUid = previousUid; this.revision = revision;
        }
    }
    private static final int DISPLAY_LIMIT = 1000;
    private final WishStore store;
    private final TokenVault vault;
    private final SharedPreferences settings;

    public WishRepository(Context context) {
        Context app = context.getApplicationContext();
        store = new WishStore(app);
        vault = new TokenVault(app);
        settings = app.getSharedPreferences("wishkeep_settings", Context.MODE_PRIVATE);
    }

    public boolean hasToken() { return vault.hasValue(); }
    /** Fail closed if the archive cannot be read; account linking must not guess an empty archive. */
    public String accountUid() {
        synchronized (MUTATION_LOCK) { return store.meta("uid", ""); }
    }
    public AccountBinding bindLinkedAccount(String uid) {
        synchronized (MUTATION_LOCK) {
            WishIdentity.verify(uid, store.meta("uid", ""), "", false);
            if (!linkedAccountUid.isEmpty() && !linkedAccountUid.equals(uid))
                throw new IllegalArgumentException("Disconnect the current HoYoLAB account before linking another game account.");
            AccountBinding binding = new AccountBinding(uid, linkedAccountUid, ++accountBindingRevision);
            linkedAccountUid = uid;
            return binding;
        }
    }
    public void restoreLinkedAccount(AccountBinding binding) {
        if (binding == null) return;
        synchronized (MUTATION_LOCK) {
            if (accountBindingRevision == binding.revision && linkedAccountUid.equals(binding.uid)) {
                linkedAccountUid = binding.previousUid;
                accountBindingRevision++;
            }
        }
    }
    public void clearLinkedAccount(String expectedUid) {
        synchronized (MUTATION_LOCK) {
            if (expectedUid != null && expectedUid.equals(linkedAccountUid)) {
                linkedAccountUid = ""; accountBindingRevision++;
            }
        }
    }
    public boolean autoSyncEnabled() { return settings.getBoolean("auto_sync", true); }
    public String connectionStatus() {
        return vault.hasValue() ? settings.getString("status", "ready") : "disconnected";
    }
    public void setAutoSync(boolean enabled) {
        if (!PreferenceWrites.commit(settings, editor -> editor.putBoolean("auto_sync", enabled), "auto_sync"))
            throw new IllegalStateException("Android could not save the automatic wish-import setting. Its previous value was retained; check device storage and try again.");
    }

    /** Worker-only metadata: does not read/archive every wish or expose the saved credential. */
    public JSONObject historyConnectionState() {
        synchronized (MUTATION_LOCK) {
            JSONObject result = new JSONObject();
            try {
                result.put("hasConnection", hasToken()).put("autoSync", autoSyncEnabled());
                result.put("uid", store.meta("uid", ""));
                result.put("lastSync", Long.parseLong(store.meta("last_sync", "0")));
                result.put("lastAttempt", Math.max(0, settings.getLong("last_attempt", 0)));
                result.put("connectionStatus", connectionStatus()).put("connectionSource", connectionSourceLocked());
                result.put("statusMessage", settings.getString("message", "Sign in to enable automatic wish importing."));
            } catch (Exception unavailable) {
                try { result.put("metadataError", true).put("connectionStatus", "error").put("statusMessage", "Saved history settings could not be read. Restart Wishkeep before changing accounts."); }
                catch (JSONException impossible) { throw new AssertionError(impossible); }
            }
            return result;
        }
    }

    private static String fingerprint(String value) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        StringBuilder result = new StringBuilder();
        for (byte next : digest) result.append(String.format(java.util.Locale.ROOT, "%02x", next & 255));
        return result.toString();
    }

    private String connectionSourceLocked() {
        if (!hasToken()) return "none";
        try {
            String secret = vault.read();
            String expected = settings.getString("credential_fingerprint", "");
            if (secret != null && expected.matches("[a-f0-9]{64}") && expected.equals(fingerprint(secret))
                    && "account".equals(settings.getString("credential_source", ""))) return "account";
        } catch (Exception unavailable) { /* A generic saved connection never claims account renewal access. */ }
        return "history_link";
    }

    /** Migrate an earlier generated connection only when its native account-vault hash still matches. */
    public void markAccountCredentialSource(String expectedSha256) {
        if (expectedSha256 == null || !expectedSha256.matches("[a-f0-9]{64}")) return;
        synchronized (MUTATION_LOCK) {
            try {
                String secret = vault.read();
                if (secret != null && expectedSha256.equals(fingerprint(secret)))
                    settings.edit().putString("credential_source", "account").putString("credential_fingerprint", expectedSha256).apply();
            } catch (Exception unavailable) { /* Source metadata cannot authorize or replace a connection. */ }
        }
    }

    public JSONObject snapshot() {
        synchronized (MUTATION_LOCK) {
            try {
                List<WishRecord> records = store.all();
                JSONObject result = new JSONObject();
                result.put("uid", store.meta("uid", ""));
                result.put("total", records.size());
                int five = 0, four = 0;
                for (WishRecord record : records) {
                    if (record.rank == 5) five++;
                    if (record.rank == 4) four++;
                }
                result.put("fiveStars", five); result.put("fourStars", four);
                long lastSync = Long.parseLong(store.meta("last_sync", "0"));
                result.put("lastSync", lastSync);
                result.put("hasConnection", hasToken()); result.put("autoSync", autoSyncEnabled());
                result.put("connectionStatus", connectionStatus());
                result.put("connectionSource", connectionSourceLocked());
                result.put("lastAttempt", Math.max(0, settings.getLong("last_attempt", 0)));
                result.put("statusMessage", settings.getString("message", "Sign in to enable automatic wish importing."));
                result.put("historyMayHaveGaps", PityCalculator.historyMayHaveGaps(records.size(),
                        lastSync, "true".equals(store.meta("source_gap", "false"))));
                result.put("historyTruncated", records.size() > DISPLAY_LIMIT);
                JSONArray banners = new JSONArray();
                for (PityCalculator.Banner banner : PityCalculator.calculate(records)) {
                    JSONObject object = new JSONObject();
                    object.put("key", banner.key); object.put("title", banner.title);
                    object.put("total", banner.total); object.put("fiveStars", banner.fiveStars);
                    object.put("fourStars", banner.fourStars); object.put("pity5", banner.pity5);
                    object.put("pity4", banner.pity4); object.put("known5", banner.known5);
                    object.put("known4", banner.known4); object.put("cap5", banner.cap5);
                    banners.put(object);
                }
                result.put("banners", banners);
                JSONArray wishes = new JSONArray();
                for (int i = 0; i < Math.min(records.size(), DISPLAY_LIMIT); i++) {
                    WishRecord record = records.get(i);
                    JSONObject object = new JSONObject();
                    object.put("id", record.id); object.put("name", record.name);
                    object.put("rank", record.rank); object.put("time", record.time);
                    object.put("banner", record.pool()); object.put("rawBanner", record.gachaType);
                    object.put("itemType", record.itemType); wishes.put(object);
                }
                result.put("wishes", wishes);
                return result;
            } catch (Exception e) {
                JSONObject error = new JSONObject();
                try {
                    error.put("uid", ""); error.put("total", 0); error.put("fiveStars", 0);
                    error.put("fourStars", 0); error.put("lastSync", 0);
                    error.put("hasConnection", hasToken()); error.put("autoSync", autoSyncEnabled());
                    error.put("connectionStatus", "error");
                    error.put("metadataError", true);
                    error.put("connectionSource", "none");
                    error.put("statusMessage", "Saved history could not be read. Restart the app before making changes.");
                    error.put("banners", new JSONArray()); error.put("wishes", new JSONArray());
                    error.put("historyTruncated", false);
                } catch (JSONException impossible) { throw new AssertionError(impossible); }
                return error;
            }
        }
    }

    public void sync(String replacementUrl, ProgressListener listener) throws Exception {
        syncInternal(replacementUrl, null, listener);
    }

    public void syncForAccount(String replacementUrl, String expectedUid, ProgressListener listener) throws Exception {
        if (replacementUrl == null) throw new IllegalArgumentException("A generated account history connection is required.");
        WishIdentity.verify(expectedUid, "", "", false);
        syncInternal(replacementUrl, expectedUid, listener);
    }

    private void syncInternal(String replacementUrl, String expectedUid, ProgressListener listener) throws Exception {
        synchronized (MUTATION_LOCK) {
            boolean replacement = replacementUrl != null;
            try {
                String effectiveUid = expectedUid;
                if (!linkedAccountUid.isEmpty()) {
                    if (effectiveUid != null && !effectiveUid.equals(linkedAccountUid))
                        throw new IllegalArgumentException("This wish request differs from the linked game account.");
                    effectiveUid = linkedAccountUid;
                }
                String secret = replacement ? replacementUrl : vault.read();
                if (secret == null || secret.trim().isEmpty())
                    throw new WishClient.SafeException("Connect a wish-history link before refreshing.", false);
                if (!replacement && "expired".equals(connectionStatus()))
                    throw new WishClient.SafeException("Connect a fresh wish-history link to resume automatic refresh. Your saved wishes are safe.", true);
                settings.edit().putLong("last_attempt", System.currentTimeMillis()).apply();
                HistoryLink link = HistoryLink.parse(secret);
                String savedUid = store.meta("uid", "");
                boolean unverifiedLegacyImport = PityCalculator.historyMayHaveGaps(store.hasRecords() ? 1 : 0,
                        Long.parseLong(store.meta("last_sync", "0")), false);
                if (effectiveUid != null) WishIdentity.verify(effectiveUid, savedUid, "", false);
                // A replacement URL may point to another account. Never let an old checkpoint
                // stop that account's identity check, and never combine its rows with ours.
                Map<String, String> checkpoints = store.checkpoints();
                WishClient.Batch batch = new WishClient().fetch(link, checkpoints, listener);
                if (replacement && expectedUid == null)
                    WishIdentity.verifyManualLink(linkedAccountUid, savedUid, batch.uid);
                if (effectiveUid != null)
                    batch.uid = WishIdentity.verify(effectiveUid, savedUid, batch.uid, !batch.records.isEmpty());
                if (!savedUid.isEmpty() && !batch.uid.isEmpty() && !savedUid.equals(batch.uid))
                    throw new WishClient.SafeException("This link belongs to a different UID. Export your saved history and erase local data before switching accounts.", false);
                if (replacement && !savedUid.isEmpty() && batch.uid.isEmpty())
                    throw new WishClient.SafeException("This link returned no wishes, so its UID could not be verified against your saved account. Your current connection is unchanged.", false);
                if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
                if (batch.timezone == null && !batch.uid.isEmpty())
                    batch.timezone = UigfCodec.inferEstablishedServerTimezone(batch.uid);
                CommitStep archive = () -> store.merge(batch.records, batch.uid, batch.timezone, link.lang,
                        batch.checkpoints, System.currentTimeMillis(), batch.sourceGap || unverifiedLegacyImport);
                if (replacement) {
                    // Do not replace an unreadable old connection: explicit disconnect can remove it.
                    String previousSecret = vault.read();
                    commitReplacement(() -> vault.save(link.canonicalSecret()), archive, () -> {
                        if (previousSecret == null) vault.clear(); else vault.save(previousSecret);
                    });
                } else archive.run();
                if (replacement) settings.edit().putString("credential_source", expectedUid == null ? "history_link" : "account")
                        .putString("credential_fingerprint", fingerprint(link.canonicalSecret())).apply();
                String message = batch.sourceGap
                        ? "Refresh complete. Some older game records are no longer available; import an older backup to fill any gaps."
                        : "History is up to date with the records currently available from the game.";
                status("ready", message);
            } catch (ConnectionRollbackFailure e) {
                status("error", e.getMessage());
                throw new Exception(e.getMessage());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                if (!replacement) status("error", "Refresh was interrupted. Your saved wishes are safe.");
                throw new Exception("Refresh was interrupted. Your saved wishes are safe.");
            } catch (WishClient.SafeException e) {
                if (!replacement) status(e.expired ? "expired" : "error", e.getMessage());
                throw new Exception(e.getMessage());
            } catch (IllegalArgumentException e) {
                // Validation errors are fixed application messages, never raw URLs or server text.
                if (!replacement) status("error", e.getMessage());
                throw new Exception(e.getMessage());
            } catch (Exception e) {
                String message = "Refresh could not finish. Your saved wishes are safe; reconnect with a fresh link or try again later.";
                if (!replacement) status("error", message);
                throw new Exception(message);
            }
        }
    }

    public void importJson(String text) throws Exception {
        synchronized (MUTATION_LOCK) {
            try {
                String savedUid = store.meta("uid", "");
                if (!linkedAccountUid.isEmpty()) WishIdentity.verify(linkedAccountUid, savedUid, "", false);
                UigfCodec.ImportData data = UigfCodec.decode(text, linkedAccountUid.isEmpty() ? savedUid : linkedAccountUid);
                if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
                // Imports never set network checkpoints or establish continuity. A valid
                // backup can omit wishes even when it contains a five-star reset anchor.
                store.merge(data.records, data.uid, data.timezone, data.lang, null, null, !data.records.isEmpty());
                settings.edit().putString("message", "Backup imported. Existing wishes were kept and duplicate IDs were skipped. Pity depends on complete records since the last rarity anchor.").apply();
            } catch (IllegalArgumentException e) {
                throw new Exception(e.getMessage());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new Exception("Import was interrupted. Nothing was imported.");
            } catch (Exception e) {
                throw new Exception("The backup could not be imported. Your existing wishes are safe.");
            }
        }
    }

    public String exportJson() throws Exception {
        synchronized (MUTATION_LOCK) {
            String timezoneText = store.meta("timezone", "");
            Integer timezone = timezoneText.isEmpty() ? null : Integer.valueOf(timezoneText);
            return UigfCodec.encode(store.meta("uid", ""), timezone, store.meta("lang", "en"),
                    store.all(), System.currentTimeMillis() / 1000);
        }
    }

    public void disconnect() {
        synchronized (MUTATION_LOCK) {
            vault.clear();
            settings.edit().remove("credential_source").remove("credential_fingerprint").remove("last_attempt").apply();
            status("disconnected", "Connection removed. Your saved wish history is still on this device.");
        }
    }

    /** Remove only a connection owned by the account linker, atomically with manual-link changes. */
    public boolean disconnectIfCredentialMatches(String expectedSha256) {
        if (expectedSha256 == null || !expectedSha256.matches("[a-f0-9]{64}")) return false;
        synchronized (MUTATION_LOCK) {
            try {
                String current = vault.read();
                if (current == null) return false;
                byte[] digest = MessageDigest.getInstance("SHA-256").digest(current.getBytes(StandardCharsets.UTF_8));
                StringBuilder actual = new StringBuilder();
                for (byte value : digest) actual.append(String.format(java.util.Locale.ROOT, "%02x", value & 255));
                if (!MessageDigest.isEqual(actual.toString().getBytes(StandardCharsets.US_ASCII),
                        expectedSha256.getBytes(StandardCharsets.US_ASCII))) return false;
                vault.clear();
                settings.edit().remove("credential_source").remove("credential_fingerprint").remove("last_attempt").apply();
                status("disconnected", "Account connection removed. Your saved wishes are still on this device.");
                return true;
            } catch (Exception unavailable) {
                throw new IllegalStateException("The generated wish connection could not be removed from secure storage. Use Disconnect history after restarting the app.");
            }
        }
    }

    public void clearData() throws Exception {
        synchronized (MUTATION_LOCK) {
            eraseAfterPause(() -> setAutoSync(false), () -> {
                vault.clear(); store.clearAll();
                // Keep the durable pause across completion, write failure and process restart.
                if (!PreferenceWrites.commit(settings, editor -> editor.remove("credential_source")
                        .remove("credential_fingerprint").remove("last_attempt").remove("status").remove("message"),
                        "credential_source", "credential_fingerprint", "last_attempt", "status", "message"))
                    throw new IllegalStateException("Wish history was erased, but some saved connection metadata could not be cleared. Automatic importing remains paused; restart Wishkeep and check device storage.");
            });
        }
    }

    private void status(String state, String message) {
        settings.edit().putString("status", state).putString("message", message).apply();
    }

}
