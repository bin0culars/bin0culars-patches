package app.bin0culars.extension.reddit;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

public final class PreviewPane extends LinearLayout implements LivePreview {

    public interface SettingHandler {
        String sceneForKey(String key);
    }

    private static final int TRACK_ALPHA = 0x24;
    private static final double DARK_LUMINANCE = 0.5;
    private static final float CHIP_HEIGHT_DP = 32f;
    private static final float CHIP_MIN_TOUCH_DP = 40f;
    private static final float CHIP_CORNER_DP = 16f;
    private static final float TRACK_CORNER_DP = 20f;

    private static final View.AccessibilityDelegate CHECKABLE_DELEGATE =
            new View.AccessibilityDelegate() {
                @Override
                public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                    super.onInitializeAccessibilityNodeInfo(host, info);
                    info.setClassName(RadioButton.class.getName());
                    info.setCheckable(true);
                    info.setChecked(host.isSelected());
                }
            };

    private static final class SceneEntry {
        final String id;
        final String title;
        final View view;
        final Runnable onSelect;
        FrameLayout chipWrapper;
        TextView chipLabel;

        SceneEntry(String id, String title, View view, Runnable onSelect) {
            this.id = id;
            this.title = title;
            this.view = view;
            this.onSelect = onSelect;
        }
    }

    private final List<SceneEntry> scenes = new ArrayList<>();
    private final LinearLayout chipRow;
    private final FrameLayout viewHost;
    private final int accentColor;
    private final int accentTextColor;
    private final int secondaryTextColor;

    private String activeId;
    private View activeView;
    private float maxHeightRatio;
    private SettingHandler settingHandler;

    public PreviewPane(Context context) {
        super(context);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);

        int primary = resolveColor(context, android.R.attr.textColorPrimary);
        int secondary = resolveColor(context, android.R.attr.textColorSecondary);
        int accent = resolveColor(context, android.R.attr.colorAccent);
        secondaryTextColor = secondary != 0 ? secondary : (primary != 0 ? primary : Color.GRAY);
        accentColor = accent != 0 ? accent : (primary != 0 ? primary : Color.BLACK);
        accentTextColor = ThemeColorMath.calculateLuminance(accentColor) < DARK_LUMINANCE
                ? Color.WHITE
                : Color.BLACK;

        chipRow = new LinearLayout(context);
        chipRow.setOrientation(HORIZONTAL);
        chipRow.setGravity(Gravity.CENTER_VERTICAL);
        int pad = dp(context, 3);
        chipRow.setPadding(pad, pad, pad, pad);
        chipRow.setBackground(roundedBackground(
                context,
                TRACK_CORNER_DP,
                ThemeColorMath.setAlphaComponent(secondaryTextColor, TRACK_ALPHA)));
        chipRow.setVisibility(GONE);

        LayoutParams chipRowParams = new LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        chipRowParams.bottomMargin = dp(context, 6);
        addView(chipRow, chipRowParams);

        viewHost = new FrameLayout(context);
        addView(viewHost, new LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    public void addScene(String id, String title, View view) {
        addScene(id, title, view, null);
    }

    public void addScene(String id, String title, View view, Runnable onSelect) {
        if (id == null || view == null) {
            return;
        }
        String label = title != null ? title : id;
        SceneEntry entry = new SceneEntry(id, label, view, onSelect);
        buildChip(entry);
        scenes.add(entry);
        chipRow.addView(entry.chipWrapper, new LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        chipRow.setVisibility(scenes.size() >= 2 ? VISIBLE : GONE);
        if (activeId == null) {
            showScene(id);
        } else {
            updateChips();
        }
    }

    public void showScene(String id) {
        SceneEntry target = findScene(id);
        if (target == null) {
            return;
        }
        boolean viewChanged = activeView != target.view;
        activeId = target.id;
        updateChips();
        if (target.onSelect != null) {
            target.onSelect.run();
        }
        if (viewChanged) {
            activeView = target.view;
            viewHost.removeAllViews();
            ViewGroup parent = target.view.getParent() instanceof ViewGroup
                    ? (ViewGroup) target.view.getParent()
                    : null;
            if (parent != null) {
                parent.removeView(target.view);
            }
            viewHost.addView(target.view, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
        }
    }

    public void setMaxHeightRatio(float ratio) {
        if (maxHeightRatio == ratio) {
            return;
        }
        maxHeightRatio = ratio;
        requestLayout();
    }

    public void setSettingHandler(SettingHandler handler) {
        settingHandler = handler;
    }

    @Override
    public void refresh() {
        if (activeView instanceof LivePreview) {
            ((LivePreview) activeView).refresh();
        }
    }

    @Override
    public void onSettingChanged(String key) {
        if (settingHandler != null && key != null) {
            String targetScene = settingHandler.sceneForKey(key);
            if (targetScene != null && !targetScene.equals(activeId)) {
                showScene(targetScene);
            }
        }
        if (activeView instanceof LivePreview) {
            ((LivePreview) activeView).onSettingChanged(key);
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        if (maxHeightRatio <= 0f) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            return;
        }
        int maxTotal = Math.round(getResources().getDisplayMetrics().heightPixels * maxHeightRatio);
        int hMode = MeasureSpec.getMode(heightMeasureSpec);
        if (hMode == MeasureSpec.AT_MOST || hMode == MeasureSpec.EXACTLY) {
            maxTotal = Math.min(maxTotal, MeasureSpec.getSize(heightMeasureSpec));
        }

        int chipTotalHeight = 0;
        if (chipRow.getVisibility() != GONE) {
            measureChildWithMargins(chipRow, widthMeasureSpec, 0, heightMeasureSpec, 0);
            LayoutParams lp = (LayoutParams) chipRow.getLayoutParams();
            chipTotalHeight = chipRow.getMeasuredHeight() + lp.topMargin + lp.bottomMargin;
        }
        int remaining = Math.max(0, maxTotal - chipTotalHeight);
        int hostHeightSpec = MeasureSpec.makeMeasureSpec(remaining, MeasureSpec.AT_MOST);
        viewHost.measure(widthMeasureSpec, hostHeightSpec);

        int width = getDefaultSize(
                Math.max(chipRow.getMeasuredWidth(), viewHost.getMeasuredWidth()),
                widthMeasureSpec);
        int desiredHeight = Math.min(maxTotal, chipTotalHeight + viewHost.getMeasuredHeight());
        setMeasuredDimension(width, resolveSize(desiredHeight, heightMeasureSpec));
    }

    private void buildChip(SceneEntry entry) {
        Context context = getContext();
        FrameLayout wrapper = new FrameLayout(context);
        wrapper.setMinimumHeight(dp(context, CHIP_MIN_TOUCH_DP));
        wrapper.setContentDescription(entry.title);
        wrapper.setClickable(true);
        wrapper.setFocusable(true);
        wrapper.setAccessibilityDelegate(CHECKABLE_DELEGATE);
        wrapper.setOnClickListener(v -> showScene(entry.id));

        TextView label = new TextView(context);
        label.setText(entry.title);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        label.setGravity(Gravity.CENTER);
        int padH = dp(context, 14);
        label.setPadding(padH, 0, padH, 0);

        FrameLayout.LayoutParams labelParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                dp(context, CHIP_HEIGHT_DP),
                Gravity.CENTER);
        wrapper.addView(label, labelParams);

        entry.chipWrapper = wrapper;
        entry.chipLabel = label;
    }

    private void updateChips() {
        Context context = getContext();
        for (SceneEntry entry : scenes) {
            boolean selected = entry.id.equals(activeId);
            entry.chipWrapper.setSelected(selected);
            entry.chipLabel.setTextColor(selected ? accentTextColor : secondaryTextColor);
            entry.chipLabel.setTypeface(selected ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            entry.chipLabel.setBackground(
                    selected ? roundedBackground(context, CHIP_CORNER_DP, accentColor) : null);
        }
    }

    private SceneEntry findScene(String id) {
        if (id == null) {
            return null;
        }
        for (SceneEntry entry : scenes) {
            if (id.equals(entry.id)) {
                return entry;
            }
        }
        return null;
    }

    private static GradientDrawable roundedBackground(Context context, float radiusDp, int color) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.RECTANGLE);
        drawable.setCornerRadius(dp(context, radiusDp));
        drawable.setColor(color);
        return drawable;
    }

    private static int resolveColor(Context context, int attr) {
        TypedValue tv = new TypedValue();
        if (!context.getTheme().resolveAttribute(attr, tv, true)) {
            return 0;
        }
        if (tv.resourceId != 0) {
            return context.getColor(tv.resourceId);
        }
        return tv.data;
    }

    private static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
