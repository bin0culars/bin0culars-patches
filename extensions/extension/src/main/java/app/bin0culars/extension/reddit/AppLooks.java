package app.bin0culars.extension.reddit;

import android.content.Context;
import android.util.Log;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import app.bin0culars.extension.reddit.settings.BinocularsMods;

final class AppLooks {

    private static final String TAG = "bin0culars";

    static final String KEY = "app_look";
    static final String MINE_KEY = "app_look_mine";
    static final String SELECTED_KEY = "app_look_selected";
    static final String MINE_ID = "mine";
    static final String REDDIT_ID = "reddit";

    static final String BAR_KEY = "glass_navigation";
    static final String SEARCH_KEY = "glass_navigation_search";
    static final String HIGH_CONTRAST_KEY = "high_contrast_navigation_buttons";
    static final String TAB_STYLE_KEY = "tab_style";
    static final String CORNER_STYLE_KEY = "corner_style";
    static final String TITLE_STYLE_KEY = "title_style";
    static final String LOADING_STYLE_KEY = "loading_style";
    static final String POST_BUTTON_STYLE_KEY = "post_button_style";
    static final String POST_CARD_STYLE_KEY = "post_card_style";
    static final String AVATAR_SHAPE_KEY = "avatar_shape";

    private static final String TEXT_SUFFIX = "_text";
    private static final String CUSTOM_CHOICE = "custom";

    private static final String[] TEMPLATE_IDS = {
            "material", "ios", "oneui", "coloros", "harmonyos"
    };

    private static final String[] THEME_BASE_KEYS = {
            ThemePatch.KEY_LIGHT,
            ThemePatch.KEY_LIGHT_CANVAS,
            ThemePatch.KEY_LIGHT_SECONDARY,
            ThemePatch.KEY_DARK,
            ThemePatch.KEY_DARK_CANVAS,
            ThemePatch.KEY_DARK_SECONDARY,
            ThemePatch.KEY_ACCENT
    };

    private static final List<String> ALL_COLOR_KEYS;
    private static final List<String> CHOICE_KEYS = Collections.unmodifiableList(Arrays.asList(
            TAB_STYLE_KEY,
            CORNER_STYLE_KEY,
            TITLE_STYLE_KEY,
            LOADING_STYLE_KEY,
            POST_BUTTON_STYLE_KEY,
            POST_CARD_STYLE_KEY,
            AVATAR_SHAPE_KEY
    ));
    private static final List<String> ALL_CONTROLLABLE_KEYS;
    private static final List<AppLook> BUILT_IN;

    static {
        List<String> colorKeys = new ArrayList<>(THEME_BASE_KEYS.length * 2);
        for (String key : THEME_BASE_KEYS) {
            colorKeys.add(key);
            colorKeys.add(key + TEXT_SUFFIX);
        }
        ALL_COLOR_KEYS = Collections.unmodifiableList(colorKeys);

        List<String> allKeys = new ArrayList<>();
        allKeys.add(GlassTemplates.KEY);
        allKeys.addAll(GlassTemplates.CONTROLLED_KEYS);
        allKeys.addAll(CHOICE_KEYS);
        allKeys.addAll(ALL_COLOR_KEYS);
        ALL_CONTROLLABLE_KEYS = Collections.unmodifiableList(allKeys);

        BUILT_IN = Collections.unmodifiableList(Arrays.asList(
                buildBuiltIn("reddit", null,
                        "app_default", "app_default", "app_default", "app_default",
                        "app_default", "reddit", "app_default", ThemeColorPreset.REDDIT),
                buildBuiltIn("material", null,
                        "filled", "expressive", "expressive", "expressive",
                        "joined_tonal", "match", "app_default", ThemeColorPreset.WALLPAPER),
                buildBuiltIn("ios", Boolean.TRUE,
                        "glass", "rounder", "app_default", "app_default",
                        "app_default", "full", "app_default", ThemeColorPreset.AMOLED),
                buildBuiltIn("oneui", null,
                        "filled", "expressive", "larger", "app_default",
                        "joined", "reddit", "soft_square", ThemeColorPreset.AMOLED),
                buildBuiltIn("coloros", null,
                        "glass", "rounder", "app_default", "app_default",
                        "joined", "fade", "app_default", ThemeColorPreset.REDDIT),
                buildBuiltIn("harmonyos", Boolean.TRUE,
                        "glass", "rounder", "app_default", "app_default",
                        "app_default", "fade", "soft_square", ThemeColorPreset.REDDIT)
        ));
    }

