package app.bin0culars.extension.reddit;

import android.app.Dialog;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;

import app.bin0culars.extension.reddit.AppLooks.AppLook;
import app.bin0culars.extension.reddit.AppLooks.Change;
import app.bin0culars.extension.reddit.settings.BinocularsMods;

final class AppLookSheet {

    private static final String TAG = "bin0culars";
    private static final float MAX_WIDTH_DP = 480f;
    private static final float TOP_CORNER_DP = 24f;
    private static final double DARK_LUMINANCE = 0.5;

    private AppLookSheet() {
    }

    static void show(Context context, AppLook look) {
        if (context == null || look == null) {
            return;
        }
        try {
            Dialog dialog = new Dialog(context, android.R.style.Theme_DeviceDefault_DayNight);
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
            dialog.setCanceledOnTouchOutside(true);
            dialog.setCancelable(true);

            Context themedContext = dialog.getContext();
            boolean night = (themedContext.getResources().getConfiguration().uiMode
                    & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
            int primary = resolveColor(themedContext, android.R.attr.textColorPrimary);
            int textColor = primary != 0 ? primary : (night ? Color.WHITE : Color.BLACK);
            int secondary = resolveColor(themedContext, android.R.attr.textColorSecondary);
            int secondaryColor = secondary != 0 ? secondary : textColor;
            int accent = resolveColor(themedContext, android.R.attr.colorAccent);
            int accentColor = accent != 0 ? accent : 0xFFFF4500;
            int bg = resolveColor(themedContext, android.R.attr.colorBackground);
            if (bg == 0) {
                bg = resolveColor(themedContext, android.R.attr.windowBackground);
            }
            int bgColor = bg != 0 ? bg : (night ? 0xFF0E1113 : Color.WHITE);
            int dividerColor = ThemeColorMath.setAlphaComponent(
                    ThemeColorMath.blendARGB(bgColor, textColor, 0.12f), 255);

            List<Change> changes = AppLooks.changes(themedContext, look);
            boolean anyRestart = false;
            for (Change c : changes) {
                if (c.restartRequired) {
                    anyRestart = true;
                    break;
                }
            }

            int padH = dp(themedContext, 20);
            int padTop = dp(themedContext, 20);
            int basePadBottom = dp(themedContext, 16);

            LinearLayout sheet = new LinearLayout(themedContext);
            sheet.setOrientation(LinearLayout.VERTICAL);
            sheet.setPadding(padH, padTop, padH, basePadBottom);

            GradientDrawable sheetBg = new GradientDrawable();
            sheetBg.setColor(bgColor);
            float topR = dp(themedContext, TOP_CORNER_DP);
            sheetBg.setCornerRadii(new float[]{topR, topR, topR, topR, 0f, 0f, 0f, 0f});
            sheet.setBackground(sheetBg);

            sheet.setOnApplyWindowInsetsListener((v, insets) -> {
                int bottomInset = getBottomInset(insets);
                v.setPadding(padH, padTop, padH, basePadBottom + bottomInset);
                return insets;
            });

            TextView title = new TextView(themedContext);
            title.setText(look.getName(themedContext));
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
            title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            title.setTextColor(textColor);
            sheet.addView(title, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            ScrollView scrollView = new ScrollView(themedContext);
            scrollView.setVerticalScrollBarEnabled(true);
            LinearLayout body = new LinearLayout(themedContext);
            body.setOrientation(LinearLayout.VERTICAL);

            if (changes.isEmpty()) {
                AppLook current = AppLooks.current();
                if (current == null || !look.id.equals(current.id)) {
                    AppLooks.select(look);
                    BinocularsMods.notifyChanged(AppLooks.KEY);
                }
                TextView empty = new TextView(themedContext);
                empty.setText(BinocularsMods.getString(themedContext, "bin0culars_app_look_using_now"));
                empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
                empty.setTextColor(secondaryColor);
                LinearLayout.LayoutParams emptyParams = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                emptyParams.topMargin = dp(themedContext, 10);
                body.addView(empty, emptyParams);
            } else {
                TextView subtitle = new TextView(themedContext);
                String subtitleText = changes.size() == 1
                        ? BinocularsMods.getString(themedContext, "bin0culars_app_look_change_one")
                        : String.format(
                                Locale.getDefault(),
                                BinocularsMods.getString(themedContext, "bin0culars_app_look_change_many"),
                                changes.size());
                subtitle.setText(subtitleText);
                subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
                subtitle.setTextColor(secondaryColor);
                LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                subParams.topMargin = dp(themedContext, 6);
                subParams.bottomMargin = dp(themedContext, 12);
                body.addView(subtitle, subParams);

                for (int i = 0; i < changes.size(); i++) {
                    if (i > 0) {
                        View divider = new View(themedContext);
                        divider.setBackgroundColor(dividerColor);
                        body.addView(divider, new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(themedContext, 0.75f))));
                    }
                    body.addView(buildChangeRow(themedContext, changes.get(i), textColor, secondaryColor));
                }

                if (anyRestart) {
                    TextView restartNote = new TextView(themedContext);
                    restartNote.setText(
                            BinocularsMods.getString(themedContext, "bin0culars_app_look_restart_note"));
                    restartNote.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                    restartNote.setTextColor(secondaryColor);
                    LinearLayout.LayoutParams noteParams = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    noteParams.topMargin = dp(themedContext, 12);
                    body.addView(restartNote, noteParams);
                }
            }

            scrollView.addView(body, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            sheet.addView(scrollView, scrollParams);

            LinearLayout buttons = new LinearLayout(themedContext);
            buttons.setOrientation(LinearLayout.HORIZONTAL);
            buttons.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams buttonsParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            buttonsParams.topMargin = dp(themedContext, 16);

            if (changes.isEmpty()) {
                Button close = buildTextButton(
                        themedContext,
                        BinocularsMods.getString(themedContext, "bin0culars_app_look_close"),
                        accentColor,
                        v -> dialog.dismiss());
                buttons.addView(close);
            } else {
                Button cancel = buildTextButton(
                        themedContext,
                        BinocularsMods.getString(themedContext, "bin0culars_app_look_cancel"),
                        textColor,
                        v -> dialog.dismiss());
                LinearLayout.LayoutParams cancelParams = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                cancelParams.setMarginEnd(dp(themedContext, 8));
                buttons.addView(cancel, cancelParams);

                Button apply = buildFilledButton(
                        themedContext,
                        BinocularsMods.getString(themedContext, "bin0culars_app_look_apply"),
                        accentColor,
                        v -> {
                            AppLooks.apply(look);
                            dialog.dismiss();
                            BinocularsMods.notifyChanged(AppLooks.KEY);
                        });
                buttons.addView(apply);
            }
            sheet.addView(buttons, buttonsParams);

            dialog.setContentView(sheet);
            Window window = dialog.getWindow();
            int width = Math.min(
                    themedContext.getResources().getDisplayMetrics().widthPixels,
                    dp(themedContext, MAX_WIDTH_DP));
            if (window != null) {
                window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                window.setDimAmount(0.5f);
                window.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
                window.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
            }
            dialog.show();
            if (window != null) {
                window.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
            }
            sheet.requestApplyInsets();
        } catch (Exception ex) {
            Log.e(TAG, "AppLookSheet show failure", ex);
        }
    }

    private static View buildChangeRow(
            Context context, Change change, int textColor, int secondaryColor) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.TOP);
        int padV = dp(context, 10);
        row.setPadding(0, padV, 0, padV);

