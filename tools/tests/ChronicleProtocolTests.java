package com.wishkeep.app;

import org.json.JSONArray;
import org.json.JSONObject;
import java.nio.charset.StandardCharsets;

/** Synthetic provider-contract, missing-data, identity and privacy tests. No account, cookies or network. */
public final class ChronicleProtocolTests {
    private static int checks;
    private interface Checked { void run() throws Exception; }
    private static void check(boolean value, String message) { checks++; if (!value) throw new AssertionError(message); }
    private static void reject(Checked action, String message) throws Exception {
        boolean failed = false; try { action.run(); } catch (Exception expected) { failed = true; }
        check(failed, message);
    }
    private static JSONObject json(String text) throws Exception { return new JSONObject(text); }
    private static JSONObject role() throws Exception { return json("{\"uid\":\"812345678\",\"region\":\"os_asia\",\"level\":60}"); }
    private static JSONObject webEvent(String url) throws Exception {
        return new JSONObject().put("list", new JSONArray().put(new JSONObject().put("id", 1).put("name", "Event").put("web_path", url)));
    }
    public static void main(String[] args) throws Exception {
        JSONObject empty = ChronicleProtocol.empty();
        check(empty.length() == 11 && ChronicleProtocol.validSource("abyssPrevious"), "All eleven fixed read sources are selectable");
        check(!ChronicleProtocol.validSource("https://elsewhere.example") && !ChronicleProtocol.validSource(null), "No arbitrary source or endpoint selection");
        check(empty.getJSONObject("overview").isNull("data") && empty.getJSONObject("overview").getLong("updatedAt") == 0, "Unfetched sources have no fabricated data or timestamp");
        check(!empty.getJSONObject("overview").getBoolean("busy"), "New sources are idle");
        check(ChronicleProtocol.optionalAccountStatus("ready", "expired").equals("partial"), "One optional authentication rejection does not expire the entire linked account");
        check(ChronicleProtocol.optionalAccountStatus("expired", "available").equals("expired"), "Optional or public source success cannot clear a core session expiry");
        check(ChronicleProtocol.optionalAccountStatus("ready", "available").equals("ready"), "Successful optional reading preserves a valid core account state");
        check(ChronicleProtocol.optionalAccountStatus("partial", "available").equals("partial"), "One successful optional reading does not hide other source failures");
        reject(() -> ChronicleProtocol.optionalAccountStatus("ready", "unrecognized"), "Unrecognized optional source status rejected");

        JSONObject overview = ChronicleProtocol.overview(json("{\"stats\":{\"achievement_number\":42,\"active_day_number\":60,\"avatar_number\":12,\"anemoculus_number\":65,\"full_fetter_avatar_num\":0,\"spiral_abyss\":\"12-3\",\"cookie\":\"SECRET\"},\"world_explorations\":[{\"id\":4,\"parent_id\":0,\"name\":\"Example region\",\"exploration_percentage\":945,\"map_url\":\"https://untrusted.example\",\"offerings\":[{\"name\":\"Tree\",\"level\":30}],\"area_exploration_list\":[{\"name\":\"Subregion\",\"exploration_percentage\":1025}]}],\"homes\":[{\"name\":\"Floating Abode\",\"level\":10,\"comfort_num\":22000,\"visit_num\":0,\"item_num\":150}],\"private\":\"SECRET\"}"));
        check(overview.getJSONObject("stats").getInt("achievements") == 42, "Overview uses official achievement counts");
        check(overview.getJSONObject("stats").getInt("maxFriendshipCharacters") == 0, "Reported zero is retained");
        check(!overview.getJSONObject("stats").has("domains"), "Absent domain total is not zero");
        check(!overview.getJSONObject("stats").getJSONObject("oculi").has("cryo"), "Absent oculi totals stay absent");
        check(overview.getJSONArray("exploration").getJSONObject(0).getDouble("exploredPercent") == 94.5, "Exploration tenths are converted accurately");
        check(overview.getJSONArray("exploration").getJSONObject(0).getJSONArray("areas").getJSONObject(0).getDouble("exploredPercent") == 102.5, "Reported subareas above 100 percent are preserved");
        check(overview.getJSONObject("teapot").getInt("comfort") == 22000 && overview.getJSONObject("teapot").getJSONArray("realms").getJSONObject(0).getString("name").equals("Floating Abode"), "Array-shaped teapot retains stats and realm names");
        check(!overview.toString().contains("SECRET") && !overview.toString().contains("https://"), "Overview strips credentials, arbitrary fields and remote URLs");
        check(!ChronicleProtocol.overview(json("{\"stats\":{},\"homes\":[]}")).has("teapot"), "No teapot remains unknown rather than a zero-level teapot");
        check(ChronicleProtocol.overview(json("{\"stats\":{},\"homes\":{\"level\":10,\"realms\":[{\"name\":\"Island\"}]}}")).getJSONObject("teapot").getJSONArray("realms").length() == 1, "Object-shaped teapot supported");
        reject(() -> ChronicleProtocol.overview(json("{\"stats\":{},\"world_explorations\":[{\"id\":1},{\"id\":1}]}")), "Duplicate exploration identities rejected");
        reject(() -> ChronicleProtocol.overview(json("{\"stats\":{\"achievement_number\":-1}}")), "Negative profile counts rejected");
        reject(() -> ChronicleProtocol.overview(json("{\"stats\":[],\"homes\":false}")), "Wrong source object types rejected");
        reject(() -> ChronicleProtocol.overview(json("{\"stats\":{},\"world_explorations\":[{\"exploration_percentage\":12.5}]}")), "Fractional raw exploration counts rejected");

        JSONObject locked = ChronicleProtocol.abyss(json("{\"is_unlock\":false,\"schedule_id\":12,\"total_star\":36,\"floors\":[{}]}"));
        check(!locked.getBoolean("unlocked") && !locked.has("stars") && !locked.has("floors"), "Locked Abyss does not invent a playable record from placeholder fields");
        JSONObject abyss = ChronicleProtocol.abyss(json("{\"is_unlock\":true,\"schedule_id\":42,\"start_time\":\"1793491200\",\"total_star\":33,\"floors\":[{\"index\":12,\"star\":6,\"max_star\":9,\"levels\":[{\"index\":3,\"star\":2,\"battles\":[{\"index\":1,\"timestamp\":1793491300,\"avatars\":[{\"id\":10000022,\"level\":90,\"rarity\":5,\"icon\":\"SECRET\"},{\"id\":0}]}]}]}]}"));
        JSONObject battle = abyss.getJSONArray("floors").getJSONObject(0).getJSONArray("chambers").getJSONObject(0).getJSONArray("battles").getJSONObject(0);
        check(abyss.getLong("startAt") == 1793491200000L && battle.getLong("at") == 1793491300000L, "Abyss server seconds normalize to milliseconds");
        check(abyss.getString("season").equals("42") && abyss.getInt("stars") == 33, "Abyss schedule and stars preserved");
        check(!abyss.has("wins") && !abyss.has("bestFloor"), "Absent Abyss statistics remain unknown");
        check(battle.getJSONArray("characters").length() == 1 && !battle.toString().contains("SECRET"), "Battle teams omit placeholders and remote image data");
        reject(() -> ChronicleProtocol.abyss(json("{\"is_unlock\":\"true\"}")), "Unlock state must be a literal boolean");
        reject(() -> ChronicleProtocol.abyss(json("{\"total_star\":0}")), "Missing unlock capability is not inferred");
        reject(() -> ChronicleProtocol.abyss(json("{\"is_unlock\":true,\"start_time\":1793491200000}")), "Milliseconds are not accidentally multiplied as seconds");

        JSONObject theater = ChronicleProtocol.theater(json("{\"is_unlock\":true,\"data\":[{\"schedule\":{\"schedule_id\":3,\"start_time\":1793491200},\"has_data\":false,\"has_detail_data\":false,\"stat\":{\"medal_num\":0},\"detail\":{\"rounds_data\":[{}]}},{\"schedule\":{\"schedule_id\":2},\"has_data\":true,\"has_detail_data\":true,\"stat\":{\"difficulty_id\":4,\"max_round_id\":10,\"medal_num\":8},\"detail\":{\"rounds_data\":[{\"round_id\":1,\"finish_time\":1793491200,\"is_get_medal\":false,\"avatars\":[{\"id\":10000022,\"level\":80,\"avatar_type\":2}]}]}}],\"tarot_card_state\":{\"curr_num\":0,\"total_num\":10}}"));
        JSONObject noTheater = theater.getJSONArray("periods").getJSONObject(0), playedTheater = theater.getJSONArray("periods").getJSONObject(1);
        check(!noTheater.getBoolean("hasData") && !noTheater.has("stats") && !noTheater.has("acts"), "Theater no-data flags suppress placeholder stats and acts");
        check(playedTheater.getJSONObject("stats").getInt("maxAct") == 10 && playedTheater.getJSONArray("acts").length() == 1, "Theater summary and detailed acts normalized");
        check(!playedTheater.getJSONObject("stats").has("lunarArcanaCompleted") && !playedTheater.getJSONArray("acts").getJSONObject(0).has("arcana"), "Missing newer Theater fields stay unknown");
        check(!playedTheater.getJSONArray("acts").getJSONObject(0).getBoolean("medal") && theater.getJSONObject("arcana").getInt("unlocked") == 0, "Explicit false medal and zero arcana progress retained");
        reject(() -> ChronicleProtocol.theater(json("{\"is_unlock\":true,\"data\":[{\"has_data\":1}]}")), "Theater data capability cannot be numeric truthiness");
        JSONObject noDetails = ChronicleProtocol.theater(json("{\"is_unlock\":true,\"data\":[{\"has_data\":true,\"stat\":{\"medal_num\":1},\"detail\":{\"rounds_data\":[{}]}}]}"));
        check(!noDetails.getJSONArray("periods").getJSONObject(0).has("acts"), "Detailed access is not assumed from a summary");

        JSONObject onslaught = ChronicleProtocol.onslaught(json("{\"data\":[{\"schedule\":{\"is_valid\":false},\"single\":{\"has_data\":true}},{\"schedule\":{\"is_valid\":true,\"schedule_id\":4,\"name\":\"Season\",\"start_time\":1793491200},\"single\":{\"has_data\":true,\"best\":{\"difficulty\":6,\"second\":99},\"challenge\":[{\"name\":\"Challenge\",\"second\":30,\"teams\":[{\"avatar_id\":10000022,\"rank\":2,\"level\":90}],\"monster\":{\"monster_id\":1,\"name\":\"Enemy\",\"level\":110}}]},\"mp\":{\"has_data\":false,\"best\":{\"difficulty\":0,\"second\":0}}}]}"));
        check(onslaught.getJSONArray("periods").length() == 1, "Invalid Stygian periods filtered");
        JSONObject stygian = onslaught.getJSONArray("periods").getJSONObject(0);
        check(stygian.getJSONObject("single").getInt("bestSeconds") == 99 && stygian.getJSONObject("single").getInt("bestDifficulty") == 6, "Solo best clear keeps returned difficulty and time");
        check(!stygian.getJSONObject("coop").getBoolean("hasData") && !stygian.getJSONObject("coop").has("bestSeconds"), "Co-op no-data is separate from a zero-second clear");
        check(stygian.getJSONObject("single").getJSONArray("challenges").getJSONObject(0).getJSONObject("enemy").getInt("level") == 110, "Enemy levels are not limited to character caps");
        check(stygian.getJSONObject("single").getJSONArray("challenges").getJSONObject(0).getJSONArray("characters").getJSONObject(0).getInt("constellation") == 2, "Stygian team constellation retained");
        reject(() -> ChronicleProtocol.onslaught(json("{\"data\":[{\"schedule\":{\"schedule_id\":1}}]}")), "Period validity must be explicitly returned");
        reject(() -> ChronicleProtocol.onslaught(json("{\"data\":[{\"schedule\":{\"is_valid\":true},\"single\":{\"has_data\":true,\"best\":{\"second\":-1}}}]}")), "Negative challenge durations rejected");

        JSONObject tcg = ChronicleProtocol.tcg(json("{\"avatar_card_num_gained\":10,\"action_card_num_gained\":0,\"avatar_card_num_total\":40,\"level\":10,\"covers\":[{\"id\":1,\"image\":\"SECRET\"}]}"));
        check(tcg.getInt("characterCards") == 10 && tcg.getInt("actionCards") == 0, "TCG collection values retain actual zeros");
        check(!tcg.has("totalActionCards") && !tcg.toString().contains("SECRET"), "TCG missing totals and remote covers are not invented");
        reject(() -> ChronicleProtocol.tcg(new JSONObject()), "Empty TCG response is not successful zero progress");
        reject(() -> ChronicleProtocol.tcg(json("{\"level\":1.5}")), "Fractional TCG count rejected");

        JSONObject diaryRaw = json("{\"uid\":812345678,\"region\":\"os_asia\",\"data_month\":11,\"optional_month\":[11,10,9],\"month_data\":{\"current_primogems\":4800,\"current_mora\":1000000,\"last_primogems\":5000,\"primogem_rate\":-4,\"group_by\":[{\"action_id\":1,\"action\":\"Quests\",\"num\":1200,\"percent\":25}]},\"day_data\":{\"current_primogems\":0},\"cookie\":\"SECRET\"}");
        JSONObject diary = ChronicleProtocol.diary(diaryRaw, role(), 11);
        check(diary.getJSONObject("income").getInt("primogems") == 4800 && diary.getJSONObject("income").getInt("primogemChangePercent") == -4, "Diary income and negative growth retained");
        check(!diary.has("wallet") && diary.getString("scope").contains("not your current wallet"), "Diary explicitly describes income rather than currency holdings");
        check(!diary.has("uid") && !diary.has("region") && !diary.toString().contains("SECRET"), "Diary verifies identity without passing account credentials to UI");
        check(diary.getJSONObject("dailyIncome").getInt("primogems") == 0 && !diary.getJSONObject("dailyIncome").has("mora"), "Diary zero versus unknown daily income retained");
        check(diary.getJSONArray("availableMonths").getInt(1) == 10 && diary.getJSONArray("categories").getJSONObject(0).getInt("percent") == 25, "Advertised diary months and categories retained");
        reject(() -> ChronicleProtocol.diary(diaryRaw, json("{\"uid\":\"812345679\",\"region\":\"os_asia\"}"), 11), "Cross-UID diary data rejected");
        reject(() -> ChronicleProtocol.diary(diaryRaw, json("{\"uid\":\"812345678\",\"region\":\"os_euro\"}"), 11), "Cross-server diary data rejected");
        reject(() -> ChronicleProtocol.diary(diaryRaw, role(), 10), "Different returned diary month rejected");
        reject(() -> ChronicleProtocol.diary(diaryRaw, role(), 13), "Unsupported month rejected");
        JSONObject duplicateMonths = json(diaryRaw.toString()).put("optional_month", new JSONArray().put(11).put(11));
        reject(() -> ChronicleProtocol.diary(duplicateMonths, role(), 11), "Duplicate advertised diary months rejected");
        JSONObject negativeIncome = json(diaryRaw.toString()); negativeIncome.getJSONObject("month_data").put("current_primogems", -1);
        reject(() -> ChronicleProtocol.diary(negativeIncome, role(), 11), "Negative absolute income rejected");

        JSONObject calendar = ChronicleProtocol.calendar(json("{\"avatar_card_pool_list\":[{\"pool_id\":1,\"pool_name\":\"Example wish\",\"pool_status\":1,\"start_timestamp\":\"1793491200\",\"end_timestamp\":1794096000,\"avatars\":[{\"id\":10000022,\"name\":\"Venti\",\"rarity\":5}],\"jump_url\":\"https://untrusted.example\"}],\"weapon_card_pool_list\":[{\"pool_id\":2,\"weapon\":[{\"id\":15501,\"name\":\"Bow\",\"rarity\":5}]}],\"mixed_card_pool_list\":[],\"act_list\":[{\"id\":3,\"name\":\"Example event\",\"desc\":\"Line one\\nLine two <b>text</b>\",\"start_timestamp\":1793491200,\"is_finished\":false,\"reward_list\":[{\"item_id\":201,\"name\":\"Primogem\",\"num\":60,\"icon\":\"SECRET\"}]}],\"fixed_act_list\":[{\"id\":3,\"name\":\"Same event\"}]}"));
        check(calendar.getJSONArray("banners").length() == 2 && calendar.getJSONArray("banners").getJSONObject(1).getString("kind").equals("weapon"), "Calendar banner families remain distinct");
        check(calendar.getJSONArray("banners").getJSONObject(0).getLong("startAt") == 1793491200000L, "Calendar strict digit-string seconds normalize to milliseconds");
        check(calendar.getJSONArray("events").length() == 1, "Repeated fixed calendar event deduplicated by id");
        JSONObject event = calendar.getJSONArray("events").getJSONObject(0);
        check(!event.getBoolean("finished") && event.getJSONArray("rewards").getJSONObject(0).getInt("count") == 60, "Calendar completion and rewards retained");
        check(event.getString("description").equals("Line one Line two <b>text</b>"), "Descriptions are bounded text, with no invented HTML interpretation");
        check(!calendar.toString().contains("https://") && !calendar.toString().contains("SECRET"), "Calendar strips provider URLs and arbitrary fields");
        check(ChronicleProtocol.calendar(json("{\"act_list\":[]}")).getJSONArray("events").length() == 0, "Verified empty calendar remains empty");
        reject(() -> ChronicleProtocol.calendar(new JSONObject()), "Missing calendar collections are not successful empty data");
        reject(() -> ChronicleProtocol.calendar(json("{\"act_list\":[{\"id\":1,\"is_finished\":\"false\"}]}")), "Calendar completion is not coerced from a string");

        JSONObject news = ChronicleProtocol.news(json("{\"list\":[{\"list\":[{\"ann_id\":1,\"title\":\"Announcement\",\"subtitle\":\"Summary\",\"start_time\":\"2026-12-01 10:00:00\",\"content\":\"SECRET HTML BODY\",\"url\":\"https://untrusted.example\"}]}],\"pic_list\":[{\"type_list\":[{\"list\":[{\"ann_id\":1,\"title\":\"Duplicate\"},{\"ann_id\":2,\"title\":\"Second announcement\"}]}]}]}"));
        check(news.getJSONArray("items").length() == 2 && !news.getBoolean("truncated"), "Announcement list and picture sections aggregate without duplicates");
        JSONObject article = news.getJSONArray("items").getJSONObject(0);
        check(article.getString("startText").equals("2026-12-01 10:00:00") && !article.has("startAt"), "Announcement date text does not invent a timezone");
        check(!news.toString().contains("SECRET") && !article.has("url"), "Announcement body HTML and unknown links never enter native UI state");
        JSONArray manyNews = new JSONArray(), nextNews = new JSONArray();
        for (int i = 1; i <= 201; i++) (i <= 200 ? manyNews : nextNews).put(new JSONObject().put("ann_id", i).put("title", "Announcement"));
        JSONObject cappedNews = ChronicleProtocol.news(new JSONObject().put("list", new JSONArray().put(new JSONObject().put("list", manyNews)).put(new JSONObject().put("list", nextNews))));
        check(cappedNews.getJSONArray("items").length() == 200 && cappedNews.getBoolean("truncated"), "Large news result advertises its bounded truncation");
        reject(() -> ChronicleProtocol.news(json("{\"list\":[{\"list\":[{\"title\":\"No identity\"}]}]}")), "Announcement rows require a real id");

        check(ChronicleProtocol.webEvents(webEvent("https://act.hoyolab.com/example?lang=en-us")).getJSONArray("items").getJSONObject(0).has("url"), "Official HTTPS event links are retained");
        check(ChronicleProtocol.webEvents(webEvent("https://act.hoyoverse.com/example")).getJSONArray("items").getJSONObject(0).has("url"), "Official HoYoverse event links are retained");
        for (String url : new String[]{"http://act.hoyolab.com/event", "https://hoyolab.com.evil.example/event", "https://hoyolab.com@evil.example/", "https://evil.example@hoyolab.com/", "https://act.hoyolab.com:444/event", "javascript:alert(1)", "https://act.hoyolab.com/?authkey=SECRET", "https://act.hoyolab.com/?cookie_token=SECRET", "https://example.com/"})
            check(!ChronicleProtocol.webEvents(webEvent(url)).getJSONArray("items").getJSONObject(0).has("url"), "Unapproved or credential-bearing event URL omitted: " + url);
        JSONArray manyEvents = new JSONArray(); for (int i = 0; i < 16; i++) manyEvents.put(new JSONObject().put("id", i).put("name", "Event"));
        JSONObject firstPage = ChronicleProtocol.webEvents(new JSONObject().put("list", manyEvents));
        check(firstPage.getJSONArray("items").length() == 15 && firstPage.getBoolean("firstPageOnly") && firstPage.getInt("limit") == 15, "Community events honestly report first-page coverage");
        reject(() -> ChronicleProtocol.webEvents(json("{\"list\":false}")), "Malformed community list rejected");

        JSONObject signIn = ChronicleProtocol.checkIn(json("{\"is_sign\":false,\"total_sign_day\":0,\"claim_url\":\"SECRET\"}"), json("{\"awards\":[{\"name\":\"Reward\",\"cnt\":0,\"icon\":\"SECRET\"},{\"name\":\"Unknown count\"}]}"));
        check(!signIn.getBoolean("signedToday") && signIn.getInt("daysClaimed") == 0, "Explicit not-yet-checked-in and zero claims retained");
        check(signIn.getJSONArray("rewards").getJSONObject(0).getInt("count") == 0 && !signIn.getJSONArray("rewards").getJSONObject(1).has("count"), "Missing check-in reward counts stay unknown");
        check(signIn.getString("scope").contains("official page") && !signIn.toString().contains("SECRET") && !signIn.has("claim"), "Check-in is scoped to status, without a claim command or foreign URL");
        reject(() -> ChronicleProtocol.checkIn(json("{\"is_sign\":\"false\",\"total_sign_day\":0}"), null), "Check-in boolean must not be a string");
        reject(() -> ChronicleProtocol.checkIn(json("{\"is_sign\":false}"), null), "Missing claimed-day total is not assumed zero");

        JSONObject success = ChronicleProtocol.source("available", 12345, "Official reading.", overview);
        overview.getJSONObject("stats").put("achievements", 999);
        check(success.getJSONObject("data").getJSONObject("stats").getInt("achievements") == 42, "Successful snapshot owns a deep copy");
        JSONObject failure = ChronicleProtocol.retainedFailure(success, "blocked", "Verification is required.", 20000);
        check(failure.getLong("updatedAt") == 12345 && failure.getJSONObject("data").getJSONObject("stats").getInt("achievements") == 42, "Failure envelope preserves last successful data and timestamp");
        check(failure.getLong("attemptedAt") == 20000 && !failure.getBoolean("busy"), "Failed attempt records its own time and clears busy state");
        JSONObject initialFailure = ChronicleProtocol.retainedFailure(empty.getJSONObject("diary"), "error", "Unavailable.", 20000);
        check(initialFailure.isNull("data") && initialFailure.getLong("updatedAt") == 0, "Failed first request cannot masquerade as a successful observation");
        reject(() -> ChronicleProtocol.retainedFailure(success, "available", "Invalid failure state.", 20000), "Failure transition cannot claim a fresh successful source");
        JSONObject saved = new JSONObject().put("overview", failure.put("busy", true).put("attemptedAt", 20000)).put("foreignSource", new JSONObject().put("url", "SECRET"));
        JSONObject restored = ChronicleProtocol.restore(saved);
        check(restored.getJSONObject("overview").getString("status").equals("blocked") && restored.getJSONObject("overview").getLong("updatedAt") == 12345, "Encrypted source status and observation time restore unchanged");
        check(!restored.getJSONObject("overview").getBoolean("busy") && restored.getJSONObject("overview").getLong("attemptedAt") == 20000, "Restored source cannot remain stuck busy; attempt throttle is retained");
        check(!restored.has("foreignSource") && restored.getJSONObject("diary").isNull("data"), "Unknown cached sources ignored and unfetched sources remain empty");
        reject(() -> ChronicleProtocol.source("success", 1, "Unrecognized status.", null), "Unsupported source status rejected");
        reject(() -> ChronicleProtocol.restore(json("{\"overview\":{\"status\":\"available\",\"updatedAt\":1,\"message\":\"ok\",\"data\":[]}}")), "Corrupt cached source object type rejected");
        reject(() -> ChronicleProtocol.source("available", 1, "Large snapshot.", new JSONObject().put("text", "x".repeat(160001))), "Oversized source snapshot rejected");
        reject(() -> ChronicleProtocol.source("available", 1, "Multibyte snapshot.", new JSONObject().put("text", "界".repeat(55000))), "Source limit counts UTF-8 bytes, not Java characters");
        JSONObject largeCache = ChronicleProtocol.empty(), multibyteData = new JSONObject().put("text", "界".repeat(50000));
        for (String key : ChronicleProtocol.SOURCES) largeCache.put(key, ChronicleProtocol.source("available", 1, "Reading.", multibyteData));
        check(largeCache.toString().getBytes(StandardCharsets.UTF_8).length < ChronicleProtocol.MAX_CACHE_BYTES
            && ChronicleProtocol.restore(largeCache).length() == 11, "All bounded multibyte source snapshots fit the aggregate cache budget");
        reject(() -> ChronicleProtocol.restore(new JSONObject().put("unknown", "界".repeat(600001))), "Cache restore rejects oversized UTF-8 input before processing fields");
        reject(() -> ChronicleProtocol.overview(new JSONObject().put("stats", new JSONObject().put("spiral_abyss", "x".repeat(181)))), "Overlong provider labels rejected");
        reject(() -> ChronicleProtocol.calendar(new JSONObject().put("act_list", new JSONArray().put(new JSONObject().put("id", 1).put("desc", "bad\u0000text")))), "Control characters cannot cross the text boundary");
        System.out.println("PASS: " + checks + " chronicle protocol assertions. Synthetic fixtures; no live account, claim or network call.");
    }
}