    enum Part {
        BAR("bin0culars_app_look_part_bar"),
        SEARCH("bin0culars_app_look_part_search"),
        TABS("bin0culars_app_look_part_tabs"),
        CORNERS("bin0culars_app_look_part_corners"),
        TITLES("bin0culars_app_look_part_titles"),
        LOADING("bin0culars_app_look_part_loading"),
        BUTTONS("bin0culars_app_look_part_buttons"),
        CARDS("bin0culars_app_look_part_cards"),
        AVATARS("bin0culars_app_look_part_avatars"),
        COLORS("bin0culars_app_look_part_colors");

        final String labelKey;

        Part(String labelKey) {
            this.labelKey = labelKey;
        }
    }

    static final class AppLook {
        final String id;
        final ThemeColorPreset preset;
        final Map<String, Object> values;

        AppLook(String id, ThemeColorPreset preset, Map<String, Object> values) {
            this.id = id;
            this.preset = preset;
            this.values = Collections.unmodifiableMap(new LinkedHashMap<>(values));
        }

        boolean isMine() {
            return MINE_ID.equals(id);
        }

        String getName(Context context) {
            return BinocularsMods.getString(context, "bin0culars_app_look_" + id);
        }

        String getCardName(Context context) {
            if ("ios".equals(id)) {
                String shortName = BinocularsMods.getString(context, "bin0culars_app_look_ios_card");
                if (!shortName.isEmpty()) {
                    return shortName;
                }
            }
            return getName(context);
        }

        boolean usesOwnColors() {
            return ThemeEditorView.isSupported() && (preset == null || preset.isAvailable());
        }
    }

    static final class Change {
        final Part part;
        final String label;
        final String oldValue;
        final String newValue;
        final boolean restartRequired;

        Change(Part part, String label, String oldValue, String newValue, boolean restartRequired) {
            this.part = part;
            this.label = label;
            this.oldValue = oldValue;
            this.newValue = newValue;
            this.restartRequired = restartRequired;
        }
    }

    private AppLooks() {
    }

    static List<AppLook> builtIn() {
        return BUILT_IN;
    }

    static List<AppLook> availableLooks() {
        List<AppLook> list = new ArrayList<>(BUILT_IN.size() + 1);
        AppLook mine = mine();
        for (AppLook look : BUILT_IN) {
            list.add(look);
            if (REDDIT_ID.equals(look.id) && mine != null) {
                list.add(mine);
            }
        }
        return list;
    }

    static boolean hasMine() {
        return mine() != null;
    }

    static boolean isMineChanged(AppLook mine, AppLook current) {
        return mine != null
                && current == null
                && MINE_ID.equals(BinocularsMods.getStoredString(SELECTED_KEY, null));
    }

    static AppLook mine() {
        String raw = BinocularsMods.getStoredString(MINE_KEY, null);
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        try {
            JSONObject json = new JSONObject(raw);
            Map<String, Object> values = new LinkedHashMap<>();
            for (String key : ALL_CONTROLLABLE_KEYS) {
                if (!json.has(key) || json.isNull(key)) {
                    values.put(key, null);
                    continue;
                }
                Object val = json.opt(key);
                if (val instanceof Boolean || val instanceof Integer || val instanceof String) {
                    values.put(key, val);
                } else {
                    values.put(key, null);
                }
            }
            return new AppLook(MINE_ID, null, values);
        } catch (Throwable ex) {
            Log.e(TAG, "Failed to parse My look", ex);
            return null;
        }
    }

    static boolean saveMine() {
        try {
            Map<String, Object> stored = BinocularsMods.getStoredValues(ALL_CONTROLLABLE_KEYS);
            JSONObject json = new JSONObject();
            for (String key : ALL_CONTROLLABLE_KEYS) {
                Object val = stored.get(key);
                if (val instanceof Boolean) {
                    json.put(key, (boolean) (Boolean) val);
                } else if (val instanceof Integer) {
                    json.put(key, (int) (Integer) val);
                } else if (val instanceof String) {
                    json.put(key, val);
                }
            }
            Map<String, Object> writes = new LinkedHashMap<>();
            writes.put(MINE_KEY, json.toString());
            writes.put(SELECTED_KEY, MINE_ID);
            BinocularsMods.putStoredValues(writes);
            return true;
        } catch (Throwable ex) {
            Log.e(TAG, "Failed to save My look", ex);
            return false;
        }
    }

