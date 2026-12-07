package com.wishkeep.app;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Bounded personal workspace only. Account snapshots and credentials have no fields here. */
public final class CompanionProtocol {
    public static final int MAX_BYTES = 512 * 1024;
    public static final int MAX_IMPORT_BYTES = 1024 * 1024;
    public static final long MAX_REVISION = 9007199254740991L;
    private static final long MAX_TIME = 253402300799999L;
    private CompanionProtocol() { }

    /** Only an app-created immutable widget intent may request an account refresh. */
    static boolean widgetRefreshAuthorized(String expected, String supplied) {
        if (expected == null || supplied == null || !expected.matches("[0-9a-f]{32}")
                || supplied.length() != 32) return false;
        return java.security.MessageDigest.isEqual(expected.getBytes(StandardCharsets.US_ASCII),
            supplied.getBytes(StandardCharsets.UTF_8));
    }

    public static JSONObject empty() {
        try { return new JSONObject().put("version", 1).put("revision", 0).put("updatedAt", 0)
            .put("teams", new JSONArray()).put("checklist", new JSONArray())
            .put("bookmarks", new JSONArray()).put("events", new JSONArray()); }
        catch (Exception impossible) { throw new IllegalStateException(impossible); }
    }

    public static JSONObject sanitize(String input) throws Exception {
        checkSize(input, MAX_BYTES);
        JSONObject source;
        try { source = parseObject(input); }
        catch (Exception invalid) { throw problem("Choose a valid Wishkeep companion workspace."); }
        if (number(source, "version", 1, 1, -1) != 1) throw problem("This workspace version is not supported.");
        JSONObject clean = empty().put("revision", number(source, "revision", 0, MAX_REVISION, 0))
            .put("updatedAt", number(source, "updatedAt", 0, MAX_TIME, 0));

        JSONArray teams = array(source, "teams", 20), next = new JSONArray();
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < teams.length(); i++) {
            JSONObject item = object(teams, i);
            JSONObject row = new JSONObject().put("id", uniqueId(item, ids))
                .put("name", text(item, "name", 80, false, false)).put("notes", text(item, "notes", 2000, true, true))
                .put("updatedAt", number(item, "updatedAt", 0, MAX_TIME, 0));
            JSONArray supplied = array(item, "characters", 4), characters = new JSONArray();
            if (supplied.length() == 0) throw problem("Choose at least one character for a team.");
            Set<String> characterIds = new HashSet<>();
            for (int j = 0; j < supplied.length(); j++) {
                Object raw = supplied.get(j);
                if (!(raw instanceof String) || !((String) raw).matches("[a-z0-9][a-z0-9_-]{0,99}") || !characterIds.add((String) raw))
                    throw problem("Choose up to four different character IDs for each team.");
                characters.put(raw);
            }
            next.put(row.put("characters", characters));
        }
        clean.put("teams", next);

        JSONArray checklist = array(source, "checklist", 60); next = new JSONArray(); ids.clear();
        for (int i = 0; i < checklist.length(); i++) {
            JSONObject item = object(checklist, i);
            String recurrence = text(item, "recurrence", 8, false, false);
            if (!recurrence.equals("once") && !recurrence.equals("daily") && !recurrence.equals("weekly"))
                throw problem("Choose once, daily, or weekly for checklist repetition.");
            String doneKey = text(item, "doneKey", 10, true, false);
            if (!doneKey.isEmpty()) {
                if (recurrence.equals("once")) {
                    if (!doneKey.equals("once")) throw problem("This checklist completion marker is invalid.");
                } else {
                    try {
                        if (!doneKey.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) throw new IllegalArgumentException();
                        LocalDate date = LocalDate.parse(doneKey);
                        if (recurrence.equals("weekly") && date.getDayOfWeek().getValue() != 1) throw new IllegalArgumentException();
                    } catch (Exception invalid) { throw problem("This recurring checklist completion date is invalid."); }
                }
            }
            next.put(new JSONObject().put("id", uniqueId(item, ids)).put("title", text(item, "title", 80, false, false))
                .put("recurrence", recurrence).put("doneKey", doneKey).put("notes", text(item, "notes", 2000, true, true)));
        }
        clean.put("checklist", next);

        JSONArray bookmarks = array(source, "bookmarks", 40); next = new JSONArray(); ids.clear();
        for (int i = 0; i < bookmarks.length(); i++) {
            JSONObject item = object(bookmarks, i);
            String kind = text(item, "kind", 8, false, false);
            if (!kind.equals("guide") && !kind.equals("route")) throw problem("Choose a guide or route bookmark.");
            next.put(new JSONObject().put("id", uniqueId(item, ids)).put("kind", kind)
                .put("title", text(item, "title", 80, false, false))
                .put("url", safeUrl(text(item, "url", 2048, false, false)))
                .put("notes", text(item, "notes", 2000, true, true)));
        }
        clean.put("bookmarks", next);