        TextView name = new TextView(context);
        name.setText(change.label);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        name.setTextColor(textColor);
        LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.42f);
        nameParams.setMarginEnd(dp(context, 12));
        row.addView(name, nameParams);

        SpannableStringBuilder diff = new SpannableStringBuilder();
        diff.append(change.oldValue);
        diff.setSpan(
                new ForegroundColorSpan(secondaryColor),
                0,
                change.oldValue.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        diff.append(" \u2192 ");
        diff.append(change.newValue);

        TextView values = new TextView(context);
        values.setText(diff);
        values.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        values.setTextColor(textColor);
        values.setGravity(Gravity.END);
        LinearLayout.LayoutParams valuesParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.58f);
        row.addView(values, valuesParams);

        return row;
    }

    private static Button buildTextButton(
            Context context, String label, int textColor, View.OnClickListener listener) {
        Button button = new Button(context, null, android.R.attr.borderlessButtonStyle);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        button.setTextColor(textColor);
        button.setMinimumHeight(dp(context, 44));
        button.setPadding(dp(context, 16), dp(context, 8), dp(context, 16), dp(context, 8));
        button.setOnClickListener(listener);
        return button;
    }

    private static Button buildFilledButton(
            Context context, String label, int accentColor, View.OnClickListener listener) {
        Button button = new Button(context, null, android.R.attr.borderlessButtonStyle);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        button.setTextColor(ThemeColorMath.calculateLuminance(accentColor) < DARK_LUMINANCE
                ? Color.WHITE
                : Color.BLACK);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(accentColor);
        bg.setCornerRadius(dp(context, 22));
        button.setBackground(bg);
        button.setMinimumHeight(dp(context, 44));
        button.setPadding(dp(context, 22), dp(context, 8), dp(context, 22), dp(context, 8));
        button.setOnClickListener(listener);
        return button;
    }

    @SuppressWarnings("deprecation")
    private static int getBottomInset(WindowInsets insets) {
        if (insets == null) {
            return 0;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return insets.getInsets(WindowInsets.Type.navigationBars()).bottom;
        }
        return insets.getSystemWindowInsetBottom();
    }

    private static int dp(Context context, float value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                value,
                context.getResources().getDisplayMetrics()));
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
}
