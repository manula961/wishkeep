package com.wishkeep.app;

import org.json.JSONArray;
import org.json.JSONObject;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Pure boundaries for the explicitly linked owner's HoYoLAB data. No Android I/O. */
public final class AccountProtocol {
    private AccountProtocol() { }
    public static final int MAX_RESPONSE_BYTES = 4 * 1024 * 1024;
    /** A corrected device clock must not trap a refresh or cooldown behind a future timestamp. */
    static boolean intervalElapsed(long now, long previous, long interval) {
        if (interval <= 0) throw new IllegalArgumentException("A positive refresh interval is required.");
        return previous <= 0 || now < previous || now - previous >= interval;
    }
    static final String[] COOKIE_NAMES = {"ltuid_v2", "ltoken_v2", "ltmid_v2", "account_id_v2",
        "cookie_token_v2", "account_mid_v2", "ltuid", "ltoken", "account_id", "cookie_token"};
    private static final Set<String> ALLOWED = new HashSet<>();
    static { for (String name : COOKIE_NAMES) ALLOWED.add(name); }

    public static final class Problem extends Exception {
        public final String status;
        public Problem(String status, String message) { super(message); this.status = status; }
    }
    static Problem invalid() { return new Problem("error", "HoYoLAB returned unsupported account data. Update Wishkeep or try again later."); }

