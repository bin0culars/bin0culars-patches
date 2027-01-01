package app.bin0culars.extension.reddit.settings;

import android.content.SharedPreferences;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

final class SettingsUndo {

    private static final String ASSISTANT_PREFIX = "assistant_";
    private static final String TEXT_SUFFIX = "_text";
    private static final String APP_LOOK_MINE_KEY = "app_look_mine";
    private static final String APP_LOOK_SELECTED_KEY = "app_look_selected";
    private static final Set<String> IGNORED_KEYS = new HashSet<>(Arrays.asList(
            "auto_captions_showing",
            "theme_migrated",
            "tab_style_migrated",
            "nav_bar_custom_feeds_known",
            "custom_feeds_drawer_list",
            "custom_feeds_drawer_collapsed"
    ));

    private static Map<String, Object> baseline;
    private static Map<String, Object> latest;
    private static final Deque<Map<String, Object>> steps = new ArrayDeque<>();

    private SettingsUndo() {
    }

    static void onOpened(SharedPreferences prefs) {
        if (prefs == null) {
            return;
        }
        Map<String, Object> current = snapshot(prefs);
        if (baseline == null || latest == null) {
            baseline = current;
            latest = copySnapshot(current);
            steps.clear();
            return;
        }
        Set<String> externalOrApplied = new HashSet<>(diffKeys(latest, current));
        for (String key : diffKeys(baseline, current)) {
            if (!needsRestart(key)) {
                externalOrApplied.add(key);
            }
        }
        for (String key : externalOrApplied) {
            if (current.containsKey(key)) {
                Object value = copyValue(current.get(key));
                baseline.put(key, value);
                latest.put(key, copyValue(value));
            } else {
                baseline.remove(key);
                latest.remove(key);
            }
            for (Map<String, Object> step : steps) {
                step.remove(key);
            }
        }
        Iterator<Map<String, Object>> it = steps.iterator();
        while (it.hasNext()) {
            if (it.next().isEmpty()) {
                it.remove();
            }
        }
        if (diffKeys(baseline, latest).isEmpty()) {
            steps.clear();
        }
    }

    static void record(SharedPreferences prefs) {
        if (prefs == null) {
            return;
        }
        Map<String, Object> current = snapshot(prefs);
        if (baseline == null || latest == null) {
            baseline = current;
            latest = copySnapshot(current);
            steps.clear();
            return;
        }
        Set<String> changed = diffKeys(latest, current);
        if (changed.isEmpty()) {
            return;
        }
        Map<String, Object> top = steps.peek();
        if (top != null && top.keySet().equals(changed) && stepMatches(top, current)) {
            steps.pop();
        } else {
            Map<String, Object> step = new HashMap<>();
            for (String key : changed) {
                step.put(key, copyValue(latest.get(key)));
            }
            steps.push(step);
        }
        latest = current;
        if (diffKeys(baseline, latest).isEmpty()) {
            steps.clear();
        }
    }

    static Set<String> undo(SharedPreferences prefs) {
        if (prefs == null || baseline == null) {
            return Collections.emptySet();
        }
        // Catch writes made without calling record() first.
        record(prefs);
        Map<String, Object> step = steps.poll();
        if (step == null) {
            return Collections.emptySet();
        }
        writeBack(prefs, step);
        latest = snapshot(prefs);
        if (diffKeys(baseline, latest).isEmpty()) {
            steps.clear();
        }
        return new HashSet<>(step.keySet());
    }

    static Set<String> discardAll(SharedPreferences prefs) {
        if (prefs == null || baseline == null) {
            return Collections.emptySet();
        }
        Map<String, Object> current = snapshot(prefs);
        Set<String> keys = diffKeys(baseline, current);
        if (!keys.isEmpty()) {
            Map<String, Object> toRestore = new HashMap<>();
            for (String key : keys) {
                toRestore.put(key, copyValue(baseline.get(key)));
            }
            writeBack(prefs, toRestore);
            latest = snapshot(prefs);
        } else {
            latest = current;
        }
        steps.clear();
        return keys;
    }

