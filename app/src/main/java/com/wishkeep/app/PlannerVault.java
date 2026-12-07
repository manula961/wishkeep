package com.wishkeep.app;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;

/** Device-local upgrade plans. Only the planner schema is accepted; no credentials are stored here. */
public final class PlannerVault {
    private static final String EMPTY = "{\"version\":1,\"activeId\":\"\",\"plans\":[]}";
    private final SharedPreferences preferences;

    public PlannerVault(Context context) {
        this(context.getApplicationContext().getSharedPreferences("wishkeep_plans", Context.MODE_PRIVATE));
    }

    PlannerVault(SharedPreferences preferences) { this.preferences = preferences; }

    public synchronized String state() {
        try { return sanitize(preferences.getString("state", EMPTY)).toString(); }
        catch (Exception ignored) { return errorState("Saved plans could not be read. Your wish history is unaffected."); }
    }

    public synchronized String save(String input) {
        try {
            String clean = sanitize(input).toString();
            if (!PreferenceWrites.commit(preferences, editor -> editor.putString("state", clean), "state"))
                return errorState("The plans could not be saved. Try again after freeing device storage.");
            return clean;
        } catch (Exception failure) {
            return errorState("Check the plan name and numbers. Save at most 20 plans, with 64 material counts per plan.");
        }
    }

    private String errorState(String message) {
        JSONObject state;
        try { state = sanitize(preferences.getString("state", EMPTY)); }
        catch (Exception ignored) { state = new JSONObject(); }
        try {
            if (!state.has("plans")) { state.put("version", 1); state.put("activeId", ""); state.put("plans", new JSONArray()); }
            state.put("error", message);
        } catch (Exception ignored) { }
        return state.toString();
    }

    static JSONObject sanitize(String input) throws Exception {
        if (input == null || input.length() > 131072 || input.getBytes(StandardCharsets.UTF_8).length > 131072)
            throw new IllegalArgumentException("Plan storage limit exceeded.");
        JSONObject source = new JSONObject(input);
        if (integer(source, "version", 1, 1, 1) != 1) throw new IllegalArgumentException();
        JSONArray supplied = source.getJSONArray("plans");
        if (supplied.length() > 20) throw new IllegalArgumentException();
        JSONArray plans = new JSONArray();
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < supplied.length(); i++) {
            JSONObject item = supplied.getJSONObject(i), clean = new JSONObject();
            String id = string(item, "id", 80, false);
            if (!id.matches("[A-Za-z0-9._-]+") || !ids.add(id)) throw new IllegalArgumentException();
            clean.put("id", id);
            clean.put("name", string(item, "name", 60, false));
            clean.put("updatedAt", integer(item, "updatedAt", 0, 9007199254740991L, 0));
            clean.put("input", planInput(item.getJSONObject("input")));
            plans.put(clean);
        }
        String active = string(source, "activeId", 80, true);
        if (!active.isEmpty() && !ids.contains(active)) throw new IllegalArgumentException();
        return new JSONObject().put("version", 1).put("activeId", active).put("plans", plans);
    }

    private static JSONObject planInput(JSONObject input) throws Exception {
        String kind = string(input, "kind", 16, false);
        if (!kind.equals("character") && !kind.equals("weapon") && !kind.equals("artifact") && !kind.equals("talent"))
            throw new IllegalArgumentException();
        JSONObject clean = new JSONObject().put("kind", kind);
        clean.put("entityId", string(input, "entityId", 120, true));
        clean.put("rarity", integer(input, "rarity", 3, 5, 5));
        clean.put("fromLevel", integer(input, "fromLevel", 0, 100, 1));
        clean.put("toLevel", integer(input, "toLevel", 0, 100, 90));
        clean.put("currentExp", integer(input, "currentExp", 0, 999999999, 0));
        clean.put("talentCount", integer(input, "talentCount", 1, 3, 1));
        for (String key : new String[]{"currentAscended", "targetAscended"}) {
            if (input.has(key) && !(input.get(key) instanceof Boolean)) throw new IllegalArgumentException();
            clean.put(key, input.optBoolean(key, false));
        }
        JSONObject owned = input.optJSONObject("owned"), inventory = new JSONObject();
        if (owned == null) owned = new JSONObject();
        for (String key : new String[]{"mora", "heroWit", "adventurerExp", "wandererAdvice", "mysticOre", "fineOre", "ore", "artifactExp"})
            inventory.put(key, integer(owned, key, 0, 999999999, 0));
        JSONObject materials = owned.optJSONObject("materials"), counts = new JSONObject();
        if (materials != null) {
            if (materials.length() > 64) throw new IllegalArgumentException();
            Iterator<String> keys = materials.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                if (key.isEmpty() || key.length() > 120 || key.matches(".*[\\p{Cntrl}].*")) throw new IllegalArgumentException();
                counts.put(key, integer(materials, key, 0, 999999999, 0));
            }
        }
        inventory.put("materials", counts);
        return clean.put("owned", inventory);
    }

    private static long integer(JSONObject object, String key, long minimum, long maximum, long fallback) throws Exception {
        if (!object.has(key)) return fallback;
        Object value = object.get(key);
        if (!(value instanceof Number)) throw new IllegalArgumentException();
        double number = ((Number)value).doubleValue();
        if (Double.isNaN(number) || Double.isInfinite(number) || number < minimum || number > maximum || number != Math.floor(number))
            throw new IllegalArgumentException();
        return ((Number)value).longValue();
    }

    private static String string(JSONObject object, String key, int maximum, boolean empty) throws Exception {
        Object raw = object.opt(key);
        if (raw == null && empty) return "";
        if (!(raw instanceof String)) throw new IllegalArgumentException();
        String value = ((String)raw).trim();
        if (value.length() > maximum || (!empty && value.isEmpty()) || value.matches(".*[\\p{Cntrl}].*"))
            throw new IllegalArgumentException();
        return value;
    }
}
