package com.wishkeep.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;

/** Durable reminders using an explicit manual reading or a verified linked-account snapshot. */
public final class ReminderController {
    public interface Observer { void onReminderState(String json); }
    private static final String PREFERENCE_FILE = "wishkeep_reminders";
    private static final String CONFIGURATION = "configuration";
    private static final int MAX_MATERIALS = 30;
    private static final String SCHEDULE_ERROR = "Android could not schedule these reminders. Reopen the app and check notification settings.";
    private static final String RESIN_NOTICE_ERROR = "Android could not show the resin reminder. Check notification settings.";
    private static final String FARM_NOTICE_ERROR = "Android could not show the farming reminder. Check notification settings.";
    private static ReminderController instance;
    private final Context context;
    private final SharedPreferences preferences;
    private final Object lock = new Object();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Set<Observer> observers = new CopyOnWriteArraySet<>();
    private final LinkedHashMap<String, Material> materials = new LinkedHashMap<>();
    private final Map<String, Long> farmNotifiedDays = new HashMap<>();
    private String server = "asia", error = "";
    private boolean farmingEnabled, resinEnabled;
    private int resinCurrent, resinThreshold = 180;
    private long resinRecordedAt, resinReadingId, resinNotifiedReadingId;
    private long farmGeneration = 1, farmNextAt;
    private String serverSource = "manual", resinSource = "manual", resinSourceStatus = "not_synced", resinAccountUid = "";
    private int resinCapacity = 200;
    private long resinFullAt;

    public static synchronized ReminderController get(Context context) {
        if (instance == null) instance = new ReminderController(context.getApplicationContext());
        return instance;
    }

    private ReminderController(Context context) {
        this.context = context;
        preferences = context.getSharedPreferences(PREFERENCE_FILE, Context.MODE_PRIVATE);
        synchronized (lock) {
            try {
                String saved = preferences.getString(CONFIGURATION, null);
                if (saved != null) readStoredLocked(new JSONObject(saved));
            } catch (Exception invalid) {
                defaultsLocked();
                error = "Saved reminders could not be restored. Enter your settings again.";
            }
        }
    }

    public String state() {
        synchronized (lock) {
            try {
                long now = System.currentTimeMillis();
                JSONArray list = new JSONArray();
                for (Material material : materials.values()) {
                    list.put(material.json().put("availableToday", ReminderRules.availableToday(material.mask, now, server))
                            .put("nextAt", ReminderRules.nextFarmAt(now, server, material.mask)));
                }
                JSONObject resin = new JSONObject().put("current", resinCurrent).put("recordedAt", resinRecordedAt)
                        .put("estimated", estimatedResinLocked(now))
                        .put("threshold", resinThreshold).put("enabled", resinEnabled)
                        .put("thresholdAt", thresholdAtLocked())
                        .put("fullAt", "hoyolab".equals(resinSource) ? resinFullAt : ReminderRules.fullAt(resinCurrent, resinRecordedAt))
                        .put("source", resinSource).put("sourceStatus", resinSourceStatus)
                        .put("capacity", resinCapacity).put("minutesPerResin", ReminderRules.MINUTES_PER_RESIN);
                return new JSONObject().put("server", server).put("serverDay", ReminderRules.serverDay(now, server))
                        .put("serverNow", now).put("serverResetAt", ReminderRules.nextResetAt(now, server))
                        .put("farmingEnabled", farmingEnabled).put("notificationPermission", reminderPermissionLocked())
                        .put("materials", list).put("resin", resin).put("serverSource", serverSource).put("error", error).toString();
            } catch (Exception unavailable) {
                return "{\"server\":\"asia\",\"serverDay\":1,\"serverNow\":0,\"serverResetAt\":0,"
                        + "\"farmingEnabled\":false,\"notificationPermission\":false,\"materials\":[],"
                        + "\"resin\":{\"current\":0,\"recordedAt\":0,\"estimated\":0,\"threshold\":180,\"enabled\":false,"
                        + "\"thresholdAt\":0,\"fullAt\":0,\"capacity\":200,\"minutesPerResin\":8},"
                        + "\"error\":\"Reminder state is unavailable. Reopen the app.\"}";
            }
        }
    }

    public void observe(Observer observer) {
        if (observer == null) return;
        observers.add(observer);
        final String snapshot = state();
        main.post(() -> { if (observers.contains(observer)) notifyObserver(observer, snapshot); });
    }

