package com.wishkeep.app;

import android.content.Context;
import android.content.SharedPreferences;
import java.lang.reflect.Constructor;
import org.json.JSONArray;
import org.json.JSONObject;

/** Runs the actual controller with injected platform/storage boundaries, not a phone or emulator. */
public final class ReminderRuntimeTests {
    private static final String CONFIG = "configuration";
    private static final long READING = 41, GENERATION = 7;
    private static int assertions, scenarios;

    private static void check(boolean condition, String label) {
        assertions++;
        if (!condition) throw new AssertionError(label);
    }
    private static final class TestContext extends Context {
        final TestPreferences preferences;
        TestContext(TestPreferences preferences) { this.preferences = preferences; }
        @Override public SharedPreferences getSharedPreferences(String name, int mode) {
            if (!"wishkeep_reminders".equals(name) || mode != Context.MODE_PRIVATE)
                throw new AssertionError("Unexpected preference destination");
            return preferences;
        }
    }
    private static ReminderController controller(TestPreferences preferences) throws Exception {
        Constructor<ReminderController> constructor = ReminderController.class.getDeclaredConstructor(Context.class);
        constructor.setAccessible(true);
        return constructor.newInstance(new TestContext(preferences));
    }
    private static JSONObject stored(TestPreferences preferences) throws Exception {
        return new JSONObject(preferences.getString(CONFIG, "{}"));
    }
    private static JSONObject durable(TestPreferences preferences) throws Exception {
        return new JSONObject((String) preferences.durable(CONFIG));
    }
    private static String stableServer(long now) {
        // Real refresh() reads the wall clock. Select a server comfortably away
        // from its reset so a test run cannot straddle a daily boundary.
        for (String server : new String[]{"asia", "europe", "america"}) {
            if (now - ReminderRules.currentResetAt(now, server) > 3_600_000L
                    && ReminderRules.nextResetAt(now, server) - now > 3_600_000L) return server;
        }
        throw new AssertionError("No server away from its reset boundary");
    }
    private static JSONObject configuration(boolean resinEnabled, boolean farmingEnabled) throws Exception {
        long now = System.currentTimeMillis();
        String server = stableServer(now);
        JSONArray days = new JSONArray();
        for (int day = 1; day <= 7; day++) days.put(day);
        JSONArray materials = new JSONArray();
        if (farmingEnabled) materials.put(new JSONObject().put("id", "synthetic-domain")
            .put("name", "Synthetic domain material").put("days", days).put("enabled", true));
        JSONObject resin = new JSONObject().put("current", 180).put("threshold", 180)
            .put("enabled", resinEnabled).put("recordedAt", now - 60_000L)
            .put("readingId", READING).put("notifiedReadingId", 0).put("source", "manual");
        return new JSONObject().put("version", 1).put("server", server).put("serverSource", "manual")
            .put("farmingEnabled", farmingEnabled).put("farmGeneration", GENERATION)
            .put("farmNextAt", farmingEnabled ? ReminderRules.currentResetAt(now, server) : 0)
            .put("farmNotifiedDays", new JSONObject()).put("materials", materials).put("resin", resin);
    }
    private static TestPreferences seed(JSONObject configuration) {
        TestPreferences preferences = new TestPreferences();
        preferences.edit().putString(CONFIG, configuration.toString()).commit();
        return preferences;
    }

    private static void resinAcknowledgmentFailure() throws Exception {
        scenarios++; ReminderScheduler.reset();
        TestPreferences preferences = seed(configuration(true, false));
        String before = preferences.getString(CONFIG, "");
        ReminderController controller = controller(preferences);
        preferences.failNextCommits(2); // Failed acknowledgment and failed compensating disk write.
        controller.refresh();
        check(ReminderScheduler.resinPosts == 0, "failed resin acknowledgment cannot post");
        check(before.equals(preferences.getString(CONFIG, "")), "resin preference memory is restored");
        check(before.equals(preferences.durable(CONFIG)), "resin durable acknowledgment is unchanged");
        check(!new JSONObject(controller.state()).getString("error").isEmpty(), "resin storage failure is visible");
        check(new JSONObject(controller.state()).getJSONObject("resin").getBoolean("enabled"), "resin choice remains enabled");
        ReminderScheduler.beforeResinPost = () -> {
            try { check(durable(preferences).getJSONObject("resin").getLong("notifiedReadingId") == READING,
                "resin acknowledgment is durable before posting"); }
            catch (Exception failure) { throw new AssertionError(failure); }
        };
        controller.refresh();
        check(ReminderScheduler.resinPosts == 1, "recovery refresh posts the still-due resin reminder");
        check(new JSONObject(controller.state()).getString("error").isEmpty(), "resin recovery clears the old scheduling error");
        controller.refresh();
        controller.onAlarm(ReminderScheduler.RESIN_ACTION, READING);
        check(ReminderScheduler.resinPosts == 1, "refresh and duplicate alarm cannot repeat resin");
        preferences.restart(); controller(preferences).refresh();
        check(ReminderScheduler.resinPosts == 1, "durable resin acknowledgment survives simulated restart");
    }

