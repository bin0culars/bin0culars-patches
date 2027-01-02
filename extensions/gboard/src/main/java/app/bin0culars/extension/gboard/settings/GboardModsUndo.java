package app.bin0culars.extension.gboard.settings;

import android.content.Context;
import app.bin0culars.extension.gboard.settings.GboardMods.SettingEntry;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

final class GboardModsUndo {

    private static final String SWITCH_PREFIX = "switch:";
    private static final String SLIDER_PREFIX = "slider:";
    private static final String TEXT_PREFIX = "text:";

    private static Map<String, Object> baseline;
    private static Map<String, Object> latest;
    private static final Deque<Map<String, Object>> steps = new ArrayDeque<>();

    private GboardModsUndo() {
    }

    static boolean isStarted() {
        return baseline != null;
    }

    static void onOpened(Context context) {
        Map<String, Object> current = snapshot(context);
        if (baseline == null) {
            baseline = new HashMap<>(current);
            latest = current;
            steps.clear();
            return;
        }
        Set<String> resetKeys = new HashSet<>();
        for (Map.Entry<String, Object> entry : current.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();
            boolean changedElsewhere = !Objects.equals(latest.get(key), value);
            // Text prefs apply immediately, so a previous value is no longer undoable after reopening.
            boolean appliedText = key.startsWith(TEXT_PREFIX) && !Objects.equals(baseline.get(key), value);
            if (changedElsewhere || appliedText) {
                baseline.put(key, value);
                latest.put(key, value);
                resetKeys.add(key);
            }
        }
        if (!resetKeys.isEmpty()) {
            Iterator<Map<String, Object>> iterator = steps.iterator();
            while (iterator.hasNext()) {
                Map<String, Object> step = iterator.next();
                step.keySet().removeAll(resetKeys);
                if (step.isEmpty()) {
                    iterator.remove();
                }
            }
        }
    }

    static void record(Context context) {
        if (baseline == null) {
            return;
        }
        Map<String, Object> current = snapshot(context);
        Map<String, Object> previous = new HashMap<>();
        for (Map.Entry<String, Object> entry : current.entrySet()) {
            String key = entry.getKey();
            Object oldValue = latest.get(key);
            if (!Objects.equals(oldValue, entry.getValue())) {
                previous.put(key, oldValue);
            }
        }
        if (previous.isEmpty()) {
            return;
        }
        Map<String, Object> top = steps.peek();
        if (top != null && reversesTop(top, previous, current)) {
            steps.pop();
        } else {
            steps.push(previous);
        }
        latest = current;
        if (current.equals(baseline)) {
            steps.clear();
        }
    }

    static void undo(Context context) {
        if (baseline == null || steps.isEmpty()) {
            return;
        }
        Map<String, Object> step = steps.pop();
        for (Map.Entry<String, Object> entry : step.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();
            if (key.startsWith(SWITCH_PREFIX) && value instanceof Boolean) {
                GboardMods.setEnabled(key.substring(SWITCH_PREFIX.length()), (Boolean) value);
            } else if (key.startsWith(SLIDER_PREFIX) && value instanceof Integer) {
                GboardMods.setSliderValue(key.substring(SLIDER_PREFIX.length()), (Integer) value);
            } else if (key.startsWith(TEXT_PREFIX) && value instanceof String) {
                GboardMods.setGboardText(context, key.substring(TEXT_PREFIX.length()), (String) value);
            }
        }
        latest = snapshot(context);
        if (latest.equals(baseline)) {
            steps.clear();
        }
    }

    static int count() {
        return steps.size();
    }

    static boolean needsRestart() {
        if (baseline == null || latest == null) {
            return false;
        }
        for (Map.Entry<String, Object> entry : latest.entrySet()) {
            String key = entry.getKey();
            if ((key.startsWith(SWITCH_PREFIX) || key.startsWith(SLIDER_PREFIX))
                    && !Objects.equals(entry.getValue(), baseline.get(key))) {
                return true;
            }
        }
        return false;
    }

    private static boolean reversesTop(
            Map<String, Object> top,
            Map<String, Object> changedKeys,
            Map<String, Object> current) {
        if (!top.keySet().equals(changedKeys.keySet())) {
            return false;
        }
        for (Map.Entry<String, Object> entry : top.entrySet()) {
            if (!Objects.equals(entry.getValue(), current.get(entry.getKey()))) {
                return false;
            }
        }
        return true;
    }

    private static Map<String, Object> snapshot(Context context) {
        Map<String, Object> state = new HashMap<>();
        for (SettingEntry entry : GboardMods.getEntries()) {
            state.put(SWITCH_PREFIX + entry.key, GboardMods.isEnabled(entry.key));
            if (entry.slider != null) {
                state.put(SLIDER_PREFIX + entry.key, GboardMods.getSliderValue(entry.key));
            }
            if (entry.textPref != null) {
                state.put(TEXT_PREFIX + entry.textPref, GboardMods.getGboardText(context, entry.textPref));
            }
        }
        return state;
    }
}
