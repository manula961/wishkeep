package com.wishkeep.app;

import org.json.JSONArray;
import org.json.JSONObject;
import java.time.Instant;

/** Synthetic workspace, backup and widget boundaries. No device account, credentials or network. */
public final class CompanionProtocolTests {
    private static int checks;
    private interface Checked { void run() throws Exception; }
    private static void check(boolean condition, String message) { checks++; if (!condition) throw new AssertionError(message); }
    private static void reject(Checked action, String message) throws Exception {
        boolean rejected = false;
        try { action.run(); } catch (Exception expected) { rejected = true; }
        check(rejected, message);
    }
    private static JSONObject clean(JSONObject value) throws Exception { return CompanionProtocol.sanitize(value.toString()); }
    private static JSONObject team(String id) throws Exception {
        return new JSONObject().put("id", id).put("name", "Overworld").put("notes", "Keep the flexible fourth slot.")
            .put("characters", new JSONArray().put("kaedehara_kazuha").put("10000022"));
    }
    private static JSONObject task(String id, String recurrence, String doneKey) throws Exception {
        return new JSONObject().put("id", id).put("title", "Spend resin").put("recurrence", recurrence).put("doneKey", doneKey).put("notes", "");
    }
    private static JSONObject bookmark(String id) throws Exception {
        return new JSONObject().put("id", id).put("kind", "route").put("title", "Material route")
            .put("url", "https://example.org/guide?chapter=2#route").put("notes", "");
    }
    private static JSONObject event(String id) throws Exception {
        return new JSONObject().put("id", id).put("title", "Co-op evening").put("startAt", 1796630400000L)
            .put("endAt", 1796634000000L).put("notes", "Bring a healer.").put("source", "manual");
    }
    private static JSONObject sample() throws Exception {
        return CompanionProtocol.empty().put("teams", new JSONArray().put(team("team-1")))
            .put("checklist", new JSONArray().put(task("daily-1", "daily", "2026-12-06")))
            .put("bookmarks", new JSONArray().put(bookmark("route-1")))
            .put("events", new JSONArray().put(event("event-1")));
    }
    private static String repeat(String value, int count) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < count; i++) result.append(value);
        return result.toString();
    }
    private static JSONObject resin(int current, int capacity, long at, long fullAt, String source) throws Exception {
        return new JSONObject().put("current", current).put("capacity", capacity).put("recordedAt", at).put("fullAt", fullAt)
            .put("source", source).put("sourceStatus", "available");
    }
    private static JSONObject reminder(JSONObject resin) throws Exception {
        return new JSONObject().put("server", "asia").put("resin", resin).put("materials", new JSONArray());
    }
    public static void main(String[] args) throws Exception {
        JSONObject initial = clean(CompanionProtocol.empty());
        check(initial.getLong("revision") == 0 && initial.getJSONArray("teams").length() == 0, "A new workspace is explicitly empty");
        check(clean(sample()).getJSONArray("teams").getJSONObject(0).getJSONArray("characters").length() == 2, "Catalog and numeric owned IDs accepted");
        JSONObject supplied = sample().put("uid", "PRIVATE-UID").put("cookies", "PRIVATE-SESSION").put("account", new JSONObject().put("wallet", 99));
        supplied.getJSONArray("teams").getJSONObject(0).put("accountUid", "PRIVATE-TEAM");
        supplied.getJSONArray("checklist").getJSONObject(0).put("authkey", "PRIVATE-TASK");
        supplied.getJSONArray("bookmarks").getJSONObject(0).put("token", "PRIVATE-BOOKMARK");
        supplied.getJSONArray("events").getJSONObject(0).put("account", "PRIVATE-EVENT");
        String whitelisted = clean(supplied).toString();
        check(!whitelisted.contains("PRIVATE") && !whitelisted.contains("wallet"), "Unknown account and credential fields are discarded at every level");
        check(supplied.has("uid"), "Normalization does not mutate the caller's object");
        JSONObject padded = sample(); padded.getJSONArray("teams").getJSONObject(0).put("name", "  My team  ").put("notes", "Line 1\r\nLine 2\tOK");
        JSONObject paddedTeam = clean(padded).getJSONArray("teams").getJSONObject(0);
        check(paddedTeam.getString("name").equals("My team") && paddedTeam.getString("notes").equals("Line 1\nLine 2\tOK"), "Whitespace normalized while readable note breaks remain");
        reject(() -> CompanionProtocol.sanitize(null), "Null workspace rejected");
        reject(() -> CompanionProtocol.sanitize("[]"), "A list cannot masquerade as a workspace");
        reject(() -> CompanionProtocol.sanitize(sample().toString() + " {}"), "A trailing JSON object cannot be ignored");
        reject(() -> CompanionProtocol.sanitize("{\"unused\":" + repeat("[", 33) + "0" + repeat("]", 33) + "}"), "Deep untrusted JSON rejected before recursive parsing");
        reject(() -> CompanionProtocol.sanitize("{\"unused\":'\"' , \"nest\":" + repeat("[", 10000) + "0" + repeat("]", 10000) + "}"), "Single-quoted strings cannot bypass the nesting preflight");
        reject(() -> CompanionProtocol.sanitize("/* \" */" + sample().toString()), "Non-JSON comments cannot bypass the nesting preflight");
        reject(() -> clean(sample().put("version", 2)), "Unknown schema version rejected");
        reject(() -> clean(sample().put("revision", "1")), "String revision rejected");
        reject(() -> clean(sample().put("revision", -1)), "Negative revision rejected");
        reject(() -> clean(sample().put("revision", 1.25)), "Fractional revision rejected");
        reject(() -> clean(sample().put("revision", CompanionProtocol.MAX_REVISION + 1)), "Unsafe JavaScript revision rejected");
        reject(() -> clean(sample().put("updatedAt", -1)), "Negative source timestamp rejected");
        reject(() -> { JSONObject bad = sample(); bad.remove("events"); clean(bad); }, "Missing list rejected rather than cleared");
        reject(() -> clean(sample().put("teams", new JSONArray().put("not-an-object"))), "Malformed rows rejected");
        reject(() -> clean(sample().put("teams", new JSONArray().put(team("same")).put(team("same")))), "Duplicate team IDs rejected");
        reject(() -> clean(sample().put("teams", new JSONArray().put(team("not an id")))), "Unsafe record identifier rejected");
        reject(() -> { JSONObject bad = sample(); bad.getJSONArray("teams").getJSONObject(0).put("characters", new JSONArray()); clean(bad); }, "Empty team rejected");
        reject(() -> { JSONObject bad = sample(); bad.getJSONArray("teams").getJSONObject(0).put("characters", new JSONArray().put("venti").put("venti")); clean(bad); }, "Duplicate team members rejected");
        reject(() -> { JSONObject bad = sample(); bad.getJSONArray("teams").getJSONObject(0).put("characters", new JSONArray().put("v").put("a").put("b").put("c").put("d")); clean(bad); }, "Fifth team member rejected");
        reject(() -> { JSONObject bad = sample(); bad.getJSONArray("teams").getJSONObject(0).put("characters", new JSONArray().put("../private")); clean(bad); }, "Character paths rejected");
        reject(() -> { JSONObject bad = sample(); bad.getJSONArray("teams").getJSONObject(0).put("name", repeat("x", 81)); clean(bad); }, "Long title rejected");
        reject(() -> { JSONObject bad = sample(); bad.getJSONArray("teams").getJSONObject(0).put("notes", repeat("x", 2001)); clean(bad); }, "Long notes rejected");
        reject(() -> { JSONObject bad = sample(); bad.getJSONArray("teams").getJSONObject(0).put("notes", "before\u0000after"); clean(bad); }, "Embedded text control rejected");
        reject(() -> { JSONObject bad = sample(); bad.getJSONArray("teams").getJSONObject(0).put("notes", "before\uD800after"); clean(bad); }, "Incomplete Unicode cannot be silently changed during encrypted UTF-8 storage");
        JSONObject emoji = sample(); emoji.getJSONArray("teams").getJSONObject(0).put("notes", "Route 🗺️ and a bracket: [ \\\" ]");
        check(clean(emoji).getJSONArray("teams").getJSONObject(0).getString("notes").contains("🗺️"), "Complete Unicode and escaped string punctuation survive the bounded preflight");
        for (String field : new String[]{"teams", "checklist", "bookmarks", "events"}) {
            int limit = field.equals("teams") ? 20 : field.equals("checklist") ? 60 : 40;
            JSONArray rows = new JSONArray();
            for (int i = 0; i < limit; i++) rows.put(field.equals("teams") ? team("id-" + i) : field.equals("checklist") ? task("id-" + i, "once", "") : field.equals("bookmarks") ? bookmark("id-" + i) : event("id-" + i));
            check(clean(CompanionProtocol.empty().put(field, rows)).getJSONArray(field).length() == limit, field + " exact count limit accepted");
            rows.put(rows.getJSONObject(0));
            reject(() -> clean(CompanionProtocol.empty().put(field, rows)), field + " count overflow rejected");
        }
        check(clean(sample().put("checklist", new JSONArray().put(task("a", "once", "once")).put(task("b", "daily", "2024-02-29")).put(task("c", "weekly", "2026-11-30")))).getJSONArray("checklist").length() == 3, "Once, leap-day daily, and Monday weekly keys accepted");
        reject(() -> clean(sample().put("checklist", new JSONArray().put(task("a", "yearly", "")))), "Unsupported recurrence rejected");
        reject(() -> clean(sample().put("checklist", new JSONArray().put(task("a", "weekly", "2026-12-06")))), "Weekly key must be Monday");
        reject(() -> clean(sample().put("checklist", new JSONArray().put(task("a", "daily", "2026-02-29")))), "Impossible calendar date rejected");
        reject(() -> clean(sample().put("checklist", new JSONArray().put(task("a", "once", "2026-12-06")))), "Once key cannot be a recurring key");
        reject(() -> clean(sample().put("checklist", new JSONArray().put(task("same", "daily", "")).put(task("same", "once", "")))), "Duplicate checklist IDs rejected");
        reject(() -> { JSONObject bad = sample(); bad.getJSONArray("bookmarks").getJSONObject(0).put("kind", "account"); clean(bad); }, "Bookmark kind cannot describe account storage");
        check(CompanionProtocol.safeUrl("https://example.org/guide?q=level%20up#section").contains("level%20up"), "Ordinary HTTPS query and fragment preserved");
        check(CompanionProtocol.safeUrl("https://example.org/guide?q=100%25").endsWith("100%25"), "Legitimate encoded percent preserved");
        check(CompanionProtocol.safeUrl("https://example.org:443/guide").contains(":443"), "Explicit default HTTPS port accepted");
        for (String unsafe : new String[]{"http://example.org/guide", "javascript:alert(1)", "file:///private", "https://name@example.org/guide", "https://example.org:8443/guide", "https://example.org/?authkey=PRIVATE", "https://example.org/?%61uthkey=PRIVATE", "https://example.org/?%2561uthkey=PRIVATE", "https://example.org/#access_token=PRIVATE", "https://example.org/?token_v2=PRIVATE", "https://example.org/?uid=812345678", "https://example.org/?ltuid_v2=123", "https://example.org/?account_mid_v2=PRIVATE", "https://example.org/?redirect=https%3A%2F%2Fa.example%2F%3Fcookie_token%3DPRIVATE", "https://example.org/?session=PRIVATE", "https://example.org/?login_ticket=PRIVATE", "https://example.org/?signature=PRIVATE", "https://example.org/%0aheader", "https://example.org/%", "https://example.org/" + repeat("x", 2048)}) {
            reject(() -> CompanionProtocol.safeUrl(unsafe), "Unsafe or credential-bearing destination rejected");
        }
        try { CompanionProtocol.safeUrl("https://example.org/?authkey=PRIVATE"); }
        catch (IllegalArgumentException expected) { check(!expected.getMessage().contains("PRIVATE"), "URL error never echoes a supplied secret"); }
        reject(() -> { JSONObject bad = sample(); bad.getJSONArray("events").getJSONObject(0).put("startAt", 0); clean(bad); }, "Missing event start is not fabricated");
        reject(() -> { JSONObject bad = sample(); bad.getJSONArray("events").getJSONObject(0).put("endAt", 1); clean(bad); }, "Event end cannot precede start");
        reject(() -> { JSONObject bad = sample(); bad.getJSONArray("events").getJSONObject(0).put("source", "hoyolab"); clean(bad); }, "Personal event cannot claim official provenance");
        reject(() -> { JSONObject bad = sample(); bad.getJSONArray("events").getJSONObject(0).put("endAt", 253402300800000L); clean(bad); }, "Out-of-range epoch rejected");
        check(CompanionProtocol.calendarEntry("  Domain reset  ", 1000, 1000, "").getString("title").equals("Domain reset"), "Calendar handoff accepts a dated instant and trims title");
        reject(() -> CompanionProtocol.calendarEntry("", 1, 2, ""), "Calendar title required");
        reject(() -> CompanionProtocol.calendarEntry("Reminder", 2, 1, ""), "Calendar handoff validates date order");
        reject(() -> CompanionProtocol.calendarEntry("Reminder", 1, 2, repeat("x", 2001)), "Calendar handoff bounds description");

        JSONObject exported = CompanionProtocol.exportBackup(sample().put("revision", 7).put("updatedAt", 123).put("error", "PRIVATE-ERROR").toString(), 1000);
        check(exported.getString("format").equals("wishkeep-companion") && exported.getLong("exportedAt") == 1000, "Companion backup has its own versioned envelope");
        check(!exported.getJSONObject("workspace").has("revision") && !exported.getJSONObject("workspace").has("updatedAt") && !exported.toString().contains("PRIVATE-ERROR"), "Backup excludes storage revisions, timestamps, and errors");
        JSONObject restored = CompanionProtocol.importBackup(exported.toString());
        check(restored.getLong("revision") == 0 && restored.getJSONArray("events").length() == 1, "Backup round trip preserves user records with a fresh local revision");
        reject(() -> CompanionProtocol.importBackup(sample().toString()), "Raw state cannot be mistaken for a backup");
        reject(() -> CompanionProtocol.importBackup(new JSONObject(exported.toString()).put("format", "uigf").toString()), "Wish-history backup rejected by companion importer");
        reject(() -> CompanionProtocol.importBackup(new JSONObject(exported.toString()).put("version", 2).toString()), "Unsupported backup version rejected");
        reject(() -> CompanionProtocol.importBackup(new JSONObject(exported.toString()).put("workspace", new JSONObject()).toString()), "Invalid backup workspace rejected as a whole");
        reject(() -> CompanionProtocol.importBackup(repeat(" ", CompanionProtocol.MAX_IMPORT_BYTES + 1)), "Import byte limit enforced before parsing");
        JSONObject tooLarge = CompanionProtocol.empty();
        JSONArray largeTasks = new JSONArray(), largeBookmarks = new JSONArray();
        for (int i = 0; i < 60; i++) largeTasks.put(task("task-" + i, "once", "").put("notes", repeat("界", 2000)));
        for (int i = 0; i < 40; i++) largeBookmarks.put(bookmark("route-" + i).put("notes", repeat("界", 2000)));
        tooLarge.put("checklist", largeTasks).put("bookmarks", largeBookmarks);
        check(tooLarge.toString().length() < CompanionProtocol.MAX_BYTES, "Multi-byte size fixture fits character limits");
        reject(() -> clean(tooLarge), "Aggregate UTF-8 byte limit enforced even inside per-field/count limits");
        check(CompanionProtocol.nextRevision(0, 0) == 1 && CompanionProtocol.nextRevision(8, 8) == 9, "Successful writes increment their expected revision");
        reject(() -> CompanionProtocol.nextRevision(8, 9), "Stale save or picker completion cannot overwrite newer work");
        reject(() -> CompanionProtocol.nextRevision(10, 9), "Invented future revision rejected");
        reject(() -> CompanionProtocol.nextRevision(-1, 0), "Uninitialized import revision rejected");
        reject(() -> CompanionProtocol.nextRevision(CompanionProtocol.MAX_REVISION, CompanionProtocol.MAX_REVISION), "Revision overflow rejected");

        long now = Instant.parse("2026-12-06T10:00:00Z").toEpochMilli();
        JSONObject missing = CompanionWidgetModel.render(new JSONObject(), now);
        check(missing.getString("resinText").equals("—") && missing.getLong("sourceAt") == 0, "Missing widget reading is unknown, not zero");
        check(missing.getString("resetText").contains("Select a game server"), "Unknown game server does not fabricate a reset");
        JSONObject defaultReading = CompanionWidgetModel.render(reminder(resin(0, 200, 0, 0, "manual")), now);
        check(defaultReading.getString("resinText").equals("—"), "Untouched manual defaults remain unknown");
        long observed = now - 60_000;
        long full = observed + 90 * AccountResinRules.INTERVAL_MS + 30_000;
        JSONObject reading = resin(109, 200, observed, full, "hoyolab");
        JSONObject accountWidget = CompanionWidgetModel.render(reminder(reading), now);
        check(accountWidget.getString("resinText").equals("≈ 110 / 200"), "Widget uses exact account recovery time, including partial interval");
        check(accountWidget.getString("sourceText").contains("Cached HoYoLAB estimate") && accountWidget.getLong("sourceAt") == observed, "Widget labels cached estimate and retains actual source timestamp");
        check(accountWidget.getString("sourceText").contains("1m ago"), "Reading age is based on the source timestamp");
        reading.put("sourceStatus", "expired");
        check(CompanionWidgetModel.render(reminder(reading), now).getString("sourceText").contains("Cached"), "Expired-source snapshot never claims a live connection");
        check(CompanionWidgetModel.render(reminder(resin(250, 200, observed, 0, "hoyolab")), now).getString("resinText").equals("≈ 250 / 200"), "Above-cap account reading is retained without natural regeneration");
        check(CompanionWidgetModel.render(reminder(resin(100, 200, observed, 0, "hoyolab")), now).getString("resinText").equals("—"), "Missing account recovery deadline remains unknown");
        JSONObject rollback = CompanionWidgetModel.render(reminder(resin(100, 200, now + 60_000, now + 60_000 + 100 * AccountResinRules.INTERVAL_MS, "hoyolab")), now);
        check(rollback.getString("resinText").equals("≈ 100 / 200") && rollback.getString("sourceText").contains("check device clock"), "Clock rollback does not subtract resin or claim a current reading");
        JSONObject manual = CompanionWidgetModel.render(reminder(resin(100, 200, now - 480_000, 0, "manual")), now);
        check(manual.getString("resinText").equals("≈ 101 / 200") && manual.getString("sourceText").startsWith("Manual"), "Manual widget estimate is explicitly distinguished");
        check(CompanionWidgetModel.render(reminder(resin(100, 200, observed, full, "unknown")), now).getString("resinText").equals("—"), "Unknown resin provenance rejected");
        check(CompanionWidgetModel.render(reminder(resin(2001, 200, observed, full, "hoyolab")), now).getString("resinText").equals("—"), "Implausible resin reading rejected");
        check(accountWidget.getString("farmingText").contains("Choose farming materials"), "No farming selections remains a setup prompt");
        JSONObject farming = reminder(reading).put("materials", new JSONArray()
            .put(new JSONObject().put("enabled", true).put("availableToday", true).put("name", "Freedom"))
            .put(new JSONObject().put("enabled", true).put("availableToday", false).put("name", "Not available"))
            .put(new JSONObject().put("enabled", false).put("availableToday", true).put("name", "Not selected"))
            .put(new JSONObject().put("enabled", true).put("availableToday", true).put("name", "Gold"))
            .put(new JSONObject().put("enabled", true).put("availableToday", true).put("name", "Justice")));
        JSONObject farmWidget = CompanionWidgetModel.render(farming, now);
        check(farmWidget.getString("farmingText").equals("Freedom · Gold +1 more"), "Farming summary includes only selected available materials and bounds its visible list");
        farming.put("materials", new JSONArray().put(new JSONObject().put("enabled", true).put("availableToday", false).put("name", "Tomorrow")));
        check(CompanionWidgetModel.render(farming, now).getString("farmingText").equals("No selected domains today"), "Unavailable selected domains do not appear available");
        long beforeReset = Instant.parse("2026-12-06T19:59:00Z").toEpochMilli();
        check(CompanionWidgetModel.render(reminder(reading), beforeReset).getString("resetText").equals("Asia · reset in 0h 1m"), "Reset countdown uses fixed Asia server offset");
        check(CompanionWidgetModel.render(reminder(reading), beforeReset + 60_000).getString("resetText").equals("Asia · reset in 24h 0m"), "Exact reset boundary moves to the next game day");
        JSONObject privateInput = reminder(reading).put("uid", "PRIVATE-UID").put("nickname", "PRIVATE-NAME").put("cookies", "PRIVATE-COOKIE").put("wallet", 99999);
        privateInput.getJSONObject("resin").put("accountUid", "PRIVATE-RESIN");
        String publicWidget = CompanionWidgetModel.render(privateInput, now).toString();
        check(!publicWidget.contains("PRIVATE") && !publicWidget.contains("wallet") && !publicWidget.contains("uid"), "Widget output excludes identity, credentials, and currency fields");
        String refreshToken = "1234567890abcdef1234567890abcdef";
        check(CompanionProtocol.widgetRefreshAuthorized(refreshToken, refreshToken), "App-created widget token is accepted");
        check(!CompanionProtocol.widgetRefreshAuthorized(null, null), "Missing stored and supplied widget tokens do not authorize refresh");
        check(!CompanionProtocol.widgetRefreshAuthorized(refreshToken, null), "Refresh flag alone is insufficient");
        check(!CompanionProtocol.widgetRefreshAuthorized(null, refreshToken), "An uninitialized widget cannot authorize an external token");
        check(!CompanionProtocol.widgetRefreshAuthorized("", ""), "Empty widget tokens are not authorization");
        check(!CompanionProtocol.widgetRefreshAuthorized(refreshToken, "2234567890abcdef1234567890abcdef"), "Forged widget token rejected");
        check(!CompanionProtocol.widgetRefreshAuthorized(refreshToken, refreshToken + "0"), "Oversized widget token rejected");
        check(!CompanionProtocol.widgetRefreshAuthorized("invalid", "invalid"), "Corrupt stored widget token rejected");
        System.out.println("Companion protocol and widget tests: " + checks + " checks passed.");
    }
}
