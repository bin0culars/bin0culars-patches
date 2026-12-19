/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/6649
 * Modified for bin0culars-patches.
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.bin0culars.extension.reddit;

import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.TextView;

import app.bin0culars.extension.reddit.ThemePreview.Part;
import app.bin0culars.extension.reddit.settings.BinocularsMods;

public final class ThemeEditorView extends LinearLayout {

    private static final String TAG = "bin0culars";
    private static final String KEY_INDENT_COLORS = "comment_line_colors";
    private static final String KEY_INDENT_PALETTE = "comment_line_palette";

    private static final String[] INDENT_VALUES = {"rainbow", "pastel", "muted"};
    private static final String[] INDENT_LABEL_KEYS = {
            "bin0culars_theme_preview_indent_rainbow",
            "bin0culars_theme_preview_indent_pastel",
            "bin0culars_theme_preview_indent_muted"
    };

    private static final int TRACK_ALPHA = 0x24;
    private static final float DIVIDER_BLEND = 0.14f;

    private static final View.AccessibilityDelegate CHECKABLE_DELEGATE = new View.AccessibilityDelegate() {
        @Override
        public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(host, info);
            info.setClassName(RadioButton.class.getName());
            info.setCheckable(true);
            info.setChecked(host.isSelected());
        }
    };

    private final int textColor;
    private final int secondaryColor;
    private final int bgColor;
    private final int dividerColor;

    private TextView comparePill;
    private TextView lightButton;
    private TextView darkButton;
    private ThemePreview preview;

    private boolean darkMode;
    private boolean showStock;
    private boolean refreshPosted;

    private final Runnable refreshRunnable = () -> {
        refreshPosted = false;
        if (preview != null) {
            preview.refresh();
        }
    };

    public ThemeEditorView(Context context) {
        super(context);
        boolean night = isNightMode(context);
        darkMode = night;

        int primary = resolveColor(context, android.R.attr.textColorPrimary);
        textColor = primary != 0 ? primary : (night ? Color.WHITE : Color.BLACK);
        int secondary = resolveColor(context, android.R.attr.textColorSecondary);
        secondaryColor = secondary != 0 ? secondary : textColor;
        int bg = resolveColor(context, android.R.attr.colorBackground);
        if (bg == 0) {
            bg = resolveColor(context, android.R.attr.windowBackground);
        }
        bgColor = bg != 0 ? bg : (night ? 0xFF0E1113 : Color.WHITE);
        dividerColor = ThemeColorMath.setAlphaComponent(
                ThemeColorMath.blendARGB(bgColor, textColor, DIVIDER_BLEND), 255);

        setOrientation(VERTICAL);
        setPadding(dp(context, 16), dp(context, 8), dp(context, 16), dp(context, 12));

        try {
            LinearLayout header = createPreviewHeader(context);
            LinearLayout.LayoutParams headerParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            headerParams.bottomMargin = dp(context, 8);
            addView(header, headerParams);

            preview = new ThemePreview(context);
            preview.setDarkMode(darkMode);
            preview.setShowStock(false);
            preview.setOnPartClickListener(this::onPartClick);
            addView(preview, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));

            updateSwitchState();
            updateComparePill();
        } catch (Exception ex) {
            Log.e(TAG, "ThemeEditorView build failure", ex);
        }
    }

    public static boolean isSupported() {
        return ThemePreview.isSupported();
    }

    public void refresh() {
        if (refreshPosted) {
            return;
        }
        refreshPosted = true;
        if (!post(refreshRunnable)) {
            refreshPosted = false;
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(refreshRunnable);
        refreshPosted = false;
        super.onDetachedFromWindow();
    }

    @SuppressLint("ClickableViewAccessibility")
    private LinearLayout createPreviewHeader(Context context) {
        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView label = new TextView(context);
        label.setText(BinocularsMods.getString(context, "bin0culars_theme_preview_title"));
        label.setTextSize(13);
        label.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        label.setTextColor(textColor);
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        labelParams.setMarginEnd(dp(context, 8));
        header.addView(label, labelParams);

        FrameLayout compareWrapper = new FrameLayout(context);
        compareWrapper.setMinimumHeight(dp(context, 44));
        compareWrapper.setContentDescription(BinocularsMods.getString(context, "bin0culars_theme_compare"));
        comparePill = new TextView(context);
        comparePill.setText(BinocularsMods.getString(context, "bin0culars_theme_compare"));
        comparePill.setTextSize(12);
        comparePill.setSingleLine(true);
        comparePill.setEllipsize(TextUtils.TruncateAt.END);
        comparePill.setPadding(dp(context, 12), dp(context, 6), dp(context, 12), dp(context, 6));
        comparePill.setGravity(Gravity.CENTER);
        compareWrapper.addView(comparePill, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        compareWrapper.setOnTouchListener((v, event) -> {
            try {
                int action = event.getActionMasked();
                ViewParent parent = v.getParent();
                if (action == MotionEvent.ACTION_DOWN) {
                    if (parent != null) {
                        parent.requestDisallowInterceptTouchEvent(true);
                    }
                    setShowStock(true);
                    return true;
                }
                if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    if (parent != null) {
                        parent.requestDisallowInterceptTouchEvent(false);
                    }
                    setShowStock(false);
                    return true;
                }
            } catch (Exception ex) {
                Log.e(TAG, "compare touch failure", ex);
            }
            return false;
        });
        LinearLayout.LayoutParams compareParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        compareParams.setMarginEnd(dp(context, 8));
        header.addView(compareWrapper, compareParams);

        LinearLayout switchTrack = new LinearLayout(context);
        switchTrack.setOrientation(LinearLayout.HORIZONTAL);
        int pad4 = dp(context, 4);
        switchTrack.setPadding(pad4, pad4, pad4, pad4);
        switchTrack.setBackground(createRoundedBackground(
                context, 22, ThemeColorMath.setAlphaComponent(secondaryColor, TRACK_ALPHA)));

        lightButton = createSwitchOption(
                context, BinocularsMods.getString(context, "bin0culars_theme_preview_light"), false);
        darkButton = createSwitchOption(
                context, BinocularsMods.getString(context, "bin0culars_theme_preview_dark"), true);
        int switchHeight = dp(context, 36);
        switchTrack.addView(lightButton, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, switchHeight));
        switchTrack.addView(darkButton, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, switchHeight));
        header.addView(switchTrack, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        return header;
    }

    private TextView createSwitchOption(Context context, String label, boolean dark) {
        TextView option = new TextView(context);
        option.setText(label);
        option.setTextSize(13);
        option.setGravity(Gravity.CENTER);
        option.setSingleLine(true);
        option.setEllipsize(TextUtils.TruncateAt.END);
        int pad12 = dp(context, 12);
        option.setPadding(pad12, 0, pad12, 0);
        option.setOnClickListener(v -> {
            try {
                setDarkMode(dark);
            } catch (Exception ex) {
                Log.e(TAG, "mode switch failure", ex);
            }
        });
        option.setAccessibilityDelegate(CHECKABLE_DELEGATE);
        return option;
    }

    private void setShowStock(boolean stock) {
        if (this.showStock == stock) {
            return;
        }
        this.showStock = stock;
        if (preview != null) {
            preview.setShowStock(stock);
        }
        updateComparePill();
    }

    private void setDarkMode(boolean dark) {
        if (darkMode == dark) {
            return;
        }
        darkMode = dark;
        if (preview != null) {
            preview.setDarkMode(dark);
        }
        updateSwitchState();
        updateComparePill();
    }

    private void updateComparePill() {
        if (comparePill == null) {
            return;
        }
        Context context = getContext();
        String key = showStock ? "bin0culars_theme_compare_active" : "bin0culars_theme_compare";
        comparePill.setText(BinocularsMods.getString(context, key));
        if (showStock) {
            comparePill.setTextColor(bgColor);
            comparePill.setBackground(createRoundedBackground(context, 18, textColor));
        } else {
            comparePill.setTextColor(textColor);
            comparePill.setBackground(createBorderedBackground(context, 18, Color.TRANSPARENT, 1, dividerColor));
        }
    }

    private void updateSwitchState() {
        if (lightButton == null || darkButton == null) {
            return;
        }
        updateSwitchOption(lightButton, !darkMode);
        updateSwitchOption(darkButton, darkMode);
    }

    private void updateSwitchOption(TextView option, boolean selected) {
        option.setSelected(selected);
        option.setTextColor(selected ? bgColor : secondaryColor);
        option.setTypeface(selected ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        option.setBackground(selected ? createRoundedBackground(getContext(), 18, textColor) : null);
    }

    private void onPartClick(Part part, boolean dark) {
        try {
            if (preview != null) {
                preview.setSelectedPart(part);
            }
            switch (part) {
                case CANVAS:
                    BinocularsMods.openSetting(dark ? ThemePatch.KEY_DARK_CANVAS : ThemePatch.KEY_LIGHT_CANVAS);
                    break;
                case BACKGROUND:
                    BinocularsMods.openSetting(dark ? ThemePatch.KEY_DARK : ThemePatch.KEY_LIGHT);
                    break;
                case BOXES:
                    BinocularsMods.openSetting(dark ? ThemePatch.KEY_DARK_SECONDARY : ThemePatch.KEY_LIGHT_SECONDARY);
                    break;
                case ACCENT:
                    if (ThemePatch.isAccentSupported()) {
                        BinocularsMods.openSetting(ThemePatch.KEY_ACCENT);
                    }
                    break;
                case LOGO:
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        toggleSwitchPreference(ThemePatch.KEY_LOGO);
                    }
                    break;
                case INDENT:
                    if (BinocularsMods.hasSetting(KEY_INDENT_COLORS)) {
                        showIndentDialog();
                    }
                    break;
                default:
                    break;
            }
        } catch (Exception ex) {
            Log.e(TAG, "onPartClick failure", ex);
        }
    }

    private void toggleSwitchPreference(String key) {
        BinocularsMods.openSetting(key);
    }

    private void showIndentDialog() {
        Context context = getContext();
        CharSequence[] labels = new CharSequence[INDENT_VALUES.length + 1];
        labels[0] = BinocularsMods.getString(context, "bin0culars_theme_preview_indent_off");
        for (int i = 0; i < INDENT_VALUES.length; i++) {
            labels[i + 1] = BinocularsMods.getString(context, INDENT_LABEL_KEYS[i]);
        }

        int checked = 0;
        if (BinocularsMods.isEnabled(KEY_INDENT_COLORS)) {
            String current = BinocularsMods.getChoice(KEY_INDENT_PALETTE);
            checked = 1;
            for (int i = 0; i < INDENT_VALUES.length; i++) {
                if (INDENT_VALUES[i].equals(current)) {
                    checked = i + 1;
                    break;
                }
            }
        }

        String title = BinocularsMods.getString(context, "bin0culars_comment_line_colors_title");
        new AlertDialog.Builder(context)
                .setTitle(title)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    try {
                        if (which == 0) {
                            BinocularsMods.setEnabled(KEY_INDENT_COLORS, false);
                        } else {
                            BinocularsMods.putStoredString(KEY_INDENT_PALETTE, INDENT_VALUES[which - 1]);
                            BinocularsMods.setEnabled(KEY_INDENT_COLORS, true);
                        }
                        refresh();
                    } catch (Exception ex) {
                        Log.e(TAG, "indent selection failure", ex);
                    }
                    dialog.dismiss();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private static GradientDrawable createRoundedBackground(Context context, int radiusDp, int fillColor) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.RECTANGLE);
        drawable.setCornerRadius(dp(context, radiusDp));
        drawable.setColor(fillColor);
        return drawable;
    }

    private static GradientDrawable createBorderedBackground(
            Context context, int radiusDp, int fillColor, int strokeDp, int strokeColor) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.RECTANGLE);
        drawable.setCornerRadius(dp(context, radiusDp));
        drawable.setColor(fillColor);
        drawable.setStroke(dp(context, strokeDp), strokeColor);
        return drawable;
    }

    private static boolean isNightMode(Context context) {
        return (context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    private static int resolveColor(Context context, int attr) {
        TypedValue typedValue = new TypedValue();
        if (context.getTheme().resolveAttribute(attr, typedValue, true)) {
            if (typedValue.type >= TypedValue.TYPE_FIRST_COLOR_INT
                    && typedValue.type <= TypedValue.TYPE_LAST_COLOR_INT) {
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

    private static int dp(Context context, float value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                value,
                context.getResources().getDisplayMetrics()));
    }
}