    private static void farmAcknowledgmentFailure(boolean previousDay) throws Exception {
        scenarios++; ReminderScheduler.reset();
        JSONObject initial = configuration(false, true);
        String server = initial.getString("server");
        long day = ReminderRules.gameEpochDay(System.currentTimeMillis(), server);
        if (previousDay) initial.getJSONObject("farmNotifiedDays").put(server, day - 1);
        TestPreferences preferences = seed(initial);
        String before = preferences.getString(CONFIG, "");
        ReminderController controller = controller(preferences);
        preferences.failNextCommits(2);
        controller.refresh();
        check(ReminderScheduler.farmPosts == 0, "failed farm acknowledgment cannot post");
        check(before.equals(preferences.getString(CONFIG, "")), "farm preference memory is restored");
        check(before.equals(preferences.durable(CONFIG)), "failed farm acknowledgment remains absent or on the prior day");
        check(stored(preferences).getLong("farmNextAt") == initial.getLong("farmNextAt"), "due farm deadline is preserved");
        check(!new JSONObject(controller.state()).getString("error").isEmpty(), "farm storage failure is visible");
        ReminderScheduler.beforeFarmPost = () -> {
            try { check(durable(preferences).getJSONObject("farmNotifiedDays").getLong(server) == day,
                "farm acknowledgment is durable before posting"); }
            catch (Exception failure) { throw new AssertionError(failure); }
        };
        controller.refresh();
        check(ReminderScheduler.farmPosts == 1, "recovery refresh posts the still-due farm reminder");
        check(new JSONObject(controller.state()).getString("error").isEmpty(), "farm recovery clears the old scheduling error");
        check(ReminderScheduler.farmNames.equals(java.util.List.of("Synthetic domain material")), "post uses selected eligible materials");
        check(durable(preferences).getLong("farmNextAt") > System.currentTimeMillis(), "next farm reset is saved after delivery");
        controller.refresh(); controller.onAlarm(ReminderScheduler.FARM_ACTION, GENERATION);
        check(ReminderScheduler.farmPosts == 1, "refresh and duplicate alarm cannot repeat today's farming notice");
        preferences.restart(); controller(preferences).refresh();
        check(ReminderScheduler.farmPosts == 1, "farm acknowledgment survives simulated restart");
    }

    private static void futureFarmDeadlineFailure() throws Exception {
        scenarios++; ReminderScheduler.reset();
        TestPreferences preferences = seed(configuration(false, true).put("farmNextAt", 0));
        ReminderController controller = controller(preferences);
        preferences.failNextCommits(2); controller.refresh();
        check(ReminderScheduler.schedules.isEmpty(), "an unsaved next reset is not scheduled");
        check(stored(preferences).getLong("farmNextAt") == 0, "failed next-reset memory stays unchanged");
        check(durable(preferences).getLong("farmNextAt") == 0, "failed next-reset disk stays unchanged");
        check(!new JSONObject(controller.state()).getString("error").isEmpty(), "next-reset storage failure is visible");
        controller.refresh();
        check(ReminderScheduler.schedules.size() == 1, "recovery schedules the next eligible reset");
        check(new JSONObject(controller.state()).getString("error").isEmpty(), "next-reset recovery clears the old scheduling error");
        long next = ReminderScheduler.schedules.get(0)[0];
        check(next > System.currentTimeMillis(), "recovered farm schedule is in the future");
        check(durable(preferences).getLong("farmNextAt") == next, "recovery persists the exact scheduled reset");
        check(ReminderScheduler.farmPosts == 0, "scheduling the next reset does not invent a due reminder");
    }

    private static void staleAlarms() throws Exception {
        scenarios++; ReminderScheduler.reset();
        TestPreferences preferences = seed(configuration(true, true));
        ReminderController controller = controller(preferences);
        int commits = preferences.commits;
        controller.onAlarm(ReminderScheduler.RESIN_ACTION, READING - 1);
        controller.onAlarm(ReminderScheduler.FARM_ACTION, GENERATION - 1);
        controller.onAlarm("unrecognized-action", READING);
        check(preferences.commits == commits, "stale and unknown alarms cannot acknowledge reminders");
        check(ReminderScheduler.resinPosts == 0 && ReminderScheduler.farmPosts == 0, "stale alarms cannot post");
        check(ReminderScheduler.schedules.isEmpty(), "stale alarms cannot reschedule");
        check(CompanionWidgetProvider.refreshes == 0, "ignored alarms do not publish widget state");
        controller.onAlarm(ReminderScheduler.FARM_ACTION, GENERATION);
        check(ReminderScheduler.farmPosts == 1 && ReminderScheduler.resinPosts == 1, "current generation handles due reminders");
        controller.onAlarm(ReminderScheduler.FARM_ACTION, GENERATION);
        check(ReminderScheduler.farmPosts == 1 && ReminderScheduler.resinPosts == 1, "current-generation duplicate stays idempotent");
        check(new JSONObject(controller.state()).getString("error").isEmpty(), "valid alarms leave no stale scheduling error");
        controller.update("{\"action\":\"unsupported-action\"}");
        String validationError = new JSONObject(controller.state()).getString("error");
        check(!validationError.isEmpty(), "invalid settings still have a visible validation error");
        controller.refresh();
        check(validationError.equals(new JSONObject(controller.state()).getString("error")),
            "successful scheduling does not erase an unrelated validation error");
    }

    public static void main(String[] args) throws Exception {
        resinAcknowledgmentFailure();
        farmAcknowledgmentFailure(false);
        farmAcknowledgmentFailure(true);
        futureFarmDeadlineFailure();
        staleAlarms();
        System.out.println("PASS: " + assertions + " reminder controller assertions across " + scenarios
            + " injected failure/recovery scenarios. Host platform doubles; no Android alarms or device notifications.");
    }
}
