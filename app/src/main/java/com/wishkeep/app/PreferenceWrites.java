package com.wishkeep.app;

import android.content.SharedPreferences;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/** Keeps rejected preference writes from becoming the process's next readable state. */
final class PreferenceWrites {
    private PreferenceWrites() { }

    /**
     * Every key changed by mutation must be named; clear() is not supported here.
     * Android changes its in-memory map before commit reports a disk failure. Restore
     * the previous values on that path, even if the compensating disk write also fails.
     * This is not a transaction spanning preferences, a database, or process death.
     */
    static boolean commit(SharedPreferences preferences, Consumer<SharedPreferences.Editor> mutation,
                          String... changedKeys) {
        synchronized (preferences) {
            Map<String, ?> current = preferences.getAll();
            Map<String, Object> previous = new HashMap<>();
            for (String key : changedKeys) {
                Object value = current.get(key);
                if (value instanceof Set<?>) value = new HashSet<>((Set<?>) value);
                previous.put(key, value);
            }
            SharedPreferences.Editor editor = preferences.edit();
            mutation.accept(editor);
            boolean saved = false;
            try {
                saved = editor.commit();
                return saved;
            } finally {
                if (!saved) {
                    SharedPreferences.Editor rollback = preferences.edit();
                    for (Map.Entry<String, Object> entry : previous.entrySet())
                        restore(rollback, entry.getKey(), entry.getValue());
                    // A second false still restores the in-memory values. The caller
                    // receives failure and must not report the attempted write as saved.
                    rollback.commit();
                }
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static void restore(SharedPreferences.Editor editor, String key, Object value) {
        if (value == null) editor.remove(key);
        else if (value instanceof String) editor.putString(key, (String) value);
        else if (value instanceof Long) editor.putLong(key, (Long) value);
        else if (value instanceof Integer) editor.putInt(key, (Integer) value);
        else if (value instanceof Boolean) editor.putBoolean(key, (Boolean) value);
        else if (value instanceof Float) editor.putFloat(key, (Float) value);
        else if (value instanceof Set<?>) editor.putStringSet(key, new HashSet<>((Set<String>) value));
        else throw new IllegalStateException("Unsupported saved preference value.");
    }
}
