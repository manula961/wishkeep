package com.wishkeep.app;

import org.json.JSONObject;

/** Pure decisions for automatic wish imports. It never receives cookies or history URLs. */
public final class WishAutoImportPolicy {
    public static final long CHECK_INTERVAL = 15 * 60000L;
    public static final long MANUAL_COOLDOWN = 30000L;
    public static final String REUSE = "reuse", AUTHORIZE = "authorize", WAIT = "wait", PAUSED = "paused", SIGN_IN = "sign_in";
    private WishAutoImportPolicy() { }

    public static final class Decision {
        public final String action, status, source, message;
        public final boolean automatic, canRenew, needsSignIn, busy;
        public final long lastSync, nextCheckAt;
        Decision(String action, String status, String source, String message, boolean automatic,
                 boolean canRenew, boolean needsSignIn, boolean busy, long lastSync, long nextCheckAt) {
            this.action = action; this.status = status; this.source = source; this.message = message;
            this.automatic = automatic; this.canRenew = canRenew; this.needsSignIn = needsSignIn;
            this.busy = busy; this.lastSync = lastSync; this.nextCheckAt = nextCheckAt;
        }
        public JSONObject json() throws Exception {
            return new JSONObject().put("status", status).put("message", message).put("source", source)
                .put("automatic", automatic).put("canRenew", canRenew).put("lastSync", lastSync)
                .put("nextCheckAt", nextCheckAt).put("needsSignIn", needsSignIn).put("busy", busy);
        }
    }

    public static Decision decide(JSONObject history, boolean linked, boolean credentialCapable,
                                  boolean rejected, long authorizationAttempt, long now, boolean force, boolean importing) {
        if (history == null) history = new JSONObject();
        boolean known = history.has("hasConnection") && history.has("autoSync");
        boolean automatic = !Boolean.FALSE.equals(history.opt("autoSync"));
        boolean connected = Boolean.TRUE.equals(history.opt("hasConnection"));
        String connection = history.optString("connectionStatus", "disconnected");
        String source = !connected ? "none" : "account".equals(history.optString("connectionSource")) ? "account" : "history_link";
        boolean canRenew = linked && credentialCapable && !rejected;
        long lastSync = time(history, "lastSync"), lastAttempt = Math.max(time(history, "lastAttempt"), Math.max(0, authorizationAttempt));
        if (Boolean.TRUE.equals(history.opt("metadataError"))) return result(WAIT, "error", source,
            "Saved history settings could not be read. Restart Wishkeep before changing accounts.", automatic, canRenew, false, false, lastSync, 0);
        if (importing) return result(WAIT, "importing", source, "Importing the game-published wish history…", automatic, canRenew, false, true, lastSync, 0);
        if (!known) return result(WAIT, "waiting", source, "Loading the saved wish connection…", automatic, canRenew, false, false, lastSync, 0);
        if (!automatic && !force) return result(PAUSED, "paused", source, "Automatic wish importing is paused. Enable it in Sync to resume; saved wishes are kept.", false, canRenew, false, false, lastSync, 0);
        boolean usable = connected && !"expired".equals(connection) && !"disconnected".equals(connection);
        if (!usable && !(linked && credentialCapable && (!rejected || force))) {
            String message = linked
                ? "Finish the additional official HoYoverse sign-in to enable automatic wish import. A valid saved history link can also be refreshed automatically."
                : "Connect your Genshin account through the official sign-in to start automatic wish import, or connect a game history link once.";
            return result(SIGN_IN, "sign_in_required", source, message, automatic, canRenew, true, false, lastSync, 0);
        }
        long interval = force ? MANUAL_COOLDOWN : CHECK_INTERVAL;
        long attemptAt = nextAt(lastAttempt, interval, now);
        long successAt = force ? 0 : nextAt(lastSync, CHECK_INTERVAL, now);
        long next = Math.max(attemptAt, successAt);
        if (next > now) {
            String message = force ? "Wait a few seconds before requesting wish history again."
                : "Automatic wish importing is enabled. Wishkeep will check again when eligible; Android can delay background work.";
            return result(WAIT, usable && lastSync > 0 && "ready".equals(connection) ? "ready" : "waiting", source,
                message, automatic, canRenew, false, false, lastSync, next);
        }
        if (usable) return result(REUSE, "waiting", source, "A saved wish connection is ready for automatic refresh.", automatic, canRenew, false, false, lastSync, 0);
        return result(AUTHORIZE, "waiting", "account", "Preparing temporary wish authorization from your verified game account…", automatic, canRenew, false, false, lastSync, 0);
    }
    private static Decision result(String action, String status, String source, String message, boolean automatic,
                                   boolean canRenew, boolean needsSignIn, boolean busy, long lastSync, long nextCheckAt) {
        return new Decision(action, status, source, message, automatic, canRenew, needsSignIn, busy, lastSync, nextCheckAt);
    }
    static long nextAt(long previous, long interval, long now) {
        if (previous <= 0 || now < previous || now < 0 || previous > Long.MAX_VALUE - interval) return 0;
        long next = previous + interval;
        return next > now ? next : 0;
    }
    static long time(JSONObject value, String key) {
        Object raw = value.opt(key);
        if (!(raw instanceof Number)) return 0;
        double number = ((Number) raw).doubleValue();
        if (!Double.isFinite(number) || number < 0 || number != Math.floor(number) || number > 253402300799999L) return 0;
        return ((Number) raw).longValue();
    }
}