    /** Discards unrelated browser cookies. Conflicting identities are never silently combined. */
    public static String cookies(String raw) throws Exception {
        if (raw == null || raw.length() > 32768) throw new Problem("blocked", "Sign in on the official page, then connect your account.");
        for (int i = 0; i < raw.length(); i++) if (raw.charAt(i) < 32 || raw.charAt(i) == 127)
            throw new Problem("blocked", "The account session is not valid. Sign in again.");
        Map<String, String> values = new LinkedHashMap<>();
        for (String pair : raw.split(";")) {
            int equals = pair.indexOf('=');
            if (equals <= 0) continue;
            String name = pair.substring(0, equals).trim();
            if (!ALLOWED.contains(name)) continue;
            String value = pair.substring(equals + 1).trim();
            if (value.isEmpty()) continue;
            if (value.length() > 8192 || !value.matches("[\\x21-\\x7E]+") || value.indexOf('"') >= 0 || value.indexOf('\\') >= 0 || value.indexOf(',') >= 0)
                throw new Problem("blocked", "The account session is not valid. Sign in again.");
            if (values.containsKey(name) && !values.get(name).equals(value))
                throw new Problem("blocked", "Conflicting account sessions were found. Sign out on the official page and sign in to one account.");
            values.put(name, value);
        }
        checkEqual(values, "ltuid_v2", "account_id_v2");
        checkEqual(values, "ltmid_v2", "account_mid_v2");
        checkEqual(values, "ltuid", "account_id");
        for (String name : new String[]{"ltuid_v2", "account_id_v2", "ltuid", "account_id"})
            if (values.containsKey(name) && !values.get(name).matches("[0-9]{1,20}"))
                throw new Problem("blocked", "The account session is not valid. Sign in again.");
        String accountIdentity = null;
        for (String name : new String[]{"ltuid_v2", "account_id_v2", "ltuid", "account_id"}) if (values.containsKey(name)) {
            if (accountIdentity == null) accountIdentity = values.get(name);
            else if (!accountIdentity.equals(values.get(name)))
                throw new Problem("blocked", "The official pages are signed in to different accounts. Sign out and reconnect one account.");
        }
        boolean v2 = values.containsKey("ltoken_v2") && (values.containsKey("ltuid_v2") || values.containsKey("account_id_v2"));
        boolean old = values.containsKey("ltoken") && values.containsKey("ltuid");
        boolean wish = values.containsKey("cookie_token_v2") && values.containsKey("account_id_v2") && values.containsKey("account_mid_v2");
        if (!v2 && !old && !wish) throw new Problem("blocked", "The official page has not supplied a usable account session. Finish signing in and try Connect again.");
        StringBuilder result = new StringBuilder();
        for (String name : COOKIE_NAMES) if (values.containsKey(name)) {
            if (result.length() > 0) result.append("; ");
            result.append(name).append('=').append(values.get(name));
        }
        if (result.length() > 24576) throw new Problem("blocked", "The account session is too large. Sign in again.");
        return result.toString();
    }
    private static void checkEqual(Map<String, String> map, String a, String b) throws Exception {
        if (map.containsKey(a) && map.containsKey(b) && !map.get(a).equals(map.get(b)))
            throw new Problem("blocked", "The official pages are signed in to different accounts. Sign out and reconnect one account.");
    }
    public static boolean hasWishAccess(String raw) {
        Map<String, String> map = cookieMap(raw);
        return map.containsKey("cookie_token_v2") && map.containsKey("account_id_v2") && map.containsKey("account_mid_v2");
    }
    static Map<String, String> cookieMap(String raw) {
        Map<String, String> map = new LinkedHashMap<>();
        if (raw != null) for (String pair : raw.split(";")) {
            int at = pair.indexOf('='); if (at > 0) map.put(pair.substring(0, at).trim(), pair.substring(at + 1).trim());
        }
        return map;
    }
    static String wishCookies(String raw) {
        Map<String, String> map = cookieMap(raw); StringBuilder result = new StringBuilder();
        for (String name : new String[]{"cookie_token_v2", "account_id_v2", "account_mid_v2"}) {
            if (!map.containsKey(name)) return "";
            if (result.length() > 0) result.append("; ");
            result.append(name).append('=').append(map.get(name));
        }
        return result.toString();
    }
    public static boolean validRegion(String value) {
        return "os_asia".equals(value) || "os_usa".equals(value) || "os_euro".equals(value) || "os_cht".equals(value);
    }
    public static String uid(Object value) throws Exception {
        String result = id(value);
        if (!result.matches("[0-9]{6,12}")) throw invalid();
        return result;
    }
    static String id(Object value) throws Exception {
        if (!(value instanceof String) && !(value instanceof Number)) throw invalid();
        String result = String.valueOf(value);
        if (!result.matches("[0-9]{1,20}")) throw invalid();
        return result;
    }
    static long number(Object value, long min, long max) throws Exception {
        if (!(value instanceof Number) && !(value instanceof String)) throw invalid();
        String text = String.valueOf(value);
        if (!text.matches("-?[0-9]{1,18}")) throw invalid();
        long result;
        try { result = Long.parseLong(text); } catch (RuntimeException ignored) { throw invalid(); }
        if (result < min || result > max) throw invalid();
        return result;
    }
    static String text(Object value, int max) throws Exception {
        if (!(value instanceof String)) throw invalid();
        String result = ((String) value).trim();
        if (result.length() > max) throw invalid();
        for (int i = 0; i < result.length(); i++) if (Character.isISOControl(result.charAt(i))) throw invalid();
        return result;
    }
    static void copyNumber(JSONObject from, String key, JSONObject to, String target, long min, long max) throws Exception {
        if (from.has(key) && !from.isNull(key)) to.put(target, number(from.get(key), min, max));
    }
    static void copyText(JSONObject from, String key, JSONObject to, String target, int max) throws Exception {
        if (from.has(key) && !from.isNull(key)) to.put(target, text(from.get(key), max));
    }
    static void copyBoolean(JSONObject from, String key, JSONObject to, String target) throws Exception {
        if (from.has(key) && !from.isNull(key)) {
            if (!(from.get(key) instanceof Boolean)) throw invalid();
            to.put(target, from.getBoolean(key));
        }
    }

    /** No API error message or raw response is returned to the interface. */
    public static JSONObject response(JSONObject envelope) throws Exception {
        long code = number(envelope.get("retcode"), -1000000, 1000000);
        if (code != 0) {
            if (code == -100 || code == 10001 || code == -101 || code == -102)
                throw new Problem("expired", "Your HoYoLAB session has expired or was rejected. Sign in again; saved wishes remain on this device.");
            if (code == 10035 || code == 5003 || code == 10041 || code == 1034)
                throw new Problem("blocked", "HoYoLAB requires a verification check. Open the official page and complete it, then refresh.");
            if (code == 10102 || code == 10104 || code == -502002 || code == -502001)
                throw new Problem("blocked", "Enable the relevant Battle Chronicle or calculator data access on the official HoYoLAB page, then refresh.");
            if (code == 10101 || code == -110 || code == 429)
                throw new Problem("blocked", "HoYoLAB is limiting requests. Wait before refreshing again.");
            throw new Problem("error", "HoYoLAB did not provide this data. Check the official tool and try again later.");
        }
        JSONObject data = envelope.optJSONObject("data");
        if (data == null) throw invalid();
        return data;
    }

