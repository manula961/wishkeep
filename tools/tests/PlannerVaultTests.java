package com.wishkeep.app;

import org.json.JSONArray;
import org.json.JSONObject;

/** Boundary regressions for persisted upgrade plans; no Android storage is invoked. */
public final class PlannerVaultTests {
    private static int assertions;
    private static void check(boolean condition, String label) {
        assertions++;
        if (!condition) throw new AssertionError(label);
    }
    private static JSONObject fixture() throws Exception {
        JSONObject inventory = new JSONObject().put("mora", 12000).put("heroWit", 40)
            .put("materials", new JSONObject().put("teachings_of_ballad", 3));
        JSONObject input = new JSONObject().put("kind", "character").put("entityId", "venti")
            .put("rarity", 5).put("fromLevel", 20).put("toLevel", 90).put("currentAscended", true)
            .put("targetAscended", false).put("currentExp", 0).put("talentCount", 1).put("owned", inventory);
        JSONObject plan = new JSONObject().put("id", "plan-1").put("name", "Venti to 90")
            .put("updatedAt", 1796428800000L).put("input", input);
        return new JSONObject().put("version", 1).put("activeId", "plan-1").put("plans", new JSONArray().put(plan));
    }
    private static JSONObject item(JSONObject state) throws Exception { return state.getJSONArray("plans").getJSONObject(0); }
    private static JSONObject input(JSONObject state) throws Exception { return item(state).getJSONObject("input"); }
    private static void rejects(JSONObject value, String label) throws Exception {
        boolean rejected = false;
        try { PlannerVault.sanitize(value.toString()); } catch (Exception expected) { rejected = true; }
        check(rejected, label);
    }
    public static void main(String[] args) throws Exception {
        JSONObject good = PlannerVault.sanitize(fixture().toString());
        check(good.getString("activeId").equals("plan-1"), "active plan retained");
        check(input(good).getBoolean("currentAscended"), "ascension choice retained");
        check(input(good).getJSONObject("owned").getInt("heroWit") == 40, "EXP inventory retained");
        check(input(good).getJSONObject("owned").getJSONObject("materials").getInt("teachings_of_ballad") == 3, "material inventory retained");
        check(item(good).getLong("updatedAt") == 1796428800000L, "timestamp precision");
        JSONObject extra = fixture().put("authkey", "synthetic");
        input(extra).put("uid", "800000001");
        JSONObject clean = PlannerVault.sanitize(extra.toString());
        check(!clean.has("authkey") && !input(clean).has("uid"), "unknown fields removed");
        check(PlannerVault.sanitize("{\"version\":1,\"activeId\":\"\",\"plans\":[]}").getJSONArray("plans").length() == 0, "empty collection");
        rejects(fixture().put("activeId", "missing"), "no dangling active selection");
        rejects(fixture().put("version", 2), "unknown schema version");
        JSONObject repeated = fixture(); repeated.getJSONArray("plans").put(item(repeated));
        rejects(repeated, "duplicate plan IDs");
        JSONObject tooMany = fixture(); JSONArray list = tooMany.getJSONArray("plans");
        for (int i = 2; i <= 21; i++) list.put(new JSONObject(item(fixture()).toString()).put("id", "plan-" + i));
        rejects(tooMany, "maximum 20 plans");
        JSONObject bad = fixture(); item(bad).put("name", ""); rejects(bad, "nonempty name");
        bad = fixture(); item(bad).put("name", String.join("", java.util.Collections.nCopies(61, "x"))); rejects(bad, "bounded name");
        bad = fixture(); item(bad).put("id", "../1"); rejects(bad, "ID characters");
        bad = fixture(); input(bad).put("kind", "unknown"); rejects(bad, "known calculator kind");
        bad = fixture(); input(bad).put("currentAscended", "true"); rejects(bad, "actual boolean required");
        bad = fixture(); input(bad).put("fromLevel", -1); rejects(bad, "nonnegative levels");
        bad = fixture(); input(bad).put("toLevel", 101); rejects(bad, "bounded levels");
        bad = fixture(); input(bad).put("currentExp", 1.5); rejects(bad, "integer EXP");
        bad = fixture(); input(bad).getJSONObject("owned").put("mora", -1); rejects(bad, "nonnegative inventory");
        bad = fixture(); input(bad).getJSONObject("owned").put("mora", "100"); rejects(bad, "numeric inventory type");
        bad = fixture(); input(bad).getJSONObject("owned").put("mora", 1000000000L); rejects(bad, "bounded inventory");
        bad = fixture(); JSONObject materials = input(bad).getJSONObject("owned").getJSONObject("materials");
        for (int i = 0; i < 64; i++) materials.put("material-" + i, 1);
        rejects(bad, "maximum 64 material keys");
        bad = fixture(); input(bad).getJSONObject("owned").getJSONObject("materials").put("bad\nkey", 1);
        rejects(bad, "control characters excluded");
        bad = fixture(); item(bad).put("name", "雷電将軍 • <b>Plan</b>");
        check(item(PlannerVault.sanitize(bad.toString())).getString("name").equals("雷電将軍 • <b>Plan</b>"), "Unicode/plain text retained");
        bad = fixture().put("extra", String.join("", java.util.Collections.nCopies(50000, "界")));
        rejects(bad, "UTF-8 byte limit");
        System.out.println("PASS: " + assertions + " saved-plan protocol assertions. Synthetic fixtures only.");
    }
}
