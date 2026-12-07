package com.wishkeep.app;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** UIGF boundary, kept separate from Android so import/export can be fixture-tested. */
public final class UigfCodec {
    private UigfCodec() {}
    private static final Set<String> KNOWN_TYPES = new HashSet<>(Arrays.asList("100", "200", "301", "302", "400", "500"));
    private static final Set<String> LANGUAGES = new HashSet<>(Arrays.asList("de-de", "en-us", "es-es", "fr-fr", "id-id", "it-it", "ja-jp", "ko-kr", "pt-pt", "ru-ru", "th-th", "tr-tr", "vi-vn", "zh-cn", "zh-tw"));

    public static final class ImportData {
        public final String uid, lang;
        public final int timezone;
        public final List<WishRecord> records;
        ImportData(String uid, String lang, int timezone, List<WishRecord> records) {
            this.uid = uid; this.lang = lang; this.timezone = timezone; this.records = records;
        }
    }

    public static ImportData decode(String text, String expectedUid) throws Exception {
        if (text == null || text.length() > 30 * 1024 * 1024)
            throw new IllegalArgumentException("Choose a UIGF JSON backup smaller than 30 MB.");
        try {
            JSONObject root = new JSONObject(text);
            JSONObject info = root.optJSONObject("info");
            if (info == null) throw new IllegalArgumentException("This file has no UIGF info section.");
            String version = info.optString("version", info.optString("uigf_version", ""));
            String uid, lang;
            Integer timezone;
            JSONArray list;
            boolean v4 = version.matches("v?4\\.[0-9]+");
            if (v4) {
                JSONArray accounts = root.optJSONArray("hk4e");
                if (accounts == null || accounts.length() == 0)
                    throw new IllegalArgumentException("This backup contains no Genshin Impact account.");
                if (accounts.length() != 1)
                    throw new IllegalArgumentException("This app supports one UID at a time. Export a UIGF file containing only the account you want to import.");
                JSONObject account = accounts.getJSONObject(0);
                uid = account.optString("uid", "");
                lang = account.optString("lang", "en-us");
                if (!account.has("timezone")) throw new IllegalArgumentException("This backup is missing the server time zone.");
                Object zone = account.get("timezone");
                if (!(zone instanceof Number) || ((Number)zone).doubleValue() != ((Number)zone).intValue())
                    throw new IllegalArgumentException("The server time zone must be an integer.");
                timezone = account.getInt("timezone");
                list = account.getJSONArray("list");
            } else if (version.matches("v?2\\.[0-9]+")) {
                uid = info.optString("uid", "");
                lang = info.optString("lang", "en-us");
                if (info.has("region_time_zone")) {
                    Object zone = info.get("region_time_zone");
                    if (!(zone instanceof Number) || ((Number) zone).doubleValue() != ((Number) zone).intValue())
                        throw new IllegalArgumentException("This older backup uses an unsupported server time zone. Re-export with the game's integer server offset; Wishkeep will not round or change your wish timestamps.");
                    timezone = info.getInt("region_time_zone");
                } else timezone = inferEstablishedServerTimezone(uid);
                if (timezone == null)
                    throw new IllegalArgumentException("This older backup has no server time zone. Export it in UIGF v4 format and try again.");
                list = root.getJSONArray("list");
            } else {
                throw new IllegalArgumentException("Supported backups are enriched UIGF v4.x or v2.x JSON. Export that format from your wish tracker.");
            }
            if (!uid.matches("[0-9]{5,16}"))
                throw new IllegalArgumentException("This backup has a missing or invalid account UID.");
            if (!lang.matches("[A-Za-z_-]{2,12}"))
                throw new IllegalArgumentException("This backup has an invalid language code.");
            if (timezone < -12 || timezone > 14)
                throw new IllegalArgumentException("This backup has an invalid server time zone.");
            if (expectedUid != null && !expectedUid.isEmpty() && !expectedUid.equals(uid))
                throw new IllegalArgumentException("This backup belongs to a different UID. Export your current history and erase local data before switching accounts.");
            JSONArray unknown = null;
            if (root.has("wishkeep_extension")) {
                JSONObject extension = root.getJSONObject("wishkeep_extension");
                if (extension.optInt("version", 0) != 1 || !uid.equals(extension.optString("uid")))
                    throw new IllegalArgumentException("This backup has an unsupported Wishkeep extension.");
                unknown = extension.getJSONArray("unknown_wishes");
            }
            if ((long)list.length() + (unknown == null ? 0 : unknown.length()) > 100000)
                throw new IllegalArgumentException("This file exceeds the 100,000-wish import limit.");
            List<WishRecord> records = new ArrayList<>();
            Map<String, WishRecord> unique = new HashMap<>();
            readRows(list, uid, lang, v4, false, records, unique);
            if (unknown != null) readRows(unknown, uid, lang, true, true, records, unique);
            return new ImportData(uid, lang, timezone, records);
        } catch (JSONException e) {
            throw new IllegalArgumentException("This is not a valid supported UIGF backup. Check its account, list, and required fields.");
        }
    }

