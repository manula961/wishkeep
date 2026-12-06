package com.wishkeep.app;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.HashSet;
import java.util.Set;
import java.net.URI;
import java.util.Locale;
import java.nio.charset.StandardCharsets;

/** Bounded, allowlisted companion readings. Missing account fields stay absent, never invented as zero. */
public final class ChronicleProtocol {
    private ChronicleProtocol() { }
    public static final String[] SOURCES = {"overview", "abyss", "abyssPrevious", "theater", "onslaught", "tcg", "diary", "calendar", "news", "webEvents", "checkIn"};
    public static final int MAX_SOURCE_BYTES = 160000, MAX_CACHE_BYTES = 1800000;
    private static final long COUNT = 999999999999L;
    private static final long SECONDS = 7258118400L;

    public static boolean validSource(String source) {
        for (String candidate : SOURCES) if (candidate.equals(source)) return true;
        return false;
    }
    public static JSONObject empty() {
        JSONObject result = new JSONObject();
        try { for (String source : SOURCES) result.put(source, source("not_synced", 0, "Connect your account to read this source.", null)); }
        catch (Exception ignored) { }
        return result;
    }
    public static JSONObject source(String status, long at, String message, JSONObject data) throws Exception {
        JSONObject result = AccountProtocol.section(status, at, message).put("busy", false);
        if (data != null && data.toString().getBytes(StandardCharsets.UTF_8).length > MAX_SOURCE_BYTES) throw AccountProtocol.invalid();
        return result.put("data", data == null ? JSONObject.NULL : new JSONObject(data.toString()));
    }
    /** A failed attempt can change availability, but never the observation time of the retained reading. */
    public static JSONObject retainedFailure(JSONObject previous, String status, String message, long attemptedAt) throws Exception {
        if (previous == null || "available".equals(status)) throw AccountProtocol.invalid();
        long at = AccountProtocol.number(previous.get("updatedAt"), 0, Long.MAX_VALUE);
        return source(status, at, message, object(previous, "data")).put("attemptedAt", Math.max(0, attemptedAt));
    }
    /** Optional endpoint rejection cannot invalidate another endpoint's accepted account credentials. */
    public static String optionalAccountStatus(String accountStatus, String sourceStatus) throws Exception {
        AccountProtocol.section(sourceStatus, 0, "");
        if ("expired".equals(accountStatus)) return "expired";
        if (!"available".equals(sourceStatus)) return "partial";
        return AccountProtocol.text(accountStatus, 40);
    }
    /** Only used for this app's authenticated encrypted snapshot, never an import from a player-supplied file. */
    public static JSONObject restore(JSONObject stored) throws Exception {
        JSONObject result = empty();
        if (stored == null) return result;
        if (stored.toString().getBytes(StandardCharsets.UTF_8).length > MAX_CACHE_BYTES) throw AccountProtocol.invalid();
        for (String key : SOURCES) {
            JSONObject row = object(stored, key);
            if (row == null) continue;
            long at = AccountProtocol.number(row.get("updatedAt"), 0, Long.MAX_VALUE);
            JSONObject clean = source(AccountProtocol.text(row.get("status"), 30), at,
                AccountProtocol.text(row.get("message"), 350), object(row, "data"));
            number(row, "attemptedAt", clean, "attemptedAt", Long.MAX_VALUE);
            result.put(key, clean);
        }
        return result;
    }
    private static JSONObject object(JSONObject from, String key) throws Exception {
        if (!from.has(key) || from.isNull(key)) return null;
        Object value = from.get(key); if (!(value instanceof JSONObject)) throw AccountProtocol.invalid();
        return (JSONObject) value;
    }
    private static JSONArray array(JSONObject from, String key, int max) throws Exception {
        if (!from.has(key) || from.isNull(key)) return null;
        Object value = from.get(key); if (!(value instanceof JSONArray) || ((JSONArray)value).length() > max) throw AccountProtocol.invalid();
        return (JSONArray)value;
    }
    private static void number(JSONObject from, String key, JSONObject to, String name, long max) throws Exception {
        AccountProtocol.copyNumber(from, key, to, name, 0, max);
    }
    private static void text(JSONObject from, String key, JSONObject to, String name) throws Exception {
        AccountProtocol.copyText(from, key, to, name, 180);
    }
    private static void bool(JSONObject from, String key, JSONObject to, String name) throws Exception {
        AccountProtocol.copyBoolean(from, key, to, name);
    }
    private static void id(JSONObject from, String key, JSONObject to, String name) throws Exception {
        if (from.has(key) && !from.isNull(key)) to.put(name, AccountProtocol.id(from.get(key)));
    }
    private static void timestamp(JSONObject from, String key, JSONObject to, String name) throws Exception {
        if (from.has(key) && !from.isNull(key)) to.put(name, AccountProtocol.number(from.get(key), 0, SECONDS) * 1000L);
    }
    private static void counts(JSONObject from, JSONObject to, String... pairs) throws Exception {
        for (int i = 0; i < pairs.length; i += 2) number(from, pairs[i], to, pairs[i + 1], COUNT);
    }
    private static void percent(JSONObject from, String key, JSONObject to, String name) throws Exception {
        // Chronicle reports tenths of a percent; some subareas legitimately exceed the displayed 100%.
        if (from.has(key) && !from.isNull(key)) to.put(name, AccountProtocol.number(from.get(key), 0, 1000000) / 10.0);
    }
    private static JSONObject character(JSONObject raw) throws Exception {
        JSONObject result = new JSONObject();
        String key = raw.has("avatar_id") ? "avatar_id" : "id";
        result.put("id", AccountProtocol.id(raw.get(key)));
        text(raw, "name", result, "name"); text(raw, "element", result, "element");
        number(raw, "level", result, "level", 100); number(raw, "rarity", result, "rarity", 105);
        number(raw, "rank", result, "constellation", 6); number(raw, "avatar_type", result, "type", 20);
        return result;
    }
    private static JSONArray characters(JSONArray rows, int max) throws Exception {
        if (rows == null) return null;
        if (rows.length() > max) throw AccountProtocol.invalid();
        JSONArray clean = new JSONArray();
        for (int i = 0; i < rows.length(); i++) {
            JSONObject entry = character(rows.getJSONObject(i));
            if (!"0".equals(entry.getString("id"))) clean.put(entry);
        }
        return clean;
    }

