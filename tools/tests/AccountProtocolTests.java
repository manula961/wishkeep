package com.wishkeep.app;

import org.json.JSONArray;
import org.json.JSONObject;

/** Synthetic security, identity, missing-data and account-calculation boundaries. No network/account. */
public final class AccountProtocolTests {
    private static int checks;
    private interface Checked { void run() throws Exception; }
    private static void check(boolean value, String message) { checks++; if (!value) throw new AssertionError(message); }
    private static void reject(Checked action, String message) throws Exception {
        boolean failed = false; try { action.run(); } catch (Exception expected) { failed = true; }
        check(failed, message);
    }
    private static JSONObject json(String value) throws Exception { return new JSONObject(value); }
    public static void main(String[] args) throws Exception {
        check(AccountProtocol.intervalElapsed(1000, 0, 900000), "No previous attempt is immediately due");
        check(!AccountProtocol.intervalElapsed(1000999, 1000000, 1000), "Cooldown remains active just before its boundary");
        check(AccountProtocol.intervalElapsed(1001000, 1000000, 1000), "Cooldown expires at its exact boundary");
        check(AccountProtocol.intervalElapsed(1000, 1000000, 900000), "Clock rollback expires a saved refresh timestamp");
        check(AccountProtocol.intervalElapsed(1000, 1000000, 5000), "Clock rollback releases manual plan cooldown");
        check(AccountProtocol.intervalElapsed(Long.MAX_VALUE, 1, 900000), "Long elapsed interval does not overflow");
        check(!AccountProtocol.intervalElapsed(Long.MAX_VALUE, Long.MAX_VALUE - 1, 1000), "Recent far-future reading keeps normal cooldown");
        reject(() -> AccountProtocol.intervalElapsed(1000, 1, 0), "Invalid interval rejected");
        String session = "ltuid_v2=12345; ltoken_v2=v2_token-abc+=; ltmid_v2=mid; account_id_v2=12345; account_mid_v2=mid; cookie_token_v2=ct_abc-123";
        String filtered = AccountProtocol.cookies(session + "; login_ticket=SHOULD_NOT_KEEP; tracking=analytics");
        check(filtered.contains("ltoken_v2=v2_token-abc+="), "Cookie punctuation must survive");
        check(!filtered.contains("login_ticket") && !filtered.contains("tracking"), "Unrelated cookies discarded");
        check(AccountProtocol.hasWishAccess(filtered), "Complete wish-cookie capability");
        check(!AccountProtocol.hasWishAccess("ltuid_v2=123; ltoken_v2=abc"), "Chronicle token is not wish access");
        check(AccountProtocol.wishCookies(filtered).equals("cookie_token_v2=ct_abc-123; account_id_v2=12345; account_mid_v2=mid"), "Wish host receives only required cookies");
        reject(() -> AccountProtocol.cookies("ltuid_v2=1; account_id_v2=2; ltoken_v2=secret"), "Reject mixed account IDs");
        reject(() -> AccountProtocol.cookies("ltuid=111; ltoken=A; account_id_v2=222; account_mid_v2=B; cookie_token_v2=C"), "Reject mixed legacy and v2 account identities");
        check(AccountProtocol.cookies("ltuid=111; ltoken=A; account_id_v2=111; account_mid_v2=B; cookie_token_v2=C").contains("ltoken=A"), "Matching credential generations remain usable");
        reject(() -> AccountProtocol.cookies("ltuid_v2=1; ltoken_v2=x; ltmid_v2=one; account_mid_v2=two"), "Reject mixed account mids");
        reject(() -> AccountProtocol.cookies("ltuid_v2=1; ltoken_v2=x; ltoken_v2=y"), "Reject duplicate differing tokens");
        reject(() -> AccountProtocol.cookies("ltuid_v2=1; ltoken_v2=x\r\nX-Evil: yes"), "No header injection");
        reject(() -> AccountProtocol.cookies("ltuid_v2=abc; ltoken_v2=secret"), "Numeric identity required");
        reject(() -> AccountProtocol.cookies("uid=800000001; token=not-a-session"), "Unknown credential format rejected");
        reject(() -> AccountProtocol.cookies("ltuid_v2=1; ltoken_v2=\"quoted\""), "Quoted token ambiguity rejected");
        check(AccountProtocol.cookies("ltuid=123; ltoken=old-token").contains("ltoken=old-token"), "Recognized legacy cookie pair");
        check(AccountProtocol.cookies("account_id_v2=1; account_mid_v2=mid; cookie_token_v2=abc").contains("cookie_token_v2"), "Wish-only official credential accepted for validation");

        JSONObject roleData = json("{\"list\":[{\"game_biz\":\"hk4e_global\",\"game_uid\":\"812345678\",\"region\":\"os_asia\",\"nickname\":\"Example\",\"level\":60,\"cookie\":\"SECRET\"},{\"game_biz\":\"hkrpg_global\",\"game_uid\":\"123456789\",\"region\":\"prod_official_asia\"},{\"game_biz\":\"hk4e_cn\",\"game_uid\":\"100000000\",\"region\":\"cn_gf01\"}]}");
        JSONArray roles = AccountProtocol.roles(roleData);
        check(roles.length() == 1, "Only supported Global Genshin roles");
        check(!roles.toString().contains("SECRET"), "Role metadata allowlist");
        check(AccountProtocol.findRole(roles, "812345678", "os_asia").getInt("level") == 60, "Valid owned role selected");
        reject(() -> AccountProtocol.findRole(roles, "812345679", "os_asia"), "Cannot select an arbitrary UID");
        reject(() -> AccountProtocol.findRole(roles, "812345678", "os_euro"), "Cannot change returned server");
        AccountProtocol.checkArchive("812345678", "812345678"); check(true, "Matching archive identity accepted");
        AccountProtocol.checkArchive("", "812345678"); check(true, "Empty archive may link authenticated role");
        reject(() -> AccountProtocol.checkArchive("812345678", "812345679"), "Existing archive blocks another UID");
        reject(() -> AccountProtocol.uid("812345678&cookie=secret"), "UID cannot carry parameters");
        reject(() -> AccountProtocol.number(Double.NaN, 0, 100), "NaN rejected");
        reject(() -> AccountProtocol.number(1.25, 0, 100), "Fractional counts rejected");
        reject(() -> AccountProtocol.number("999999999999999999999", 0, 100), "Overflow rejected");

        JSONObject note = json("{\"current_resin\":146,\"max_resin\":200,\"resin_recovery_time\":\"25920\",\"finished_task_num\":2,\"total_task_num\":4,\"is_extra_task_reward_received\":false,\"expeditions\":[{\"status\":\"Ongoing\",\"remained_time\":\"1200\",\"avatar_side_icon\":\"https://untrusted.example/secret\"}],\"secret\":\"PRIVATE\"}");
        JSONObject notes = AccountProtocol.notes(note, 1000000);
        check(notes.getJSONObject("resin").getInt("current") == 146, "Actual resin normalized");
        check(notes.getJSONObject("resin").getLong("fullAt") == 26920000L, "Recovery deadline from returned seconds");
        check(notes.getJSONObject("resin").getLong("observedAt") == 1000000L, "Observation timestamp explicit");
        check(!notes.has("realmCurrency"), "Missing realm currency remains absent");
        check(!notes.has("wallet") && !notes.has("primogems"), "No invented currency balances");
        check(!notes.toString().contains("PRIVATE") && !notes.toString().contains("https://"), "Notes omit arbitrary fields and remote icon URLs");
        check(notes.getJSONArray("expeditions").getJSONObject(0).getLong("finishedAt") == 2200000L, "Expedition timer preserved");
        note.put("current_resin", 250); check(AccountProtocol.notes(note, 1).getJSONObject("resin").getInt("current") == 250, "Above-cap actual resin is not clamped");
        note.remove("current_resin"); reject(() -> AccountProtocol.notes(note, 1), "Missing resin is not zero");

        JSONObject roster = json("{\"list\":[{\"base\":{\"id\":10000022,\"name\":\"Venti\",\"level\":80,\"rarity\":5,\"element\":\"Anemo\",\"fetter\":10,\"actived_constellation_num\":0},\"weapon\":{\"id\":15501,\"name\":\"Example bow\",\"level\":80,\"rarity\":5,\"affix_level\":1,\"promote_level\":6},\"skills\":[{\"skill_id\":1,\"name\":\"Burst\",\"level\":13,\"skill_type\":3}],\"relics\":[{\"id\":1,\"name\":\"Example artifact\",\"rarity\":5,\"level\":20,\"pos\":1}],\"raw_token\":\"SECRET\"}]}");
        JSONObject character = AccountProtocol.characters(roster).getJSONObject(0);
        check(character.getString("id").equals("10000022") && character.getInt("level") == 80, "Nested chronicle base flattened");
        check(character.getJSONObject("weapon").getInt("ascension") == 6, "Explicit weapon ascension retained");
        check(!character.has("ascension") && !character.has("currentExp"), "Missing character ascension/EXP not inferred");
        check(character.getJSONArray("artifacts").getJSONObject(0).getInt("level") == 20, "HoYoLAB artifact level retained without Enka decrement");
        check(!character.getJSONArray("talents").getJSONObject(0).getBoolean("baseLevelKnown"), "Boosted chronicle talent is not labeled invested level");
        check(!character.toString().contains("SECRET"), "Character field allowlist");

        JSONArray calc = AccountProtocol.calculatorCharacters(new JSONArray("[{\"id\":10000022,\"name\":\"Venti\",\"level_current\":80,\"avatar_level\":5,\"promote_level\":6,\"max_level\":90,\"element_attr_id\":2,\"secret\":\"DROP\"}]"));
        check(calc.getJSONObject(0).getInt("ascension") == 6 && !calc.toString().contains("DROP"), "Calculator investment fields explicit and filtered");
        JSONObject enriched = AccountProtocol.enrichCharacters(new JSONArray().put(character), calc, 12345).getJSONObject(0);
        check(enriched.getInt("ascension") == 6 && enriched.getJSONObject("weapon").getInt("level") == 80, "Calculator fields enrich owned equipment");
        check(enriched.getLong("calculatorObservedAt") == 12345, "Enrichment has source timestamp");
        JSONObject input = AccountProtocol.planInput("{\"requestKey\":\"plan-1\",\"kind\":\"character\",\"avatarId\":\"10000022\",\"toLevel\":90,\"currentLevel\":1,\"uid\":\"999999999\",\"cookies\":\"SECRET\"}");
        check(!input.has("uid") && !input.has("cookies") && !input.has("currentLevel"), "UI cannot replace account identity or starting levels");
        JSONObject item = AccountProtocol.planItem(input, calc, null);
        check(item.getInt("avatar_level_current") == 80 && item.getInt("avatar_level_target") == 90, "Plan starts from server account level");
        check(item.getInt("avatar_promote_level") == 6 && item.getBoolean("from_user_sync"), "Plan uses explicit synced ascension");
        reject(() -> AccountProtocol.planInput("{\"requestKey\":\"x\",\"kind\":\"character\",\"avatarId\":\"1\",\"toLevel\":100}"), "Unverified 100-level account API target blocked");
        reject(() -> AccountProtocol.planItem(AccountProtocol.planInput("{\"requestKey\":\"x\",\"kind\":\"character\",\"avatarId\":\"2\",\"toLevel\":90}"), calc, null), "Unowned character target rejected");
        JSONArray missingAscension = new JSONArray(calc.toString()); missingAscension.getJSONObject(0).remove("ascension");
        reject(() -> AccountProtocol.planItem(input, missingAscension, null), "No guessing ascension at a cap");
        JSONObject weaponInput = AccountProtocol.planInput("{\"requestKey\":\"w\",\"kind\":\"weapon\",\"avatarId\":\"10000022\",\"weaponId\":\"15501\",\"toLevel\":90}");
        JSONObject detail = json("{\"weapon\":{\"id\":15501,\"level_current\":80,\"max_level\":90},\"skill_list\":[{\"group_id\":2239,\"level_current\":8,\"max_level\":10}]} ");
        check(AccountProtocol.planItem(weaponInput, calc, detail).getJSONObject("weapon").getInt("level_current") == 80, "Equipped weapon source level");
        detail.getJSONObject("weapon").put("id", 15502); reject(() -> AccountProtocol.planItem(weaponInput, calc, detail), "Changed equipped weapon cannot reuse stale selection");
        JSONObject talent = AccountProtocol.planInput("{\"requestKey\":\"t\",\"kind\":\"talent\",\"avatarId\":\"10000022\",\"talentId\":\"2239\",\"toLevel\":10}");
        check(AccountProtocol.planItem(talent, calc, detail).getJSONArray("skill_list").getJSONObject(0).getInt("level_current") == 8, "Talent uses explicit calculator invested level");
        JSONObject explicitDetail = AccountProtocol.characterDetail(detail, "10000022", 5000);
        check(explicitDetail.getJSONArray("talents").getJSONObject(0).getString("id").equals("2239"), "Detail exposes actual calculator talent group ID");
        check(explicitDetail.getJSONArray("talents").getJSONObject(0).getBoolean("baseLevelKnown") && !explicitDetail.getJSONArray("talents").getJSONObject(0).has("name"), "Detail does not invent absent talent names");
        check(explicitDetail.getJSONObject("weapon").getInt("level") == 80 && !explicitDetail.getJSONObject("weapon").has("ascension"), "Detail keeps explicit weapon level without invented ascension");

        JSONObject result = AccountProtocol.planResult(json("{\"has_user_info\":true,\"overall_consume\":[{\"id\":202,\"name\":\"Mora\",\"num\":1000,\"lack_num\":0},{\"id\":100023,\"name\":\"Cecilia\",\"num\":60,\"lack_num\":20}],\"cookie\":\"SECRET\"}"), input, 123);
        JSONObject enough = result.getJSONArray("materials").getJSONObject(0), shortfall = result.getJSONArray("materials").getJSONObject(1);
        check(enough.getLong("creditedTowardPlan") == 1000 && !enough.has("ownedExact") && !enough.has("ownedAtLeast"), "Sufficient plan credit is not an exact inventory claim");
        check(shortfall.getInt("missing") == 20 && shortfall.getInt("creditedTowardPlan") == 40 && !shortfall.has("ownedExact"), "Positive shortage retains plan credit without claiming a bag stack");
        check(!result.toString().contains("SECRET") && result.getString("requestKey").equals("plan-1"), "Calculation response scoped to requested plan");
        reject(() -> AccountProtocol.planResult(json("{\"has_user_info\":true,\"overall_consume\":[{\"id\":202,\"name\":\"Mora\",\"num\":1000}]}"), input, 1), "Missing shortage field never becomes zero");
        reject(() -> AccountProtocol.planResult(json("{\"has_user_info\":true,\"overall_consume\":[{\"id\":202,\"name\":\"Mora\",\"num\":10,\"lack_num\":11}]}"), input, 1), "Impossible shortage rejected");
        JSONObject noInventory = json("{\"has_user_info\":false,\"overall_consume\":[{\"id\":202,\"name\":\"Mora\",\"num\":1000,\"lack_num\":0}]}");
        try { AccountProtocol.planResult(noInventory, input, 1); throw new AssertionError("Unverified account materials accepted"); }
        catch (AccountProtocol.Problem unavailable) { check(unavailable.status.equals("unavailable"), "No account data is explicitly unavailable rather than Enough"); }
        noInventory.remove("has_user_info");
        reject(() -> AccountProtocol.planResult(noInventory, input, 1), "Missing account material capability never implies success");
        noInventory.put("has_user_info", "true");
        reject(() -> AccountProtocol.planResult(noInventory, input, 1), "Inventory capability requires a boolean");
        try { AccountProtocol.response(json("{\"retcode\":10001,\"message\":\"authkey=SECRET https://private\",\"data\":{}}")); throw new AssertionError(); }
        catch (AccountProtocol.Problem problem) { check(problem.status.equals("expired") && !problem.getMessage().contains("SECRET"), "Credential error sanitized"); }
        try { AccountProtocol.response(json("{\"retcode\":1034,\"message\":\"private challenge details\",\"data\":{}}")); throw new AssertionError(); }
        catch (AccountProtocol.Problem problem) { check(problem.status.equals("blocked") && problem.getMessage().contains("verification"), "Challenge reported without bypass"); }
        try { AccountProtocol.response(json("{\"retcode\":-502002,\"data\":{}}")); throw new AssertionError(); }
        catch (AccountProtocol.Problem problem) { check(problem.status.equals("blocked"), "Permission not silently enabled"); }
        check(AccountProtocol.response(json("{\"retcode\":0,\"data\":{\"ok\":true}}" )).getBoolean("ok"), "Successful envelope parsed");
        String url = AccountProtocol.wishUrl(json("{\"authkey\":\"token%2Bwith%3Dsign\"}"), roles.getJSONObject(0));
        check(url.startsWith("https://public-operation-hk4e-sg.hoyoverse.com/gacha_info/api/getGachaLog?") && url.contains("token%2Bwith%3Dsign"), "Wish credential stays on fixed official host and encoded once");
        check(AccountProtocol.fingerprint("example").equals("50d858e0985ecc7f60418aaf0cc5ab587f42c2570a884095a9e8ccacd0f6545c"), "Stable private ownership fingerprint");
        check(AccountProtocol.ds(1700000000L, "AbCdEf").startsWith("1700000000,AbCdEf,"), "Primary Global DS format");
        reject(() -> AccountProtocol.ds(1, "a,b,c"), "DS nonce cannot inject header structure");
        System.out.println("PASS: " + checks + " account protocol assertions. Synthetic fixtures; no live account or network call.");
    }
}
