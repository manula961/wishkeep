package com.wishkeep.app;

import org.json.JSONArray;
import org.json.JSONObject;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Hermetic regression tests: all accounts, records and credentials below are synthetic. */
public final class CoreTests {
    static int assertions;
    static void check(boolean condition, String label) {
        assertions++;
        if (!condition) throw new AssertionError(label);
    }
    interface Checked { void run() throws Exception; }
    static void rejects(Checked operation, String label) throws Exception {
        assertions++;
        try { operation.run(); } catch (Exception expected) { return; }
        throw new AssertionError("Expected rejection: " + label);
    }
    static WishRecord wish(String id, String type, int rank) {
        return new WishRecord("800000001", id, "Synthetic test item " + rank,
                "10000001", "Character", type, "2026-01-01 12:34:56", rank, "en-us");
    }
    static JSONObject row(String id, String type, int rank) throws Exception {
        return new JSONObject().put("uid", "800000001").put("id", id)
                .put("name", "Synthetic test item").put("item_id", "")
                .put("item_type", "Character").put("gacha_type", type)
                .put("uigf_gacha_type", WishRecord.poolFor(type))
                .put("rank_type", Integer.toString(rank)).put("time", "2026-01-01 12:34:56");
    }
    static JSONObject response(JSONArray list) throws Exception {
        return new JSONObject().put("retcode", 0).put("data", new JSONObject()
                .put("region", "os_asia").put("list", list));
    }
    static Map<String,String> params(String url) throws Exception {
        Map<String,String> query = new HashMap<>();
        for (String pair : new URI(url).getRawQuery().split("&")) {
            String[] parts = pair.split("=",2);
            query.put(URLDecoder.decode(parts[0],"UTF-8"), URLDecoder.decode(parts[1],"UTF-8"));
        }
        return query;
    }
    static PityCalculator.Banner banner(List<PityCalculator.Banner> list, String type) {
        for (PityCalculator.Banner value : list) if (value.key.equals(type)) return value;
        throw new AssertionError("Missing banner " + type);
    }
    static final String VALID = "https://gs.hoyoverse.com/genshin/event/e20190909gacha-v3/index.html?authkey=AAAAAAAAAAAAAAAAAAAAAAAAAB%2BC%2F%3D&region=os_asia&lang=en&auth_appid=webview_gacha#/log";

    static void credentialCommitFailures() throws Exception {
        String[] credential = {"previous-credential"};
        int[] merges = {0}, restores = {0};
        Exception diskFailure = new Exception("Synthetic archive failure");
        try {
            WishRepository.commitReplacement(() -> credential[0] = "replacement-credential", () -> { throw diskFailure; },
                    () -> { credential[0] = "previous-credential"; restores[0]++; });
            throw new AssertionError("Archive failure must not report success");
        } catch (Exception failure) { check(failure == diskFailure, "Successful credential compensation preserves the archive failure"); }
        check(credential[0].equals("previous-credential") && restores[0] == 1,
                "Failed archive merge restores the previous saved wish credential");
        credential[0] = null;
        rejects(() -> WishRepository.commitReplacement(() -> credential[0] = "first-credential", () -> { throw diskFailure; },
                () -> credential[0] = null), "Failed first archive merge is reported");
        check(credential[0] == null, "Failed first connection removes its uncommitted credential");
        rejects(() -> WishRepository.commitReplacement(() -> { throw diskFailure; }, () -> merges[0]++, () -> restores[0]++),
                "Rejected credential save does not attempt archive commit");
        check(merges[0] == 0 && restores[0] == 1, "Failed credential save neither merges nor runs an unnecessary restoration");
        WishRepository.commitReplacement(() -> credential[0] = "accepted-credential", () -> merges[0]++, () -> restores[0]++);
        check(credential[0].equals("accepted-credential") && merges[0] == 1 && restores[0] == 1,
                "Successful replacement commits the archive once and keeps its new credential");
        try {
            WishRepository.commitReplacement(() -> credential[0] = "unrestored-credential", () -> { throw diskFailure; },
                    () -> { throw new Exception("Synthetic restoration failure"); });
            throw new AssertionError("Failed compensation must not report success");
        } catch (WishRepository.ConnectionRollbackFailure failure) {
            check(!failure.getMessage().contains("unrestored-credential"), "Failed compensation is explicit without disclosing credentials");
        }
        boolean[] automatic = {true}, archiveExists = {true};
        rejects(() -> WishRepository.eraseAfterPause(() -> { throw diskFailure; }, () -> archiveExists[0] = false),
                "An unsaved automatic-import pause aborts erasure");
        check(automatic[0] && archiveExists[0], "A failed pause cannot remove the archive or its previous setting");
        rejects(() -> WishRepository.eraseAfterPause(() -> automatic[0] = false, () -> { throw diskFailure; }),
                "An erase storage failure remains visible after the saved pause");
        check(!automatic[0] && archiveExists[0], "A later erase failure cannot reenable automatic imports");
        WishRepository.eraseAfterPause(() -> automatic[0] = false, () -> archiveExists[0] = false);
        check(!automatic[0] && !archiveExists[0], "Completed erasure keeps automatic importing paused");
    }