    public static JSONObject overview(JSONObject raw) throws Exception {
        JSONObject result = new JSONObject(), stats = object(raw, "stats");
        if (stats == null) throw AccountProtocol.invalid();
        JSONObject clean = new JSONObject();
        counts(stats, clean, "achievement_number", "achievements", "active_day_number", "daysActive", "avatar_number", "characters",
            "way_point_number", "waypoints", "domain_number", "domains", "full_fetter_avatar_num", "maxFriendshipCharacters",
            "common_chest_number", "commonChests", "exquisite_chest_number", "exquisiteChests", "precious_chest_number", "preciousChests",
            "luxurious_chest_number", "luxuriousChests", "magic_chest_number", "remarkableChests");
        text(stats, "spiral_abyss", clean, "abyssBest");
        JSONObject oculi = new JSONObject();
        counts(stats, oculi, "anemoculus_number", "anemo", "geoculus_number", "geo", "electroculus_number", "electro", "dendroculus_number", "dendro",
            "hydroculus_number", "hydro", "pyroculus_number", "pyro", "moonoculus_number", "lunar", "iceculus_number", "cryo");
        if (oculi.length() > 0) clean.put("oculi", oculi);
        result.put("stats", clean);
        JSONArray regions = array(raw, "world_explorations", 150);
        if (regions != null) {
            JSONArray output = new JSONArray(); Set<String> seen = new HashSet<>();
            for (int i = 0; i < regions.length(); i++) {
                JSONObject row = regions.getJSONObject(i), item = new JSONObject();
                id(row, "id", item, "id"); id(row, "parent_id", item, "parentId");
                if (item.has("id") && !seen.add(item.getString("id"))) throw AccountProtocol.invalid();
                text(row, "name", item, "name"); text(row, "type", item, "type");
                number(row, "level", item, "level", 1000); percent(row, "exploration_percentage", item, "exploredPercent");
                JSONArray offerings = array(row, "offerings", 30);
                if (offerings != null) {
                    JSONArray entries = new JSONArray();
                    for (int j = 0; j < offerings.length(); j++) {
                        JSONObject entry = offerings.getJSONObject(j), value = new JSONObject();
                        text(entry, "name", value, "name"); number(entry, "level", value, "level", 10000); entries.put(value);
                    }
                    item.put("offerings", entries);
                }
                JSONArray areas = array(row, "area_exploration_list", 100);
                if (areas != null) {
                    JSONArray entries = new JSONArray();
                    for (int j = 0; j < areas.length(); j++) {
                        JSONObject entry = areas.getJSONObject(j), value = new JSONObject();
                        text(entry, "name", value, "name"); percent(entry, "exploration_percentage", value, "exploredPercent"); entries.put(value);
                    }
                    item.put("areas", entries);
                }
                output.put(item);
            }
            result.put("exploration", output);
        }
        Object homes = raw.opt("homes");
        if (homes != null && homes != JSONObject.NULL) {
            JSONObject home; JSONArray realms = null;
            if (homes instanceof JSONArray) { realms = (JSONArray)homes; if (realms.length() > 20) throw AccountProtocol.invalid(); home = realms.length() == 0 ? null : realms.getJSONObject(0); }
            else if (homes instanceof JSONObject) { home = (JSONObject)homes; realms = array(home, "realms", 20); }
            else throw AccountProtocol.invalid();
            if (home != null) {
                JSONObject value = new JSONObject(); counts(home, value, "level", "level", "visit_num", "visitors", "comfort_num", "comfort", "item_num", "items");
                text(home, "comfort_level_name", value, "comfortName");
                if (realms != null) {
                    JSONArray names = new JSONArray();
                    for (int i = 0; i < realms.length(); i++) { JSONObject realm = new JSONObject(); text(realms.getJSONObject(i), "name", realm, "name"); names.put(realm); }
                    value.put("realms", names);
                }
                result.put("teapot", value);
            }
        }
        return result;
    }