    static boolean removeMine() {
        AppLook current = current();
        if (current != null && current.isMine()) {
            AppLook reddit = builtInById(REDDIT_ID);
            if (reddit != null) {
                Map<String, Object> writes = writesFor(reddit);
                writes.put(MINE_KEY, null);
                BinocularsMods.putStoredValues(writes);
                return true;
            }
        }
        Map<String, Object> writes = new LinkedHashMap<>();
        writes.put(MINE_KEY, null);
        if (MINE_ID.equals(BinocularsMods.getStoredString(SELECTED_KEY, null))) {
            writes.put(SELECTED_KEY, null);
        }
        BinocularsMods.putStoredValues(writes);
        return false;
    }

    private static AppLook builtInById(String id) {
        for (AppLook look : BUILT_IN) {
            if (id.equals(look.id)) {
                return look;
            }
        }
        return null;
    }

    static void select(AppLook look) {
        if (look == null) {
            return;
        }
        BinocularsMods.putStoredString(SELECTED_KEY, look.id);
    }

    static AppLook current() {
        Map<String, Object> stored = BinocularsMods.getStoredValues(ALL_CONTROLLABLE_KEYS);
        String selectedId = BinocularsMods.getStoredString(SELECTED_KEY, null);
        AppLook mine = mine();
        List<AppLook> candidates = new ArrayList<>(BUILT_IN.size() + 1);
        if (mine != null) {
            candidates.add(mine);
        }
        candidates.addAll(BUILT_IN);
        if (selectedId != null && !selectedId.isEmpty()) {
            for (int i = 0; i < candidates.size(); i++) {
                if (selectedId.equals(candidates.get(i).id)) {
                    AppLook selected = candidates.remove(i);
                    candidates.add(0, selected);
                    break;
                }
            }
        }
        for (AppLook look : candidates) {
            if (matchesAll(stored, look)) {
                return look;
            }
        }
        return null;
    }