    public static JSONArray roles(JSONObject data) throws Exception {
        JSONArray input = data.optJSONArray("list");
        if (input == null || input.length() > 50) throw invalid();
        JSONArray result = new JSONArray(); Set<String> seen = new HashSet<>();
        for (int i = 0; i < input.length(); i++) {
            JSONObject row = input.getJSONObject(i);
            if (!"hk4e_global".equals(row.optString("game_biz"))) continue;
            String region = row.optString("region"); if (!validRegion(region)) continue;
            String uid = uid(row.get("game_uid"));
            if (!seen.add(uid + ":" + region)) continue;
            JSONObject role = new JSONObject().put("uid", uid).put("region", region);
            copyText(row, "nickname", role, "nickname", 100);
            copyNumber(row, "level", role, "level", 1, 100);
            result.put(role);
        }
        return result;
    }
    public static JSONObject findRole(JSONArray roles, String uid, String region) throws Exception {
        for (int i = 0; i < roles.length(); i++) {
            JSONObject role = roles.getJSONObject(i);
            if (role.getString("uid").equals(uid) && role.getString("region").equals(region)) return new JSONObject(role.toString());
        }
        throw new Problem("blocked", "Choose a Genshin account returned by this signed-in session.");
    }
    public static void checkArchive(String archiveUid, String roleUid) throws Exception {
        if (archiveUid != null && !archiveUid.isEmpty() && !archiveUid.equals(roleUid))
            throw new Problem("blocked", "This account has a different UID from your saved wish archive. Export that archive before deliberately switching accounts.");
    }

