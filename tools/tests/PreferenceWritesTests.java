package com.wishkeep.app;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

/** Exercises real save methods with a memory-before-disk preference implementation. */
public final class PreferenceWritesTests {
    private static int assertions;
    private static void check(boolean condition, String label) {
        assertions++;
        if (!condition) throw new AssertionError(label);
    }
    private static String plan(String name) throws Exception {
        JSONObject input = new JSONObject().put("kind", "character").put("entityId", "venti");
        JSONObject row = new JSONObject().put("id", "p1").put("name", name).put("input", input);
        return new JSONObject().put("version", 1).put("activeId", "p1")
            .put("plans", new JSONArray().put(row)).toString();
    }
    private static String planName(String value) throws Exception {
        return new JSONObject(value).getJSONArray("plans").getJSONObject(0).getString("name");
    }
    private static String wallet(int primogems) {
        return "{\"primogems\":" + primogems + ",\"intertwined\":2,\"acquaint\":1,\"banner\":\"301\"}";
    }
    public static void main(String[] args) throws Exception {
        TestPreferences bare = new TestPreferences();
        bare.edit().putString("record", "old").commit();
        bare.failNextCommits(1);
        check(!bare.edit().putString("record", "failed").commit(), "fixture reports disk failure");
        check("failed".equals(bare.getString("record", "")), "fixture models changed in-memory values");
        check("old".equals(bare.durable("record")), "fixture keeps previous disk state");

        TestPreferences preferences = new TestPreferences();
        preferences.edit().putString("record", "old").putLong("time", 7L).putInt("count", 3)
            .putFloat("ratio", 1.5f).putBoolean("enabled", true)
            .putStringSet("tags", new HashSet<>(Arrays.asList("one", "two"))).putString("unrelated", "kept").commit();
        Map<String, ?> before = preferences.getAll();
        preferences.failNextCommits(2);
        check(!PreferenceWrites.commit(preferences, editor -> editor.putString("record", "new")
            .putLong("time", 8L).putInt("count", 9).putFloat("ratio", 4.0f).putBoolean("enabled", false)
            .putStringSet("tags", new HashSet<>()).putString("added", "value"),
            "record", "time", "count", "ratio", "enabled", "tags", "added"), "failed write never reports success");
        check(before.equals(preferences.getAll()), "all touched types restored despite failed rollback persistence");
        check("kept".equals(preferences.getString("unrelated", "")), "unrelated keys preserved");
        check(!preferences.contains("added"), "failed insertion restores absence");
        check("old".equals(preferences.durable("record")), "original durable value preserved in failure fixture");
        preferences.failNextCommits(1);
        check(!PreferenceWrites.commit(preferences, editor -> editor.remove("record"), "record"), "failed removal reports failure");
        check("old".equals(preferences.getString("record", "")), "failed removal restores connection value");
        check(PreferenceWrites.commit(preferences, editor -> editor.putString("record", "accepted"), "record"), "later successful save works");
        preferences.restart();
        check("accepted".equals(preferences.getString("record", "")), "successful save survives simulated restart");

        TestPreferences planPrefs = new TestPreferences();
        PlannerVault plans = new PlannerVault(planPrefs);
        check(!new JSONObject(plans.save(plan("Original"))).has("error"), "initial plan saved");
        planPrefs.failNextCommits(2);
        String rejected = plans.save(plan("Unsaved replacement"));
        check(new JSONObject(rejected).has("error"), "failed plan write has an error");
        check("Original".equals(planName(rejected)), "failed save response carries previous plan");
        check("Original".equals(planName(plans.state())), "later plan reads do not expose unsaved changes");
        planPrefs.edit().putBoolean("unrelated", true).commit();
        planPrefs.restart();
        check("Original".equals(planName(new PlannerVault(planPrefs).state())), "unrelated write cannot persist the failed plan");

        TestPreferences journeyPrefs = new TestPreferences();
        JourneyVault journey = new JourneyVault(journeyPrefs);
        JSONObject saved = new JSONObject(journey.save(wallet(160)));
        long time = saved.getLong("updatedAt");
        journeyPrefs.failNextCommits(2);
        JSONObject failed = new JSONObject(journey.save(wallet(320)));
        check(!failed.getString("error").isEmpty(), "failed wallet write has an error");
        check(failed.getJSONObject("wallet").getInt("primogems") == 160, "failed wallet keeps active balance");
        check(failed.getLong("updatedAt") == time, "failed wallet keeps saved timestamp");
        check(new JSONObject(journeyPrefs.getString("wallet", "{}")).getInt("primogems") == 160, "wallet preference memory rolls back");
        check(journeyPrefs.getLong("updated_at", 0) == time, "wallet timestamp preference rolls back");
        journeyPrefs.edit().putBoolean("unrelated", true).commit();
        journeyPrefs.restart();
        check(new JSONObject(new JourneyVault(journeyPrefs).state()).getJSONObject("wallet").getInt("primogems") == 160,
            "failed wallet cannot reappear after later persistence");
        System.out.println("PASS: " + assertions + " failed-save preference assertions. Injected storage behavior; no Android disk or Keystore.");
    }
}