    public void remove(Observer observer) { observers.remove(observer); }

    public void update(String actionJson) {
        synchronized (lock) {
            JSONObject before = null;
            try {
                if (actionJson == null || actionJson.length() > 16_384)
                    throw new IllegalArgumentException("This reminder setting is too large.");
                JSONObject action = new JSONObject(actionJson);
                String kind = requiredString(action, "action", "Choose a reminder action.");
                before = storedLocked();
                boolean clearFarm = false, clearResin = false;
                switch (kind) {
                    case "server": {
                        if ("hoyolab".equals(serverSource))
                            throw new IllegalArgumentException("The game server comes from your linked account.");
                        String selected = requiredString(action, "server", "Choose a Genshin server.");
                        if (!ReminderRules.validServer(selected)) throw new IllegalArgumentException("Choose a supported Genshin server.");
                        if (!selected.equals(server)) {
                            server = selected;
                            changedFarmLocked();
                            clearFarm = true;
                        }
                        break;
                    }
                    case "resin": {
                        if ("hoyolab".equals(resinSource))
                            throw new IllegalArgumentException("This resin reading comes from HoYoLAB. Save the alert settings or refresh your account.");
                        int current = integer(action.get("current"), 0, 200, "Enter an Original Resin reading from 0 to 200.");
                        int threshold = integer(action.get("threshold"), 1, 200, "Choose a resin reminder between 1 and 200.");
                        boolean enabled = requiredBoolean(action, "enabled");
                        resinCurrent = current;
                        resinThreshold = threshold;
                        resinEnabled = enabled;
                        resinRecordedAt = System.currentTimeMillis();
                        resinReadingId = resinReadingId == Long.MAX_VALUE ? 1 : resinReadingId + 1;
                        resinNotifiedReadingId = 0;
                        resinSource = "manual"; resinSourceStatus = "not_synced"; resinAccountUid = "";
                        resinCapacity = 200; resinFullAt = 0;
                        clearResin = true;
                        break;
                    }
                    case "resinPreferences": {
                        int threshold = integer(action.get("threshold"), 1, Math.min(200, resinCapacity), "Choose a supported resin reminder threshold.");
                        boolean enabled = requiredBoolean(action, "enabled");
                        if (!"hoyolab".equals(resinSource))
                            throw new IllegalArgumentException("Connect an account resin reading or save a manual reading first.");
                        if (threshold != resinThreshold || enabled != resinEnabled) {
                            boolean keep = resinReadingId == resinNotifiedReadingId && threshold == resinThreshold && enabled == resinEnabled;
                            resinReadingId = nextReadingId();
                            resinNotifiedReadingId = keep ? resinReadingId : 0;
                            clearResin = true;
                        }
                        resinThreshold = threshold; resinEnabled = enabled;
                        break;
                    }
                    case "farm": {
                        JSONObject row = action.optJSONObject("material");
                        if (row == null) throw new IllegalArgumentException("Select a farming material.");
                        Material material = Material.read(row, requiredBoolean(action, "enabled"));
                        if (!materials.containsKey(material.id) && materials.size() >= MAX_MATERIALS)
                            throw new IllegalArgumentException("You can save up to 30 farming materials. Remove one before adding another.");
                        materials.put(material.id, material);
                        changedFarmLocked();
                        clearFarm = true;
                        break;
                    }
                    case "removeFarm": {
                        String id = materialId(requiredString(action, "id", "Select a farming material to remove."));
                        materials.remove(id);
                        changedFarmLocked();
                        clearFarm = true;
                        break;
                    }
                    case "farmingEnabled": {
                        boolean enabled = requiredBoolean(action, "enabled");
                        if (enabled != farmingEnabled) {
                            farmingEnabled = enabled;
                            changedFarmLocked();
                            clearFarm = true;
                        }
                        break;
                    }
                    default: throw new IllegalArgumentException("This reminder action is not supported.");
                }
                saveLocked();
                error = "";
                if (clearFarm) ReminderScheduler.clearFarmNotice(context);
                if (clearResin) ReminderScheduler.clearResinNotice(context);
                rescheduleLocked(System.currentTimeMillis());
            } catch (Exception failure) {
                // Validation and disk failures must not leave half-applied settings in memory.
                if (before != null) {
                    try { readStoredLocked(before); } catch (Exception ignored) { defaultsLocked(); }
                }
                error = failure instanceof IllegalArgumentException ? failure.getMessage()
                        : "The reminder setting could not be saved. Try again.";
            }
        }
        publish();
    }