    static int count() {
        return steps.size();
    }

    static boolean needsRestart() {
        if (baseline == null || latest == null) {
            return false;
        }
        for (String key : diffKeys(baseline, latest)) {
            if (needsRestart(key)) {
                return true;
            }
        }
        return false;
    }

    private static boolean needsRestart(String key) {
        if (APP_LOOK_MINE_KEY.equals(key) || APP_LOOK_SELECTED_KEY.equals(key)) {
            return false;
        }
        BinocularsMods.SettingEntry entry = BinocularsMods.findEntry(key);
        if (entry == null && key.endsWith(TEXT_SUFFIX)) {
            entry = BinocularsMods.findEntry(key.substring(0, key.length() - TEXT_SUFFIX.length()));
        }
        return entry == null || entry.restartRequired;
    }

    private static boolean isIgnored(String key) {
        return key == null || IGNORED_KEYS.contains(key) || key.startsWith(ASSISTANT_PREFIX);
    }

    private static Map<String, Object> snapshot(SharedPreferences prefs) {
        Map<String, Object> copy = new HashMap<>();
        for (Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
            String key = entry.getKey();
            if (isIgnored(key)) {
                continue;
            }
            Object value = entry.getValue();
            if (value != null) {
                copy.put(key, copyValue(value));
            }
        }
        return copy;
    }

    private static Object copyValue(Object value) {
        if (value instanceof Set) {
            return new HashSet<>((Set<?>) value);
        }
        return value;
    }

    private static Map<String, Object> copySnapshot(Map<String, Object> source) {
        Map<String, Object> copy = new HashMap<>(source.size());
        for (Map.Entry<String, Object> entry : source.entrySet()) {
            copy.put(entry.getKey(), copyValue(entry.getValue()));
        }
        return copy;
    }

    private static Object effectiveValue(String key, Object value) {
        if (value != null) {
            return value;
        }
        BinocularsMods.SettingEntry entry = BinocularsMods.findEntry(key);
        if (entry == null) {
            return "";
        }
        if (entry.isSwitch) {
            return entry.defaultBoolean;
        }
        if (entry.isSlider) {
            return entry.defaultInt;
        }
        return entry.defaultChoice != null ? entry.defaultChoice : "";
    }

    private static boolean valuesEqual(String key, Object a, Object b) {
        return Objects.equals(effectiveValue(key, a), effectiveValue(key, b));
    }

    private static Set<String> diffKeys(Map<String, Object> a, Map<String, Object> b) {
        Set<String> allKeys = new HashSet<>(a.keySet());
        allKeys.addAll(b.keySet());
        Set<String> changed = new HashSet<>();
        for (String key : allKeys) {
            if (!valuesEqual(key, a.get(key), b.get(key))) {
                changed.add(key);
            }
        }
        return changed;
    }

    private static boolean stepMatches(Map<String, Object> step, Map<String, Object> current) {
        for (Map.Entry<String, Object> entry : step.entrySet()) {
            if (!valuesEqual(entry.getKey(), entry.getValue(), current.get(entry.getKey()))) {
                return false;
            }
        }
        return true;
    }

    @SuppressWarnings("unchecked")
    private static void writeBack(SharedPreferences prefs, Map<String, Object> values) {
        SharedPreferences.Editor editor = prefs.edit();
        for (Map.Entry<String, Object> entry : values.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();
            if (value == null) {
                editor.remove(key);
            } else if (value instanceof Boolean) {
                editor.putBoolean(key, (Boolean) value);
            } else if (value instanceof Integer) {
                editor.putInt(key, (Integer) value);
            } else if (value instanceof Long) {
                editor.putLong(key, (Long) value);
            } else if (value instanceof Float) {
                editor.putFloat(key, (Float) value);
            } else if (value instanceof String) {
                editor.putString(key, (String) value);
            } else if (value instanceof Set) {
                editor.putStringSet(key, new HashSet<>((Set<String>) value));
            }
        }
        // commit() because restartApp() exits the process immediately after.
        editor.commit();
    }
}