    public static JSONObject abyss(JSONObject raw) throws Exception {
        JSONObject result = new JSONObject(); bool(raw, "is_unlock", result, "unlocked");
        if (!result.has("unlocked")) throw AccountProtocol.invalid();
        id(raw, "schedule_id", result, "season"); timestamp(raw, "start_time", result, "startAt"); timestamp(raw, "end_time", result, "endAt");
        if (!result.getBoolean("unlocked")) return result;
        counts(raw, result, "total_battle_times", "battles", "total_win_times", "wins", "total_star", "stars");
        text(raw, "max_floor", result, "bestFloor");
        JSONArray floors = array(raw, "floors", 20);
        if (floors != null) {
            JSONArray values = new JSONArray();
            for (int i = 0; i < floors.length(); i++) {
                JSONObject row = floors.getJSONObject(i), floor = new JSONObject();
                number(row, "index", floor, "floor", 100); number(row, "star", floor, "stars", 100); number(row, "max_star", floor, "maxStars", 100);
                JSONArray levels = array(row, "levels", 20);
                if (levels != null) {
                    JSONArray chambers = new JSONArray();
                    for (int j = 0; j < levels.length(); j++) {
                        JSONObject level = levels.getJSONObject(j), chamber = new JSONObject();
                        number(level, "index", chamber, "chamber", 100); number(level, "star", chamber, "stars", 100); number(level, "max_star", chamber, "maxStars", 100);
                        JSONArray battles = array(level, "battles", 2);
                        if (battles != null) {
                            JSONArray matches = new JSONArray();
                            for (int k = 0; k < battles.length(); k++) {
                                JSONObject battle = battles.getJSONObject(k), match = new JSONObject(); number(battle, "index", match, "half", 2);
                                timestamp(battle, "timestamp", match, "at"); JSONArray team = characters(array(battle, "avatars", 4), 4);
                                if (team != null) match.put("characters", team); matches.put(match);
                            }
                            chamber.put("battles", matches);
                        }
                        chambers.put(chamber);
                    }
                    floor.put("chambers", chambers);
                }
                values.put(floor);
            }
            result.put("floors", values);
        }
        return result;
    }