    static List<Change> changes(Context context, AppLook look) {
        if (look == null) {
            return Collections.emptyList();
        }
        Map<String, Object> stored = BinocularsMods.getStoredValues(ALL_CONTROLLABLE_KEYS);
        List<Change> result = new ArrayList<>();

        boolean barNow = isBarEnabled(stored);
        boolean barLook = isBarEnabled(look.values);
        boolean bothBarsOff = !barNow && !barLook;

        // BAR
        boolean barDiff = false;
        boolean barRestart = false;
        for (String key : GlassTemplates.CONTROLLED_KEYS) {
            if (SEARCH_KEY.equals(key) || !BinocularsMods.hasSetting(key)) {
                continue;
            }
            if (bothBarsOff && !BAR_KEY.equals(key) && !HIGH_CONTRAST_KEY.equals(key)) {
                continue;
            }
            if (!valuesEqual(key, stored.get(key), look.values.get(key))) {
                barDiff = true;
                if (BinocularsMods.requiresRestart(key)) {
                    barRestart = true;
                }
            }
        }
        if (barDiff) {
            String oldLabel = templateLabel(context, currentTemplateId(stored));
            String newLabel = look.isMine()
                    ? templateLabel(context, templateIdForValues(look.values, false))
                    : templateLabel(context, look.id);
            result.add(new Change(Part.BAR, partLabel(context, Part.BAR), oldLabel, newLabel, barRestart));
        }

        // SEARCH
        if (BinocularsMods.hasSetting(SEARCH_KEY) && !bothBarsOff) {
            boolean searchNow = BinocularsMods.isEnabled(SEARCH_KEY);
            boolean searchLook = isSearchEnabledInLook(look.values, barLook);
            if (searchNow != searchLook) {
                String on = BinocularsMods.getString(context, "bin0culars_app_look_on");
                String off = BinocularsMods.getString(context, "bin0culars_app_look_off");
                result.add(new Change(
                        Part.SEARCH,
                        partLabel(context, Part.SEARCH),
                        searchNow ? on : off,
                        searchLook ? on : off,
                        BinocularsMods.requiresRestart(SEARCH_KEY)));
            }
        }

        // Choice parts
        addChoiceChange(context, result, stored, look, Part.TABS, TAB_STYLE_KEY);
        addChoiceChange(context, result, stored, look, Part.CORNERS, CORNER_STYLE_KEY);
        addChoiceChange(context, result, stored, look, Part.TITLES, TITLE_STYLE_KEY);
        addChoiceChange(context, result, stored, look, Part.LOADING, LOADING_STYLE_KEY);
        addChoiceChange(context, result, stored, look, Part.BUTTONS, POST_BUTTON_STYLE_KEY);
        addChoiceChange(context, result, stored, look, Part.CARDS, POST_CARD_STYLE_KEY);
        addChoiceChange(context, result, stored, look, Part.AVATARS, AVATAR_SHAPE_KEY);

        // COLORS
        if (look.usesOwnColors()) {
            boolean colorDiff = false;
            boolean colorRestart = false;
            for (String key : THEME_BASE_KEYS) {
                if (isAccentKey(key) && !ThemePatch.isAccentSupported()) {
                    continue;
                }
                if (!valuesEqual(key, stored.get(key), look.values.get(key))) {
                    colorDiff = true;
                    if (BinocularsMods.requiresRestart(key)) {
                        colorRestart = true;
                    }
                    continue;
                }
                if (CUSTOM_CHOICE.equals(effectiveString(key, stored.get(key)))
                        && CUSTOM_CHOICE.equals(effectiveString(key, look.values.get(key)))) {
                    String textKey = key + TEXT_SUFFIX;
                    if (!textValuesEqual(stored.get(textKey), look.values.get(textKey))) {
                        colorDiff = true;
                        if (BinocularsMods.requiresRestart(key)) {
                            colorRestart = true;
                        }
                    }
                }
            }
            if (colorDiff) {
                String oldLabel = currentColorLabel(context);
                String newLabel = look.preset != null
                        ? look.preset.getName(context)
                        : matchingColorLabel(context, look.values);
                result.add(new Change(Part.COLORS, partLabel(context, Part.COLORS), oldLabel, newLabel, colorRestart));
            }
        }

        return result;
    }

    static void apply(AppLook look) {
        if (look == null) {
            return;
        }
        BinocularsMods.putStoredValues(writesFor(look));
    }

    private static Map<String, Object> writesFor(AppLook look) {
        Map<String, Object> writes = new LinkedHashMap<>();
        boolean anyBarSupported = false;
        for (String key : GlassTemplates.CONTROLLED_KEYS) {
            if (!BinocularsMods.hasSetting(key)) {
                continue;
            }
            if (!SEARCH_KEY.equals(key)) {
                anyBarSupported = true;
            }
            writes.put(key, look.values.get(key));
        }
        if (anyBarSupported && BinocularsMods.hasSetting(GlassTemplates.KEY)) {
            writes.put(GlassTemplates.KEY, look.values.get(GlassTemplates.KEY));
        }
        for (String key : CHOICE_KEYS) {
            String target = choiceValueForSupport(key, look.values.get(key));
            if (target != null && BinocularsMods.hasChoice(key, target)) {
                writes.put(key, look.values.get(key));
            }
        }
        if (look.usesOwnColors()) {
            Map<String, Object> colorSource = look.preset != null ? look.preset.storedValues() : look.values;
            for (String key : ALL_COLOR_KEYS) {
                if (isAccentKey(key) && !ThemePatch.isAccentSupported()) {
                    continue;
                }
                if (look.preset != null && !colorSource.containsKey(key)) {
                    continue;
                }
                writes.put(key, colorSource.get(key));
            }
        }
        writes.put(SELECTED_KEY, look.id);
        return writes;
    }

