package app.bin0culars.extension.gboard.settings;

import android.R;
import android.app.ActionBar;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.os.Bundle;
import android.os.Process;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import app.bin0culars.extension.gboard.settings.GboardMods.SettingEntry;
import java.util.ArrayList;
import java.util.List;

public class GboardModsActivity extends Activity {

    private static final String STATE_CHANGED = "bin0culars_changed";
    private static final int MAX_TEXT_LENGTH = 500;

    private boolean changed;
    private View restartBanner;
    private LinearLayout contentLayout;

    private int bgColor;
    private int cardColor;
    private int primaryTextColor;
    private int secondaryTextColor;
    private int accentColor;
    private int bannerBgColor;
    private int bannerTextColor;
    private int bannerButtonColor;
    private int dividerColor;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        GboardMods.cacheContext(this);
        changed = savedInstanceState != null && savedInstanceState.getBoolean(STATE_CHANGED, false);

        resolveColors();

        FrameLayout rootLayout = new FrameLayout(this);
        rootLayout.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        rootLayout.setBackgroundColor(bgColor);
        rootLayout.setFitsSystemWindows(true);

        ScrollView scrollView = new ScrollView(this);
        scrollView.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        contentLayout = new LinearLayout(this);
        contentLayout.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        contentLayout.setOrientation(LinearLayout.VERTICAL);
        contentLayout.setPadding(0, dp(4), 0, dp(24));

        List<SettingEntry> allEntries = GboardMods.getEntries();
        for (String sectionId : GboardMods.getOrderedSections()) {
            List<SettingEntry> sectionEntries = filterBySection(allEntries, sectionId);
            if (sectionEntries.isEmpty()) {
                continue;
            }
            contentLayout.addView(buildSectionHeader(sectionId));
            contentLayout.addView(buildSectionCard(sectionEntries));
        }

        scrollView.addView(contentLayout);
        rootLayout.addView(scrollView);