        JSONArray events = array(source, "events", 40); next = new JSONArray(); ids.clear();
        for (int i = 0; i < events.length(); i++) {
            JSONObject item = object(events, i);
            long start = number(item, "startAt", 1, MAX_TIME, -1);
            long end = number(item, "endAt", start, MAX_TIME, -1);
            String sourceKind = text(item, "source", 10, false, false);
            if (!sourceKind.equals("manual")) throw problem("Personal calendar entries must be labeled manual.");
            next.put(new JSONObject().put("id", uniqueId(item, ids)).put("title", text(item, "title", 80, false, false))
                .put("startAt", start).put("endAt", end).put("source", "manual")
                .put("notes", text(item, "notes", 2000, true, true)));
        }
        clean.put("events", next);
        checkSize(clean.toString(), MAX_BYTES);
        return clean;
    }

    /** Normalize safe web destinations; private sign-in/history URLs must never become bookmarks. */
    public static String safeUrl(String input) {
        try {
            URI uri = new URI(input);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getRawUserInfo() != null
                || (uri.getPort() != -1 && uri.getPort() != 443) || input.length() > 2048) throw new IllegalArgumentException();
            String decoded = input;
            for (int i = 0; i < 4; i++) {
                String lower = decoded.toLowerCase(Locale.ROOT);
                if (lower.matches("(?s).*(authkey|auth_key|access_token|refresh_token|id_token|api_key|apikey|cookie_token|ltoken|stoken|password|passwd|session_token|secret_key).*"))
                    throw new IllegalArgumentException();
                if (lower.matches("(?s).*[?&#;][^?&#;=]*(token|auth|cookie|password|passwd|secret|session|ticket|signature)[^?&#;=]*=.*")
                    || lower.matches("(?s).*[?&#;](uid|account_id|account_mid|ltuid|ltmid)(_v[0-9]+)?=.*"))
                    throw new IllegalArgumentException();
                for (int j = 0; j < decoded.length(); j++) if (Character.isISOControl(decoded.charAt(j))) throw new IllegalArgumentException();
                // A legitimate encoded percent may become a literal percent on a later pass.
                String next = URLDecoder.decode(decoded.replaceAll("%(?![0-9a-fA-F]{2})", "%25"), "UTF-8");
                if (next.equals(decoded)) break;
                decoded = next;
                if (i == 3) throw new IllegalArgumentException();
            }
            return uri.toASCIIString();
        } catch (Exception invalid) { throw problem("Use an HTTPS guide or route URL without sign-in details, account IDs, or private history credentials."); }
    }

    public static JSONObject exportBackup(String state, long now) throws Exception {
        JSONObject workspace = sanitize(state);
        workspace.remove("revision"); workspace.remove("updatedAt");
        if (now < 0 || now > MAX_TIME) throw problem("The device clock cannot be used for this backup.");
        return new JSONObject().put("format", "wishkeep-companion").put("version", 1)
            .put("exportedAt", now).put("workspace", workspace);
    }

    public static JSONObject calendarEntry(String title, long startAt, long endAt, String notes) throws Exception {
        JSONObject input = new JSONObject().put("title", title).put("startAt", startAt).put("endAt", endAt).put("notes", notes);
        long start = number(input, "startAt", 1, MAX_TIME, -1);
        long end = number(input, "endAt", start, MAX_TIME, -1);
        return new JSONObject().put("title", text(input, "title", 80, false, false))
            .put("notes", text(input, "notes", 2000, true, true)).put("startAt", start).put("endAt", end);
    }

    public static long nextRevision(long expected, long current) {
        if (expected < 0 || current < 0 || expected > MAX_REVISION || current > MAX_REVISION)
            throw problem("The companion workspace revision is invalid.");
        if (expected != current)
            throw problem("The workspace changed while this action was pending. Your newer saved changes were kept; review them before trying again.");
        if (current == MAX_REVISION) throw problem("The workspace revision limit has been reached.");
        return current + 1;
    }

    public static JSONObject importBackup(String input) throws Exception {
        checkSize(input, MAX_IMPORT_BYTES);
        JSONObject backup;
        try { backup = parseObject(input); }
        catch (Exception invalid) { throw problem("Choose a Wishkeep companion backup JSON file."); }
        if (!"wishkeep-companion".equals(backup.opt("format")) || number(backup, "version", 1, 1, -1) != 1)
            throw problem("Choose a supported Wishkeep companion backup. Wish-history backups use a separate import.");
        JSONObject workspace = backup.optJSONObject("workspace");
        if (workspace == null) throw problem("This companion backup is missing its workspace.");
        JSONObject clean = sanitize(workspace.toString());
        clean.put("revision", 0).put("updatedAt", 0);
        return clean;
    }

    private static void checkSize(String value, int limit) {
        if (value == null || value.length() > limit || value.getBytes(StandardCharsets.UTF_8).length > limit)
            throw problem("This companion workspace is too large. Reduce its notes or entries before saving.");
    }
    /** Bound parser recursion before org.json builds any untrusted object graph. */
    private static JSONObject parseObject(String input) throws Exception {
        char[] nesting = new char[32];
        int depth = 0;
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (c == '"') {
                boolean closed = false;
                for (i++; i < input.length(); i++) {
                    c = input.charAt(i);
                    if (c == '"') { closed = true; break; }
                    if (c < 0x20) throw new IllegalArgumentException();
                    if (c == '\\') {
                        if (++i >= input.length()) throw new IllegalArgumentException();
                        char escape = input.charAt(i);
                        if (escape == 'u') {
                            for (int digit = 0; digit < 4; digit++) {
                                if (++i >= input.length() || "0123456789abcdefABCDEF".indexOf(input.charAt(i)) < 0)
                                    throw new IllegalArgumentException();
                            }
                        } else if ("\"\\/bfnrt".indexOf(escape) < 0) throw new IllegalArgumentException();
                    }
                }
                if (!closed) throw new IllegalArgumentException();
            } else if (c == '{' || c == '[') {
                if (depth == nesting.length) throw new IllegalArgumentException();
                nesting[depth++] = c;
            } else if (c == '}' || c == ']') {
                if (depth == 0 || nesting[--depth] != (c == '}' ? '{' : '[')) throw new IllegalArgumentException();
            } else if (c != ':' && c != ',' && !jsonSpace(c)) {
                int start = i;
                while (i < input.length() && !jsonSpace(input.charAt(i)) && "{}[],:".indexOf(input.charAt(i)) < 0) i++;
                String token = input.substring(start, i--);
                if (!token.equals("true") && !token.equals("false") && !token.equals("null")
                    && !token.matches("-?(0|[1-9][0-9]*)(\\.[0-9]+)?([eE][+-]?[0-9]+)?")) throw new IllegalArgumentException();
            }
        }
        if (depth != 0) throw new IllegalArgumentException();
        JSONTokener tokener = new JSONTokener(input);
        Object parsed = tokener.nextValue();
        if (!(parsed instanceof JSONObject) || tokener.nextClean() != 0) throw new IllegalArgumentException();
        return (JSONObject) parsed;
    }
    private static boolean jsonSpace(char value) { return value == ' ' || value == '\n' || value == '\r' || value == '\t'; }
    private static JSONArray array(JSONObject source, String key, int max) throws Exception {
        JSONArray value = source.optJSONArray(key);
        if (value == null || value.length() > max) throw problem("Check the companion lists and their entry limits.");
        return value;
    }
    private static JSONObject object(JSONArray array, int index) throws Exception {
        Object value = array.get(index);
        if (!(value instanceof JSONObject)) throw problem("Each companion entry must be an object.");
        return (JSONObject) value;
    }
    private static String uniqueId(JSONObject item, Set<String> ids) {
        String id = text(item, "id", 80, false, false);
        if (!id.matches("[A-Za-z0-9._-]+") || !ids.add(id)) throw problem("Companion entries need distinct, valid identifiers.");
        return id;
    }
    private static String text(JSONObject object, String key, int limit, boolean optional, boolean multiline) {
        Object raw = object.opt(key);
        if (raw == null && optional) return "";
        if (!(raw instanceof String)) throw problem("Check the companion titles, notes, and selections.");
        String value = ((String) raw).replace("\r\n", "\n").trim();
        if (value.length() > limit || (!optional && value.isEmpty())) throw problem("A companion title or note exceeds its allowed length.");
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (Character.isISOControl(c) && !(multiline && (c == '\n' || c == '\t')))
                throw problem("Companion text contains an unsupported control character.");
            if (Character.isHighSurrogate(c)) {
                if (i + 1 >= value.length() || !Character.isLowSurrogate(value.charAt(++i)))
                    throw problem("Companion text contains an incomplete Unicode character.");
            } else if (Character.isLowSurrogate(c)) throw problem("Companion text contains an incomplete Unicode character.");
        }
        return value;
    }
    private static long number(JSONObject object, String key, long min, long max, long fallback) throws Exception {
        if (!object.has(key)) {
            if (fallback < min || fallback > max) throw problem("A required companion number or date is missing.");
            return fallback;
        }
        Object raw = object.get(key);
        if (!(raw instanceof Number)) throw problem("Companion dates and revisions must be whole numbers.");
        double value = ((Number) raw).doubleValue();
        if (!Double.isFinite(value) || value < min || value > max || value != Math.floor(value))
            throw problem("A companion number or date is outside its supported range.");
        return ((Number) raw).longValue();
    }
    private static IllegalArgumentException problem(String message) { return new IllegalArgumentException(message); }
}