    public void refresh() {
        synchronized (lock) { rescheduleLocked(System.currentTimeMillis()); }
        publish();
    }

    /** Native-only input from the verified account controller; never accepts credentials. */
    public void applyAccountSnapshot(JSONObject account) {
        synchronized (lock) {
            JSONObject before = null;
            try {
                before = storedLocked();
                JSONObject role = account.optJSONObject("role");
                boolean connected = account.optBoolean("configured", false) && role != null;
                if (!connected) {
                    serverSource = "manual";
                    if ("hoyolab".equals(resinSource)) {
                        resinSource = "manual"; resinSourceStatus = "not_synced"; resinAccountUid = "";
                        resinCurrent = 0; resinRecordedAt = 0; resinFullAt = 0; resinCapacity = 200;
                        resinReadingId = nextReadingId(); resinNotifiedReadingId = 0;
                        ReminderScheduler.clearResinNotice(context);
                    }
                } else {
                    String uid = role.optString("uid", "");
                    if (!uid.matches("[0-9]{6,20}")) throw new IllegalArgumentException();
                    if ("hoyolab".equals(resinSource) && !uid.equals(resinAccountUid)) {
                        resinSource = "manual"; resinSourceStatus = "not_synced"; resinAccountUid = "";
                        resinCurrent = 0; resinRecordedAt = 0; resinFullAt = 0; resinCapacity = 200;
                        resinReadingId = nextReadingId(); resinNotifiedReadingId = 0;
                        ReminderScheduler.clearResinNotice(context);
                    }
                    String region = role.optString("region", "");
                    String selected = "os_asia".equals(region) ? "asia" : "os_usa".equals(region) ? "america"
                            : "os_euro".equals(region) ? "europe" : "os_cht".equals(region) ? "tw" : "";
                    if (!ReminderRules.validServer(selected)) throw new IllegalArgumentException();
                    if (!server.equals(selected)) { server = selected; changedFarmLocked(); ReminderScheduler.clearFarmNotice(context); }
                    serverSource = "hoyolab";
                    JSONObject sections = account.optJSONObject("sections");
                    JSONObject section = sections == null ? null : sections.optJSONObject("notes");
                    JSONObject notes = account.optJSONObject("notes");
                    JSONObject reading = notes == null ? null : notes.optJSONObject("resin");
                    String noteStatus = section == null ? "not_synced" : section.optString("status", "not_synced");
                    if ("hoyolab".equals(resinSource)) resinSourceStatus = noteStatus;
                    if ("available".equals(noteStatus) && reading != null) {
                        int current = integer(reading.get("current"), 0, 2000, "Invalid account resin reading.");
                        int capacity = integer(reading.get("capacity"), 1, 2000, "Invalid account resin capacity.");
                        long observed = reading.optLong("observedAt", 0), full = reading.optLong("fullAt", 0);
                        AccountResinRules.estimated(current, capacity, observed, full, observed);
                        if (observed > System.currentTimeMillis() + 300000L) throw new IllegalArgumentException();
                        if (!"hoyolab".equals(resinSource) || !uid.equals(resinAccountUid) || observed > resinRecordedAt) {
                            boolean keep = "hoyolab".equals(resinSource) && uid.equals(resinAccountUid)
                                    && AccountResinRules.keepAcknowledgment(resinReadingId == resinNotifiedReadingId, current, resinThreshold);
                            resinCurrent = current; resinCapacity = capacity; resinRecordedAt = observed; resinFullAt = full;
                            resinThreshold = Math.min(resinThreshold, Math.min(200, capacity));
                            resinSource = "hoyolab"; resinSourceStatus = "available"; resinAccountUid = uid;
                            resinReadingId = nextReadingId(); resinNotifiedReadingId = keep ? resinReadingId : 0;
                            ReminderScheduler.clearResinNotice(context);
                        }
                    }
                }
                if (!before.toString().equals(storedLocked().toString())) saveLocked();
                rescheduleLocked(System.currentTimeMillis());
            } catch (Exception invalid) {
                if (before != null) try { readStoredLocked(before); } catch (Exception ignored) { defaultsLocked(); }
                error = "The account reminder reading could not be applied. Refresh the account and try again.";
            }
        }
        publish();
    }

