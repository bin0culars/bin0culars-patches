package app.bin0culars.extension.gboard.settings;

import android.content.Context;
import android.content.SharedPreferences;
import android.preference.PreferenceManager;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class GboardMods {

    private static final String PREFS_NAME = "bin0culars_mods";
    private static final String[] SECTION_ORDER = {
        "voice", "typing", "layout", "privacy", "appearance", "misc"
    };

    private static volatile Context appContext;
    private static volatile SharedPreferences cachedPrefs;
    private static volatile Registry cachedRegistry;

    public static final class FlagOverride {
        public final String name;
        public final Object value;

        FlagOverride(String name, Object value) {
            this.name = name;
            this.value = value;
        }
    }

    public static final class SettingEntry {
        public final String key;
        public final String sectionId;
        public final boolean defaultBoolean;
        public final List<FlagOverride> flags;
        public final String textPref;

        SettingEntry(
                String key,
                String sectionId,
                boolean defaultBoolean,
                List<FlagOverride> flags,
                String textPref) {
            this.key = key;
            this.sectionId = sectionId;
            this.defaultBoolean = defaultBoolean;
            this.flags = Collections.unmodifiableList(flags);
            this.textPref = textPref;
        }
    }

    private static final class FlagBinding {
        final String settingKey;
        final Object value;

        FlagBinding(String settingKey, Object value) {
            this.settingKey = settingKey;
            this.value = value;
        }
    }

    private static final class Registry {
        final List<SettingEntry> entries;
        final Map<String, SettingEntry> entryByKey;
        final Map<String, List<FlagBinding>> flagBindings;

        Registry(
                List<SettingEntry> entries,
                Map<String, SettingEntry> entryByKey,
                Map<String, List<FlagBinding>> flagBindings) {
            this.entries = Collections.unmodifiableList(entries);
            this.entryByKey = Collections.unmodifiableMap(entryByKey);
            this.flagBindings = Collections.unmodifiableMap(flagBindings);
        }
    }

    private GboardMods() {
    }

    private static String registryData() {
        // Replaced at patch time.
        return "";
    }

    private static Registry getRegistry() {
        Registry current = cachedRegistry;
        if (current != null) {
            return current;
        }
        synchronized (GboardMods.class) {
            if (cachedRegistry != null) {
                return cachedRegistry;
            }
            cachedRegistry = parseRegistry(registryData());
            return cachedRegistry;
        }
    }

    private static Registry parseRegistry(String data) {
        if (data == null || data.isEmpty()) {
            return new Registry(
                    Collections.emptyList(),
                    Collections.emptyMap(),
                    Collections.emptyMap());
        }
        List<SettingEntry> entries = new ArrayList<>();
        Map<String, SettingEntry> entryByKey = new HashMap<>();
        Map<String, List<FlagBinding>> flagBindings = new HashMap<>();

        String[] lines = data.split("\n");
        for (String line : lines) {
            if (line.isEmpty()) {
                continue;
            }
            String[] parts = line.split("\\|", -1);
            if (parts.length < 4) {
                continue;
            }
            String key = parts[0];
            String sectionId = parts[1];
            boolean defaultBoolean = "1".equals(parts[2]);
            List<FlagOverride> flags = parseFlags(parts[3]);
            if (key.isEmpty() || sectionId.isEmpty() || flags.isEmpty()) {
                continue;
            }
            String textPref = parts.length > 4 && !parts[4].isEmpty() ? parts[4] : null;
            SettingEntry entry = new SettingEntry(key, sectionId, defaultBoolean, flags, textPref);
            entries.add(entry);
            entryByKey.put(key, entry);
            for (FlagOverride flag : flags) {
                flagBindings
                        .computeIfAbsent(flag.name, ignored -> new ArrayList<>())
                        .add(new FlagBinding(key, flag.value));
            }
        }
        return new Registry(entries, entryByKey, flagBindings);
    }

    private static List<FlagOverride> parseFlags(String rawFlags) {
        if (rawFlags == null || rawFlags.isEmpty()) {
            return Collections.emptyList();
        }
        String[] tokens = rawFlags.split(";", -1);
        List<FlagOverride> flags = new ArrayList<>(tokens.length);
        for (String token : tokens) {
            int eq = token.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            int colon = token.indexOf(':', eq + 1);
            if (colon <= eq + 1) {
                continue;
            }
            String flagName = token.substring(0, eq);
            String type = token.substring(eq + 1, colon);
            String rawValue = token.substring(colon + 1);
            Object parsed = parseTypedValue(type, rawValue);
            if (parsed != null) {
                flags.add(new FlagOverride(flagName, parsed));
            }
        }
        return flags;
    }

    private static Object parseTypedValue(String type, String rawValue) {
        try {
            switch (type) {
                case "b":
                    return "1".equals(rawValue) || "true".equalsIgnoreCase(rawValue);
                case "l":
                    return Long.valueOf(rawValue);
                case "d":
                    return Double.valueOf(rawValue);
                case "s":
                    return rawValue;
                default:
                    return null;
            }
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    static void cacheContext(Context context) {
        if (appContext == null && context != null) {
            Context app = context.getApplicationContext();
            appContext = app != null ? app : context;
        }
    }

    private static Context getApplicationContext() {
        if (appContext != null) {
            return appContext;
        }
        try {
            Context context = (Context) Class.forName("android.app.ActivityThread")
                    .getMethod("currentApplication")
                    .invoke(null);
            if (context != null) {
                appContext = context;
            }
        } catch (Throwable ignored) {
        }
        return appContext;
    }

    private static SharedPreferences getPrefs() {
        SharedPreferences current = cachedPrefs;
        if (current != null) {
            return current;
        }
        synchronized (GboardMods.class) {
            if (cachedPrefs != null) {
                return cachedPrefs;
            }
            Context context = getApplicationContext();
            if (context == null) {
                return null;
            }
            try {
                Context storageContext = context.createDeviceProtectedStorageContext();
                if (storageContext == null) {
                    storageContext = context;
                }
                cachedPrefs = storageContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            } catch (Throwable ignored) {
                return null;
            }
            return cachedPrefs;
        }
    }

    public static boolean isStorageReady() {
        return getPrefs() != null;
    }

    public static boolean isManagedFlag(String flagName) {
        return flagName != null && getRegistry().flagBindings.containsKey(flagName);
    }

    public static Object resolveFlagOverride(String flagName) {
        if (flagName == null) {
            return null;
        }
        List<FlagBinding> bindings = getRegistry().flagBindings.get(flagName);
        if (bindings == null) {
            return null;
        }
        Object winner = null;
        for (FlagBinding binding : bindings) {
            if (isEnabled(binding.settingKey)) {
                winner = binding.value;
            }
        }
        return winner;
    }

    public static List<SettingEntry> getEntries() {
        return getRegistry().entries;
    }

    public static List<String> getOrderedSections() {
        List<SettingEntry> entries = getEntries();
        if (entries.isEmpty()) {
            return Collections.emptyList();
        }
        Set<String> present = new LinkedHashSet<>();
        for (SettingEntry entry : entries) {
            present.add(entry.sectionId);
        }
        List<String> ordered = new ArrayList<>(present.size());
        for (String sectionId : SECTION_ORDER) {
            if (present.remove(sectionId)) {
                ordered.add(sectionId);
            }
        }
        ordered.addAll(present);
        return Collections.unmodifiableList(ordered);
    }

    public static boolean isEnabled(String key) {
        SettingEntry entry = getRegistry().entryByKey.get(key);
        if (entry == null) {
            return false;
        }
        try {
            SharedPreferences prefs = getPrefs();
            if (prefs == null) {
                return entry.defaultBoolean;
            }
            return prefs.getBoolean(entry.key, entry.defaultBoolean);
        } catch (Throwable ignored) {
            return entry.defaultBoolean;
        }
    }

    public static void setEnabled(String key, boolean enabled) {
        try {
            SharedPreferences prefs = getPrefs();
            if (prefs != null) {
                prefs.edit().putBoolean(key, enabled).commit();
            }
        } catch (Throwable ignored) {
        }
    }

    private static SharedPreferences getGboardDefaultPrefs(Context context) {
        if (context == null) {
            return null;
        }
        try {
            Context storageContext = context.isDeviceProtectedStorage()
                    ? context
                    : context.createDeviceProtectedStorageContext();
            if (storageContext == null) {
                storageContext = context;
            }
            return PreferenceManager.getDefaultSharedPreferences(storageContext);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static String getGboardText(Context context, String prefKey) {
        if (prefKey == null || prefKey.isEmpty()) {
            return "";
        }
        try {
            SharedPreferences prefs = getGboardDefaultPrefs(context);
            if (prefs == null) {
                return "";
            }
            String value = prefs.getString(prefKey, "");
            return value != null ? value : "";
        } catch (Throwable ignored) {
            return "";
        }
    }

    public static boolean setGboardText(Context context, String prefKey, String value) {
        if (prefKey == null || prefKey.isEmpty()) {
            return false;
        }
        try {
            SharedPreferences prefs = getGboardDefaultPrefs(context);
            if (prefs == null) {
                return false;
            }
            SharedPreferences.Editor editor = prefs.edit();
            if (value == null || value.isEmpty()) {
                editor.remove(prefKey);
            } else {
                editor.putString(prefKey, value);
            }
            return editor.commit();
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static String getString(Context context, String name) {
        if (context == null || name == null) {
            return "";
        }
        try {
            int id = context.getResources().getIdentifier(name, "string", context.getPackageName());
            if (id != 0) {
                return context.getString(id);
            }
        } catch (Throwable ignored) {
        }
        return "";
    }
}