    public static void main(String[] args) throws Exception {
        credentialCommitFailures();
        HistoryLink link = HistoryLink.parse(VALID);
        check(link.timezone() == 8, "Asia server time zone");
        check(link.requestUrl("301",1,"0").startsWith("https://public-operation-hk4e-sg.hoyoverse.com/gacha_info/api/getGachaLog?"), "fixed API host");
        check(params(link.requestUrl("301",2,"123")).get("authkey").equals("AAAAAAAAAAAAAAAAAAAAAAAAAB+C/="), "authkey plus not corrupted or double encoded");
        check(params(link.requestUrl("301",2,"123")).get("end_id").equals("123"), "end cursor");
        check(params(link.requestUrl("301",2,"123")).get("size").equals("20"), "page size");
        check(HistoryLink.parse(link.canonicalSecret()).canonicalSecret().equals(link.canonicalSecret()), "encrypted canonical URL roundtrip");
        rejects(() -> HistoryLink.parse(VALID.replace("https://", "http://")), "cleartext");
        rejects(() -> HistoryLink.parse(VALID.replace("gs.hoyoverse.com", "gs.hoyoverse.com.attacker.example")), "host suffix confusion");
        rejects(() -> HistoryLink.parse(VALID.replace("gs.hoyoverse.com", "evil@gs.hoyoverse.com")), "userinfo");
        rejects(() -> HistoryLink.parse(VALID.replace("gs.hoyoverse.com", "gs.hoyoverse.com:444")), "nonstandard port");
        rejects(() -> HistoryLink.parse(VALID.replace("#/log", "&authkey=BBBBBBBBBBBBBBBBBBBB#/log")), "duplicate authkey");
        rejects(() -> HistoryLink.parse(VALID.replace("webview_gacha", "webview_feedback")), "feedback key");
        rejects(() -> HistoryLink.parse(VALID.replace("os_asia", "cn_gf01")), "unsupported mainland region");
        rejects(() -> HistoryLink.parse(VALID.replace("e20190909gacha-v3", "login")), "nonhistory page");
        rejects(() -> HistoryLink.parse(VALID.replace("AB%2BC", "AB%0A%0AC")), "credential control characters");
        rejects(() -> HistoryLink.parse("800000001"), "UID cannot fetch wishes");
        check(HistoryLink.parse(VALID.replace("#/log", "").replace("?authkey=", "#/log?authkey=")).region.equals("os_asia"), "hash route query");

        List<WishRecord> records = Arrays.asList(wish("9007199254740991","301",5),
                wish("9007199254740992","400",3), wish("9007199254740993","301",4),
                wish("9007199254740994","400",3), wish("9007199254740995","302",5),
                wish("9007199254740996","500",3), wish("9007199254740997","777",4));
        List<PityCalculator.Banner> banners = PityCalculator.calculate(records);
        PityCalculator.Banner character = banner(banners,"301");
        check(character.total == 4, "event banners share one pool");
        check(character.pity5 == 3 && character.known5, "5-star counter across301/400");
        check(character.pity4 == 1 && character.known4, "4-star-or-higher counter");
        check(character.cap5 == 90 && banner(banners,"302").cap5 == 80, "known hard caps");
        check(banner(banners,"302").pity5 == 0, "fresh5 star resets count");
        check(banner(banners,"302").pity4 == 0, "5-star resets4-star-or-higher counter");
        check(banner(banners,"500").pity5 == 1 && !banner(banners,"500").known5, "no5 star anchor is lower bound");
        check(!banner(banners,"200").known5 && banner(banners,"200").pity5 == 0, "empty unknown history");
        check(banner(banners,"100").cap5 == 0, "beginner cap not invented");
        check(banner(banners,"777").cap5 == 0, "unknown banner separate without cap");
        check(WishRecord.compareIds("999", "1000") < 0, "numeric ID ordering different lengths");
        check(WishRecord.compareIds("9007199254740993", "9007199254740992") > 0, "ID precision above JavaScript safe range");
        rejects(() -> new WishRecord("800000001","1","name","1","Character","301","2026-02-30 12:00:00",5,"en"), "invalid calendar date");
        rejects(() -> wish("92233720368547758070","301",5), "oversized UIGF ID");

        String exported = UigfCodec.encode("800000001",8,"en",records,1234567890);
        JSONObject exportedRoot = new JSONObject(exported);
        check(exportedRoot.getJSONObject("info").getString("version").equals("v4.2"), "correct UIGF4 version key");
        check(exportedRoot.getJSONObject("info").getString("export_app_version").equals(BuildConfig.VERSION_NAME), "export identifies the installed app release");
        check(!exportedRoot.getJSONObject("info").has("uigf_version"), "legacy key not exported");
        JSONObject account = exportedRoot.getJSONArray("hk4e").getJSONObject(0);
        check(account.getString("lang").equals("en-us"), "standard language code");
        check(account.getJSONArray("list").length() == 6, "only schema-supported rows in hk4e");
        check(exportedRoot.getJSONObject("wishkeep_extension").getJSONArray("unknown_wishes").length() == 1, "unknown record preserved in extension");
        UigfCodec.ImportData imported = UigfCodec.decode(exported,"800000001");
        check(imported.records.size() == 7, "all rows roundtrip including unknown banner");
        check(imported.timezone == 8, "timezone retained");
        check(imported.records.get(0).id.equals("9007199254740991"), "ID retained as string");
        check(imported.records.get(0).time.equals("2026-01-01 12:34:56"), "server-local timestamp unchanged");
        check(!exported.contains("authkey"), "no credential in export");
        // A schema-valid partial backup can keep a reset anchor while omitting wishes
        // after it. Do not turn that anchor into a promise of exact pity or wallet gap.
        JSONObject partialBackup = new JSONObject(exported);
        partialBackup.remove("wishkeep_extension");
        partialBackup.getJSONArray("hk4e").getJSONObject(0).put("list", new JSONArray()
                .put(account.getJSONArray("list").getJSONObject(0))
                .put(account.getJSONArray("list").getJSONObject(3)));
        UigfCodec.ImportData partial = UigfCodec.decode(partialBackup.toString(), "800000001");
        PityCalculator.Banner partialBanner = banner(PityCalculator.calculate(partial.records), "301");
        check(partialBanner.known5 && partialBanner.pity5 == 1, "partial backup can retain a misleading rarity anchor");
        check(PityCalculator.historyMayHaveGaps(partial.records.size(), 0, false), "legacy import-only archive remains uncertain despite an anchor");
        check(PityCalculator.historyMayHaveGaps(partial.records.size(), 1234567890L, true), "import uncertainty survives a later incremental refresh");
        check(!PityCalculator.historyMayHaveGaps(records.size(), 1234567890L, false), "uninterrupted game archive keeps its source confidence");
        check(!PityCalculator.historyMayHaveGaps(0, 0, false), "empty archive does not fabricate an import gap");
        WishRecord emptyItemId = new WishRecord("800000001","12345","Synthetic live item","", "Character", "301", "2026-01-01 12:34:56",5,"en-us");
        String emptyIdExport = UigfCodec.encode("800000001",8,"en",Collections.singletonList(emptyItemId),1234567890);
        check(UigfCodec.decode(emptyIdExport,"").records.get(0).itemId.isEmpty(), "empty live API item ID roundtrips without invention");
        check(new JSONObject(emptyIdExport).getJSONArray("hk4e").getJSONObject(0).getJSONArray("list").getJSONObject(0).getString("item_id").isEmpty(), "empty item ID exported as required string");
        JSONObject invalidCount = new JSONObject(emptyIdExport);
        invalidCount.getJSONArray("hk4e").getJSONObject(0).getJSONArray("list").getJSONObject(0).put("count","10");
        rejects(() -> UigfCodec.decode(invalidCount.toString(),""),"aggregated record count not silently miscounted");
        rejects(() -> UigfCodec.decode(exported,"700000001"), "different-account import");
        JSONObject multiple = new JSONObject(exported);
        multiple.getJSONArray("hk4e").put(account);
        rejects(() -> UigfCodec.decode(multiple.toString(),""), "multi-account file");
        JSONObject missingRank = new JSONObject(exported);
        missingRank.getJSONArray("hk4e").getJSONObject(0).getJSONArray("list").getJSONObject(0).remove("rank_type");
        rejects(() -> UigfCodec.decode(missingRank.toString(),""), "missing rank cannot create fake stats");
        JSONObject duplicate = new JSONObject(exported);
        JSONArray duplicateList = duplicate.getJSONArray("hk4e").getJSONObject(0).getJSONArray("list");
        duplicateList.put(new JSONObject(duplicateList.getJSONObject(0).toString()));
        check(UigfCodec.decode(duplicate.toString(),"").records.size() == 7, "exact duplicates deduplicated");
        duplicateList.getJSONObject(duplicateList.length()-1).put("rank_type","3");
        rejects(() -> UigfCodec.decode(duplicate.toString(),""), "conflicting duplicate rejected");
        JSONObject numeric = new JSONObject(exported);
        numeric.getJSONArray("hk4e").getJSONObject(0).getJSONArray("list").getJSONObject(0).put("id",9007199254740993L);
        rejects(() -> UigfCodec.decode(numeric.toString(),""), "numeric record ID rejected before precision loss");
        JSONObject fractional = new JSONObject(exported);
        fractional.getJSONArray("hk4e").getJSONObject(0).put("timezone",5.5);
        rejects(() -> UigfCodec.decode(fractional.toString(),""), "fractional server time zone rejected");
        JSONObject mismatched = new JSONObject(exported);
        mismatched.getJSONArray("hk4e").getJSONObject(0).getJSONArray("list").getJSONObject(0).put("uid","700000001");
        rejects(() -> UigfCodec.decode(mismatched.toString(),""), "row-level foreign UID");
        JSONObject v2 = new JSONObject().put("info",new JSONObject().put("uigf_version","v2.3").put("uid","800000001").put("lang","en-us"))
                .put("list",new JSONArray().put(row("1234567","400",5)));
        check(UigfCodec.decode(v2.toString(),"").records.size() == 1,"v2 import");
        check(UigfCodec.decode(v2.toString(),"").timezone == 8,"known v2 UID timezone");
        v2.getJSONObject("info").put("region_time_zone", 5.5);
        rejects(() -> UigfCodec.decode(v2.toString(), ""), "legacy fractional timezone must not be silently rounded");
        v2.getJSONObject("info").put("region_time_zone", "8");
        rejects(() -> UigfCodec.decode(v2.toString(), ""), "legacy timezone type must be numeric");
        v2.getJSONObject("info").put("region_time_zone", -5);
        UigfCodec.ImportData explicitLegacyZone = UigfCodec.decode(v2.toString(), "");
        check(explicitLegacyZone.timezone == -5, "valid explicit legacy offset takes precedence over UID inference");
        check(explicitLegacyZone.records.get(0).time.equals("2026-01-01 12:34:56"), "legacy explicit timezone does not convert wall-time strings");
        v2.getJSONObject("info").put("uigf_version","v3.0");
        rejects(() -> UigfCodec.decode(v2.toString(),""),"v3 not incorrectly interpreted as v2");

        // Short pages MUST continue until empty; 301 includes raw400.
        final int[] calls = {0};
        WishClient full = new WishClient(url -> {
            calls[0]++;
            Map<String,String> q=params(url);
            JSONArray page=new JSONArray();
            if(q.get("gacha_type").equals("301")) {
                if(q.get("end_id").equals("0")) page.put(row("1003","400",3));
                else if(q.get("end_id").equals("1003")) page.put(row("1002","301",5));
            }
            return response(page);
        });
        WishClient.Batch fullBatch=full.fetch(link,Collections.emptyMap(),null);
        check(fullBatch.records.size()==2,"full import follows short pages");
        check(fullBatch.records.get(0).itemId.isEmpty(),"live-style API empty item_id accepted");
        check(fullBatch.checkpoints.get("301").equals("1003"),"API head checkpoint recorded");
        check(calls[0]==7,"all five pools queried plus pagination");
        check(fullBatch.uid.equals("800000001") && fullBatch.timezone==8,"API account identity");
        final int[] incrementalCalls={0};
        WishClient incremental=new WishClient(url -> {
            incrementalCalls[0]++;
            Map<String,String> q=params(url);
            JSONArray page=new JSONArray();
            if(q.get("gacha_type").equals("301")) page.put(row("1004","301",3)).put(row("1003","400",3)).put(row("1002","301",5));
            return response(page);
        });
        WishClient.Batch incrementalBatch=incremental.fetch(link,Collections.singletonMap("301","1003"),null);
        check(incrementalBatch.records.size()==1,"incremental import stops at exact API checkpoint");
        check(incrementalBatch.checkpoints.get("301").equals("1004"),"checkpoint advances to new head");
        check(!incrementalBatch.sourceGap,"overlap proves source continuity");
        check(incrementalCalls[0]==5,"incremental minimal requests");
        WishClient noOverlap=new WishClient(url -> {
            Map<String,String> q=params(url);
            return response(q.get("gacha_type").equals("301") && q.get("end_id").equals("0")
                    ? new JSONArray().put(row("2000","301",3)) : new JSONArray());
        });
        check(noOverlap.fetch(link,Collections.singletonMap("301","1003"),null).sourceGap,"missing old source checkpoint flags gap");
        WishClient stalled=new WishClient(url -> response(new JSONArray().put(row("1003","301",3))));
        rejects(() -> stalled.fetch(link,Collections.emptyMap(),null),"nonadvancing pagination");
        WishClient mixed=new WishClient(url -> {
            Map<String,String> q=params(url);
            if(q.get("gacha_type").equals("301") && q.get("end_id").equals("0")) return response(new JSONArray().put(row("1003","301",3)).put(row("1002","301",5).put("uid","700000001")));
            return response(new JSONArray());
        });
        rejects(() -> mixed.fetch(link,Collections.emptyMap(),null),"mixed server account batch");
        WishClient duplicateAcrossPools = new WishClient(url -> {
            Map<String,String> q=params(url); String pool=q.get("gacha_type");
            boolean firstPage=q.get("end_id").equals("0");
            return response(firstPage && (pool.equals("301") || pool.equals("302"))
                    ? new JSONArray().put(row("1003",pool,pool.equals("301") ? 3 : 5)) : new JSONArray());
        });
        rejects(() -> duplicateAcrossPools.fetch(link,Collections.emptyMap(),null),
                "conflicting wish ID across banner pools cannot silently discard a record");
        rejects(() -> duplicateAcrossPools.fetch(link,Collections.singletonMap("301","1003"),null),
                "an overlapping checkpoint still participates in cross-pool ID validation");
        Thread.currentThread().interrupt();
        rejects(() -> new WishClient(url -> response(new JSONArray())).fetch(link,Collections.emptyMap(),null),"cancellation stops fetch");
        Thread.interrupted();
        if(args.length>0) Files.writeString(Path.of(args[0]), exported);
        System.out.println("PASS: " + assertions + " core assertions. Synthetic fixtures only; no game account was contacted.");
    }
}