        restartBanner = buildRestartBanner();
        restartBanner.setVisibility(View.GONE);
        restartBanner.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) ->
                updateContentBottomPadding());
        rootLayout.addView(restartBanner);

        if (changed) {
            showRestartBanner();
        }

        setContentView(rootLayout);
        configureWindowAndActionBar();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(STATE_CHANGED, changed);
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private boolean isDarkTheme() {
        return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    private void resolveColors() {
        boolean dark = isDarkTheme();
        bgColor = getColor(dark ? R.color.system_neutral1_900 : R.color.system_neutral1_50);
        cardColor = getColor(dark ? R.color.system_neutral1_800 : R.color.system_neutral1_0);
        primaryTextColor = getColor(dark ? R.color.system_neutral1_50 : R.color.system_neutral1_900);
        secondaryTextColor = getColor(dark ? R.color.system_neutral1_300 : R.color.system_neutral1_700);
        accentColor = getColor(dark ? R.color.system_accent1_200 : R.color.system_accent1_600);
        bannerBgColor = getColor(dark ? R.color.system_accent1_800 : R.color.system_accent1_100);
        bannerTextColor = getColor(dark ? R.color.system_accent1_100 : R.color.system_accent1_900);
        bannerButtonColor = getColor(dark ? R.color.system_accent1_200 : R.color.system_accent1_700);
        dividerColor = Color.argb(
                28,
                Color.red(primaryTextColor),
                Color.green(primaryTextColor),
                Color.blue(primaryTextColor));
    }

    private void configureWindowAndActionBar() {
        ActionBar actionBar = getActionBar();
        if (actionBar != null) {
            String title = GboardMods.getString(this, "bin0culars_gboard_mods_title");
            if (!title.isEmpty()) {
                actionBar.setTitle(title);
            }
            actionBar.setDisplayHomeAsUpEnabled(true);
            actionBar.setBackgroundDrawable(new ColorDrawable(bgColor));
            actionBar.setElevation(0f);
        }

        Window window = getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(bgColor));
            window.setStatusBarColor(bgColor);
            window.setNavigationBarColor(bgColor);
            WindowInsetsController controller = window.getInsetsController();
            if (controller != null) {
                int lightBars = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                controller.setSystemBarsAppearance(isDarkTheme() ? 0 : lightBars, lightBars);
            }
        }
    }

    private View buildRestartBanner() {
        LinearLayout banner = new LinearLayout(this);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM);
        params.setMargins(dp(16), 0, dp(16), dp(16));
        banner.setLayoutParams(params);
        banner.setElevation(dp(6));
        banner.setOrientation(LinearLayout.HORIZONTAL);
        banner.setGravity(Gravity.CENTER_VERTICAL);
        banner.setPaddingRelative(dp(16), dp(10), dp(8), dp(10));

        GradientDrawable background = new GradientDrawable();
        background.setShape(GradientDrawable.RECTANGLE);
        background.setCornerRadius(dp(16));
        background.setColor(bannerBgColor);
        banner.setBackground(background);

        TextView hint = new TextView(this);
        LinearLayout.LayoutParams hintParams = new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f);
        hintParams.setMarginEnd(dp(8));
        hint.setLayoutParams(hintParams);
        hint.setText(GboardMods.getString(this, "bin0culars_gboard_restart_hint"));
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        hint.setTextColor(bannerTextColor);
        banner.addView(hint);

        Button restartButton = new Button(this, null, R.attr.borderlessButtonStyle);
        restartButton.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        restartButton.setText(GboardMods.getString(this, "bin0culars_gboard_restart"));
        restartButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        restartButton.setTypeface(Typeface.DEFAULT_BOLD);
        restartButton.setAllCaps(false);
        restartButton.setMinimumHeight(0);
        restartButton.setMinimumWidth(0);
        restartButton.setPaddingRelative(dp(12), dp(6), dp(12), dp(6));
        restartButton.setTextColor(bannerButtonColor);
        restartButton.setOnClickListener(v -> Process.killProcess(Process.myPid()));
        banner.addView(restartButton);

        return banner;
    }

    private View buildSectionHeader(String sectionId) {
        TextView header = new TextView(this);
        header.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        String title = GboardMods.getString(this, "bin0culars_gboard_section_" + sectionId);
        header.setText(!title.isEmpty() ? title : sectionId);
        header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        header.setTypeface(Typeface.DEFAULT_BOLD);
        header.setTextColor(accentColor);
        header.setPaddingRelative(dp(20), dp(16), dp(20), dp(8));
        return header;
    }

    private View buildSectionCard(List<SettingEntry> entries) {
        LinearLayout card = new LinearLayout(this);
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        cardParams.setMargins(dp(16), 0, dp(16), dp(8));
        card.setLayoutParams(cardParams);
        card.setOrientation(LinearLayout.VERTICAL);

        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setShape(GradientDrawable.RECTANGLE);
        cardBg.setCornerRadius(dp(20));
        cardBg.setColor(cardColor);
        card.setBackground(cardBg);
        card.setClipToOutline(true);

        for (int i = 0; i < entries.size(); i++) {
            if (i > 0) {
                View divider = new View(this);
                LinearLayout.LayoutParams divParams = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        Math.max(1, dp(0.5f)));
                divParams.setMargins(dp(16), 0, dp(16), 0);
                divider.setLayoutParams(divParams);
                divider.setBackgroundColor(dividerColor);
                card.addView(divider);
            }
            card.addView(buildSettingRow(entries.get(i)));
        }

        return card;
    }

    private View buildSettingRow(SettingEntry entry) {
        LinearLayout row = new LinearLayout(this);
        row.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(64));
        row.setPaddingRelative(dp(16), dp(14), dp(16), dp(14));
        row.setClickable(true);
        row.setFocusable(true);
        applySelectableBackground(row);

        LinearLayout textColumn = new LinearLayout(this);
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f);
        textParams.setMarginEnd(dp(16));
        textColumn.setLayoutParams(textParams);
        textColumn.setOrientation(LinearLayout.VERTICAL);

        TextView titleView = new TextView(this);
        titleView.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        String title = GboardMods.getString(this, "bin0culars_gboard_" + entry.key + "_title");
        titleView.setText(!title.isEmpty() ? title : entry.key);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        titleView.setTextColor(primaryTextColor);
        textColumn.addView(titleView);

        String summary = GboardMods.getString(this, "bin0culars_gboard_" + entry.key + "_summary");
        if (!summary.isEmpty()) {
            TextView summaryView = new TextView(this);
            LinearLayout.LayoutParams summaryParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            summaryParams.topMargin = dp(2);
            summaryView.setLayoutParams(summaryParams);
            summaryView.setText(summary);
            summaryView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            summaryView.setTextColor(secondaryTextColor);
            textColumn.addView(summaryView);
        }

        boolean enabled = GboardMods.isEnabled(entry.key);
        TextView textLine = entry.textPref != null ? buildTextPreview(entry, enabled) : null;
        if (textLine != null) {
            textColumn.addView(textLine);
        }

        row.addView(textColumn);

        Switch switchView = new Switch(this);
        switchView.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        switchView.setClickable(false);
        switchView.setFocusable(false);
        switchView.setChecked(enabled);
        row.addView(switchView);

        row.setOnClickListener(v -> {
            boolean next = !switchView.isChecked();
            switchView.setChecked(next);
            GboardMods.setEnabled(entry.key, next);
            if (textLine != null) {
                textLine.setVisibility(next ? View.VISIBLE : View.GONE);
                if (next) {
                    updateTextPreview(textLine, entry.textPref);
                }
            }
            changed = true;
            showRestartBanner();
        });

        return row;
    }

    private TextView buildTextPreview(SettingEntry entry, boolean visible) {
        TextView textLine = new TextView(this);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(2);
        textLine.setLayoutParams(params);
        textLine.setSingleLine(true);
        textLine.setEllipsize(TextUtils.TruncateAt.END);
        textLine.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        textLine.setMinimumHeight(dp(48));
        textLine.setGravity(Gravity.CENTER_VERTICAL);
        textLine.setPaddingRelative(0, dp(8), dp(8), dp(8));
        textLine.setClickable(true);
        textLine.setFocusable(true);
        applySelectableBackground(textLine);
        updateTextPreview(textLine, entry.textPref);
        textLine.setVisibility(visible ? View.VISIBLE : View.GONE);
        textLine.setOnClickListener(v -> showTextEditDialog(entry, textLine));
        return textLine;
    }

    private void updateTextPreview(TextView textLine, String prefKey) {
        String current = GboardMods.getGboardText(this, prefKey);
        if (current.isEmpty()) {
            textLine.setText(GboardMods.getString(this, "bin0culars_gboard_text_empty"));
            textLine.setTextColor(secondaryTextColor);
        } else {
            textLine.setText(current);
            textLine.setTextColor(accentColor);
        }
    }

    private void showTextEditDialog(SettingEntry entry, TextView textLine) {
        String title = GboardMods.getString(this, "bin0culars_gboard_" + entry.key + "_text_title");
        if (title.isEmpty()) {
            title = GboardMods.getString(this, "bin0culars_gboard_" + entry.key + "_title");
        }
        if (title.isEmpty()) {
            title = entry.key;
        }

        TextView titleView = new TextView(this);
        titleView.setText(title);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        titleView.setTypeface(Typeface.DEFAULT_BOLD);
        titleView.setTextColor(primaryTextColor);
        titleView.setPaddingRelative(dp(24), dp(20), dp(24), dp(8));

        FrameLayout container = new FrameLayout(this);
        container.setPaddingRelative(dp(24), dp(8), dp(24), dp(4));

        EditText editText = new EditText(this);
        editText.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        editText.setInputType(
                InputType.TYPE_CLASS_TEXT
                        | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                        | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        editText.setMinLines(2);
        editText.setMaxLines(6);
        editText.setGravity(Gravity.TOP | Gravity.START);
        editText.setFilters(new InputFilter[] { new InputFilter.LengthFilter(MAX_TEXT_LENGTH) });
        editText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        editText.setTextColor(primaryTextColor);
        editText.setHintTextColor(secondaryTextColor);
        editText.setPaddingRelative(dp(14), dp(12), dp(14), dp(12));

        GradientDrawable inputBg = new GradientDrawable();
        inputBg.setShape(GradientDrawable.RECTANGLE);
        inputBg.setCornerRadius(dp(12));
        inputBg.setColor(bgColor);
        inputBg.setStroke(Math.max(1, dp(1)), dividerColor);
        editText.setBackground(inputBg);

        String hint = GboardMods.getString(this, "bin0culars_gboard_" + entry.key + "_text_hint");
        if (!hint.isEmpty()) {
            editText.setHint(hint);
        }
        editText.setText(GboardMods.getGboardText(this, entry.textPref));
        editText.setSelection(editText.getText().length());
        container.addView(editText);

        AlertDialog dialog = new AlertDialog.Builder(this, R.style.Theme_DeviceDefault_Dialog_Alert)
                .setCustomTitle(titleView)
                .setView(container)
                .setPositiveButton(GboardMods.getString(this, "bin0culars_gboard_text_save"), (d, which) -> {
                    String value = editText.getText().toString().trim();
                    GboardMods.setGboardText(this, entry.textPref, value);
                    updateTextPreview(textLine, entry.textPref);
                })
                .setNegativeButton(GboardMods.getString(this, "bin0culars_gboard_text_cancel"), null)
                .setNeutralButton(GboardMods.getString(this, "bin0culars_gboard_text_clear"), (d, which) -> {
                    GboardMods.setGboardText(this, entry.textPref, "");
                    updateTextPreview(textLine, entry.textPref);
                })
                .create();

        Window dialogWindow = dialog.getWindow();
        if (dialogWindow != null) {
            GradientDrawable dialogBg = new GradientDrawable();
            dialogBg.setShape(GradientDrawable.RECTANGLE);
            dialogBg.setCornerRadius(dp(24));
            dialogBg.setColor(cardColor);
            dialogWindow.setBackgroundDrawable(new InsetDrawable(dialogBg, dp(16)));
            dialogWindow.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        }

        dialog.show();
        editText.requestFocus();

        for (int which : new int[] {
                DialogInterface.BUTTON_POSITIVE,
                DialogInterface.BUTTON_NEGATIVE,
                DialogInterface.BUTTON_NEUTRAL
        }) {
            Button button = dialog.getButton(which);
            if (button != null) {
                button.setTextColor(accentColor);
            }
        }
    }

    private void showRestartBanner() {
        if (restartBanner.getVisibility() == View.VISIBLE) {
            return;
        }
        restartBanner.setVisibility(View.VISIBLE);
        restartBanner.setAlpha(0f);
        restartBanner.setTranslationY(dp(24));
        restartBanner.animate().alpha(1f).translationY(0f).setDuration(200).start();
        updateContentBottomPadding();
    }

    private void updateContentBottomPadding() {
        int bottomPadding = dp(24);
        if (restartBanner.getVisibility() == View.VISIBLE && restartBanner.getHeight() > 0) {
            bottomPadding += restartBanner.getHeight() + dp(16);
        }
        if (contentLayout.getPaddingBottom() != bottomPadding) {
            contentLayout.setPadding(0, dp(4), 0, bottomPadding);
        }
    }

    private void applySelectableBackground(View view) {
        TypedValue typedValue = new TypedValue();
        if (getTheme().resolveAttribute(R.attr.selectableItemBackground, typedValue, true)
                && typedValue.resourceId != 0) {
            view.setBackgroundResource(typedValue.resourceId);
        }
    }

    private List<SettingEntry> filterBySection(List<SettingEntry> entries, String sectionId) {
        List<SettingEntry> result = new ArrayList<>();
        for (SettingEntry entry : entries) {
            if (sectionId.equals(entry.sectionId)) {
                result.add(entry);
            }
        }
        return result;
    }

    private int dp(float value) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                value,
                getResources().getDisplayMetrics());
    }
}
