package com.wishkeep.app;

import android.content.SharedPreferences;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Test double for Android's memory-before-disk commit behavior. No Android storage is used. */
final class TestPreferences implements SharedPreferences {
    private final Map<String, Object> memory = new HashMap<>(), disk = new HashMap<>();
    private final ArrayDeque<Boolean> results = new ArrayDeque<>();
    int commits;

    void failNextCommits(int count) { for (int i = 0; i < count; i++) results.add(false); }
    Object durable(String key) { return disk.get(key); }
    void restart() { memory.clear(); memory.putAll(disk); }
    @Override public Map<String, ?> getAll() { return new HashMap<>(memory); }
    @Override public String getString(String key, String fallback) { return (String) memory.getOrDefault(key, fallback); }
    @SuppressWarnings("unchecked")
    @Override public Set<String> getStringSet(String key, Set<String> fallback) {
        Set<String> value = (Set<String>) memory.getOrDefault(key, fallback);
        return value == null ? null : new HashSet<>(value);
    }
    @Override public int getInt(String key, int fallback) { return (Integer) memory.getOrDefault(key, fallback); }
    @Override public long getLong(String key, long fallback) { return (Long) memory.getOrDefault(key, fallback); }
    @Override public float getFloat(String key, float fallback) { return (Float) memory.getOrDefault(key, fallback); }
    @Override public boolean getBoolean(String key, boolean fallback) { return (Boolean) memory.getOrDefault(key, fallback); }
    @Override public boolean contains(String key) { return memory.containsKey(key); }
    @Override public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener listener) { }
    @Override public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener listener) { }
    @Override public Editor edit() {
        return new Editor() {
            private final Map<String, Object> changes = new HashMap<>();
            private boolean clearing;
            @Override public Editor putString(String key, String value) { changes.put(key, value); return this; }
            @Override public Editor putStringSet(String key, Set<String> value) {
                changes.put(key, value == null ? null : new HashSet<>(value)); return this;
            }
            @Override public Editor putInt(String key, int value) { changes.put(key, value); return this; }
            @Override public Editor putLong(String key, long value) { changes.put(key, value); return this; }
            @Override public Editor putFloat(String key, float value) { changes.put(key, value); return this; }
            @Override public Editor putBoolean(String key, boolean value) { changes.put(key, value); return this; }
            @Override public Editor remove(String key) { changes.put(key, null); return this; }
            @Override public Editor clear() { clearing = true; return this; }
            @Override public boolean commit() {
                commits++;
                if (clearing) memory.clear();
                for (Map.Entry<String, Object> entry : changes.entrySet()) {
                    if (entry.getValue() == null) memory.remove(entry.getKey());
                    else memory.put(entry.getKey(), entry.getValue());
                }
                boolean success = results.isEmpty() || results.remove();
                if (success) { disk.clear(); disk.putAll(memory); }
                return success;
            }
            @Override public void apply() { commit(); }
        };
    }
}
