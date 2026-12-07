package com.wishkeep.app;

import org.json.JSONObject;

/** Synthetic policy transitions only. No account session, history URL, or network is used. */
public final class WishAutoImportPolicyTests {
    private static int passed;
    private static final long NOW = 1_800_000_000_000L;
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); passed++; }
    private static JSONObject history(boolean connection, boolean automatic, String status, String source, long sync, long attempt) throws Exception {
        return new JSONObject().put("hasConnection", connection).put("autoSync", automatic).put("connectionStatus", status)
            .put("connectionSource", source).put("lastSync", sync).put("lastAttempt", attempt);
    }
    private static WishAutoImportPolicy.Decision decide(JSONObject history, boolean linked, boolean capable, boolean rejected, long authAt, boolean force) {
        return WishAutoImportPolicy.decide(history, linked, capable, rejected, authAt, NOW, force, false);
    }
    public static void main(String[] args) throws Exception {
        JSONObject empty = history(false, true, "disconnected", "none", 0, 0);
        JSONObject manual = history(true, true, "ready", "history_link", 0, 0);
        JSONObject account = history(true, true, "ready", "account", 0, 0);
        JSONObject expired = history(true, true, "expired", "history_link", 0, 0);
        WishAutoImportPolicy.Decision d = decide(empty, true, true, false, 0, false);
        check(WishAutoImportPolicy.AUTHORIZE.equals(d.action), "Verified stronger session imports automatically without a pasted URL");
        check(d.canRenew && d.automatic && !d.needsSignIn, "Automatic account authorization exposes correct capabilities");
        check("account".equals(d.source) && !d.busy, "Authorization planning claims no completed import");
        d = decide(empty, false, true, false, 0, false);
        check(WishAutoImportPolicy.SIGN_IN.equals(d.action) && !d.canRenew, "Cookies without a verified linked role cannot authorize");
        d = decide(empty, true, false, false, 0, false);
        check(d.needsSignIn && !d.canRenew, "A basic account sign-in does not pretend to grant wish access");
        d = decide(empty, false, false, false, 0, false);
        check("sign_in_required".equals(d.status) && "none".equals(d.source), "No account or saved connection requests official connection");

        JSONObject paused = history(false, false, "disconnected", "none", 0, 0);
        d = decide(paused, true, true, false, 0, false);
        check(WishAutoImportPolicy.PAUSED.equals(d.action) && "paused".equals(d.status), "Automatic foreground and background entry points both respect pause");
        check(!d.automatic && !d.needsSignIn && d.nextCheckAt == 0, "Paused state never requests unnecessary authentication");
        d = decide(paused, true, true, false, 0, true);
        check(WishAutoImportPolicy.AUTHORIZE.equals(d.action) && !d.automatic, "Explicit manual refresh is one-time permission while automatic importing is paused");
        d = decide(history(true, false, "ready", "history_link", 0, 0), false, false, false, 0, true);
        check(WishAutoImportPolicy.REUSE.equals(d.action) && !d.automatic, "Manual one-time refresh also works for an unlinked saved connection");

        d = decide(manual, false, false, false, 0, false);
        check(WishAutoImportPolicy.REUSE.equals(d.action), "Existing valid history link refreshes automatically without account credentials");
        check("history_link".equals(d.source) && !d.canRenew, "Saved-link fallback does not claim account-generated authorization");
        d = decide(manual, true, true, false, 0, false);
        check(WishAutoImportPolicy.REUSE.equals(d.action), "Even a stronger session reuses its working history credential before generating another");
        d = decide(account, true, true, false, 0, false);
        check("account".equals(d.source) && WishAutoImportPolicy.REUSE.equals(d.action), "Generated history remains reusable");
        d = decide(expired, true, true, false, 0, false);
        check(WishAutoImportPolicy.AUTHORIZE.equals(d.action), "An expired temporary history credential is automatically renewed");
        d = decide(expired, true, false, false, 0, false);
        check(d.needsSignIn && !d.canRenew, "Unrenewable expiry is explicitly user-action-required");
        d = decide(expired, true, true, true, 0, false);
        check(d.needsSignIn && !d.canRenew, "Rejected stronger authorization is not retried silently forever");
        d = decide(expired, true, true, true, 0, true);
        check(WishAutoImportPolicy.AUTHORIZE.equals(d.action), "Explicit refresh can recheck authorization after the player completed verification");
        d = decide(manual, true, true, true, 0, false);
        check(WishAutoImportPolicy.REUSE.equals(d.action) && !d.needsSignIn && !d.canRenew, "Rejected renewal credentials do not disable a working saved-link fallback");
        d = decide(history(true, true, "error", "history_link", 0, 0), true, true, false, 0, false);
        check(WishAutoImportPolicy.REUSE.equals(d.action), "Transient wish-fetch errors retry the saved link without wasting authorization requests");

        long interval = WishAutoImportPolicy.CHECK_INTERVAL;
        JSONObject recent = history(true, true, "ready", "history_link", NOW - 10_000L, NOW - 20_000L);
        d = decide(recent, false, false, false, 0, false);
        check(WishAutoImportPolicy.WAIT.equals(d.action) && "ready".equals(d.status), "Successful recent import waits without losing readiness");
        check(d.lastSync == NOW - 10_000L && d.nextCheckAt == NOW - 10_000L + interval, "Eligibility uses the latest successful read and preserves its timestamp");
        d = decide(history(true, true, "ready", "account", NOW - interval, NOW - interval), true, true, false, 0, false);
        check(WishAutoImportPolicy.REUSE.equals(d.action) && d.nextCheckAt == 0, "The exact automatic interval boundary is eligible");
        d = decide(history(true, true, "ready", "account", NOW - interval - 1, NOW - 5_000L), true, true, false, 0, false);
        check(WishAutoImportPolicy.WAIT.equals(d.action) && d.nextCheckAt == NOW - 5_000L + interval, "A failed recent import attempt also throttles automatic requests");
        d = decide(empty, true, true, false, NOW - 60_000L, false);
        check(WishAutoImportPolicy.WAIT.equals(d.action) && d.nextCheckAt == NOW - 60_000L + interval, "Authorization requests keep their own persistent cooldown without a saved history token");
        d = decide(history(true, true, "ready", "account", 0, NOW - 70_000L), true, true, false, NOW - 40_000L, false);
        check(d.nextCheckAt == NOW - 40_000L + interval, "Combined request clocks use the more recent history or authorization attempt");
        d = decide(recent, false, false, false, 0, true);
        check(WishAutoImportPolicy.WAIT.equals(d.action) && d.nextCheckAt == NOW + 10_000L, "Explicit manual refresh still enforces a short request cooldown");
        d = decide(history(true, true, "ready", "account", NOW - 10_000L, NOW - 30_000L), true, true, false, 0, true);
        check(WishAutoImportPolicy.REUSE.equals(d.action), "Manual refresh bypasses ordinary due time exactly at its anti-spam boundary");
        d = decide(empty, true, true, true, NOW - 5_000L, true);
        check(WishAutoImportPolicy.WAIT.equals(d.action) && d.nextCheckAt == NOW + 25_000L, "Repeated explicit rejected-authorization retries are also throttled");
        d = decide(paused, true, true, false, NOW - 5_000L, true);
        check(WishAutoImportPolicy.WAIT.equals(d.action) && !d.automatic, "Turning off automatic checks does not bypass manual cooldown");

        d = decide(history(true, true, "ready", "history_link", NOW + 50_000L, NOW + 60_000L), false, false, false, 0, false);
        check(WishAutoImportPolicy.REUSE.equals(d.action), "Device clock rollback does not trap imports behind future timestamps");
        check(WishAutoImportPolicy.nextAt(Long.MAX_VALUE, interval, Long.MAX_VALUE) == 0, "Deadline arithmetic cannot overflow into an invalid schedule");
        check(WishAutoImportPolicy.nextAt(0, interval, NOW) == 0, "Unknown request timestamp is immediately eligible");
        d = decide(new JSONObject(), true, true, false, 0, false);
        check(WishAutoImportPolicy.WAIT.equals(d.action) && "waiting".equals(d.status), "An unloaded coordinator does not invent connectivity or start duplicate authentication");
        d = decide(null, false, false, false, 0, false);
        check(!d.needsSignIn && d.nextCheckAt == 0, "Absent initial metadata is loading rather than a false sign-in failure");
        JSONObject unreadable = new JSONObject().put("metadataError", true);
        d = decide(unreadable, true, true, false, 0, false);
        check("error".equals(d.status) && WishAutoImportPolicy.WAIT.equals(d.action), "Metadata failure is visible even before connection fields were read");
        d = decide(history(true, true, "error", "account", 0, 0).put("metadataError", true), true, true, false, 0, true);
        check("error".equals(d.status) && WishAutoImportPolicy.WAIT.equals(d.action), "Storage failure never authorizes or imports even under explicit force");

        d = WishAutoImportPolicy.decide(manual, true, false, false, 0, NOW, false, true);
        check(d.busy && "importing".equals(d.status) && WishAutoImportPolicy.WAIT.equals(d.action), "An in-flight operation never initiates a second policy action");
        check(d.nextCheckAt == 0 && !d.needsSignIn, "In-flight progress does not falsely ask for sign-in");
        d = WishAutoImportPolicy.decide(paused, true, true, false, 0, NOW, false, true);
        check(d.busy && !d.automatic, "One-time manual import can show progress while the automatic preference stays off");

        for (Object bad : new Object[]{JSONObject.NULL, "1800000000000", -1L, 1.5, 253402300800000L, true}) {
            JSONObject malformed = history(true, true, "ready", "account", 0, 0).put("lastSync", bad).put("lastAttempt", bad);
            d = decide(malformed, true, true, false, 0, false);
            check(d.lastSync == 0 && d.nextCheckAt == 0, "Malformed timestamps cannot manufacture freshness or a cooldown");
        }
        d = decide(manual.put("cookie_token_v2", "PRIVATE_TEST_VALUE").put("authkey", "PRIVATE_TEST_VALUE"), true, true, false, 0, false);
        JSONObject publicState = d.json();
        check(publicState.length() == 9, "Public import contract has only the nine agreed metadata fields");
        check(!publicState.toString().contains("PRIVATE_TEST_VALUE") && !publicState.has("action"), "Policy status never serializes supplied credentials or internal action fields");
        check(publicState.has("automatic") && publicState.has("canRenew") && publicState.has("lastSync") && publicState.has("nextCheckAt")
            && publicState.has("needsSignIn") && publicState.has("busy"), "UI contract provides automation, eligibility, and authentication status");
        System.out.println("PASS: " + passed + " automatic wish import policy assertions. Synthetic metadata only.");
    }
}