    private static AppLook buildBuiltIn(
            String id,
            Boolean searchOverride,
            String tabStyle,
            String cornerStyle,
            String titleStyle,
            String loadingStyle,
            String postButtonStyle,
            String postCardStyle,
            String avatarShape,
            ThemeColorPreset preset) {
        Map<String, Object> map = new LinkedHashMap<>();
        boolean isReset = REDDIT_ID.equals(id);
        Map<String, Object> templateValues = isReset ? null : GlassTemplates.values(id);
        for (String key : GlassTemplates.CONTROLLED_KEYS) {
            map.put(key, isReset ? null : templateValues.get(key));
        }
        if (searchOverride != null) {
            map.put(SEARCH_KEY, searchOverride);
        }
        map.put(GlassTemplates.KEY, id);
        map.put(TAB_STYLE_KEY, tabStyle);
        map.put(CORNER_STYLE_KEY, cornerStyle);
        map.put(TITLE_STYLE_KEY, titleStyle);
        map.put(LOADING_STYLE_KEY, loadingStyle);
        map.put(POST_BUTTON_STYLE_KEY, postButtonStyle);
        map.put(POST_CARD_STYLE_KEY, postCardStyle);
        map.put(AVATAR_SHAPE_KEY, avatarShape);
        map.putAll(preset.storedValues());
        return new AppLook(id, preset, map);
    }