    private long nextReadingId() { return resinReadingId == Long.MAX_VALUE ? 1 : resinReadingId + 1; }
    private int estimatedResinLocked(long now) {
        if (resinRecordedAt <= 0) return 0;
        return "hoyolab".equals(resinSource)
                ? AccountResinRules.estimated(resinCurrent, resinCapacity, resinRecordedAt, resinFullAt, now)
                : ReminderRules.estimatedResin(resinCurrent, resinRecordedAt, now);
    }
    private long thresholdAtLocked() {
        if (resinRecordedAt <= 0) return 0;
        return "hoyolab".equals(resinSource)
                ? AccountResinRules.thresholdAt(resinCurrent, resinCapacity, resinThreshold, resinRecordedAt, resinFullAt)
                : ReminderRules.thresholdAt(resinCurrent, resinThreshold, resinRecordedAt);
    }

    void onAlarm(String action, long token) {
        synchronized (lock) {
            if (ReminderScheduler.FARM_ACTION.equals(action)) {
                if (token != farmGeneration) return;
            } else if (ReminderScheduler.RESIN_ACTION.equals(action)) {
                if (token != resinReadingId) return;
            } else return;
            rescheduleLocked(System.currentTimeMillis());
        }
        publish();
    }

    private void rescheduleLocked(long now) {
        if (SCHEDULE_ERROR.equals(error) || RESIN_NOTICE_ERROR.equals(error) || FARM_NOTICE_ERROR.equals(error)) error = "";
        try {
            ReminderScheduler.createChannels(context);
            boolean resinAllowed = ReminderScheduler.canNotify(context, ReminderScheduler.RESIN_CHANNEL);
            boolean farmAllowed = ReminderScheduler.canNotify(context, ReminderScheduler.FARM_CHANNEL);
            long resinAlarmAt = 0;
            if (resinEnabled && resinRecordedAt > 0 && resinReadingId != resinNotifiedReadingId) {
                long deadline = thresholdAtLocked();
                if (now >= deadline) {
                    if (resinAllowed) {
                        long previous = resinNotifiedReadingId;
                        resinNotifiedReadingId = resinReadingId;
                        // Persist before posting: a killed process or a duplicate alarm cannot re-alert.
                        try { saveLocked(); }
                        catch (Exception failure) { resinNotifiedReadingId = previous; throw failure; }
                        if (!ReminderScheduler.notifyResin(context,
                                estimatedResinLocked(now), resinThreshold, resinCapacity, "hoyolab".equals(resinSource))) {
                            resinNotifiedReadingId = previous;
                            saveLocked();
                            error = RESIN_NOTICE_ERROR;
                        }
                    }
                } else if (resinAllowed) resinAlarmAt = deadline;
            }

            int mask = 0;
            for (Material material : materials.values()) if (material.enabled) mask |= material.mask;
            long nextFarm = 0;
            boolean pendingToday = false;
            if (farmingEnabled && mask != 0) {
                long lastDay = lastFarmDayLocked();
                if (ReminderRules.farmDue(farmNextAt, now, server, mask, lastDay)) {
                    if (farmAllowed) {
                        List<String> names = new ArrayList<>();
                        for (Material material : materials.values())
                            if (material.enabled && ReminderRules.availableToday(material.mask, now, server)) names.add(material.name);
                        farmNotifiedDays.put(server, ReminderRules.gameEpochDay(now, server));
                        try { saveLocked(); }
                        catch (Exception failure) {
                            if (lastDay == Long.MIN_VALUE) farmNotifiedDays.remove(server);
                            else farmNotifiedDays.put(server, lastDay);
                            throw failure;
                        }
                        if (!ReminderScheduler.notifyFarm(context, server, names)) {
                            if (lastDay == Long.MIN_VALUE) farmNotifiedDays.remove(server);
                            else farmNotifiedDays.put(server, lastDay);
                            saveLocked();
                            pendingToday = true;
                            error = FARM_NOTICE_ERROR;
                        }
                    } else pendingToday = true;
                }
                if (pendingToday) nextFarm = farmNextAt;
                else {
                    long after = now;
                    long notified = lastFarmDayLocked();
                    if (notified != Long.MIN_VALUE) after = Math.max(after, ReminderRules.resetForDay(notified, server));
                    nextFarm = ReminderRules.nextFarmAt(after, server, mask);
                }
            }
            if (nextFarm != farmNextAt) {
                long previous = farmNextAt;
                farmNextAt = nextFarm;
                try { saveLocked(); }
                catch (Exception failure) { farmNextAt = previous; throw failure; }
            }
            // Denied/disabled notifications preserve choices without wakeups or retry loops.
            ReminderScheduler.schedule(context, farmAllowed && !pendingToday ? farmNextAt : 0,
                    farmGeneration, resinAlarmAt, resinReadingId);
        } catch (Exception failure) {
            error = SCHEDULE_ERROR;
        }
    }

