package app.bin0culars.extension.reddit.settings;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import app.bin0culars.extension.reddit.AppLookCardsView;
import app.bin0culars.extension.reddit.GlassTemplates;
import app.bin0culars.extension.reddit.LivePreview;
import app.bin0culars.extension.reddit.NavigationBarPreview;
import app.bin0culars.extension.reddit.NavigationExtrasPreview;
import app.bin0culars.extension.reddit.PreviewPane;
import app.bin0culars.extension.reddit.SettingsNamePatch;
import app.bin0culars.extension.reddit.ShapesPreview;
import app.bin0culars.extension.reddit.TabsPreview;
import app.bin0culars.extension.reddit.ThemeEditorView;
import app.bin0culars.extension.reddit.ThemePreview;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class BinocularsMods {

    public interface CustomRow {
        String getSummary(Context context);

        void open(Context context, Runnable onChanged);
    }

    private static final String TAG = "bin0culars";
    private static final String PREFS_NAME = "bin0culars_mods";
    private static final float PINNED_PREVIEW_MAX_HEIGHT_RATIO = 0.34f;
    private static final String[] SECTION_ORDER = {
        "feed",
        "posts",
        "comments",
        "media",
        "appearance",
        "appearance_colors",
        "theme_colors",
        "appearance_shapes",
        "appearance_posts",
        "appearance_tabs",
        "navigation",
        "links",
        "privacy",
        "inbox",
        "misc",
        "about"
    };

    private static Context appContext;
    private static SharedPreferences cachedPrefs;
    private static List<SettingEntry> registryEntries;
    private static Dialog shownDialog;
    private static DialogState shownState;
    private static final Map<String, CustomRow> customRowInstances = new HashMap<>();

    static final class SettingEntry {
        final String key;
        final String sectionId;
        final String parentKey;
        final String groupId;
        final String textChoice;
        final boolean isSwitch;
        final boolean defaultBoolean;
        final String defaultChoice;
        final List<String> choiceValues;
        final boolean isSlider;
        final int sliderMin;
        final int sliderMax;
        final int sliderStep;
        final String sliderUnit;
        final int defaultInt;
        final String customRowClass;
        final boolean restartRequired;
        final String blockedByKey;

        SettingEntry(
                String key,
                String sectionId,
                String parentKey,
                String groupId,
                String textChoice,
                boolean isSwitch,
                boolean defaultBoolean,
                String defaultChoice,
                List<String> choiceValues,
                boolean isSlider,
                int sliderMin,
                int sliderMax,
                int sliderStep,
                String sliderUnit,
                int defaultInt,
                String customRowClass,
                boolean restartRequired,
                String blockedByKey) {
            this.key = key;
            this.sectionId = sectionId;
            this.parentKey = parentKey != null && !parentKey.isEmpty() ? parentKey : null;
            this.groupId = groupId != null && !groupId.isEmpty() ? groupId : null;
            this.textChoice = textChoice != null && !textChoice.isEmpty() ? textChoice : null;
            this.isSwitch = isSwitch;
            this.defaultBoolean = defaultBoolean;
            this.defaultChoice = defaultChoice;
            this.choiceValues = Collections.unmodifiableList(choiceValues);
            this.isSlider = isSlider;
            this.sliderMin = sliderMin;
            this.sliderMax = sliderMax;
            this.sliderStep = sliderStep;
            this.sliderUnit = sliderUnit;
            this.defaultInt = defaultInt;
            this.customRowClass = customRowClass;
            this.restartRequired = restartRequired;
            this.blockedByKey = blockedByKey != null && !blockedByKey.isEmpty() ? blockedByKey : null;
        }
    }

    static final class RowViewHolder {
        final SettingEntry entry;
        final View rowView;
        final TextView summaryView;
        final Switch switchView;
        final TextView choiceLabelView;
        final SeekBar seekBar;
        View needsView;

        RowViewHolder(
                SettingEntry entry,
                View rowView,
                TextView summaryView,
                Switch switchView,
                TextView choiceLabelView,
                SeekBar seekBar) {
            this.entry = entry;
            this.rowView = rowView;
            this.summaryView = summaryView;
            this.switchView = switchView;
            this.choiceLabelView = choiceLabelView;
            this.seekBar = seekBar;
        }
    }

    private static String registryData() {
        // Modified during patching.
        return "";
    }

    static synchronized List<SettingEntry> getEntries() {
        if (registryEntries != null) {
            return registryEntries;
        }
        String data = registryData();
        if (data == null || data.isEmpty()) {
            registryEntries = Collections.emptyList();
            return registryEntries;
        }
        List<SettingEntry> entries = new ArrayList<>();
        String[] lines = data.split("\n");
        for (String line : lines) {
            if (line.isEmpty()) {
                continue;
            }
            String[] parts = line.split("\\|", -1);
            if (parts.length < 6) {
                continue;
            }
            String key = parts[0];
            String sectionId = parts[1];
            String parentKey = parts[2].isEmpty() ? null : parts[2];
            String groupId = parts.length > 6 && !parts[6].isEmpty() ? parts[6] : null;
            String textChoice = parts.length > 7 && !parts[7].isEmpty() ? parts[7] : null;
            boolean restartRequired = parts.length <= 8 || !"0".equals(parts[8]);
            String blockedByKey = parts.length > 9 && !parts[9].isEmpty() ? parts[9] : null;
            String type = parts[3];
            boolean isSlider = "N".equalsIgnoreCase(type);
            boolean isSwitch = "S".equalsIgnoreCase(type);
            boolean isCustomRow = "A".equalsIgnoreCase(type);
            boolean defaultBoolean = false;
            String defaultChoice = null;
            int defaultInt = 0;
            int sliderMin = 0;
            int sliderMax = 0;
            int sliderStep = 0;
            String sliderUnit = "";
            String customRowClass = null;
            List<String> choiceValues = new ArrayList<>();

            if (isSlider) {
                try {
                    defaultInt = Integer.parseInt(parts[4]);
                    String[] sliderParts = parts[5].split(",", -1);
                    if (sliderParts.length < 3) {
                        continue;
                    }
                    sliderMin = Integer.parseInt(sliderParts[0]);
                    sliderMax = Integer.parseInt(sliderParts[1]);
                    sliderStep = Integer.parseInt(sliderParts[2]);
                    sliderUnit = sliderParts.length > 3 ? sliderParts[3] : "";
                } catch (Throwable ignored) {
                    continue;
                }
            } else if (isSwitch) {
                defaultBoolean = "1".equals(parts[4]);
            } else if (isCustomRow) {
                if (parts[5].isEmpty()) {
                    continue;
                }
                customRowClass = parts[5];
            } else {
                defaultChoice = parts[4];
                if (!parts[5].isEmpty()) {
                    String[] cv = parts[5].split(",");
                    for (String c : cv) {
                        if (!c.isEmpty()) {
                            choiceValues.add(c);
                        }
                    }
                }
            }
            entries.add(
                    new SettingEntry(
                            key,
                            sectionId,
                            parentKey,
                            groupId,
                            textChoice,
                            isSwitch,
                            defaultBoolean,
                            defaultChoice,
                            choiceValues,
                            isSlider,
                            sliderMin,
                            sliderMax,
                            sliderStep,
                            sliderUnit,
                            defaultInt,
                            customRowClass,
                            restartRequired,
                            blockedByKey));
        }
        registryEntries = Collections.unmodifiableList(entries);
        return registryEntries;
    }

    static SettingEntry findEntry(String key) {
        if (key == null) {
            return null;
        }
        for (SettingEntry entry : getEntries()) {
            if (key.equals(entry.key)) {
                return entry;
            }
        }
        return null;
    }

    public static Context getApplicationContext() {
        if (appContext != null) {
            return appContext;
        }
        try {
            appContext = (Context) Class.forName("android.app.ActivityThread")
                    .getMethod("currentApplication")
                    .invoke(null);
        } catch (Throwable ignored) {
        }
        return appContext;
    }

    private static synchronized SharedPreferences getPrefs() {
        if (cachedPrefs != null) {
            return cachedPrefs;
        }
        Context context = getApplicationContext();
        if (context != null) {
            cachedPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        }
        return cachedPrefs;
    }

    public static boolean hasSetting(String key) {
        return findEntry(key) != null;
    }

    public static boolean isEnabled(String key) {
        try {
            SettingEntry entry = findEntry(key);
            if (entry == null || !entry.isSwitch) {
                return false;
            }
            if (entry.parentKey != null && !isEnabled(entry.parentKey)) {
                return false;
            }
            if (entry.blockedByKey != null && isEnabled(entry.blockedByKey)) {
                return false;
            }
            SharedPreferences prefs = getPrefs();
            if (prefs == null) {
                return entry.defaultBoolean;
            }
            return prefs.getBoolean(entry.key, entry.defaultBoolean);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static int getInt(String key) {
        SettingEntry entry = null;
        try {
            entry = findEntry(key);
            if (entry == null || !entry.isSlider) {
                return 0;
            }
            SharedPreferences prefs = getPrefs();
            int val = prefs != null ? prefs.getInt(entry.key, entry.defaultInt) : entry.defaultInt;
            if (val < entry.sliderMin) {
                return entry.sliderMin;
            }
            if (val > entry.sliderMax) {
                return entry.sliderMax;
            }
            return val;
        } catch (Throwable ignored) {
            return entry != null && entry.isSlider ? entry.defaultInt : 0;
        }
    }

    public static boolean hasChoice(String key, String value) {
        if (value == null) {
            return false;
        }
        SettingEntry entry = findEntry(key);
        return entry != null && entry.choiceValues.contains(value);
    }

    public static String getChoice(String key) {
        try {
            SettingEntry entry = findEntry(key);
            if (entry == null || entry.isSwitch || entry.isSlider || entry.customRowClass != null) {
                return "";
            }
            String def = entry.defaultChoice != null ? entry.defaultChoice : "";
            SharedPreferences prefs = getPrefs();
            if (prefs == null) {
                return def;
            }
            String val = prefs.getString(entry.key, def);
            return val != null ? val : def;
        } catch (Throwable ignored) {
            return "";
        }
    }

    public static String getChoiceText(String key) {
        try {
            SettingEntry entry = findEntry(key);
            if (entry == null || entry.isSwitch || entry.isSlider) {
                return "";
            }
            SharedPreferences prefs = getPrefs();
            if (prefs == null) {
                return "";
            }
            String val = prefs.getString(entry.key + "_text", "");
            return val != null ? val.trim() : "";
        } catch (Throwable ignored) {
            return "";
        }
    }

    public static boolean getStoredBoolean(String key, boolean def) {
        try {
            SharedPreferences prefs = getPrefs();
            if (prefs == null) {
                return def;
            }
            return prefs.getBoolean(key, def);
        } catch (Throwable ignored) {
            return def;
        }
    }

    public static void putStoredBoolean(String key, boolean value) {
        try {
            SharedPreferences prefs = getPrefs();
            if (prefs != null) {
                prefs.edit().putBoolean(key, value).apply();
            }
        } catch (Throwable ignored) {
        }
    }

    public static float getStoredFloat(String key, float def) {
        try {
            SharedPreferences prefs = getPrefs();
            if (prefs == null) {
                return def;
            }
            return prefs.getFloat(key, def);
        } catch (Throwable ignored) {
            return def;
        }
    }

    public static void putStoredFloat(String key, float value) {
        try {
            SharedPreferences prefs = getPrefs();
            if (prefs != null) {
                prefs.edit().putFloat(key, value).apply();
            }
        } catch (Throwable ignored) {
        }
    }

    static int getStoredInt(String key, int def) {
        try {
            SharedPreferences prefs = getPrefs();
            if (prefs == null) {
                return def;
            }
            return prefs.getInt(key, def);
        } catch (Throwable ignored) {
            return def;
        }
    }

    static void putStoredInt(String key, int value) {
        try {
            SharedPreferences prefs = getPrefs();
            if (prefs != null) {
                prefs.edit().putInt(key, value).apply();
            }
        } catch (Throwable ignored) {
        }
    }

    static long getStoredLong(String key, long def) {
        try {
            SharedPreferences prefs = getPrefs();
            if (prefs == null) {
                return def;
            }
            return prefs.getLong(key, def);
        } catch (Throwable ignored) {
            return def;
        }
    }

    static void putStoredLong(String key, long value) {
        try {
            SharedPreferences prefs = getPrefs();
            if (prefs != null) {
                prefs.edit().putLong(key, value).apply();
            }
        } catch (Throwable ignored) {
        }
    }

    public static String getStoredString(String key, String def) {
        try {
            SharedPreferences prefs = getPrefs();
            if (prefs == null) {
                return def;
            }
            String val = prefs.getString(key, def);
            return val != null ? val : def;
        } catch (Throwable ignored) {
            return def;
        }
    }

    public static synchronized SharedPreferences getPreferences() {
        return getPrefs();
    }

    public static Object getDefaultValue(String key) {
        SettingEntry entry = findEntry(key);
        if (entry == null || entry.customRowClass != null) {
            return null;
        }
        if (entry.isSwitch) {
            return entry.defaultBoolean;
        }
        if (entry.isSlider) {
            return entry.defaultInt;
        }
        return entry.defaultChoice != null ? entry.defaultChoice : "";
    }

    public static boolean requiresRestart(String key) {
        SettingEntry entry = findEntry(key);
        return entry != null && entry.restartRequired;
    }

    public static Map<String, Object> getStoredValues(Iterable<String> keys) {
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            SharedPreferences prefs = getPrefs();
            if (prefs == null || keys == null) {
                return result;
            }
            Map<String, ?> all = prefs.getAll();
            for (String key : keys) {
                if (key == null || !all.containsKey(key)) {
                    continue;
                }
                Object val = all.get(key);
                if (val instanceof Boolean || val instanceof Integer || val instanceof String) {
                    result.put(key, val);
                }
            }
        } catch (Throwable ignored) {
        }
        return result;
    }

    public static void putStoredValues(Map<String, Object> values) {
        if (values == null || values.isEmpty()) {
            return;
        }
        try {
            SharedPreferences prefs = getPrefs();
            if (prefs == null) {
                return;
            }
            SharedPreferences.Editor editor = prefs.edit();
            for (Map.Entry<String, Object> entry : values.entrySet()) {
                String key = entry.getKey();
                Object value = entry.getValue();
                if (key == null) {
                    continue;
                }
                if (value == null) {
                    editor.remove(key);
                } else if (value instanceof Boolean) {
                    editor.putBoolean(key, (Boolean) value);
                } else if (value instanceof Integer) {
                    editor.putInt(key, (Integer) value);
                } else if (value instanceof String) {
                    editor.putString(key, (String) value);
                }
            }
            editor.apply();
        } catch (Throwable ignored) {
        }
    }

    public static void putStoredString(String key, String value) {
        try {
            SharedPreferences prefs = getPrefs();
            if (prefs != null) {
                if (value == null) {
                    prefs.edit().remove(key).apply();
                } else {
                    prefs.edit().putString(key, value).apply();
                }
            }
        } catch (Throwable ignored) {
        }
    }

    public static void setEnabled(String key, boolean value) {
        try {
            SharedPreferences prefs = getPrefs();
            if (prefs != null) {
                prefs.edit().putBoolean(key, value).apply();
            }
        } catch (Throwable ignored) {
        }
    }

    public static void openSettings(Activity activity) {
        if (activity == null) {
            return;
        }
        if (appContext == null) {
            appContext = activity.getApplicationContext();
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            showSettings(activity);
        } else {
            activity.runOnUiThread(() -> showSettings(activity));
        }
    }

    public static boolean openIfOurs(Activity activity, Uri uri) {
        if (activity == null || uri == null) {
            return false;
        }
        if (appContext == null) {
            appContext = activity.getApplicationContext();
        }
        try {
            int resId = activity.getResources().getIdentifier("content_policy_uri", "string", activity.getPackageName());
            if (resId == 0) {
                return false;
            }
            String contentPolicyUri = activity.getString(resId);
            if (contentPolicyUri.equals(uri.toString()) || uri.equals(Uri.parse(contentPolicyUri))) {
                if (Looper.myLooper() == Looper.getMainLooper()) {
                    showSettings(activity);
                } else {
                    activity.runOnUiThread(() -> showSettings(activity));
                }
                return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static void restartApp(Activity activity) {
        try {
            Context context = activity != null ? activity : getApplicationContext();
            if (context != null) {
                String packageName = context.getPackageName();
                Intent launchIntent = context.getPackageManager().getLaunchIntentForPackage(packageName);
                if (launchIntent != null) {
                    ComponentName component = launchIntent.getComponent();
                    if (component != null) {
                        Intent restartIntent = Intent.makeRestartActivityTask(component);
                        context.startActivity(restartIntent);
                    } else {
                        context.startActivity(launchIntent);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        System.exit(0);
    }

    private static boolean isParentChecked(String parentKey, List<RowViewHolder> holders) {
        for (RowViewHolder h : holders) {
            if (parentKey.equals(h.entry.key)) {
                if (h.switchView != null) {
                    if (h.entry.parentKey != null && !isParentChecked(h.entry.parentKey, holders)) {
                        return false;
                    }
                    if (h.entry.blockedByKey != null && isParentChecked(h.entry.blockedByKey, holders)) {
                        return false;
                    }
                    return h.switchView.isChecked();
                }
                return false;
            }
        }
        return isEnabled(parentKey);
    }

    static void updateSubSwitches(List<RowViewHolder> holders) {
        for (RowViewHolder h : holders) {
            if (h.entry.parentKey != null || h.entry.blockedByKey != null) {
                boolean usable = (h.entry.parentKey == null || isParentChecked(h.entry.parentKey, holders))
                        && (h.entry.blockedByKey == null || !isParentChecked(h.entry.blockedByKey, holders));
                h.rowView.setEnabled(usable);
                if (!h.entry.isSlider) {
                    h.rowView.setClickable(usable);
                }
                if (h.needsView != null) {
                    // Keep the cross-page hint clickable and at full opacity while dimming the rest of the row.
                    h.rowView.setAlpha(1.0f);
                    h.needsView.setVisibility(usable ? View.GONE : View.VISIBLE);
                    setDimmedExcluding(h.rowView, usable ? 1.0f : 0.38f, h.needsView);
                } else {
                    h.rowView.setAlpha(usable ? 1.0f : 0.38f);
                }
                if (h.switchView != null) {
                    h.switchView.setEnabled(usable);
                }
                if (h.seekBar != null) {
                    h.seekBar.setEnabled(usable);
                }
            }
        }
    }

    private static void setDimmedExcluding(View view, float alpha, View excluded) {
        if (view == excluded) {
            view.setAlpha(1.0f);
            return;
        }
        if (view instanceof ViewGroup && containsView((ViewGroup) view, excluded)) {
            view.setAlpha(1.0f);
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                setDimmedExcluding(group.getChildAt(i), alpha, excluded);
            }
        } else {
            view.setAlpha(alpha);
        }
    }

    private static boolean containsView(ViewGroup group, View target) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child == target) {
                return true;
            }
            if (child instanceof ViewGroup && containsView((ViewGroup) child, target)) {
                return true;
            }
        }
        return false;
    }

    private static SettingEntry getCrossPageParent(SettingEntry entry) {
        if (entry.parentKey == null) {
            return null;
        }
        SettingEntry parent = findEntry(entry.parentKey);
        if (parent == null || entry.sectionId.equals(parent.sectionId)) {
            return null;
        }
        return parent;
    }

    private static void applyGlassTemplate(
            Context context,
            SharedPreferences prefs,
            String template,
            List<RowViewHolder> holders) {
        boolean reset = GlassTemplates.isReset(template);
        boolean isMine = GlassTemplates.MINE.equals(template);
        Map<String, Object> values = reset
                ? null
                : (isMine ? GlassTemplates.mineValues(prefs) : GlassTemplates.values(template));
        if (!reset && (values == null || (!isMine && values.isEmpty()))) {
            return;
        }
        boolean setGlassTabStyle = !reset
                && !isMine
                && Boolean.TRUE.equals(values.get("glass_navigation_search"))
                && hasChoice("tab_style", "glass");
        boolean wroteGlassTabStyle = false;
        if (prefs != null) {
            SharedPreferences.Editor editor = prefs.edit();
            for (String key : GlassTemplates.CONTROLLED_KEYS) {
                if (findEntry(key) == null) {
                    continue;
                }
                if (reset) {
                    editor.remove(key);
                } else {
                    Object val = values.get(key);
                    if (val instanceof Boolean) {
                        editor.putBoolean(key, (Boolean) val);
                    } else if (val instanceof String) {
                        editor.putString(key, (String) val);
                    } else if (val instanceof Integer) {
                        editor.putInt(key, (Integer) val);
                    } else if (isMine) {
                        editor.remove(key);
                    }
                }
            }
            if (setGlassTabStyle) {
                String currentTabStyle = prefs.getString("tab_style", "app_default");
                if (currentTabStyle == null || "app_default".equals(currentTabStyle)) {
                    editor.putString("tab_style", "glass");
                    wroteGlassTabStyle = true;
                }
            }
            editor.apply();
        }
        for (RowViewHolder h : holders) {
            SettingEntry e = h.entry;
            if (!GlassTemplates.isControlled(e.key)
                    && !(wroteGlassTabStyle && "tab_style".equals(e.key))) {
                continue;
            }
            if (e.isSwitch && h.switchView != null) {
                boolean checked = prefs != null
                        ? prefs.getBoolean(e.key, e.defaultBoolean)
                        : e.defaultBoolean;
                h.switchView.setChecked(checked);
            } else if (e.isSlider && h.seekBar != null) {
                h.seekBar.setProgress(sliderProgress(e, getInt(e.key)));
            } else if (h.choiceLabelView != null) {
                String def = e.defaultChoice != null ? e.defaultChoice : "";
                String val = prefs != null ? prefs.getString(e.key, def) : def;
                if (val == null) {
                    val = def;
                }
                String label = getString(context, "bin0culars_" + e.key + "_choice_" + val);
                h.choiceLabelView.setText(!label.isEmpty() ? label : val);
            }
        }
        updateSubSwitches(holders);
    }

    private static final class SearchReturnState {
        final String query;
        final String originSectionId;
        final SettingsAssistant.ReturnState aiState;

        SearchReturnState(
                String query,
                String originSectionId,
                SettingsAssistant.ReturnState aiState) {
            this.query = query;
            this.originSectionId = originSectionId;
            this.aiState = aiState;
        }
    }

    static final class DialogState {
        Activity activity;
        Dialog dialog;
        Context context;
        SharedPreferences prefs;
        int textColorPrimary;
        int textColorSecondary;
        int colorAccent;
        int colorBackground;
        boolean searching;
        String currentSectionId;
        String searchOriginSectionId;
        SearchReturnState searchReturnState;
        View restartBanner;
        TextView restartHint;
        Button restartButton;
        TextView titleView;
        ImageButton searchButton;
        AiSearchIconDrawable aiSearchIconDrawable;
        LinearLayout searchContainer;
        EditText searchInput;
        ImageButton clearButton;
        TextView aiStatusView;
        ProgressBar aiProgressBar;
        FrameLayout previewContainer;
        LivePreview pagePreview;
        ThemeEditorView themeEditor;
        AppLookCardsView appLook;
        ScrollView scrollView;
        LinearLayout contentLayout;
        final List<RowViewHolder> viewHolders = new ArrayList<>();
    }

    private static void switchTemplateToCustom(
            Context context,
            SharedPreferences prefs,
            List<RowViewHolder> holders) {
        RowViewHolder templateHolder = null;
        for (RowViewHolder h : holders) {
            if (GlassTemplates.KEY.equals(h.entry.key)) {
                templateHolder = h;
                break;
            }
        }
        SettingEntry templateEntry = templateHolder != null
                ? templateHolder.entry
                : findEntry(GlassTemplates.KEY);
        if (templateEntry == null) {
            return;
        }
        String def = templateEntry.defaultChoice != null
                ? templateEntry.defaultChoice
                : GlassTemplates.CUSTOM;
        String current = prefs != null ? prefs.getString(GlassTemplates.KEY, def) : def;
        if (GlassTemplates.CUSTOM.equals(current)) {
            return;
        }
        if (prefs != null) {
            prefs.edit().putString(GlassTemplates.KEY, GlassTemplates.CUSTOM).apply();
        }
        if (templateHolder != null && templateHolder.choiceLabelView != null) {
            String label = getString(
                    context,
                    "bin0culars_" + GlassTemplates.KEY + "_choice_" + GlassTemplates.CUSTOM);
            templateHolder.choiceLabelView.setText(!label.isEmpty() ? label : GlassTemplates.CUSTOM);
        }
    }

    public static void dismissSettings() {
        Dialog dialog = shownDialog;
        shownDialog = null;
        shownState = null;
        if (dialog != null && dialog.isShowing()) {
            dialog.dismiss();
        }
    }

    public static void notifyChanged(String key) {
        DialogState state = shownState;
        if (state != null) {
            markChanged(state, findEntry(key));
        }
    }

    public static void openSetting(String key) {
        DialogState state = shownState;
        if (state == null || key == null) {
            return;
        }
        for (RowViewHolder h : state.viewHolders) {
            if (key.equals(h.entry.key)) {
                h.rowView.performClick();
                return;
            }
        }
    }

    private static void showSettings(Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        DialogState state = new DialogState();
        state.activity = activity;
        Dialog dialog = new Dialog(activity, android.R.style.Theme_DeviceDefault_DayNight) {
            @Override
            public void onBackPressed() {
                handleBackPressed(state);
            }
        };
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        state.dialog = dialog;
        shownDialog = dialog;
        shownState = state;
        dialog.setOnDismissListener(d -> {
            if (shownDialog == d) {
                shownDialog = null;
                shownState = null;
            }
            state.searchReturnState = null;
            if (state.aiSearchIconDrawable != null) {
                state.aiSearchIconDrawable.cancelPulse();
            }
            hideNavigationPreview(state);
            SettingsAssistant.onDialogDismissed();
        });
        state.context = dialog.getContext();
        state.prefs = getPrefs();
        SettingsUndo.onOpened(state.prefs);
        state.textColorPrimary = resolveColor(state.context, android.R.attr.textColorPrimary);
        state.textColorSecondary = resolveColor(state.context, android.R.attr.textColorSecondary);
        state.colorAccent = resolveColor(state.context, android.R.attr.colorAccent);
        state.colorBackground = resolveColor(state.context, android.R.attr.colorBackground);
        if (state.colorBackground == 0) {
            state.colorBackground = resolveColor(state.context, android.R.attr.windowBackground);
        }

        LinearLayout rootLayout = new LinearLayout(state.context);
        rootLayout.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
        rootLayout.setOrientation(LinearLayout.VERTICAL);
        if (state.colorBackground != 0) {
            rootLayout.setBackgroundColor(state.colorBackground);
        }
        rootLayout.setFitsSystemWindows(true);

        rootLayout.addView(buildTopBar(state));
        state.restartBanner = buildRestartBanner(state);
        rootLayout.addView(state.restartBanner);
        updateRestartBanner(state);

        int sidePad = dp(state.context, 16);
        TextView aiStatusView = new TextView(state.context);
        aiStatusView.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        aiStatusView.setPaddingRelative(sidePad, dp(state.context, 4), sidePad, dp(state.context, 4));
        aiStatusView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        if (state.textColorSecondary != 0) {
            aiStatusView.setTextColor(state.textColorSecondary);
        }
        aiStatusView.setVisibility(View.GONE);
        state.aiStatusView = aiStatusView;
        rootLayout.addView(aiStatusView);

        ProgressBar aiProgressBar = new ProgressBar(
                state.context, null, android.R.attr.progressBarStyleHorizontal);
        LinearLayout.LayoutParams progressParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        progressParams.setMargins(sidePad, dp(state.context, 2), sidePad, dp(state.context, 2));
        aiProgressBar.setLayoutParams(progressParams);
        aiProgressBar.setIndeterminate(true);
        aiProgressBar.setVisibility(View.GONE);
        state.aiProgressBar = aiProgressBar;
        rootLayout.addView(aiProgressBar);

        FrameLayout previewContainer = new FrameLayout(state.context);
        previewContainer.setLayoutParams(newPreviewMargins(state.context));
        previewContainer.setVisibility(View.GONE);
        attachPreviewScrollGuard(state, previewContainer);
        state.previewContainer = previewContainer;
        rootLayout.addView(previewContainer);

        ScrollView scrollView = new ScrollView(state.context);
        scrollView.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
        ));
        state.scrollView = scrollView;

        LinearLayout contentLayout = new LinearLayout(state.context);
        contentLayout.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        contentLayout.setOrientation(LinearLayout.VERTICAL);
        contentLayout.setPadding(0, 0, 0, dp(state.context, 16));
        state.contentLayout = contentLayout;

        scrollView.addView(contentLayout);
        rootLayout.addView(scrollView);

        showRoot(state);

        dialog.setContentView(rootLayout);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        dialog.show();
        if (window != null) {
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        }
    }

    private static void handleBackPressed(DialogState state) {
        if (state.searching) {
            if (isKeyboardVisible(state.searchInput)) {
                hideKeyboard(state);
            } else {
                closeSearch(state);
            }
            return;
        }
        if (state.currentSectionId != null) {
            if (state.searchReturnState != null) {
                SearchReturnState saved = state.searchReturnState;
                state.searchReturnState = null;
                restoreSearch(state, saved);
            } else {
                String parent = getSectionParent(state.context, state.currentSectionId);
                if (!parent.isEmpty()) {
                    showSection(state, parent, null);
                } else {
                    showRoot(state);
                }
            }
            return;
        }
        SettingsUndo.record(state.prefs);
        if (SettingsUndo.needsRestart()) {
            new AlertDialog.Builder(state.context)
                    .setTitle(getString(state.context, "bin0culars_restart_title"))
                    .setMessage(getString(state.context, "bin0culars_restart_message"))
                    .setPositiveButton(getString(state.context, "bin0culars_restart"), (d, w) -> restartApp(state.activity))
                    .setNegativeButton(getString(state.context, "bin0culars_later"), (d, w) -> state.dialog.dismiss())
                    .setNeutralButton(getString(state.context, "bin0culars_discard"), (d, w) -> {
                        Set<String> keys = SettingsUndo.discardAll(state.prefs);
                        if (keys.contains("settings_assistant")) {
                            onAssistantToggled(state);
                        }
                        state.dialog.dismiss();
                    })
                    .show();
        } else {
            state.dialog.dismiss();
        }
    }

    private static View buildTopBar(DialogState state) {
        Context context = state.context;
        LinearLayout topBar = new LinearLayout(context);
        topBar.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(context, 56)
        ));
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPaddingRelative(dp(context, 4), 0, dp(context, 4), 0);

        int iconPad = dp(context, 12);

        ImageButton backButton = new ImageButton(context);
        backButton.setLayoutParams(new LinearLayout.LayoutParams(
                dp(context, 48),
                dp(context, 48)
        ));
        backButton.setContentDescription(getString(context, "bin0culars_back"));
        backButton.setScaleType(ImageView.ScaleType.FIT_CENTER);
        backButton.setPadding(iconPad, iconPad, iconPad, iconPad);

        int backResId = appDrawable(context, "icon_arrow_back");
        if (backResId == 0) {
            TypedValue homeUpValue = new TypedValue();
            if (context.getTheme().resolveAttribute(android.R.attr.homeAsUpIndicator, homeUpValue, true)) {
                backResId = homeUpValue.resourceId;
            }
        }
        if (backResId == 0) {
            backResId = context.getResources().getIdentifier("ic_arrow_back", "drawable", "android");
        }
        if (backResId == 0) {
            backResId = context.getResources().getIdentifier("action_bar_up_indicator", "drawable", "android");
        }
        if (backResId != 0) {
            backButton.setImageResource(backResId);
        }
        if (state.textColorPrimary != 0) {
            backButton.setColorFilter(state.textColorPrimary);
        }
        applySelectableBackground(context, backButton, android.R.attr.selectableItemBackgroundBorderless);
        backButton.setOnClickListener(v -> state.dialog.onBackPressed());
        topBar.addView(backButton);

        TextView titleView = new TextView(context);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
        );
        titleParams.setMarginStart(dp(context, 8));
        titleView.setLayoutParams(titleParams);
        titleView.setText(SettingsNamePatch.getName(context));
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        titleView.setTypeface(Typeface.DEFAULT_BOLD);
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        if (state.textColorPrimary != 0) {
            titleView.setTextColor(state.textColorPrimary);
        }
        state.titleView = titleView;
        topBar.addView(titleView);

        LinearLayout searchContainer = new LinearLayout(context);
        LinearLayout.LayoutParams searchContainerParams = new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.MATCH_PARENT,
                1f
        );
        searchContainerParams.setMarginStart(dp(context, 8));
        searchContainer.setLayoutParams(searchContainerParams);
        searchContainer.setOrientation(LinearLayout.HORIZONTAL);
        searchContainer.setGravity(Gravity.CENTER_VERTICAL);
        searchContainer.setVisibility(View.GONE);
        state.searchContainer = searchContainer;

        EditText searchInput = new EditText(context);
        searchInput.setLayoutParams(new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
        ));
        searchInput.setBackground(null);
        searchInput.setPadding(0, 0, 0, 0);
        searchInput.setHint(getString(context, "bin0culars_search_hint"));
        searchInput.setSingleLine(true);
        searchInput.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        searchInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        if (state.textColorPrimary != 0) {
            searchInput.setTextColor(state.textColorPrimary);
        }
        if (state.textColorSecondary != 0) {
            searchInput.setHintTextColor(state.textColorSecondary);
        }
        state.searchInput = searchInput;
        searchContainer.addView(searchInput);

        ImageButton clearButton = new ImageButton(context);
        clearButton.setLayoutParams(new LinearLayout.LayoutParams(
                dp(context, 48),
                dp(context, 48)
        ));
        clearButton.setContentDescription(getString(context, "bin0culars_clear"));
        clearButton.setScaleType(ImageView.ScaleType.FIT_CENTER);
        clearButton.setPadding(iconPad, iconPad, iconPad, iconPad);
        int clearResId = appDrawable(context, "icon_close");
        clearButton.setImageResource(clearResId != 0 ? clearResId : android.R.drawable.ic_menu_close_clear_cancel);
        int clearTint = state.textColorSecondary != 0 ? state.textColorSecondary : state.textColorPrimary;
        if (clearTint != 0) {
            clearButton.setColorFilter(clearTint);
        }
        applySelectableBackground(context, clearButton, android.R.attr.selectableItemBackgroundBorderless);
        clearButton.setVisibility(View.GONE);
        clearButton.setOnClickListener(v -> {
            searchInput.setText("");
            focusSearchInput(state);
        });
        state.clearButton = clearButton;
        searchContainer.addView(clearButton);

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                clearButton.setVisibility(s.length() > 0 ? View.VISIBLE : View.GONE);
                if (state.searching) {
                    String text = s.toString();
                    SettingsAssistant.onSearchQueryChanged(state, text);
                    renderSearchResults(state, text);
                }
            }
        });
        searchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH
                    || (event != null
                            && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                            && event.getAction() == KeyEvent.ACTION_DOWN)) {
                hideKeyboard(state);
                if (state.searching) {
                    String text = searchInput.getText() != null
                            ? searchInput.getText().toString()
                            : "";
                    SettingsAssistant.submitSearch(state, text);
                }
                return true;
            }
            return false;
        });

        topBar.addView(searchContainer);

        ImageButton searchButton = new ImageButton(context);
        searchButton.setLayoutParams(new LinearLayout.LayoutParams(
                dp(context, 48),
                dp(context, 48)
        ));
        searchButton.setScaleType(ImageView.ScaleType.FIT_CENTER);
        searchButton.setPadding(iconPad, iconPad, iconPad, iconPad);
        applySelectableBackground(context, searchButton, android.R.attr.selectableItemBackgroundBorderless);
        searchButton.setOnClickListener(v -> openSearch(state));
        state.searchButton = searchButton;
        updateSearchButton(state, false);
        topBar.addView(searchButton);

        return topBar;
    }

    private static void updateSearchButton(DialogState state, boolean animate) {
        if (state.searchButton == null) {
            return;
        }
        if (SettingsAssistant.isEnabled(state.context)) {
            String cd = getString(state.context, "bin0culars_ai_search");
            state.searchButton.setContentDescription(
                    !cd.isEmpty() ? cd : getString(state.context, "bin0culars_search"));
            if (state.aiSearchIconDrawable == null) {
                int searchResId = appDrawable(state.context, "icon_search");
                Drawable base = state.context.getDrawable(
                        searchResId != 0 ? searchResId : android.R.drawable.ic_menu_search);
                if (base != null) {
                    state.aiSearchIconDrawable = new AiSearchIconDrawable(base, state.textColorPrimary);
                }
            }
            if (state.aiSearchIconDrawable != null) {
                state.searchButton.setImageDrawable(state.aiSearchIconDrawable);
                if (animate) {
                    state.aiSearchIconDrawable.startPulse();
                }
                return;
            }
        }
        if (state.aiSearchIconDrawable != null) {
            state.aiSearchIconDrawable.cancelPulse();
        }
        state.searchButton.setContentDescription(getString(state.context, "bin0culars_search"));
        int searchResId = appDrawable(state.context, "icon_search");
        state.searchButton.setImageResource(
                searchResId != 0 ? searchResId : android.R.drawable.ic_menu_search);
        if (state.textColorPrimary != 0) {
            state.searchButton.setColorFilter(state.textColorPrimary);
        } else {
            state.searchButton.clearColorFilter();
        }
    }

    private static View buildRestartBanner(DialogState state) {
        Context context = state.context;
        LinearLayout restartBanner = new LinearLayout(context);
        LinearLayout.LayoutParams bannerParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        bannerParams.setMargins(dp(context, 16), dp(context, 8), dp(context, 16), dp(context, 4));
        bannerParams.setMarginStart(dp(context, 16));
        bannerParams.setMarginEnd(dp(context, 16));
        restartBanner.setLayoutParams(bannerParams);
        restartBanner.setOrientation(LinearLayout.HORIZONTAL);
        restartBanner.setGravity(Gravity.CENTER_VERTICAL);
        restartBanner.setPadding(dp(context, 12), dp(context, 8), dp(context, 12), dp(context, 8));

        GradientDrawable bannerBg = new GradientDrawable();
        bannerBg.setShape(GradientDrawable.RECTANGLE);
        bannerBg.setCornerRadius(dp(context, 8));
        int tintColor = state.textColorPrimary != 0
                ? Color.argb(20, Color.red(state.textColorPrimary), Color.green(state.textColorPrimary), Color.blue(state.textColorPrimary))
                : 0x14888888;
        bannerBg.setColor(tintColor);
        restartBanner.setBackground(bannerBg);
        restartBanner.setVisibility(View.GONE);

        TextView hintText = new TextView(context);
        hintText.setLayoutParams(new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
        ));
        hintText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        if (state.textColorSecondary != 0) {
            hintText.setTextColor(state.textColorSecondary);
        }
        state.restartHint = hintText;
        restartBanner.addView(hintText);

        restartBanner.addView(buildBannerButton(state, "bin0culars_undo", v -> undoLatest(state)));

        Button restartButton = buildBannerButton(
                state, "bin0culars_restart", v -> restartApp(state.activity));
        state.restartButton = restartButton;
        restartBanner.addView(restartButton);

        return restartBanner;
    }

    private static Button buildBannerButton(
            DialogState state, String stringName, View.OnClickListener listener) {
        Context context = state.context;
        Button button = new Button(context, null, android.R.attr.borderlessButtonStyle);
        button.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        button.setText(getString(context, stringName));
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        button.setMinimumHeight(0);
        button.setMinimumWidth(0);
        button.setMinWidth(0);
        button.setMinHeight(dp(context, 40));
        button.setPadding(dp(context, 12), dp(context, 4), dp(context, 12), dp(context, 4));
        if (state.colorAccent != 0) {
            button.setTextColor(state.colorAccent);
        }
        button.setOnClickListener(listener);
        return button;
    }

    private static void updateRestartBanner(DialogState state) {
        if (state.restartBanner == null) {
            return;
        }
        int count = SettingsUndo.count();
        if (count <= 0) {
            state.restartBanner.setVisibility(View.GONE);
            return;
        }
        boolean needsRestart = SettingsUndo.needsRestart();
        String text;
        if (needsRestart) {
            text = count == 1
                    ? getString(state.context, "bin0culars_changes_restart_one")
                    : String.format(
                            Locale.getDefault(),
                            getString(state.context, "bin0culars_changes_restart_many"),
                            count);
        } else {
            text = count == 1
                    ? getString(state.context, "bin0culars_changes_applied_one")
                    : String.format(
                            Locale.getDefault(),
                            getString(state.context, "bin0culars_changes_applied_many"),
                            count);
        }
        if (state.restartHint != null) {
            state.restartHint.setText(text);
        }
        if (state.restartButton != null) {
            state.restartButton.setVisibility(needsRestart ? View.VISIBLE : View.GONE);
        }
        state.restartBanner.setVisibility(View.VISIBLE);
    }

    private static LinearLayout.LayoutParams newPreviewMargins(Context context) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        int side = dp(context, 16);
        params.setMargins(side, dp(context, 4), side, dp(context, 8));
        params.setMarginStart(side);
        params.setMarginEnd(side);
        return params;
    }

    private static void attachPreviewScrollGuard(DialogState state, View previewView) {
        previewView.addOnLayoutChangeListener((v, left, top, right, bottom,
                oldLeft, oldTop, oldRight, oldBottom) -> {
            int oldH = oldBottom - oldTop;
            int delta = (bottom - top) - oldH;
            if (oldH > 0 && delta != 0 && state.scrollView != null) {
                int scrollY = state.scrollView.getScrollY();
                if (scrollY > 0) {
                    state.scrollView.scrollTo(0, Math.max(0, scrollY + delta));
                }
            }
        });
    }

    private static void hideNavigationPreview(DialogState state) {
        if (state.previewContainer != null) {
            state.previewContainer.removeAllViews();
            state.previewContainer.setVisibility(View.GONE);
        }
        state.pagePreview = null;
        state.themeEditor = null;
        state.appLook = null;
    }

    static void showRoot(DialogState state) {
        SettingsAssistant.detachSearch(state);
        hideNavigationPreview(state);
        state.searchReturnState = null;
        state.searching = false;
        state.currentSectionId = null;
        state.searchContainer.setVisibility(View.GONE);
        state.titleView.setVisibility(View.VISIBLE);
        state.searchButton.setVisibility(View.VISIBLE);
        updateSearchButton(state, true);
        state.titleView.setText(SettingsNamePatch.getName(state.context));

        state.viewHolders.clear();
        state.contentLayout.removeAllViews();
        for (String sectionId : getOrderedSections(state.context, getEntries())) {
            state.contentLayout.addView(buildSectionRow(state, sectionId));
        }
        state.scrollView.scrollTo(0, 0);
    }

    private static View buildSectionRow(DialogState state, String sectionId) {
        Context context = state.context;
        LinearLayout row = new LinearLayout(context);
        row.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(context, 56));
        row.setPaddingRelative(dp(context, 16), dp(context, 12), dp(context, 16), dp(context, 12));
        row.setClickable(true);
        row.setFocusable(true);
        applySelectableBackground(context, row, android.R.attr.selectableItemBackground);

        LinearLayout textContainer = new LinearLayout(context);
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
        );
        textParams.setMarginEnd(dp(context, 16));
        textContainer.setLayoutParams(textParams);
        textContainer.setOrientation(LinearLayout.VERTICAL);

        TextView titleView = new TextView(context);
        titleView.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        String sectionTitle = getString(context, "bin0culars_section_" + sectionId);
        titleView.setText(!sectionTitle.isEmpty() ? sectionTitle : sectionId);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        if (state.textColorPrimary != 0) {
            titleView.setTextColor(state.textColorPrimary);
        }
        textContainer.addView(titleView);

        String summary = getString(context, "bin0culars_section_" + sectionId + "_summary");
        if (!summary.isEmpty()) {
            TextView summaryView = new TextView(context);
            LinearLayout.LayoutParams summaryParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            summaryParams.topMargin = dp(context, 2);
            summaryView.setLayoutParams(summaryParams);
            summaryView.setText(summary);
            summaryView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            if (state.textColorSecondary != 0) {
                summaryView.setTextColor(state.textColorSecondary);
            }
            textContainer.addView(summaryView);
        }

        row.addView(textContainer);
        row.addView(buildChevronView(state));
        row.setOnClickListener(v -> showSection(state, sectionId, null));
        return row;
    }

    private static View buildChevronView(DialogState state) {
        Context context = state.context;
        int chevronId = appDrawable(context, "icon_chevron_right");
        if (chevronId == 0) {
            chevronId = context.getResources().getIdentifier("ic_chevron_right", "drawable", "android");
        }
        if (chevronId != 0) {
            ImageView chevron = new ImageView(context);
            chevron.setLayoutParams(new LinearLayout.LayoutParams(
                    dp(context, 20),
                    dp(context, 20)
            ));
            chevron.setScaleType(ImageView.ScaleType.FIT_CENTER);
            chevron.setImageResource(chevronId);
            if (state.textColorSecondary != 0) {
                chevron.setColorFilter(state.textColorSecondary);
            }
            return chevron;
        }
        TextView chevronText = new TextView(context);
        chevronText.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        chevronText.setText("\u203A");
        chevronText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        if (state.textColorSecondary != 0) {
            chevronText.setTextColor(state.textColorSecondary);
        }
        return chevronText;
    }

    private static void showSection(DialogState state, String sectionId, String scrollToKey) {
        SettingsAssistant.detachSearch(state);
        hideNavigationPreview(state);
        state.searching = false;
        state.currentSectionId = sectionId;
        state.searchContainer.setVisibility(View.GONE);
        state.titleView.setVisibility(View.VISIBLE);
        state.searchButton.setVisibility(View.VISIBLE);
        updateSearchButton(state, true);

        String sectionTitle = getString(state.context, "bin0culars_section_" + sectionId);
        state.titleView.setText(!sectionTitle.isEmpty() ? sectionTitle : sectionId);

        state.viewHolders.clear();
        state.contentLayout.removeAllViews();

        View targetRow = null;
        String lastGroupId = null;
        for (SettingEntry entry : getEntries()) {
            if (!sectionId.equals(entry.sectionId)) {
                continue;
            }
            if ("appearance".equals(sectionId) && "app_look".equals(entry.key)) {
                continue;
            }
            if (getString(state.context, "bin0culars_" + entry.key + "_title").isEmpty()) {
                continue;
            }
            if (entry.groupId != null && !entry.groupId.equals(lastGroupId)) {
                String groupTitle = getString(state.context, "bin0culars_group_" + entry.groupId);
                if (!groupTitle.isEmpty()) {
                    boolean isFirst = state.contentLayout.getChildCount() == 0;
                    state.contentLayout.addView(buildGroupHeading(state, groupTitle, isFirst));
                }
            }
            lastGroupId = entry.groupId;
            View row = buildSettingRow(state, entry, false);
            state.contentLayout.addView(row);
            if (scrollToKey != null && scrollToKey.equals(entry.key)) {
                targetRow = row;
            }
        }
        updateSubSwitches(state.viewHolders);
        boolean editorInserted = false;
        if ("appearance_colors".equals(sectionId) && ThemeEditorView.isSupported()) {
            ThemeEditorView editor = new ThemeEditorView(state.context);
            state.themeEditor = editor;
            state.contentLayout.addView(editor, 0, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            editorInserted = true;
        } else if ("appearance".equals(sectionId) && hasSetting("app_look")) {
            AppLookCardsView cards = new AppLookCardsView(state.context);
            state.appLook = cards;
            state.contentLayout.addView(cards, 0, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            if ("app_look".equals(scrollToKey)) {
                targetRow = cards;
            }
            editorInserted = true;
        }
        int childInsertIndex = editorInserted ? 1 : 0;
        List<String> childSections = new ArrayList<>();
        for (String candidate : getAllOrderedSections(state.context, getEntries())) {
            if (sectionId.equals(getSectionParent(state.context, candidate))) {
                childSections.add(candidate);
            }
        }
        for (String childId : childSections) {
            state.contentLayout.addView(buildSectionRow(state, childId), childInsertIndex++);
        }
        addPagePreview(state, sectionId);

        if (targetRow != null) {
            View scrollTarget = targetRow;
            state.scrollView.post(() -> {
                state.scrollView.smoothScrollTo(0, scrollTarget.getTop());
                highlightRow(state, scrollTarget);
            });
        } else {
            state.scrollView.scrollTo(0, 0);
        }
    }

    private static void addPagePreview(DialogState state, String sectionId) {
        boolean compactScreen = state.context.getResources().getConfiguration().screenHeightDp < 480;
        if ("appearance_posts".equals(sectionId)) {
            ThemePreview preview = new ThemePreview(state.context);
            preview.setSelectedPart(null);
            preview.setClickable(false);
            preview.setContentDescription(getString(state.context, "bin0culars_preview_description"));
            preview.setScene(ThemePreview.Scene.FEED);
            PreviewPane pane = new PreviewPane(state.context);
            if (!compactScreen) {
                pane.setMaxHeightRatio(PINNED_PREVIEW_MAX_HEIGHT_RATIO);
                preview.setMaxHeightRatio(PINNED_PREVIEW_MAX_HEIGHT_RATIO);
            }
            String feedLabel = getString(state.context, "bin0culars_preview_feed");
            String commentsLabel = getString(state.context, "bin0culars_preview_comments");
            pane.addScene("feed", feedLabel, preview, () -> preview.setScene(ThemePreview.Scene.FEED));
            pane.addScene(
                    "comments",
                    commentsLabel,
                    preview,
                    () -> preview.setScene(ThemePreview.Scene.COMMENTS));
            pane.setSettingHandler(
                    key -> key != null && key.startsWith("comment_line_") ? "comments" : "feed");
            pane.showScene("feed");
            mountPagePreview(state, pane, pane, compactScreen);
            return;
        }
        if ("theme_colors".equals(sectionId)) {
            ThemePreview preview = new ThemePreview(state.context);
            preview.setSelectedPart(null);
            preview.setClickable(false);
            preview.setContentDescription(getString(state.context, "bin0culars_preview_description"));
            preview.setScene(ThemePreview.Scene.FULL);
            if (!compactScreen) {
                preview.setMaxHeightRatio(PINNED_PREVIEW_MAX_HEIGHT_RATIO);
            }
            mountPagePreview(state, preview, preview, compactScreen);
            return;
        }
        if ("appearance_shapes".equals(sectionId)) {
            ShapesPreview preview = new ShapesPreview(state.context);
            PreviewPane pane = new PreviewPane(state.context);
            if (!compactScreen) {
                pane.setMaxHeightRatio(PINNED_PREVIEW_MAX_HEIGHT_RATIO);
            }
            pane.addScene(
                    "shapes",
                    getString(state.context, "bin0culars_preview_description"),
                    preview);
            pane.showScene("shapes");
            mountPagePreview(state, pane, pane, compactScreen);
            return;
        }
        if ("appearance_tabs".equals(sectionId)) {
            TabsPreview preview = new TabsPreview(state.context);
            PreviewPane pane = new PreviewPane(state.context);
            if (!compactScreen) {
                pane.setMaxHeightRatio(PINNED_PREVIEW_MAX_HEIGHT_RATIO);
            }
            boolean hasScrolling = hasSetting("see_through_status_bar");
            pane.addScene(
                    "home",
                    getString(state.context, "bin0culars_preview_home"),
                    preview,
                    () -> preview.setScene(TabsPreview.Scene.HOME));
            if (hasScrolling) {
                pane.addScene(
                        "scrolling",
                        getString(state.context, "bin0culars_preview_scrolling"),
                        preview,
                        () -> preview.setScene(TabsPreview.Scene.SCROLLING));
            }
            pane.addScene(
                    "community",
                    getString(state.context, "bin0culars_preview_community"),
                    preview,
                    () -> preview.setScene(TabsPreview.Scene.COMMUNITY));
            pane.setSettingHandler(key -> {
                if ("collapsed_page_headers".equals(key)) {
                    return "community";
                }
                if (hasScrolling
                        && ("see_through_status_bar".equals(key)
                                || "see_through_status_bar_fade".equals(key))) {
                    return "scrolling";
                }
                return "home";
            });
            pane.showScene("home");
            mountPagePreview(state, pane, pane, compactScreen);
            return;
        }
        if ("navigation".equals(sectionId)) {
            addNavigationPagePreview(state, compactScreen);
        }
    }

    private static void addNavigationPagePreview(DialogState state, boolean compactScreen) {
        boolean hasBar = NavigationBarPreview.isSupported();
        boolean hasCommunity = hasSetting("subreddit_create_button");
        boolean hasSideMenu = hasSetting("custom_feeds_drawer_row");
        if (!hasBar && !hasCommunity && !hasSideMenu) {
            return;
        }
        if (hasBar && !hasCommunity && !hasSideMenu) {
            NavigationBarPreview preview = new NavigationBarPreview(state.context);
            mountPagePreview(state, preview, preview, compactScreen);
            return;
        }
        PreviewPane pane = new PreviewPane(state.context);
        NavigationBarPreview barPreview = hasBar ? new NavigationBarPreview(state.context) : null;
        NavigationExtrasPreview extrasPreview = (hasCommunity || hasSideMenu)
                ? new NavigationExtrasPreview(state.context)
                : null;
        String firstScene = null;
        if (barPreview != null) {
            pane.addScene("bar", getString(state.context, "bin0culars_preview_bar"), barPreview);
            firstScene = "bar";
        }
        if (hasCommunity) {
            pane.addScene(
                    "community",
                    getString(state.context, "bin0culars_preview_community"),
                    extrasPreview,
                    () -> extrasPreview.setScene(NavigationExtrasPreview.Scene.COMMUNITY));
            if (firstScene == null) {
                firstScene = "community";
            }
        }
        if (hasSideMenu) {
            pane.addScene(
                    "side_menu",
                    getString(state.context, "bin0culars_preview_side_menu"),
                    extrasPreview,
                    () -> extrasPreview.setScene(NavigationExtrasPreview.Scene.SIDE_MENU));
            if (firstScene == null) {
                firstScene = "side_menu";
            }
        }
        pane.setSettingHandler(key -> {
            if ("subreddit_create_button".equals(key) && hasCommunity) {
                return "community";
            }
            if ("custom_feeds_drawer_row".equals(key) && hasSideMenu) {
                return "side_menu";
            }
            return hasBar ? "bar" : null;
        });
        pane.showScene(firstScene);
        mountPagePreview(state, pane, pane, compactScreen);
    }

    private static void mountPagePreview(
            DialogState state, View previewView, LivePreview livePreview, boolean compactScreen) {
        state.pagePreview = livePreview;
        if (compactScreen) {
            attachPreviewScrollGuard(state, previewView);
            state.contentLayout.addView(previewView, 0, newPreviewMargins(state.context));
        } else {
            state.previewContainer.addView(
                    previewView,
                    new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT));
            state.previewContainer.setVisibility(View.VISIBLE);
        }
    }

    private static View buildGroupHeading(DialogState state, String title, boolean isFirst) {
        Context context = state.context;
        TextView heading = new TextView(context);
        heading.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        heading.setText(title);
        heading.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        if (state.colorAccent != 0) {
            heading.setTextColor(state.colorAccent);
        }
        int startEndPad = dp(context, 16);
        heading.setPaddingRelative(startEndPad, dp(context, isFirst ? 8 : 20), startEndPad, dp(context, 4));
        return heading;
    }

    private static void openSearch(DialogState state) {
        hideNavigationPreview(state);
        state.searchReturnState = null;
        state.searchOriginSectionId = state.currentSectionId;
        if (state.aiSearchIconDrawable != null) {
            state.aiSearchIconDrawable.cancelPulse();
        }
        state.searching = false;
        state.searchInput.setText("");
        SettingsAssistant.clearLastResults();
        state.searching = true;
        state.titleView.setVisibility(View.GONE);
        state.searchButton.setVisibility(View.GONE);
        state.searchContainer.setVisibility(View.VISIBLE);
        state.clearButton.setVisibility(View.GONE);
        SettingsAssistant.attachSearch(state);
        renderSearchResults(state, "");

        focusSearchInput(state);
    }

    private static void focusSearchInput(DialogState state) {
        state.searchInput.requestFocus();
        state.searchInput.post(() -> {
            InputMethodManager imm =
                    (InputMethodManager) state.context.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.showSoftInput(state.searchInput, InputMethodManager.SHOW_IMPLICIT);
            }
        });
    }

    private static void restoreSearch(DialogState state, SearchReturnState saved) {
        hideNavigationPreview(state);
        state.currentSectionId = saved.originSectionId;
        state.searchOriginSectionId = saved.originSectionId;
        if (state.aiSearchIconDrawable != null) {
            state.aiSearchIconDrawable.cancelPulse();
        }
        state.searching = false;
        state.titleView.setVisibility(View.GONE);
        state.searchButton.setVisibility(View.GONE);
        state.searchContainer.setVisibility(View.VISIBLE);
        SettingsAssistant.restoreReturnState(saved.aiState);
        state.searchInput.setText(saved.query);
        state.searchInput.setSelection(saved.query.length());
        state.clearButton.setVisibility(saved.query.isEmpty() ? View.GONE : View.VISIBLE);
        state.searching = true;
        SettingsAssistant.attachSearch(state);
        renderSearchResults(state, saved.query);
    }

    private static void closeSearch(DialogState state) {
        SettingsAssistant.detachSearch(state);
        SettingsAssistant.clearLastResults();
        state.searchReturnState = null;
        // Clear searching before resetting input so TextWatcher skips a redundant rebuild.
        state.searching = false;
        hideKeyboard(state);
        state.searchInput.setText("");
        if (state.currentSectionId != null) {
            showSection(state, state.currentSectionId, null);
        } else {
            showRoot(state);
        }
    }

    private static void openFromSearch(DialogState state, SettingEntry entry) {
        String query = state.searchInput.getText() != null
                ? state.searchInput.getText().toString()
                : "";
        SettingsAssistant.ReturnState aiState = SettingsAssistant.hasResultsFor(query.trim())
                ? SettingsAssistant.captureReturnState()
                : null;
        state.searchReturnState = new SearchReturnState(query, state.searchOriginSectionId, aiState);
        SettingsAssistant.detachSearch(state);
        state.searching = false;
        hideKeyboard(state);
        state.searchInput.setText("");
        showSection(state, entry.sectionId, entry.key);
    }

    static void renderSearchResults(DialogState state, String query) {
        state.viewHolders.clear();
        state.contentLayout.removeAllViews();

        String trimmed = query != null ? query.trim() : "";
        if (trimmed.isEmpty()) {
            if (SettingsAssistant.isEnabled(state.context) && !SettingsAssistant.isGuideDismissed()) {
                state.contentLayout.addView(SettingsAssistant.buildGuideCard(state));
            }
            addCenteredMessage(state, "bin0culars_search_empty");
            state.scrollView.scrollTo(0, 0);
            return;
        }
        List<SettingEntry> plainMatches = filterEntries(state.context, trimmed);
        boolean hasAi = SettingsAssistant.isEnabled(state.context)
                && SettingsAssistant.hasResultsFor(trimmed);
        if (hasAi) {
            LinearLayout aiContainer = new LinearLayout(state.context);
            aiContainer.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            ));
            aiContainer.setOrientation(LinearLayout.VERTICAL);
            Set<String> shownKeys = SettingsAssistant.renderAiResults(state, aiContainer, trimmed);
            state.contentLayout.addView(aiContainer);

            List<SettingEntry> remainingPlain = new ArrayList<>();
            for (SettingEntry entry : plainMatches) {
                if (!shownKeys.contains(entry.key)) {
                    remainingPlain.add(entry);
                }
            }
            if (!remainingPlain.isEmpty()) {
                String moreTitle = getString(state.context, "bin0culars_search_more_results");
                if (!moreTitle.isEmpty()) {
                    state.contentLayout.addView(buildMoreResultsHeader(state, moreTitle));
                }
                for (SettingEntry entry : remainingPlain) {
                    state.contentLayout.addView(buildSettingRow(state, entry, true));
                }
            }
            SettingsAssistant.appendAiFooter(state, state.contentLayout, trimmed);
            updateSubSwitches(state.viewHolders);
            state.scrollView.scrollTo(0, 0);
            return;
        }
        if (plainMatches.isEmpty()) {
            addCenteredMessage(state, "bin0culars_search_no_results");
            return;
        }
        for (SettingEntry entry : plainMatches) {
            state.contentLayout.addView(buildSettingRow(state, entry, true));
        }
        updateSubSwitches(state.viewHolders);
        state.scrollView.scrollTo(0, 0);
    }

    private static TextView buildMoreResultsHeader(DialogState state, String title) {
        Context context = state.context;
        int sidePad = dp(context, 16);
        TextView header = new TextView(context);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        params.topMargin = sidePad;
        header.setLayoutParams(params);
        header.setText(title);
        header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        header.setTypeface(Typeface.DEFAULT_BOLD);
        if (state.colorAccent != 0) {
            header.setTextColor(state.colorAccent);
        }
        header.setPaddingRelative(sidePad, 0, sidePad, dp(context, 4));
        return header;
    }

    private static void addCenteredMessage(DialogState state, String stringName) {
        Context context = state.context;
        TextView msg = new TextView(context);
        msg.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        msg.setGravity(Gravity.CENTER);
        msg.setPadding(dp(context, 24), dp(context, 48), dp(context, 24), dp(context, 24));
        msg.setText(getString(context, stringName));
        msg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        if (state.textColorSecondary != 0) {
            msg.setTextColor(state.textColorSecondary);
        }
        state.contentLayout.addView(msg);
    }

    private static List<SettingEntry> filterEntries(Context context, String query) {
        String lowerQuery = query.toLowerCase(Locale.ROOT);
        List<SettingEntry> entries = getEntries();
        List<SettingEntry> results = new ArrayList<>();
        for (String sectionId : getAllOrderedSections(context, entries)) {
            for (SettingEntry entry : entries) {
                if (sectionId.equals(entry.sectionId) && matchesQuery(context, entry, lowerQuery)) {
                    results.add(entry);
                }
            }
        }
        return results;
    }

    static boolean matchesQuery(Context context, SettingEntry entry, String lowerQuery) {
        String title = getString(context, "bin0culars_" + entry.key + "_title");
        if (title.isEmpty()) {
            return false;
        }
        if (title.toLowerCase(Locale.ROOT).contains(lowerQuery)) {
            return true;
        }
        String summary = getString(context, "bin0culars_" + entry.key + "_summary");
        if (!summary.isEmpty() && summary.toLowerCase(Locale.ROOT).contains(lowerQuery)) {
            return true;
        }
        if (entry.customRowClass != null) {
            String customSummary = getCustomRowSummary(context, entry);
            if (!customSummary.isEmpty() && customSummary.toLowerCase(Locale.ROOT).contains(lowerQuery)) {
                return true;
            }
        }
        for (String choiceVal : entry.choiceValues) {
            String label = getString(context, "bin0culars_" + entry.key + "_choice_" + choiceVal);
            String effective = !label.isEmpty() ? label : choiceVal;
            if (effective.toLowerCase(Locale.ROOT).contains(lowerQuery)) {
                return true;
            }
        }
        return false;
    }

    static View buildSettingRow(DialogState state, SettingEntry entry, boolean showBreadcrumb) {
        Context context = state.context;
        String title = getString(context, "bin0culars_" + entry.key + "_title");

        LinearLayout row = new LinearLayout(context);
        row.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(context, 56));
        SettingEntry crossPageParent = getCrossPageParent(entry);
        int startPadding = !showBreadcrumb && entry.parentKey != null && crossPageParent == null
                ? dp(context, 32)
                : dp(context, 16);
        row.setPaddingRelative(startPadding, dp(context, 12), dp(context, 16), dp(context, 12));
        if (!entry.isSlider) {
            row.setClickable(true);
            row.setFocusable(true);
            applySelectableBackground(context, row, android.R.attr.selectableItemBackground);
        }

        LinearLayout textContainer = new LinearLayout(context);
        LinearLayout.LayoutParams textContainerParams = new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
        );
        textContainerParams.setMarginEnd(dp(context, 16));
        textContainer.setLayoutParams(textContainerParams);
        textContainer.setOrientation(LinearLayout.VERTICAL);

        if (showBreadcrumb) {
            TextView breadcrumb = new TextView(context);
            LinearLayout.LayoutParams bcParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            bcParams.bottomMargin = dp(context, 2);
            breadcrumb.setLayoutParams(bcParams);
            String breadcrumbText = getSectionPath(context, entry.sectionId, " \u203A ");
            if (entry.groupId != null) {
                String groupTitle = getString(context, "bin0culars_group_" + entry.groupId);
                if (!groupTitle.isEmpty()) {
                    breadcrumbText = breadcrumbText + " \u203A " + groupTitle;
                }
            }
            breadcrumb.setText(breadcrumbText + " \u203A");
            breadcrumb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            int bcPadV = dp(context, 4);
            breadcrumb.setPaddingRelative(0, bcPadV, 0, bcPadV);
            breadcrumb.setClickable(true);
            breadcrumb.setFocusable(true);
            applySelectableBackground(context, breadcrumb, android.R.attr.selectableItemBackground);
            String cdFormat = getString(context, "bin0culars_open_setting_cd");
            breadcrumb.setContentDescription(!cdFormat.isEmpty()
                    ? String.format(Locale.getDefault(), cdFormat, breadcrumbText)
                    : breadcrumbText);
            breadcrumb.setOnClickListener(v -> openFromSearch(state, entry));
            if (state.colorAccent != 0) {
                breadcrumb.setTextColor(state.colorAccent);
            }
            textContainer.addView(breadcrumb);
        }

        TextView rowTitle = new TextView(context);
        rowTitle.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        rowTitle.setText(title);
        rowTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        if (state.textColorPrimary != 0) {
            rowTitle.setTextColor(state.textColorPrimary);
        }
        textContainer.addView(rowTitle);

        String summary = entry.customRowClass != null
                ? getCustomRowSummary(context, entry)
                : getString(context, "bin0culars_" + entry.key + "_summary");
        TextView rowSummary = null;
        if (!summary.isEmpty() || entry.customRowClass != null) {
            rowSummary = new TextView(context);
            LinearLayout.LayoutParams summaryParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            summaryParams.topMargin = dp(context, 2);
            rowSummary.setLayoutParams(summaryParams);
            rowSummary.setText(summary);
            rowSummary.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            if (state.textColorSecondary != 0) {
                rowSummary.setTextColor(state.textColorSecondary);
            }
            if (summary.isEmpty()) {
                rowSummary.setVisibility(View.GONE);
            }
            textContainer.addView(rowSummary);
        }
        TextView needsView = null;
        if (crossPageParent != null) {
            needsView = buildNeedsParentView(state, crossPageParent);
            if (needsView != null) {
                textContainer.addView(needsView);
            }
        }
        row.addView(textContainer);

        if (entry.isSwitch) {
            attachSwitchControl(state, entry, row);
        } else if (entry.isSlider) {
            attachSliderControl(state, entry, row, textContainer);
        } else if (entry.customRowClass != null) {
            attachCustomRowControl(state, entry, row, rowSummary);
        } else {
            attachChoiceControl(state, entry, row, title);
        }
        if (needsView != null && !state.viewHolders.isEmpty()) {
            state.viewHolders.get(state.viewHolders.size() - 1).needsView = needsView;
        }

        if (showBreadcrumb) {
            View.OnLongClickListener longClick = v -> {
                openFromSearch(state, entry);
                return true;
            };
            row.setOnLongClickListener(longClick);
            textContainer.setLongClickable(true);
            textContainer.setOnLongClickListener(longClick);
        }
        return row;
    }

    private static CustomRow getCustomRow(SettingEntry entry) {
        if (entry.customRowClass == null) {
            return null;
        }
        synchronized (customRowInstances) {
            CustomRow cached = customRowInstances.get(entry.key);
            if (cached != null) {
                return cached;
            }
            try {
                Object instance = Class.forName(entry.customRowClass)
                        .getDeclaredConstructor()
                        .newInstance();
                if (instance instanceof CustomRow) {
                    CustomRow row = (CustomRow) instance;
                    customRowInstances.put(entry.key, row);
                    return row;
                }
            } catch (Throwable t) {
                Log.e(TAG, "Failed to instantiate custom row " + entry.customRowClass, t);
            }
            return null;
        }
    }

    static String getCustomRowSummary(Context context, SettingEntry entry) {
        CustomRow customRow = getCustomRow(entry);
        if (customRow != null) {
            try {
                String summary = customRow.getSummary(context);
                if (summary != null && !summary.isEmpty()) {
                    return summary;
                }
            } catch (Throwable t) {
                Log.e(TAG, "CustomRow.getSummary failure for " + entry.key, t);
            }
        }
        return getString(context, "bin0culars_" + entry.key + "_summary");
    }

    private static void attachCustomRowControl(
            DialogState state,
            SettingEntry entry,
            LinearLayout row,
            TextView summaryView) {
        row.addView(buildChevronView(state));
        state.viewHolders.add(new RowViewHolder(entry, row, summaryView, null, null, null));

        row.setOnClickListener(v -> {
            if (!row.isEnabled()) {
                return;
            }
            CustomRow customRow = getCustomRow(entry);
            if (customRow != null) {
                try {
                    customRow.open(state.context, () -> markChanged(state, entry));
                } catch (Throwable t) {
                    Log.e(TAG, "CustomRow.open failure for " + entry.key, t);
                }
            }
        });
    }

    private static void attachSwitchControl(DialogState state, SettingEntry entry, LinearLayout row) {
        Context context = state.context;
        Switch switchView = new Switch(context);
        switchView.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        switchView.setFocusable(false);
        switchView.setClickable(false);
        boolean currentChecked = state.prefs != null
                ? state.prefs.getBoolean(entry.key, entry.defaultBoolean)
                : entry.defaultBoolean;
        switchView.setChecked(currentChecked);
        row.addView(switchView);

        state.viewHolders.add(new RowViewHolder(entry, row, null, switchView, null, null));

        row.setOnClickListener(v -> {
            if (!row.isEnabled()) {
                return;
            }
            boolean newState = !switchView.isChecked();
            switchView.setChecked(newState);
            if (state.prefs != null) {
                state.prefs.edit().putBoolean(entry.key, newState).apply();
            }
            updateSubSwitches(state.viewHolders);
            if (GlassTemplates.isControlled(entry.key)) {
                switchTemplateToCustom(context, state.prefs, state.viewHolders);
            }
            markChanged(state, entry);
        });
    }

    private static void attachSliderControl(
            DialogState state,
            SettingEntry entry,
            LinearLayout row,
            LinearLayout textContainer) {
        Context context = state.context;
        SeekBar seekBar = new SeekBar(context);
        LinearLayout.LayoutParams seekBarParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        seekBarParams.topMargin = dp(context, 8);
        seekBar.setLayoutParams(seekBarParams);
        int maxProgress = entry.sliderStep > 0
                ? (entry.sliderMax - entry.sliderMin) / entry.sliderStep
                : 0;
        seekBar.setMax(maxProgress);
        int currentValue = getInt(entry.key);
        seekBar.setProgress(sliderProgress(entry, currentValue));
        textContainer.addView(seekBar);

        TextView valueLabel = new TextView(context);
        valueLabel.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        valueLabel.setMaxWidth((int) (context.getResources().getDisplayMetrics().widthPixels * 0.4f));
        valueLabel.setMaxLines(2);
        valueLabel.setEllipsize(TextUtils.TruncateAt.END);
        valueLabel.setGravity(Gravity.END);
        valueLabel.setPaddingRelative(dp(context, 12), 0, 0, 0);
        valueLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        if (state.colorAccent != 0) {
            valueLabel.setTextColor(state.colorAccent);
        }
        valueLabel.setText(currentValue + entry.sliderUnit);
        row.addView(valueLabel);

        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                int val = entry.sliderMin + p * entry.sliderStep;
                valueLabel.setText(val + entry.sliderUnit);
                if (fromUser && state.pagePreview != null && val != getInt(entry.key)) {
                    if (state.prefs != null) {
                        state.prefs.edit().putInt(entry.key, val).apply();
                    }
                    state.pagePreview.onSettingChanged(entry.key);
                    state.pagePreview.refresh();
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar sb) {
                int val = entry.sliderMin + sb.getProgress() * entry.sliderStep;
                if (state.prefs != null) {
                    state.prefs.edit().putInt(entry.key, val).apply();
                }
                if (GlassTemplates.isControlled(entry.key)) {
                    switchTemplateToCustom(context, state.prefs, state.viewHolders);
                }
                markChanged(state, entry);
            }
        });

        state.viewHolders.add(new RowViewHolder(entry, row, null, null, null, seekBar));
    }

    private static void attachChoiceControl(
            DialogState state,
            SettingEntry entry,
            LinearLayout row,
            String title) {
        Context context = state.context;
        TextView choiceLabelView = new TextView(context);
        choiceLabelView.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        choiceLabelView.setMaxWidth((int) (context.getResources().getDisplayMetrics().widthPixels * 0.4f));
        choiceLabelView.setMaxLines(2);
        choiceLabelView.setEllipsize(TextUtils.TruncateAt.END);
        choiceLabelView.setGravity(Gravity.END);
        choiceLabelView.setPaddingRelative(dp(context, 12), 0, 0, 0);
        choiceLabelView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        if (state.colorAccent != 0) {
            choiceLabelView.setTextColor(state.colorAccent);
        }

        String def = entry.defaultChoice != null ? entry.defaultChoice : "";
        String initialVal = state.prefs != null ? state.prefs.getString(entry.key, def) : def;
        choiceLabelView.setText(choiceRowLabel(context, state.prefs, entry, initialVal));
        row.addView(choiceLabelView);

        state.viewHolders.add(new RowViewHolder(entry, row, null, null, choiceLabelView, null));

        row.setOnClickListener(v -> {
            if (!row.isEnabled()) {
                return;
            }
            boolean isTemplateRow = GlassTemplates.KEY.equals(entry.key);
            List<String> values;
            if (isTemplateRow) {
                boolean hasMine = GlassTemplates.hasMine(state.prefs);
                values = new ArrayList<>(entry.choiceValues.size());
                for (String val : entry.choiceValues) {
                    if (!GlassTemplates.MINE.equals(val)) {
                        values.add(val);
                        if (hasMine && GlassTemplates.CUSTOM.equals(val)) {
                            values.add(GlassTemplates.MINE);
                        }
                    }
                }
            } else {
                values = entry.choiceValues;
            }
            CharSequence[] items = new CharSequence[values.size()];
            for (int i = 0; i < values.size(); i++) {
                String val = values.get(i);
                String cl = getString(context, "bin0culars_" + entry.key + "_choice_" + val);
                items[i] = !cl.isEmpty() ? cl : val;
            }
            String currentVal = state.prefs != null ? state.prefs.getString(entry.key, def) : def;
            int checkedItem = values.indexOf(currentVal);

            AlertDialog.Builder builder = new AlertDialog.Builder(context)
                    .setTitle(title)
                    .setSingleChoiceItems(items, checkedItem, (d, which) -> {
                        if (which >= 0 && which < values.size()) {
                            String selectedVal = values.get(which);
                            if (entry.textChoice != null && entry.textChoice.equals(selectedVal)) {
                                d.dismiss();
                                showTextChoiceDialog(state, entry, choiceLabelView, title, selectedVal);
                                return;
                            }
                            if (state.prefs != null) {
                                state.prefs.edit().putString(entry.key, selectedVal).apply();
                            }
                            choiceLabelView.setText(items[which]);
                            if (isTemplateRow) {
                                if (!GlassTemplates.CUSTOM.equals(selectedVal)) {
                                    applyGlassTemplate(context, state.prefs, selectedVal, state.viewHolders);
                                }
                            } else if (GlassTemplates.isControlled(entry.key)) {
                                switchTemplateToCustom(context, state.prefs, state.viewHolders);
                            }
                            markChanged(state, entry);
                        }
                        d.dismiss();
                    });
            if (isTemplateRow) {
                boolean isMineSelected = GlassTemplates.MINE.equals(currentVal);
                String buttonLabel = getString(
                        context,
                        isMineSelected
                                ? "bin0culars_glass_navigation_template_remove"
                                : "bin0culars_glass_navigation_template_save");
                builder.setNeutralButton(buttonLabel, (d, which) -> {
                    if (isMineSelected) {
                        removeMyTemplate(state, entry, choiceLabelView);
                    } else {
                        saveMyTemplate(state, entry, choiceLabelView);
                    }
                    d.dismiss();
                    markChanged(state, entry);
                });
            }
            builder.show();
        });
    }

    private static void saveMyTemplate(
            DialogState state, SettingEntry entry, TextView choiceLabelView) {
        if (state.prefs == null) {
            return;
        }
        Map<String, ?> all = state.prefs.getAll();
        Map<String, Object> toSave = new LinkedHashMap<>();
        for (String key : GlassTemplates.CONTROLLED_KEYS) {
            if (findEntry(key) != null && state.prefs.contains(key)) {
                Object val = all.get(key);
                if (val instanceof Boolean || val instanceof Integer || val instanceof String) {
                    toSave.put(key, val);
                }
            }
        }
        if (!GlassTemplates.saveMine(state.prefs, toSave)) {
            return;
        }
        state.prefs.edit().putString(GlassTemplates.KEY, GlassTemplates.MINE).apply();
        choiceLabelView.setText(
                choiceRowLabel(state.context, state.prefs, entry, GlassTemplates.MINE));
        showTemplateToast(state.context, "bin0culars_glass_navigation_template_saved");
    }

    private static void removeMyTemplate(
            DialogState state, SettingEntry entry, TextView choiceLabelView) {
        if (state.prefs != null) {
            GlassTemplates.clearMine(state.prefs);
            state.prefs.edit().putString(GlassTemplates.KEY, GlassTemplates.CUSTOM).apply();
        }
        choiceLabelView.setText(
                choiceRowLabel(state.context, state.prefs, entry, GlassTemplates.CUSTOM));
        showTemplateToast(state.context, "bin0culars_glass_navigation_template_removed");
    }

    private static void showTemplateToast(Context context, String stringName) {
        String msg = getString(context, stringName);
        if (!msg.isEmpty()) {
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show();
        }
    }

    private static String choiceRowLabel(
            Context context,
            SharedPreferences prefs,
            SettingEntry entry,
            String value) {
        String effectiveValue = value != null ? value : "";
        if (entry.textChoice != null && entry.textChoice.equals(effectiveValue)) {
            String raw = prefs != null ? prefs.getString(entry.key + "_text", "") : "";
            String trimmed = raw != null ? raw.trim() : "";
            if (!trimmed.isEmpty()) {
                return trimmed;
            }
        }
        String label = getString(context, "bin0culars_" + entry.key + "_choice_" + effectiveValue);
        return !label.isEmpty() ? label : effectiveValue;
    }

    private static void showTextChoiceDialog(
            DialogState state,
            SettingEntry entry,
            TextView choiceLabelView,
            String title,
            String selectedVal) {
        Context context = state.context;
        EditText input = new EditText(context);
        input.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        String hint = getString(context, "bin0culars_" + entry.key + "_text_hint");
        if (!hint.isEmpty()) {
            input.setHint(hint);
        }
        String storedText = getChoiceText(entry.key);
        if (!storedText.isEmpty()) {
            input.setText(storedText);
            input.setSelection(storedText.length());
        }

        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(dp(context, 20), dp(context, 12), dp(context, 20), dp(context, 4));
        container.addView(input);

        new AlertDialog.Builder(context)
                .setTitle(title)
                .setView(container)
                .setPositiveButton(android.R.string.ok, (d, which) -> {
                    String typed = input.getText() != null ? input.getText().toString().trim() : "";
                    if (state.prefs != null) {
                        state.prefs.edit()
                                .putString(entry.key, selectedVal)
                                .putString(entry.key + "_text", typed)
                                .apply();
                    }
                    choiceLabelView.setText(choiceRowLabel(context, state.prefs, entry, selectedVal));
                    if (GlassTemplates.isControlled(entry.key)) {
                        switchTemplateToCustom(context, state.prefs, state.viewHolders);
                    }
                    markChanged(state, entry);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private static TextView buildNeedsParentView(DialogState state, SettingEntry parent) {
        String format = getString(state.context, "bin0culars_needs_setting");
        if (format.isEmpty()) {
            return null;
        }
        Context context = state.context;
        String parentTitle = getString(context, "bin0culars_" + parent.key + "_title");
        String parentSectionTitle = getString(context, "bin0culars_section_" + parent.sectionId);
        TextView view = new TextView(context);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        params.topMargin = dp(context, 4);
        view.setLayoutParams(params);
        view.setText(String.format(
                Locale.getDefault(),
                format,
                !parentTitle.isEmpty() ? parentTitle : parent.key,
                !parentSectionTitle.isEmpty() ? parentSectionTitle : parent.sectionId));
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        int padV = dp(context, 4);
        view.setPaddingRelative(0, padV, 0, padV);
        if (state.colorAccent != 0) {
            view.setTextColor(state.colorAccent);
        }
        view.setClickable(true);
        view.setFocusable(true);
        applySelectableBackground(context, view, android.R.attr.selectableItemBackground);
        view.setOnClickListener(v -> {
            if (state.searching) {
                hideKeyboard(state);
            }
            showSection(state, parent.sectionId, parent.key);
        });
        return view;
    }

    static String getSectionParent(Context context, String sectionId) {
        return getString(context, "bin0culars_section_" + sectionId + "_parent");
    }

    static String getSectionRoot(Context context, String sectionId) {
        String current = sectionId;
        Set<String> seen = new HashSet<>();
        while (current != null && !current.isEmpty() && seen.add(current)) {
            String parent = getSectionParent(context, current);
            if (parent.isEmpty()) {
                return current;
            }
            current = parent;
        }
        return sectionId != null ? sectionId : "";
    }

    static String getSectionPath(Context context, String sectionId, String separator) {
        List<String> titles = new ArrayList<>();
        String current = sectionId;
        Set<String> seen = new HashSet<>();
        while (current != null && !current.isEmpty() && seen.add(current)) {
            String title = getString(context, "bin0culars_section_" + current);
            titles.add(!title.isEmpty() ? title : current);
            current = getSectionParent(context, current);
        }
        Collections.reverse(titles);
        return String.join(separator, titles);
    }

    static List<String> getAllOrderedSections(Context context, List<SettingEntry> entries) {
        Set<String> nonEmptySet = new LinkedHashSet<>();
        for (SettingEntry entry : entries) {
            if (getString(context, "bin0culars_" + entry.key + "_title").isEmpty()) {
                continue;
            }
            String current = entry.sectionId;
            while (current != null && !current.isEmpty() && nonEmptySet.add(current)) {
                current = getSectionParent(context, current);
            }
        }
        List<String> ordered = new ArrayList<>();
        for (String secId : SECTION_ORDER) {
            if (nonEmptySet.contains(secId) && !ordered.contains(secId)) {
                ordered.add(secId);
            }
        }
        for (String secId : nonEmptySet) {
            if (!ordered.contains(secId)) {
                ordered.add(secId);
            }
        }
        return ordered;
    }

    static List<String> getOrderedSections(Context context, List<SettingEntry> entries) {
        List<String> rootSections = new ArrayList<>();
        for (String sectionId : getAllOrderedSections(context, entries)) {
            if (getSectionParent(context, sectionId).isEmpty()) {
                rootSections.add(sectionId);
            }
        }
        return rootSections;
    }

    private static int sliderProgress(SettingEntry entry, int value) {
        return entry.sliderStep > 0 ? (value - entry.sliderMin) / entry.sliderStep : 0;
    }

    private static void markChanged(DialogState state, SettingEntry entry) {
        SettingsUndo.record(state.prefs);
        updateRestartBanner(state);
        if (state.pagePreview != null && entry != null) {
            state.pagePreview.onSettingChanged(entry.key);
        }
        refreshVisibleRows(state);
        if (state.themeEditor != null && entry != null && "theme_logo".equals(entry.key)) {
            state.themeEditor.revealPreview();
        }
        if (entry != null && "settings_assistant".equals(entry.key)) {
            onAssistantToggled(state);
        }
    }

    private static void onAssistantToggled(DialogState state) {
        SettingsAssistant.onToggleChanged(state);
        updateSearchButton(state, !state.searching && SettingsAssistant.isEnabled(state.context));
        if (state.searching && state.searchInput != null) {
            renderSearchResults(state, state.searchInput.getText().toString());
        }
    }

    private static void undoLatest(DialogState state) {
        Set<String> keys = SettingsUndo.undo(state.prefs);
        updateRestartBanner(state);
        refreshVisibleRows(state);
        if (keys.contains("settings_assistant")) {
            onAssistantToggled(state);
        }
    }

    private static void refreshVisibleRows(DialogState state) {
        for (RowViewHolder h : state.viewHolders) {
            SettingEntry e = h.entry;
            if (e.isSwitch && h.switchView != null) {
                boolean checked = state.prefs != null
                        ? state.prefs.getBoolean(e.key, e.defaultBoolean)
                        : e.defaultBoolean;
                if (h.switchView.isChecked() != checked) {
                    h.switchView.setChecked(checked);
                }
            } else if (e.isSlider && h.seekBar != null) {
                h.seekBar.setProgress(sliderProgress(e, getInt(e.key)));
            } else if (e.customRowClass != null && h.summaryView != null) {
                String summary = getCustomRowSummary(state.context, e);
                h.summaryView.setText(summary);
                h.summaryView.setVisibility(summary.isEmpty() ? View.GONE : View.VISIBLE);
            } else if (h.choiceLabelView != null) {
                String def = e.defaultChoice != null ? e.defaultChoice : "";
                String val = state.prefs != null ? state.prefs.getString(e.key, def) : def;
                if (val == null) {
                    val = def;
                }
                h.choiceLabelView.setText(choiceRowLabel(state.context, state.prefs, e, val));
            }
        }
        updateSubSwitches(state.viewHolders);
        if (state.pagePreview != null) {
            state.pagePreview.refresh();
        }
        if (state.themeEditor != null) {
            state.themeEditor.refresh();
        }
        if (state.appLook != null) {
            state.appLook.refresh();
        }
    }

    private static void highlightRow(DialogState state, View row) {
        Drawable originalBg = row.getBackground();
        int accent = state.colorAccent != 0 ? state.colorAccent : state.textColorPrimary;
        if (accent == 0) {
            accent = 0xFF888888;
        }
        int r = Color.red(accent);
        int g = Color.green(accent);
        int b = Color.blue(accent);
        ValueAnimator animator = ValueAnimator.ofInt(64, 0);
        animator.setDuration(600);
        animator.addUpdateListener(anim ->
                row.setBackgroundColor(Color.argb((int) anim.getAnimatedValue(), r, g, b)));
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                row.setBackground(originalBg);
            }

            @Override
            public void onAnimationCancel(Animator animation) {
                row.setBackground(originalBg);
            }
        });
        animator.start();
    }

    private static boolean isKeyboardVisible(View view) {
        if (view == null) {
            return false;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsets insets = view.getRootWindowInsets();
            if (insets != null) {
                return insets.isVisible(WindowInsets.Type.ime());
            }
        }
        Rect rect = new Rect();
        View root = view.getRootView();
        root.getWindowVisibleDisplayFrame(rect);
        int screenHeight = root.getHeight();
        return screenHeight > 0 && (screenHeight - rect.bottom) > screenHeight * 0.15f;
    }

    private static void hideKeyboard(DialogState state) {
        hideKeyboard(state, state.searchInput);
    }

    private static void hideKeyboard(DialogState state, View input) {
        if (input == null) {
            return;
        }
        InputMethodManager imm =
                (InputMethodManager) state.context.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(input.getWindowToken(), 0);
        }
        input.clearFocus();
    }

    static void applySelectableBackground(Context context, View view, int attr) {
        TypedValue typedValue = new TypedValue();
        if (context.getTheme().resolveAttribute(attr, typedValue, true)
                && typedValue.resourceId != 0) {
            view.setBackgroundResource(typedValue.resourceId);
        } else {
            view.setBackground(null);
        }
    }

    public static int appDrawable(Context context, String name) {
        return context.getResources().getIdentifier(name, "drawable", context.getPackageName());
    }

    public static String getString(Context context, String name) {
        try {
            int id = context.getResources().getIdentifier(name, "string", context.getPackageName());
            if (id != 0) {
                return context.getString(id);
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    static int dp(Context context, float dp) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                dp,
                context.getResources().getDisplayMetrics()
        );
    }

    private static int resolveColor(Context context, int attr) {
        TypedValue typedValue = new TypedValue();
        if (context.getTheme().resolveAttribute(attr, typedValue, true)) {
            if (typedValue.type >= TypedValue.TYPE_FIRST_COLOR_INT && typedValue.type <= TypedValue.TYPE_LAST_COLOR_INT) {
                return typedValue.data;
            }
            if (typedValue.resourceId != 0) {
                try {
                    return context.getColor(typedValue.resourceId);
                } catch (Throwable ignored) {
                }
            }
        }
        return 0;
    }

    static String getPageMap(Context context) {
        List<SettingEntry> entries = getEntries();
        Map<String, String> pageLabels = new LinkedHashMap<>();
        Map<String, List<String>> pageTitles = new LinkedHashMap<>();
        for (String sectionId : getAllOrderedSections(context, entries)) {
            String basePage = sanitizeCatalogField(getSectionPath(context, sectionId, " > "));
            for (SettingEntry entry : entries) {
                if (!sectionId.equals(entry.sectionId)) {
                    continue;
                }
                String title = getString(context, "bin0culars_" + entry.key + "_title");
                if (title.isEmpty()) {
                    continue;
                }
                String id = sectionId;
                String page = basePage;
                if (entry.groupId != null) {
                    String groupTitle = getString(context, "bin0culars_group_" + entry.groupId);
                    id = sectionId + "/" + entry.groupId;
                    if (!groupTitle.isEmpty()) {
                        page = basePage + " > " + sanitizeCatalogField(groupTitle);
                    }
                }
                if (!pageLabels.containsKey(id)) {
                    pageLabels.put(id, page);
                    pageTitles.put(id, new ArrayList<>());
                }
                pageTitles.get(id).add(sanitizeCatalogField(title));
            }
        }
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, List<String>> e : pageTitles.entrySet()) {
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(e.getKey())
                    .append(" | ")
                    .append(pageLabels.get(e.getKey()))
                    .append(" | ")
                    .append(String.join(", ", e.getValue()));
        }
        return sb.toString();
    }

    static String getSettingDetail(Context context, SettingEntry entry) {
        String title = getString(context, "bin0culars_" + entry.key + "_title");
        if (title.isEmpty()) {
            return "";
        }
        String where = sanitizeCatalogField(getSectionPath(context, entry.sectionId, " > "));
        if (entry.groupId != null) {
            String groupTitle = getString(context, "bin0culars_group_" + entry.groupId);
            if (!groupTitle.isEmpty()) {
                where = where + " > " + sanitizeCatalogField(groupTitle);
            }
        }

        StringBuilder sb = new StringBuilder();
        sb.append('[').append(entry.key).append(']');
        sb.append("\nwhere: ").append(where);
        sb.append("\ntitle: ").append(sanitizeCatalogField(title));

        String summary = getString(context, "bin0culars_" + entry.key + "_summary");
        if (summary.isEmpty() && entry.customRowClass != null) {
            summary = getCustomRowSummary(context, entry);
        }
        if (!summary.isEmpty()) {
            sb.append("\ndoes: ").append(sanitizeCatalogField(summary));
        }

        if (entry.isSlider) {
            String unit = entry.sliderUnit != null ? entry.sliderUnit : "";
            sb.append("\noptions: ")
                    .append(entry.sliderMin)
                    .append('\u2013')
                    .append(entry.sliderMax)
                    .append(sanitizeCatalogField(unit));
        } else if (!entry.isSwitch && entry.customRowClass == null && !entry.choiceValues.isEmpty()) {
            List<String> labels = new ArrayList<>(entry.choiceValues.size());
            for (String choiceVal : entry.choiceValues) {
                String label = getString(context, "bin0culars_" + entry.key + "_choice_" + choiceVal);
                String effective = !label.isEmpty() ? label : choiceVal;
                if (!effective.isEmpty()) {
                    labels.add(sanitizeCatalogField(effective));
                }
            }
            if (!labels.isEmpty()) {
                sb.append("\noptions: ").append(String.join(", ", labels));
            }
        }

        String stateText = getCatalogState(context, getPrefs(), entry);
        if (!stateText.isEmpty()) {
            sb.append("\nnow: ").append(sanitizeCatalogField(stateText));
        }

        if (entry.parentKey != null) {
            String parentTitle = getString(context, "bin0culars_" + entry.parentKey + "_title");
            if (!parentTitle.isEmpty()) {
                sb.append("\nneeds: ").append(sanitizeCatalogField(parentTitle)).append(" turned on");
            }
        }
        if (entry.blockedByKey != null) {
            String blockerTitle = getString(context, "bin0culars_" + entry.blockedByKey + "_title");
            if (!blockerTitle.isEmpty()) {
                sb.append("\nneeds: ").append(sanitizeCatalogField(blockerTitle)).append(" turned off");
            }
        }

        List<SettingEntry> related = SettingsAssistant.findLinkedEntries(context, entry, summary);
        if (!related.isEmpty()) {
            List<String> relatedTitles = new ArrayList<>(related.size());
            for (SettingEntry rel : related) {
                String relTitle = getString(context, "bin0culars_" + rel.key + "_title");
                if (!relTitle.isEmpty()) {
                    relatedTitles.add(sanitizeCatalogField(relTitle));
                }
            }
            if (!relatedTitles.isEmpty()) {
                sb.append("\nrelated: ").append(String.join(", ", relatedTitles));
            }
        }

        String how = getString(context, "bin0culars_" + entry.key + "_how");
        if (!how.isEmpty()) {
            sb.append("\nhow: ").append(sanitizeCatalogField(how));
        }

        return sb.toString();
    }

    private static String getCatalogState(
            Context context, SharedPreferences prefs, SettingEntry entry) {
        if (entry.isSwitch) {
            return getStoredBoolean(entry.key, entry.defaultBoolean) ? "on" : "off";
        }
        if (entry.isSlider) {
            String unit = entry.sliderUnit != null ? entry.sliderUnit : "";
            return getInt(entry.key) + unit;
        }
        if (entry.customRowClass != null) {
            return "";
        }
        return choiceRowLabel(context, prefs, entry, getChoice(entry.key));
    }

    static String sanitizeCatalogField(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        return value.replace('|', ' ').replace('\n', ' ').replace('\r', ' ').trim();
    }
}