    private static boolean matchesAll(Map<String, Object> stored, AppLook look) {
        boolean barNow = isBarEnabled(stored);
        boolean barLook = isBarEnabled(look.values);
        boolean bothBarsOff = !barNow && !barLook;

        for (String key : GlassTemplates.CONTROLLED_KEYS) {
            if (!BinocularsMods.hasSetting(key)) {
                continue;
            }
            if (SEARCH_KEY.equals(key)) {
                if (!bothBarsOff && BinocularsMods.isEnabled(SEARCH_KEY) != isSearchEnabledInLook(look.values, barLook)) {
                    return false;
                }
                continue;
            }
            if (bothBarsOff && !BAR_KEY.equals(key) && !HIGH_CONTRAST_KEY.equals(key)) {
                continue;
            }
            if (!valuesEqual(key, stored.get(key), look.values.get(key))) {
                return false;
            }
        }
        for (String key : CHOICE_KEYS) {
            String target = choiceValueForSupport(key, look.values.get(key));
            if (target == null || !BinocularsMods.hasChoice(key, target)) {
                continue;
            }
            if (!valuesEqual(key, stored.get(key), look.values.get(key))) {
                return false;
            }
        }
        if (look.usesOwnColors()) {
            for (String key : THEME_BASE_KEYS) {
                if (isAccentKey(key) && !ThemePatch.isAccentSupported()) {
                    continue;
                }
                if (!valuesEqual(key, stored.get(key), look.values.get(key))) {
                    return false;
                }
                if (CUSTOM_CHOICE.equals(effectiveString(key, stored.get(key)))
                        && CUSTOM_CHOICE.equals(effectiveString(key, look.values.get(key)))) {
                    String textKey = key + TEXT_SUFFIX;
                    if (!textValuesEqual(stored.get(textKey), look.values.get(textKey))) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    private static void addChoiceChange(
            Context context,
            List<Change> result,
            Map<String, Object> stored,
            AppLook look,
            Part part,
            String key) {
        String target = choiceValueForSupport(key, look.values.get(key));
        if (target == null || !BinocularsMods.hasChoice(key, target)) {
            return;
        }
        String oldVal = effectiveString(key, stored.get(key));
        String newVal = effectiveString(key, look.values.get(key));
        if (!Objects.equals(oldVal, newVal)) {
            result.add(new Change(
                    part,
                    partLabel(context, part),
                    choiceLabel(context, key, oldVal),
                    choiceLabel(context, key, newVal),
                    BinocularsMods.requiresRestart(key)));
        }
    }

    private static String choiceValueForSupport(String key, Object value) {
        Object effective = effectiveValue(key, value);
        return effective instanceof String && !((String) effective).isEmpty() ? (String) effective : null;
    }

    private static boolean isBarEnabled(Map<String, Object> values) {
        if (!BinocularsMods.hasSetting(BAR_KEY)) {
            return false;
        }
        return Boolean.TRUE.equals(effectiveValue(BAR_KEY, values.get(BAR_KEY)));
    }

    private static boolean isSearchEnabledInLook(Map<String, Object> values, boolean barLook) {
        if (BinocularsMods.hasSetting(BAR_KEY) && !barLook) {
            return false;
        }
        return Boolean.TRUE.equals(effectiveValue(SEARCH_KEY, values.get(SEARCH_KEY)));
    }

    private static Object effectiveValue(String key, Object raw) {
        if (raw != null) {
            return raw;
        }
        Object def = BinocularsMods.getDefaultValue(key);
        return def != null ? def : "";
    }

    private static String effectiveString(String key, Object raw) {
        Object eff = effectiveValue(key, raw);
        return eff instanceof String ? (String) eff : String.valueOf(eff);
    }

    private static boolean valuesEqual(String key, Object a, Object b) {
        return Objects.equals(effectiveValue(key, a), effectiveValue(key, b));
    }

    private static boolean textValuesEqual(Object a, Object b) {
        String sa = a instanceof String ? ((String) a).trim() : "";
        String sb = b instanceof String ? ((String) b).trim() : "";
        return sa.equalsIgnoreCase(sb);
    }

    private static boolean isAccentKey(String key) {
        return ThemePatch.KEY_ACCENT.equals(key) || (ThemePatch.KEY_ACCENT + TEXT_SUFFIX).equals(key);
    }

    private static String currentTemplateId(Map<String, Object> stored) {
        return templateIdForValues(stored, true);
    }

    private static String templateIdForValues(Map<String, Object> values, boolean allowMineTemplate) {
        if (BinocularsMods.hasSetting(BAR_KEY) && !isBarEnabled(values)) {
            if (!BinocularsMods.hasSetting(HIGH_CONTRAST_KEY)
                    || valuesEqual(HIGH_CONTRAST_KEY, values.get(HIGH_CONTRAST_KEY), null)) {
                return REDDIT_ID;
            }
            return GlassTemplates.CUSTOM;
        }
        for (String id : TEMPLATE_IDS) {
            if (barKeysMatch(values, GlassTemplates.values(id))) {
                return id;
            }
        }
        if (allowMineTemplate) {
            Map<String, Object> mineTemplate = GlassTemplates.mineValues(BinocularsMods.getPreferences());
            if (mineTemplate != null && barKeysMatch(values, mineTemplate)) {
                return GlassTemplates.MINE;
            }
        }
        return GlassTemplates.CUSTOM;
    }

    private static boolean barKeysMatch(Map<String, Object> a, Map<String, Object> b) {
        for (String key : GlassTemplates.CONTROLLED_KEYS) {
            if (SEARCH_KEY.equals(key) || !BinocularsMods.hasSetting(key)) {
                continue;
            }
            if (!valuesEqual(key, a.get(key), b.get(key))) {
                return false;
            }
        }
        return true;
    }

    private static String currentColorLabel(Context context) {
        for (ThemeColorPreset preset : ThemeColorPreset.values()) {
            if (preset.isAvailable() && preset.matches()) {
                return preset.getName(context);
            }
        }
        return BinocularsMods.getString(context, "bin0culars_app_look_custom");
    }

    private static String matchingColorLabel(Context context, Map<String, Object> values) {
        for (ThemeColorPreset preset : ThemeColorPreset.values()) {
            if (!preset.isAvailable()) {
                continue;
            }
            Map<String, Object> presetValues = preset.storedValues();
            boolean matches = true;
            for (String key : THEME_BASE_KEYS) {
                if (isAccentKey(key) && !ThemePatch.isAccentSupported()) {
                    continue;
                }
                if (!valuesEqual(key, values.get(key), presetValues.get(key))) {
                    matches = false;
                    break;
                }
                if (CUSTOM_CHOICE.equals(effectiveString(key, presetValues.get(key)))) {
                    String textKey = key + TEXT_SUFFIX;
                    if (!textValuesEqual(values.get(textKey), presetValues.get(textKey))) {
                        matches = false;
                        break;
                    }
                }
            }
            if (matches) {
                return preset.getName(context);
            }
        }
        return BinocularsMods.getString(context, "bin0culars_app_look_custom");
    }

    private static String partLabel(Context context, Part part) {
        return BinocularsMods.getString(context, part.labelKey);
    }

    private static String choiceLabel(Context context, String key, String value) {
        String label = BinocularsMods.getString(context, "bin0culars_" + key + "_choice_" + value);
        return !label.isEmpty() ? label : value;
    }

    private static String templateLabel(Context context, String id) {
        String label = BinocularsMods.getString(
                context, "bin0culars_" + GlassTemplates.KEY + "_choice_" + id);
        return !label.isEmpty() ? label : id;
    }
}