    private long lastFarmDayLocked() {
        Long value = farmNotifiedDays.get(server);
        return value == null ? Long.MIN_VALUE : value;
    }

    /** Keep the settings button visible if an enabled reminder's Android channel is blocked. */
    private boolean reminderPermissionLocked() {
        if (!ReminderScheduler.notificationPermission(context)) return false;
        if (resinEnabled && !ReminderScheduler.canNotify(context, ReminderScheduler.RESIN_CHANNEL)) return false;
        if (farmingEnabled) for (Material material : materials.values()) {
            if (material.enabled && !ReminderScheduler.canNotify(context, ReminderScheduler.FARM_CHANNEL)) return false;
        }
        return true;
    }

    private void changedFarmLocked() {
        farmGeneration = farmGeneration == Long.MAX_VALUE ? 1 : farmGeneration + 1;
        farmNextAt = 0;
    }

    private void saveLocked() throws Exception {
        String stored = storedLocked().toString();
        if (!PreferenceWrites.commit(preferences, editor -> editor.putString(CONFIGURATION, stored), CONFIGURATION))
            throw new IllegalStateException("Reminder storage is unavailable.");
    }

    private JSONObject storedLocked() throws Exception {
        JSONArray rows = new JSONArray();
        for (Material material : materials.values()) rows.put(material.json());
        JSONObject lastDays = new JSONObject();
        for (Map.Entry<String, Long> entry : farmNotifiedDays.entrySet()) lastDays.put(entry.getKey(), entry.getValue());
        JSONObject resin = new JSONObject().put("current", resinCurrent).put("threshold", resinThreshold)
                .put("enabled", resinEnabled).put("recordedAt", resinRecordedAt).put("readingId", resinReadingId)
                .put("notifiedReadingId", resinNotifiedReadingId).put("source", resinSource).put("sourceStatus", resinSourceStatus)
                .put("accountUid", resinAccountUid).put("capacity", resinCapacity).put("fullAt", resinFullAt);
        return new JSONObject().put("version", 1).put("server", server).put("farmingEnabled", farmingEnabled)
                .put("farmGeneration", farmGeneration).put("farmNextAt", farmNextAt).put("farmNotifiedDays", lastDays)
                .put("materials", rows).put("resin", resin).put("serverSource", serverSource);
    }