    public static JSONObject notes(JSONObject raw, long now) throws Exception {
        if (now <= 0) throw invalid();
        JSONObject result = new JSONObject().put("observedAt", now);
        JSONObject resin = new JSONObject().put("current", number(raw.get("current_resin"), 0, 999999))
            .put("capacity", number(raw.get("max_resin"), 1, 10000))
            .put("recoverySeconds", number(raw.get("resin_recovery_time"), 0, 31 * 86400L)).put("observedAt", now);
        resin.put("fullAt", now + resin.getLong("recoverySeconds") * 1000);
        result.put("resin", resin);
        if (raw.has("current_home_coin") && raw.has("max_home_coin") && raw.has("home_coin_recovery_time")) {
            JSONObject realm = new JSONObject().put("current", number(raw.get("current_home_coin"), 0, 999999999))
                .put("capacity", number(raw.get("max_home_coin"), 1, 999999999))
                .put("recoverySeconds", number(raw.get("home_coin_recovery_time"), 0, 366 * 86400L));
            realm.put("fullAt", now + realm.getLong("recoverySeconds") * 1000); result.put("realmCurrency", realm);
        }
        JSONObject commissions = new JSONObject();
        copyNumber(raw, "finished_task_num", commissions, "completed", 0, 100);
        copyNumber(raw, "total_task_num", commissions, "total", 0, 100);
        copyBoolean(raw, "is_extra_task_reward_received", commissions, "rewardClaimed");
        if (commissions.length() > 0) result.put("commissions", commissions);
        JSONObject discounts = new JSONObject();
        copyNumber(raw, "remain_resin_discount_num", discounts, "remaining", 0, 100);
        copyNumber(raw, "resin_discount_num_limit", discounts, "total", 0, 100);
        if (discounts.length() > 0) result.put("weeklyBossDiscounts", discounts);
        JSONArray rows = raw.optJSONArray("expeditions");
        if (rows != null) {
            if (rows.length() > 30) throw invalid();
            JSONArray expeditions = new JSONArray();
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.getJSONObject(i); String status = text(row.get("status"), 40);
                long seconds = number(row.get("remained_time"), 0, 31 * 86400L);
                expeditions.put(new JSONObject().put("status", status).put("remainingSeconds", seconds).put("finishedAt", now + seconds * 1000));
            }
            result.put("expeditions", expeditions);
            copyNumber(raw, "max_expedition_num", result, "maxExpeditions", 0, 30);
        }
        JSONObject transformer = raw.optJSONObject("transformer");
        if (transformer != null && Boolean.TRUE.equals(transformer.opt("obtained"))) {
            JSONObject recovery = transformer.optJSONObject("recovery_time");
            if (recovery != null) {
                long seconds = number(recovery.get("Day"), 0, 365) * 86400 + number(recovery.get("Hour"), 0, 23) * 3600
                    + number(recovery.get("Minute"), 0, 59) * 60 + number(recovery.get("Second"), 0, 59);
                result.put("transformer", new JSONObject().put("recoverySeconds", seconds).put("readyAt", now + seconds * 1000));
            }
        }
        JSONObject quests = raw.optJSONObject("archon_quest_progress");
        if (quests != null) {
            JSONObject clean = new JSONObject();
            copyBoolean(quests, "is_finish_all_mainline", clean, "mainlinesFinished");
            copyBoolean(quests, "is_open_archon_quest", clean, "unlocked");
            copyBoolean(quests, "is_finish_all_interchapter", clean, "interchaptersFinished");
            JSONArray list = quests.optJSONArray("list");
            if (list != null) {
                if (list.length() > 200) throw invalid(); JSONArray items = new JSONArray();
                for (int i = 0; i < list.length(); i++) {
                    JSONObject row = list.getJSONObject(i), item = new JSONObject();
                    if (row.has("id")) item.put("id", id(row.get("id")));
                    copyText(row, "status", item, "status", 50); copyText(row, "chapter_num", item, "chapter", 50);
                    copyText(row, "chapter_title", item, "title", 150); items.put(item);
                }
                clean.put("items", items);
            }
            result.put("archonQuests", clean);
        }
        return result;
    }

    public static JSONArray characters(JSONObject raw) throws Exception {
        JSONArray list = raw.optJSONArray("list");
        if (list == null || list.length() > 400) throw invalid();
        JSONArray result = new JSONArray(); Set<String> seen = new HashSet<>();
        for (int i = 0; i < list.length(); i++) {
            JSONObject row = list.getJSONObject(i), base = row.optJSONObject("base"); if (base == null) base = row;
            String id = id(base.get("id")); if (!seen.add(id)) throw invalid();
            JSONObject item = new JSONObject().put("id", id).put("name", text(base.get("name"), 120))
                .put("level", number(base.get("level"), 1, 100));
            long rarity = number(base.get("rarity"), 1, 105); item.put("rarity", rarity == 105 ? 5 : rarity);
            copyText(base, "element", item, "element", 30);
            copyNumber(base, "actived_constellation_num", item, "constellation", 0, 6);
            copyNumber(base, "fetter", item, "friendship", 0, 10);
            copyNumber(base, "promote_level", item, "ascension", 0, 6);
            copyNumber(base, "max_level", item, "maxLevel", 1, 100);
            JSONObject weapon = row.optJSONObject("weapon"); if (weapon == null) weapon = base.optJSONObject("weapon");
            if (weapon != null) item.put("weapon", weapon(weapon));
            JSONArray artifacts = row.optJSONArray("relics"); if (artifacts == null) artifacts = row.optJSONArray("reliquaries");
            if (artifacts != null) {
                if (artifacts.length() > 5) throw invalid(); JSONArray clean = new JSONArray();
                for (int a = 0; a < artifacts.length(); a++) {
                    JSONObject source = artifacts.getJSONObject(a), artifact = new JSONObject().put("id", id(source.get("id")));
                    copyText(source, "name", artifact, "name", 120); copyNumber(source, "rarity", artifact, "rarity", 1, 5);
                    copyNumber(source, "level", artifact, "level", 0, 20); copyNumber(source, "pos", artifact, "slot", 1, 5);
                    JSONObject set = source.optJSONObject("set"); if (set != null) copyText(set, "name", artifact, "setName", 120);
                    clean.put(artifact);
                }
                item.put("artifacts", clean);
            }
            JSONArray skills = row.optJSONArray("skills");
            if (skills != null) {
                if (skills.length() > 30) throw invalid(); JSONArray clean = new JSONArray();
                for (int t = 0; t < skills.length(); t++) {
                    JSONObject source = skills.getJSONObject(t), skill = new JSONObject().put("id", id(source.get("skill_id")));
                    copyText(source, "name", skill, "name", 120); copyNumber(source, "level", skill, "level", 0, 20);
                    copyNumber(source, "skill_type", skill, "type", 0, 100); skill.put("source", "battle_chronicle");
                    // Chronicle display levels can include bonuses; do not label them as base talent levels.
                    skill.put("baseLevelKnown", false); clean.put(skill);
                }
                item.put("talents", clean);
            }
            result.put(item);
        }
        return result;
    }
    static JSONObject weapon(JSONObject source) throws Exception {
        JSONObject result = new JSONObject().put("id", id(source.get("id")));
        copyText(source, "name", result, "name", 120); copyNumber(source, "level", result, "level", 1, 100);
        copyNumber(source, "rarity", result, "rarity", 1, 5); copyNumber(source, "affix_level", result, "refinement", 1, 5);
        copyNumber(source, "promote_level", result, "ascension", 0, 6);
        return result;
    }
    public static JSONArray calculatorCharacters(JSONArray source) throws Exception {
        if (source == null || source.length() > 400) throw invalid();
        JSONArray result = new JSONArray(); Set<String> seen = new HashSet<>();
        for (int i = 0; i < source.length(); i++) {
            JSONObject raw = source.getJSONObject(i); String id = id(raw.get("id"));
            if (!seen.add(id)) throw invalid();
            long level = number(raw.get("level_current"), 1, 100);
            JSONObject item = new JSONObject().put("id", id).put("level", level);
            copyText(raw, "name", item, "name", 120);
            if (raw.has("rarity")) copyNumber(raw, "rarity", item, "rarity", 1, 5);
            else copyNumber(raw, "avatar_level", item, "rarity", 1, 5);
            copyNumber(raw, "promote_level", item, "ascension", 0, 6);
            copyNumber(raw, "max_level", item, "maxLevel", 1, 100);
            copyNumber(raw, "element_attr_id", item, "elementId", 1, 7);
            copyNumber(raw, "constellation_num", item, "constellation", 0, 6);
            result.put(item);
        }
        return result;
    }
    public static JSONArray enrichCharacters(JSONArray chronicle, JSONArray calculator, long observedAt) throws Exception {
        JSONArray result = new JSONArray(); Map<String, JSONObject> byId = new LinkedHashMap<>();
        for (int i = 0; i < chronicle.length(); i++) byId.put(chronicle.getJSONObject(i).getString("id"), new JSONObject(chronicle.getJSONObject(i).toString()));
        for (int i = 0; i < calculator.length(); i++) {
            JSONObject extra = calculator.getJSONObject(i), row = byId.get(extra.getString("id"));
            if (row == null) row = new JSONObject(extra.toString());
            // The calculator source gives the account's current investment, without copying unrelated fields.
            for (String key : new String[]{"level", "ascension", "maxLevel", "elementId"}) if (extra.has(key)) row.put(key, extra.get(key));
            row.put("calculatorObservedAt", observedAt); byId.put(extra.getString("id"), row);
        }
        for (JSONObject row : byId.values()) result.put(row);
        return result;
    }
    public static JSONObject characterDetail(JSONObject raw, String avatarId, long now) throws Exception {
        JSONObject result = new JSONObject().put("avatarId", id(avatarId)).put("status", "available").put("busy", false)
            .put("updatedAt", now).put("error", "").put("source", "HoYoLAB Enhancement Progression Calculator");
        JSONObject sourceWeapon = raw.optJSONObject("weapon");
        if (sourceWeapon != null && sourceWeapon.has("id")) {
            JSONObject weapon = new JSONObject().put("id", id(sourceWeapon.get("id")));
            copyText(sourceWeapon, "name", weapon, "name", 120);
            copyNumber(sourceWeapon, "level_current", weapon, "level", 1, 100);
            copyNumber(sourceWeapon, "max_level", weapon, "maxLevel", 1, 100);
            copyNumber(sourceWeapon, "weapon_level", weapon, "rarity", 1, 5);
            copyNumber(sourceWeapon, "promote_level", weapon, "ascension", 0, 6);
            result.put("weapon", weapon);
        }
        JSONArray skills = raw.optJSONArray("skill_list");
        if (skills == null || skills.length() > 30) throw invalid();
        JSONArray talents = new JSONArray(); Set<String> groups = new HashSet<>();
        for (int i = 0; i < skills.length(); i++) {
            JSONObject source = skills.getJSONObject(i);
            if (!source.has("max_level") || number(source.get("max_level"), 1, 20) != 10) continue;
            String group = id(source.get("group_id")); if (!groups.add(group)) throw invalid();
            JSONObject skill = new JSONObject().put("id", group).put("level", number(source.get("level_current"), 1, 10))
                .put("maxLevel", 10).put("baseLevelKnown", true).put("source", "calculator");
            copyText(source, "name", skill, "name", 120); talents.put(skill);
        }
        result.put("talents", talents); return result;
    }
    public static JSONObject planInput(String raw) throws Exception {
        if (raw == null || raw.length() > 4096) throw invalid(); JSONObject input = new JSONObject(raw);
        String requestKey = text(input.get("requestKey"), 160);
        if (!requestKey.matches("[A-Za-z0-9_.:-]{1,160}")) throw new Problem("error", "Choose the plan again before syncing its materials.");
        String kind = input.optString("kind");
        if (!"character".equals(kind) && !"weapon".equals(kind) && !"talent".equals(kind))
            throw new Problem("unavailable", "Account material checks support a character, its equipped weapon, or one supported talent.");
        JSONObject clean = new JSONObject().put("requestKey", requestKey).put("kind", kind).put("avatarId", id(input.get("avatarId")))
            .put("toLevel", number(input.get("toLevel"), 1, "talent".equals(kind) ? 10 : 90));
        if (input.has("weaponId")) clean.put("weaponId", id(input.get("weaponId")));
        if (input.has("talentId")) clean.put("talentId", id(input.get("talentId")));
        return clean;
    }
    public static JSONObject planItem(JSONObject input, JSONArray calculator, JSONObject detail) throws Exception {
        JSONObject avatar = null; String wanted = input.getString("avatarId"), kind = input.getString("kind");
        for (int i = 0; i < calculator.length(); i++) if (wanted.equals(calculator.getJSONObject(i).getString("id"))) avatar = calculator.getJSONObject(i);
        if (avatar == null) throw new Problem("blocked", "Choose a character owned by this linked account.");
        int current = avatar.getInt("level"), target = input.getInt("toLevel");
        if (current > 90) throw new Problem("unavailable", "This account calculation currently supports ordinary levels through 90. Use the local breakthrough plan for higher levels.");
        if (!avatar.has("ascension")) throw new Problem("unavailable", "HoYoLAB did not supply this character's ascension stage, so an exact account upgrade cannot be calculated here.");
        JSONObject item = new JSONObject().put("avatar_id", Long.parseLong(wanted)).put("avatar_level_current", current)
            .put("avatar_level_target", "character".equals(kind) ? target : current).put("avatar_promote_level", avatar.getInt("ascension"))
            .put("from_user_sync", true).put("skill_list", new JSONArray());
        if (avatar.has("elementId")) item.put("element_attr_id", avatar.getInt("elementId"));
        if ("character".equals(kind)) {
            if (target <= current) throw new Problem("error", "Choose a target level above the character's account level.");
        } else if ("weapon".equals(kind)) {
            JSONObject weapon = detail == null ? null : detail.optJSONObject("weapon");
            if (weapon == null || !weapon.has("level_current")) throw new Problem("unavailable", "HoYoLAB did not supply the equipped weapon's current level.");
            String id = id(weapon.get("id"));
            if (input.has("weaponId") && !id.equals(input.getString("weaponId"))) throw new Problem("blocked", "This character's equipped weapon changed. Refresh the plan before calculating.");
            int level = (int) number(weapon.get("level_current"), 1, 90);
            if (target <= level) throw new Problem("error", "Choose a target level above the equipped weapon's account level.");
            item.put("weapon", new JSONObject().put("id", Long.parseLong(id)).put("level_current", level).put("level_target", target));
        } else {
            if (!input.has("talentId")) throw new Problem("error", "Choose one of the account's supported talent groups.");
            JSONArray skills = detail == null ? null : detail.optJSONArray("skill_list"); JSONObject selected = null;
            if (skills != null) for (int i = 0; i < Math.min(30, skills.length()); i++) {
                JSONObject skill = skills.getJSONObject(i);
                if (skill.has("group_id") && id(skill.get("group_id")).equals(input.getString("talentId"))) selected = skill;
            }
            if (selected == null || number(selected.get("max_level"), 1, 20) != 10)
                throw new Problem("unavailable", "HoYoLAB did not supply this as a supported upgradeable talent.");
            int level = (int) number(selected.get("level_current"), 1, 10);
            if (target <= level) throw new Problem("error", "Choose a talent target above its current invested level.");
            item.put("skill_list", new JSONArray().put(new JSONObject().put("id", Long.parseLong(input.getString("talentId")))
                .put("level_current", level).put("level_target", target)));
        }
        return item;
    }
    public static JSONObject planResult(JSONObject raw, JSONObject input, long now) throws Exception {
        if (!Boolean.TRUE.equals(raw.opt("has_user_info")))
            throw new Problem("unavailable", "HoYoLAB did not include this account's material data. Check calculator inventory access on the official page, then try again.");
        JSONArray consume = raw.optJSONArray("overall_consume");
        if (consume == null || consume.length() > 300) throw invalid();
        JSONArray materials = new JSONArray(); Set<String> seen = new HashSet<>();
        for (int i = 0; i < consume.length(); i++) {
            JSONObject row = consume.getJSONObject(i); String id = id(row.get("id")); if (!seen.add(id)) throw invalid();
            long required = number(row.get("num"), 0, 999999999), missing = number(row.get("lack_num"), 0, required);
            // Credited material can include craftable lower-tier items; it is not an exact bag stack.
            materials.put(new JSONObject().put("id", id).put("name", text(row.get("name"), 120)).put("required", required)
                .put("missing", missing).put("creditedTowardPlan", required - missing));
        }
        return new JSONObject().put("requestKey", input.getString("requestKey")).put("kind", input.getString("kind"))
            .put("avatarId", input.getString("avatarId")).put("toLevel", input.getInt("toLevel")).put("busy", false)
            .put("status", "available").put("updatedAt", now).put("materials", materials).put("error", "")
            .put("source", "HoYoLAB Enhancement Progression Calculator")
            .put("scope", "Shortages for this plan; credited material may include craftable items, not an inventory export.");
    }
    public static JSONObject section(String status, long at, String message) throws Exception {
        if (!new HashSet<String>(java.util.Arrays.asList("not_synced", "available", "unavailable", "blocked", "expired", "error")).contains(status)) throw invalid();
        return new JSONObject().put("status", status).put("updatedAt", Math.max(0, at)).put("message", text(message, 350));
    }
    public static String wishUrl(JSONObject raw, JSONObject role) throws Exception {
        String authkey = text(raw.get("authkey"), 16384);
        if (authkey.isEmpty()) throw invalid();
        // genAuthKey can return an already percent-encoded credential. Decode once, as the primary client does.
        try { authkey = URLDecoder.decode(authkey.replace("+", "%2B"), "UTF-8"); } catch (RuntimeException ignored) { throw invalid(); }
        if (authkey.isEmpty() || authkey.length() > 16384) throw invalid();
        for (int i = 0; i < authkey.length(); i++) if (Character.isISOControl(authkey.charAt(i))) throw invalid();
        String region = role.getString("region"); if (!validRegion(region)) throw invalid();
        return "https://public-operation-hk4e-sg.hoyoverse.com/gacha_info/api/getGachaLog?authkey_ver=1&authkey="
            + URLEncoder.encode(authkey, "UTF-8") + "&game_biz=hk4e_global&region=" + region + "&lang=en";
    }
    public static String fingerprint(String value) throws Exception {
        byte[] bytes = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        StringBuilder result = new StringBuilder(); for (byte b : bytes) result.append(String.format(java.util.Locale.US, "%02x", b & 255));
        return result.toString();
    }
    static String ds(long seconds, String nonce) throws Exception {
        if (seconds <= 0 || !nonce.matches("[a-zA-Z]{6}")) throw invalid();
        String content = "salt=6s25p5ox5y14umn1p61aqyyvbvvl3lrt&t=" + seconds + "&r=" + nonce;
        byte[] digest = MessageDigest.getInstance("MD5").digest(content.getBytes(StandardCharsets.UTF_8));
        StringBuilder hex = new StringBuilder(); for (byte b : digest) hex.append(String.format(java.util.Locale.US, "%02x", b & 255));
        return seconds + "," + nonce + "," + hex;
    }
}