    private static void readRows(JSONArray rows, String uid, String lang, boolean v4,
                                 boolean extension, List<WishRecord> records,
                                 Map<String, WishRecord> unique) throws Exception {
        for (int i = 0; i < rows.length(); i++) {
            if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
            JSONObject row = rows.getJSONObject(i);
            WishRecord record = parseRecord(row, uid, lang);
            if (!uid.equals(record.uid))
                throw new IllegalArgumentException("This backup mixes records from different UIDs. Nothing was imported.");
            if (v4 && !record.pool().equals(row.optString("uigf_gacha_type", "")))
                throw new IllegalArgumentException("A wish has a missing or inconsistent uigf_gacha_type.");
            if (extension && KNOWN_TYPES.contains(record.gachaType))
                throw new IllegalArgumentException("A known banner was stored in the unknown-banner extension.");
            WishRecord prior = unique.put(record.id, record);
            if (prior != null && (prior.rank != record.rank || !prior.itemId.equals(record.itemId) ||
                    !prior.pool().equals(record.pool()) || !prior.time.equals(record.time)))
                throw new IllegalArgumentException("This backup contains conflicting duplicate wish IDs. Nothing was imported.");
            if (prior == null) records.add(record);
        }
    }

    static WishRecord parseRecord(JSONObject row, String uid, String lang) throws Exception {
        String rowUid = row.optString("uid", uid);
        if (rowUid.isEmpty()) rowUid = uid;
        String rank = row.optString("rank_type", "");
        if (!rank.matches("[345]"))
            throw new IllegalArgumentException("Every wish must include rank_type (3, 4, or 5). Export an enriched wish-history file.");
        // ID must be a string: converting a JSON floating point number can corrupt large IDs.
        if (!(row.opt("id") instanceof String))
            throw new IllegalArgumentException("Wish IDs must be stored as strings to preserve their full precision.");
        if (row.has("count") && !"1".equals(row.optString("count", "")))
            throw new IllegalArgumentException("A wish record has an unsupported count. Import individual wish records with count 1.");
        return new WishRecord(rowUid, row.optString("id", ""), row.optString("name", ""),
                row.optString("item_id", ""), row.optString("item_type", ""),
                row.optString("gacha_type", ""), row.optString("time", ""),
                Integer.parseInt(rank), row.optString("lang", lang));
    }

    public static String encode(String uid, Integer timezone, String lang,
                                List<WishRecord> records, long timestampSeconds) throws Exception {
        if (uid == null || uid.isEmpty()) throw new IllegalArgumentException("Import or refresh your account before exporting a backup.");
        if (timezone == null) timezone = inferEstablishedServerTimezone(uid);
        if (timezone == null)
            throw new IllegalArgumentException("Your server time zone is unknown. Reconnect using the complete game history link (including region) before exporting.");
        JSONObject root = new JSONObject();
        JSONObject info = new JSONObject();
        info.put("export_timestamp", timestampSeconds); info.put("export_app", "Wishkeep");
        info.put("export_app_version", BuildConfig.VERSION_NAME); info.put("version", "v4.2");
        root.put("info", info);
        JSONObject account = new JSONObject();
        account.put("uid", uid); account.put("timezone", timezone);
        String normalizedLang = normalizeLanguage(lang);
        if (normalizedLang != null) account.put("lang", normalizedLang);
        JSONArray list = new JSONArray(), unknown = new JSONArray();
        for (WishRecord record : records) {
            if (!uid.equals(record.uid)) throw new IllegalArgumentException("Cannot export more than one UID in this account.");
            JSONObject row = new JSONObject();
            row.put("id", record.id); row.put("gacha_type", record.gachaType);
            row.put("uigf_gacha_type", record.pool()); row.put("item_id", record.itemId);
            row.put("time", record.time); row.put("name", record.name);
            row.put("item_type", record.itemType); row.put("rank_type", Integer.toString(record.rank));
            row.put("count", "1");
            if (KNOWN_TYPES.contains(record.gachaType)) list.put(row); else unknown.put(row);
        }
        account.put("list", list); root.put("hk4e", new JSONArray().put(account));
        if (unknown.length() > 0) {
            JSONObject extension = new JSONObject();
            extension.put("version", 1); extension.put("uid", uid);
            extension.put("unknown_wishes", unknown); root.put("wishkeep_extension", extension);
        }
        return root.toString(2);
    }

    static String normalizeLanguage(String lang) {
        if (lang == null) return null;
        String normalized = lang.toLowerCase(Locale.ROOT).replace('_', '-');
        if (LANGUAGES.contains(normalized)) return normalized;
        for (String language : LANGUAGES) if (language.startsWith(normalized + "-")) return language;
        return null;
    }

    static Integer inferEstablishedServerTimezone(String uid) {
        if (uid == null || uid.length() != 9) return null;
        switch (uid.charAt(0)) {
            case '6': return -5;
            case '7': return 1;
            case '8': case '9': return 8;
            default: return null;
        }
    }
}