    private void readStoredLocked(JSONObject stored) throws Exception {
        defaultsLocked();
        String chosen = stored.optString("server", "asia");
        if (!ReminderRules.validServer(chosen)) throw new IllegalArgumentException("Invalid saved server.");
        server = chosen;
        serverSource = "hoyolab".equals(stored.optString("serverSource")) ? "hoyolab" : "manual";
        farmingEnabled = stored.optBoolean("farmingEnabled", false);
        farmGeneration = Math.max(1, stored.optLong("farmGeneration", 1));
        farmNextAt = Math.max(0, stored.optLong("farmNextAt", 0));
        JSONObject lastDays = stored.optJSONObject("farmNotifiedDays");
        if (lastDays != null) for (String name : new String[]{"asia", "europe", "america", "tw"}) {
            if (lastDays.has(name)) farmNotifiedDays.put(name, lastDays.getLong(name));
        }
        JSONArray rows = stored.optJSONArray("materials");
        if (rows != null) {
            if (rows.length() > MAX_MATERIALS) throw new IllegalArgumentException("Too many saved materials.");
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.getJSONObject(i);
                Material material = Material.read(row, requiredBoolean(row, "enabled"));
                materials.put(material.id, material);
            }
        }
        JSONObject resin = stored.optJSONObject("resin");
        if (resin != null) {
            resinSource = "hoyolab".equals(resin.optString("source")) ? "hoyolab" : "manual";
            resinSourceStatus = resin.optString("sourceStatus", "not_synced");
            resinAccountUid = resin.optString("accountUid", "");
            resinCapacity = "hoyolab".equals(resinSource) ? integer(resin.get("capacity"), 1, 2000, "Invalid saved resin capacity.") : 200;
            resinFullAt = Math.max(0, resin.optLong("fullAt", 0));
            resinCurrent = integer(resin.get("current"), 0, "hoyolab".equals(resinSource) ? 2000 : 200, "Invalid saved resin.");
            resinThreshold = integer(resin.get("threshold"), 1, 200, "Invalid saved resin threshold.");
            resinRecordedAt = Math.max(0, resin.optLong("recordedAt", 0));
            resinReadingId = Math.max(0, resin.optLong("readingId", 0));
            resinNotifiedReadingId = Math.max(0, resin.optLong("notifiedReadingId", 0));
            resinEnabled = resin.optBoolean("enabled", false) && resinRecordedAt > 0 && resinReadingId > 0;
            if ("hoyolab".equals(resinSource)) AccountResinRules.estimated(resinCurrent, resinCapacity, resinRecordedAt, resinFullAt, resinRecordedAt);
        }
    }

    private void defaultsLocked() {
        server = "asia"; farmingEnabled = false; resinEnabled = false;
        resinCurrent = 0; resinThreshold = 180; resinRecordedAt = 0; resinReadingId = 0; resinNotifiedReadingId = 0;
        farmGeneration = 1; farmNextAt = 0; materials.clear(); farmNotifiedDays.clear();
        serverSource = "manual"; resinSource = "manual"; resinSourceStatus = "not_synced"; resinAccountUid = ""; resinCapacity = 200; resinFullAt = 0;
    }

    private void publish() {
        final String snapshot = state();
        main.post(() -> { for (Observer observer : observers) notifyObserver(observer, snapshot); });
        CompanionWidgetProvider.refreshAll(context);
    }

    private static void notifyObserver(Observer observer, String snapshot) {
        try { observer.onReminderState(snapshot); } catch (RuntimeException ignored) { /* One closed screen must not break reminders. */ }
    }

    private static String requiredString(JSONObject object, String key, String message) throws Exception {
        Object value = object.opt(key);
        if (!(value instanceof String)) throw new IllegalArgumentException(message);
        return (String) value;
    }

    private static boolean requiredBoolean(JSONObject object, String key) throws Exception {
        Object value = object.opt(key);
        if (!(value instanceof Boolean)) throw new IllegalArgumentException("Choose whether this reminder is enabled.");
        return (Boolean) value;
    }

    private static int integer(Object value, int minimum, int maximum, String message) {
        if (!(value instanceof Number)) throw new IllegalArgumentException(message);
        double number = ((Number) value).doubleValue();
        if (!Double.isFinite(number) || Math.floor(number) != number || number < minimum || number > maximum)
            throw new IllegalArgumentException(message);
        return (int) number;
    }

    private static String materialId(String value) {
        if (!value.matches("[A-Za-z0-9][A-Za-z0-9_.:-]{0,119}"))
            throw new IllegalArgumentException("This material identifier is not supported.");
        return value;
    }

    private static final class Material {
        final String id, name;
        final int mask;
        final boolean enabled;
        Material(String id, String name, int mask, boolean enabled) {
            this.id = id; this.name = name; this.mask = mask; this.enabled = enabled;
        }
        static Material read(JSONObject row, boolean enabled) throws Exception {
            String id = materialId(requiredString(row, "id", "Select a farming material."));
            String name = requiredString(row, "name", "This material needs a name.").trim();
            if (name.isEmpty() || name.length() > 100) throw new IllegalArgumentException("Use a material name of 1 to 100 characters.");
            for (int i = 0; i < name.length(); i++) if (Character.isISOControl(name.charAt(i)))
                throw new IllegalArgumentException("The material name contains unsupported characters.");
            JSONArray days = row.optJSONArray("days");
            if (days == null || days.length() < 1 || days.length() > 7)
                throw new IllegalArgumentException("Select at least one farming day for this material.");
            int mask = 0;
            for (int i = 0; i < days.length(); i++) {
                int day = integer(days.get(i), 1, 7, "Farming days must be between Monday and Sunday.");
                mask |= ReminderRules.dayMask(day);
            }
            return new Material(id, name, mask, enabled);
        }
        JSONObject json() throws Exception {
            JSONArray days = new JSONArray();
            for (int day = 1; day <= 7; day++) if ((mask & ReminderRules.dayMask(day)) != 0) days.put(day);
            return new JSONObject().put("id", id).put("name", name).put("days", days).put("enabled", enabled);
        }
    }
}