    private static JSONObject schedule(JSONObject raw) throws Exception {
        JSONObject result = new JSONObject(); id(raw, "schedule_id", result, "scheduleId"); text(raw, "name", result, "name");
        timestamp(raw, "start_time", result, "startAt"); timestamp(raw, "end_time", result, "endAt"); return result;
    }
    public static JSONObject theater(JSONObject raw) throws Exception {
        JSONObject result = new JSONObject(); bool(raw, "is_unlock", result, "unlocked");
        if (!result.has("unlocked")) throw AccountProtocol.invalid();
        JSONArray periods = array(raw, "data", 24);
        if (periods != null) {
            JSONArray output = new JSONArray();
            for (int i = 0; i < periods.length(); i++) {
                JSONObject row = periods.getJSONObject(i), season = object(row, "schedule");
                JSONObject value = season == null ? new JSONObject() : schedule(season);
                bool(row, "has_data", value, "hasData"); bool(row, "has_detail_data", value, "hasDetails");
                if (Boolean.TRUE.equals(row.opt("has_data"))) {
                    JSONObject stats = object(row, "stat");
                    if (stats != null) {
                        JSONObject clean = new JSONObject();
                        counts(stats, clean, "difficulty_id", "difficulty", "max_round_id", "maxAct", "medal_num", "medals", "coin_num", "flowersUsed",
                            "avatar_bonus_num", "audienceSupport", "rent_cnt", "assists", "tarot_finished_cnt", "lunarArcanaCompleted");
                        value.put("stats", clean);
                    }
                    JSONObject detail = object(row, "detail");
                    JSONArray acts = detail == null || !Boolean.TRUE.equals(row.opt("has_detail_data")) ? null : array(detail, "rounds_data", 30);
                    if (acts != null) {
                        JSONArray rounds = new JSONArray();
                        for (int j = 0; j < acts.length(); j++) {
                            JSONObject act = acts.getJSONObject(j), clean = new JSONObject();
                            number(act, "round_id", clean, "round", 100); timestamp(act, "finish_time", clean, "finishedAt");
                            bool(act, "is_get_medal", clean, "medal"); bool(act, "is_tarot", clean, "arcana");
                            JSONArray team = characters(array(act, "avatars", 4), 4); if (team != null) clean.put("characters", team);
                            rounds.put(clean);
                        }
                        value.put("acts", rounds);
                    }
                }
                output.put(value);
            }
            result.put("periods", output);
        }
        JSONObject arcana = object(raw, "tarot_card_state");
        if (arcana != null) { JSONObject value = new JSONObject(); counts(arcana, value, "total_num", "total", "curr_num", "unlocked"); result.put("arcana", value); }
        return result;
    }
    private static JSONObject challengeMode(JSONObject raw) throws Exception {
        JSONObject result = new JSONObject(); bool(raw, "has_data", result, "hasData");
        if (!Boolean.TRUE.equals(raw.opt("has_data"))) return result;
        JSONObject best = object(raw, "best");
        if (best != null) { number(best, "difficulty", result, "bestDifficulty", 100); number(best, "second", result, "bestSeconds", 31536000); }
        JSONArray rows = array(raw, "challenge", 12);
        if (rows != null) {
            JSONArray values = new JSONArray();
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.getJSONObject(i), clean = new JSONObject(); text(row, "name", clean, "name"); number(row, "second", clean, "seconds", 31536000);
                JSONArray team = characters(array(row, "teams", 12), 12); if (team != null) clean.put("characters", team);
                JSONObject enemy = object(row, "monster");
                if (enemy != null) { JSONObject value = new JSONObject(); id(enemy, "monster_id", value, "id"); text(enemy, "name", value, "name"); number(enemy, "level", value, "level", 1000); clean.put("enemy", value); }
                values.put(clean);
            }
            result.put("challenges", values);
        }
        return result;
    }
    public static JSONObject onslaught(JSONObject raw) throws Exception {
        JSONArray rows = array(raw, "data", 24); if (rows == null) throw AccountProtocol.invalid();
        JSONArray output = new JSONArray();
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.getJSONObject(i), season = object(row, "schedule");
            if (season == null || !(season.opt("is_valid") instanceof Boolean)) throw AccountProtocol.invalid();
            if (!season.getBoolean("is_valid")) continue;
            JSONObject value = schedule(season), single = object(row, "single"), coop = object(row, "mp");
            if (single != null) value.put("single", challengeMode(single));
            if (coop != null) value.put("coop", challengeMode(coop));
            output.put(value);
        }
        return new JSONObject().put("periods", output);
    }
    public static JSONObject tcg(JSONObject raw) throws Exception {
        JSONObject result = new JSONObject();
        counts(raw, result, "avatar_card_num_gained", "characterCards", "action_card_num_gained", "actionCards",
            "avatar_card_num_total", "totalCharacterCards", "action_card_num_total", "totalActionCards", "level", "level");
        text(raw, "nickname", result, "nickname");
        if (result.length() == 0) throw AccountProtocol.invalid();
        JSONArray rows = array(raw, "covers", 100);
        if (rows != null) { JSONArray cards = new JSONArray(); for (int i = 0; i < rows.length(); i++) { JSONObject card = new JSONObject(); id(rows.getJSONObject(i), "id", card, "id"); cards.put(card); } result.put("covers", cards); }
        return result;
    }
    public static JSONObject diary(JSONObject raw, JSONObject role, int month) throws Exception {
        if (month < 1 || month > 12 || !AccountProtocol.uid(raw.get("uid")).equals(AccountProtocol.uid(role.get("uid"))))
            throw AccountProtocol.invalid();
        if (!role.getString("region").equals(raw.getString("region")) || AccountProtocol.number(raw.get("data_month"), 1, 12) != month) throw AccountProtocol.invalid();
        JSONObject monthly = object(raw, "month_data"); if (monthly == null) throw AccountProtocol.invalid();
        JSONObject result = new JSONObject().put("month", month).put("scope", "Income recorded by Traveler's Diary; these amounts are not your current wallet balance.");
        JSONObject income = new JSONObject(); counts(monthly, income, "current_primogems", "primogems", "current_mora", "mora", "last_primogems", "previousPrimogems", "last_mora", "previousMora");
        AccountProtocol.copyNumber(monthly, "primogem_rate", income, "primogemChangePercent", -1000000, 1000000);
        AccountProtocol.copyNumber(monthly, "mora_rate", income, "moraChangePercent", -1000000, 1000000);
        result.put("income", income);
        JSONObject daily = object(raw, "day_data");
        if (daily != null) { JSONObject value = new JSONObject(); counts(daily, value, "current_primogems", "primogems", "current_mora", "mora"); result.put("dailyIncome", value); }
        JSONArray categories = array(monthly, "group_by", 50);
        if (categories != null) {
            JSONArray values = new JSONArray();
            for (int i = 0; i < categories.length(); i++) {
                JSONObject row = categories.getJSONObject(i), value = new JSONObject();
                id(row, "action_id", value, "id"); text(row, "action", value, "name"); number(row, "num", value, "amount", COUNT); number(row, "percent", value, "percent", 100);
                values.put(value);
            }
            result.put("categories", values);
        }
        JSONArray months = array(raw, "optional_month", 12);
        if (months != null) { JSONArray values = new JSONArray(); Set<Long> seen = new HashSet<>(); for (int i = 0; i < months.length(); i++) { long value = AccountProtocol.number(months.get(i), 1, 12); if (!seen.add(value)) throw AccountProtocol.invalid(); values.put(value); } result.put("availableMonths", values); }
        return result;
    }

    private static void description(JSONObject from, String key, JSONObject to, String target) throws Exception {
        if (!from.has(key) || from.isNull(key)) return;
        if (!(from.get(key) instanceof String)) throw AccountProtocol.invalid();
        // This remains text. Callers must use textContent; no HTML or URL is evaluated here.
        String value = from.getString(key).replace("\\n", "\n").replace('\n', ' ').replace('\r', ' ').replace('\t', ' ');
        to.put(target, AccountProtocol.text(value, 6000));
    }
    private static JSONArray rewards(JSONArray raw) throws Exception {
        JSONArray values = new JSONArray();
        if (raw == null) return values;
        for (int i = 0; i < raw.length(); i++) {
            JSONObject row = raw.getJSONObject(i), item = new JSONObject();
            id(row, "item_id", item, "id"); text(row, "name", item, "name");
            number(row, "num", item, "count", COUNT); number(row, "cnt", item, "count", COUNT);
            number(row, "rarity", item, "rarity", 10); values.put(item);
        }
        return values;
    }
    public static JSONObject calendar(JSONObject raw) throws Exception {
        JSONObject result = new JSONObject(); JSONArray banners = new JSONArray(), events = new JSONArray();
        boolean recognized = false;
        String[] lists = {"avatar_card_pool_list", "weapon_card_pool_list", "mixed_card_pool_list"};
        String[] kinds = {"character", "weapon", "mixed"};
        for (int kind = 0; kind < lists.length; kind++) {
            JSONArray rows = array(raw, lists[kind], 40); if (rows == null) continue; recognized = true;
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.getJSONObject(i), item = new JSONObject().put("kind", kinds[kind]);
                id(row, "pool_id", item, "id"); text(row, "pool_name", item, "name"); text(row, "version_name", item, "version");
                number(row, "pool_type", item, "type", 10000); number(row, "pool_status", item, "status", 100);
                number(row, "countdown_seconds", item, "countdownSeconds", SECONDS);
                timestamp(row, "start_timestamp", item, "startAt"); timestamp(row, "end_timestamp", item, "endAt");
                JSONArray team = characters(array(row, "avatars", 20), 20); if (team != null) item.put("characters", team);
                JSONArray weapons = array(row, "weapon", 30);
                if (weapons != null) {
                    JSONArray values = new JSONArray();
                    for (int j = 0; j < weapons.length(); j++) { JSONObject value = new JSONObject(), weapon = weapons.getJSONObject(j); id(weapon, "id", value, "id"); text(weapon, "name", value, "name"); number(weapon, "rarity", value, "rarity", 5); values.put(value); }
                    item.put("weapons", values);
                }
                banners.put(item);
            }
        }
        Set<String> seen = new HashSet<>();
        for (String key : new String[]{"act_list", "fixed_act_list"}) {
            JSONArray rows = array(raw, key, 100); if (rows == null) continue; recognized = true;
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.getJSONObject(i), item = new JSONObject();
                id(row, "id", item, "id"); if (item.has("id") && !seen.add(item.getString("id"))) continue;
                text(row, "name", item, "name"); text(row, "type", item, "type"); description(row, "desc", item, "description");
                number(row, "status", item, "status", 100); number(row, "countdown_seconds", item, "countdownSeconds", SECONDS);
                timestamp(row, "start_timestamp", item, "startAt"); timestamp(row, "end_timestamp", item, "endAt"); bool(row, "is_finished", item, "finished");
                JSONArray prizes = array(row, "reward_list", 100); if (prizes != null) item.put("rewards", rewards(prizes));
                events.put(item);
            }
        }
        if (!recognized) throw AccountProtocol.invalid();
        return result.put("banners", banners).put("events", events);
    }
    private static String officialUrl(Object raw) {
        if (!(raw instanceof String) || ((String)raw).length() > 2048) return null;
        try {
            String text = (String)raw, lower = text.toLowerCase(Locale.ROOT); URI uri = new URI(text);
            String host = uri.getHost(); if (host == null) return null; host = host.toLowerCase(Locale.ROOT);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getUserInfo() != null || (uri.getPort() != -1 && uri.getPort() != 443)) return null;
            if (!(host.equals("hoyolab.com") || host.endsWith(".hoyolab.com") || host.equals("hoyoverse.com") || host.endsWith(".hoyoverse.com"))) return null;
            if (lower.contains("authkey") || lower.contains("access_token") || lower.contains("cookie_token") || lower.contains("ltoken") || lower.contains("api_key")) return null;
            return uri.toASCIIString();
        } catch (Exception ignored) { return null; }
    }
    /** Service date strings have no verified offset. Preserve their label without inventing an instant. */
    private static void reportedDate(JSONObject raw, String key, JSONObject clean, String target) throws Exception {
        if (!raw.has(key) || raw.isNull(key)) return;
        Object value = raw.get(key);
        if (value instanceof String) clean.put(target, AccountProtocol.text(value, 100));
        else if (value instanceof Number) clean.put(target, String.valueOf(AccountProtocol.number(value, 0, Long.MAX_VALUE)));
        else throw AccountProtocol.invalid();
    }
    private static void announcementRows(JSONArray rows, JSONArray output, Set<String> seen) throws Exception {
        if (rows == null) return;
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.getJSONObject(i); String id = AccountProtocol.id(row.get("ann_id"));
            if (!seen.add(id)) continue;
            if (output.length() >= 200) continue;
            JSONObject item = new JSONObject().put("id", id);
            text(row, "title", item, "title"); description(row, "subtitle", item, "summary"); text(row, "type_label", item, "category");
            reportedDate(row, "start_time", item, "startText"); reportedDate(row, "end_time", item, "endText");
            output.put(item);
        }
    }
    public static JSONObject news(JSONObject raw) throws Exception {
        JSONArray values = new JSONArray(); Set<String> seen = new HashSet<>(); boolean recognized = false;
        JSONArray sections = array(raw, "list", 30);
        if (sections != null) { recognized = true; for (int i = 0; i < sections.length(); i++) announcementRows(array(sections.getJSONObject(i), "list", 200), values, seen); }
        JSONArray pictures = array(raw, "pic_list", 10);
        if (pictures != null) {
            recognized = true;
            for (int i = 0; i < pictures.length(); i++) {
                JSONArray types = array(pictures.getJSONObject(i), "type_list", 30);
                if (types != null) for (int j = 0; j < types.length(); j++) announcementRows(array(types.getJSONObject(j), "list", 200), values, seen);
            }
        }
        if (!recognized) throw AccountProtocol.invalid();
        return new JSONObject().put("items", values).put("truncated", seen.size() > values.length());
    }
    public static JSONObject webEvents(JSONObject raw) throws Exception {
        JSONArray rows = array(raw, "list", 100); if (rows == null) throw AccountProtocol.invalid();
        JSONArray output = new JSONArray();
        for (int i = 0; i < Math.min(rows.length(), 15); i++) {
            JSONObject row = rows.getJSONObject(i), item = new JSONObject(); id(row, "id", item, "id"); text(row, "name", item, "title");
            description(row, "desc", item, "summary"); reportedDate(row, "start", item, "startText"); reportedDate(row, "end", item, "endText");
            number(row, "status", item, "status", 100);
            String url = officialUrl(row.opt("web_path")); if (url != null) item.put("url", url);
            output.put(item);
        }
        return new JSONObject().put("items", output).put("firstPageOnly", true).put("limit", 15);
    }
    public static JSONObject checkIn(JSONObject info, JSONObject home) throws Exception {
        if (!(info.opt("is_sign") instanceof Boolean)) throw AccountProtocol.invalid();
        JSONObject result = new JSONObject().put("signedToday", info.getBoolean("is_sign"))
            .put("daysClaimed", AccountProtocol.number(info.get("total_sign_day"), 0, 366))
            .put("scope", "HoYoLAB account check-in status. Claim rewards on the official page.");
        JSONArray prizes = home == null ? null : array(home, "awards", 366);
        if (prizes != null) result.put("rewards", rewards(prizes));
        return result;
    }
}
