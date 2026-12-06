package com.wishkeep.app;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

/** Pure widget presentation. Output deliberately contains no profile, UID, or credentials. */
public final class CompanionWidgetModel {
    private CompanionWidgetModel() { }

    public static JSONObject render(JSONObject reminder, long now) throws Exception {
        String resinText = "—", sourceText = "Connect an account in Wishkeep";
        long sourceAt = 0;
        JSONObject resin = reminder.optJSONObject("resin");
        if (resin != null) {
            try {
                String source = resin.optString("source", "");
                int current = (int) number(resin, "current", 0, 2000);
                int capacity = (int) number(resin, "capacity", 1, 2000);
                long observedAt = number(resin, "recordedAt", 1, 253402300799999L);
                int estimated;
                if (source.equals("hoyolab")) {
                    long fullAt = number(resin, "fullAt", 0, 253402300799999L);
                    estimated = AccountResinRules.estimated(current, capacity, observedAt, fullAt, now);
                    sourceText = "Cached HoYoLAB estimate";
                } else if (source.equals("manual") && capacity == 200 && current <= 200) {
                    estimated = ReminderRules.estimatedResin(current, observedAt, now);
                    sourceText = "Manual estimate";
                } else throw new IllegalArgumentException();
                resinText = "≈ " + estimated + " / " + capacity;
                sourceAt = observedAt;
                sourceText += " · " + age(observedAt, now);
            } catch (Exception invalid) { resinText = "—"; sourceText = "No usable resin reading"; }
        }
        List<String> farm = new ArrayList<>();
        int selected = 0;
        JSONArray materials = reminder.optJSONArray("materials");
        if (materials != null) for (int i = 0; i < Math.min(30, materials.length()); i++) {
            JSONObject item = materials.optJSONObject(i);
            if (item == null || !Boolean.TRUE.equals(item.opt("enabled"))) continue;
            selected++;
            if (!Boolean.TRUE.equals(item.opt("availableToday"))) continue;
            Object name = item.opt("name");
            if (!(name instanceof String) || ((String) name).isEmpty() || ((String) name).length() > 100) continue;
            String safe = (String) name;
            boolean controls = false;
            for (int j = 0; j < safe.length(); j++) if (Character.isISOControl(safe.charAt(j))) controls = true;
            if (!controls) farm.add(safe);
        }
        String farmingText = selected == 0 ? "Choose farming materials in Wishkeep" : farm.isEmpty() ? "No selected domains today" : farm.get(0);
        if (farm.size() > 1) farmingText += " · " + farm.get(1);
        if (farm.size() > 2) farmingText += " +" + (farm.size() - 2) + " more";

        String resetText = "Select a game server in Wishkeep";
        String server = reminder.optString("server", "");
        if (ReminderRules.validServer(server)) {
            long remaining = Math.max(0, ReminderRules.nextResetAt(now, server) - now);
            long minutes = (remaining + 59999L) / 60000L;
            resetText = ReminderRules.serverName(server) + " · reset in " + (minutes / 60) + "h " + (minutes % 60) + "m";
        }
        return new JSONObject().put("resinText", resinText).put("sourceText", sourceText)
            .put("farmingText", farmingText).put("resetText", resetText).put("sourceAt", sourceAt).put("renderedAt", now);
    }
    private static String age(long at, long now) {
        if (now < at) return "check device clock";
        long minutes = (now - at) / 60000L;
        if (minutes < 1) return "read just now";
        if (minutes < 60) return "read " + minutes + "m ago";
        if (minutes < 1440) return "read " + (minutes / 60) + "h ago";
        return "read " + (minutes / 1440) + "d ago";
    }
    private static long number(JSONObject object, String key, long min, long max) throws Exception {
        Object raw = object.opt(key);
        if (!(raw instanceof Number)) throw new IllegalArgumentException();
        double value = ((Number) raw).doubleValue();
        if (!Double.isFinite(value) || value != Math.floor(value) || value < min || value > max) throw new IllegalArgumentException();
        return ((Number) raw).longValue();
    }
}
