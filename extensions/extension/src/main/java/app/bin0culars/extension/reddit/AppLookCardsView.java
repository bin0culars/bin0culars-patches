package app.bin0culars.extension.reddit;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import app.bin0culars.extension.reddit.AppLooks.AppLook;
import app.bin0culars.extension.reddit.ThemeColorPreset.PreviewColors;
import app.bin0culars.extension.reddit.settings.BinocularsMods;

public final class AppLookCardsView extends LinearLayout {

    private static final String TAG = "bin0culars";
    private static final int STOCK_LOGO_ORANGE = 0xFFFF4500;
    private static final double DARK_LUMINANCE = 0.5;
    private static final float DIVIDER_BLEND = 0.14f;
    private static final int TITLE_ALPHA = Math.round(0.75f * 255);
    private static final int SKY_LIGHT = 0xFF7CB2E8;
    private static final int SKY_DARK = 0xFF2B4C73;
    private static final int SUN_LIGHT = 0xFFFFDF7A;
    private static final int SUN_DARK = 0xFFEBC860;
    private static final int HILL_BACK_LIGHT = 0xFF6DA68A;
    private static final int HILL_BACK_DARK = 0xFF2F5E4E;
    private static final int HILL_FRONT_LIGHT = 0xFF477A65;
    private static final int HILL_FRONT_DARK = 0xFF204338;

    private static final View.AccessibilityDelegate CHECKABLE_DELEGATE = new View.AccessibilityDelegate() {
        @Override
        public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(host, info);
            info.setClassName(RadioButton.class.getName());
            info.setCheckable(true);
            info.setChecked(host.isSelected());
        }
    };

    private static final class CardEntry {
        AppLook look;
        final boolean mineSlot;
        final LinearLayout card;
        final ThumbnailView thumbnail;
        final RemoveBadgeView removeBadge;
        final TextView updateButton;
        final TextView label;

        CardEntry(
                AppLook look,
                boolean mineSlot,
                LinearLayout card,
                ThumbnailView thumbnail,
                RemoveBadgeView removeBadge,
                TextView updateButton,
                TextView label) {
            this.look = look;
            this.mineSlot = mineSlot;
            this.card = card;
            this.thumbnail = thumbnail;
            this.removeBadge = removeBadge;
            this.updateButton = updateButton;
            this.label = label;
        }
    }

    private final int textColor;
    private final int secondaryColor;
    private final int dividerColor;
    private final TextView hintView;
    private final HorizontalScrollView scrollView;
    private final List<CardEntry> cardEntries = new ArrayList<>();
    private final String cdFormat;
    private String lastSelectedId;
    private boolean revealPending;

    public AppLookCardsView(Context context) {
        super(context);
        boolean night = isNightMode(context);
        int primary = resolveColor(context, android.R.attr.textColorPrimary);
        textColor = primary != 0 ? primary : (night ? Color.WHITE : Color.BLACK);
        int secondary = resolveColor(context, android.R.attr.textColorSecondary);
        secondaryColor = secondary != 0 ? secondary : textColor;
        int bg = resolveColor(context, android.R.attr.colorBackground);
        if (bg == 0) {
            bg = resolveColor(context, android.R.attr.windowBackground);
        }
        int bgColor = bg != 0 ? bg : (night ? 0xFF0E1113 : Color.WHITE);
        dividerColor = ThemeColorMath.setAlphaComponent(
                ThemeColorMath.blendARGB(bgColor, textColor, DIVIDER_BLEND), 255);
        cdFormat = BinocularsMods.getString(context, "bin0culars_app_look_card_cd");

        setOrientation(VERTICAL);
        setPadding(0, ThemeCardsView.dp(context, 12), 0, ThemeCardsView.dp(context, 8));

        TextView hint = null;
        HorizontalScrollView scroll = null;
        try {
            ThemeCardsView.HeaderViews header = ThemeCardsView.buildHeader(
                    context,
                    BinocularsMods.getString(context, "bin0culars_app_look_title"),
                    "",
                    textColor,
                    secondaryColor);
            hint = header.hint;
            addView(header.container, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            LinearLayout row = ThemeCardsView.buildCardRow(context, this);
            scroll = (HorizontalScrollView) row.getParent();
            int cardWidth = ThemeCardsView.dp(context, ThemeCardsView.CARD_WIDTH_DP);
            int thumbHeight = ThemeCardsView.dp(context, ThemeCardsView.THUMB_HEIGHT_DP);
            int cardGap = ThemeCardsView.dp(context, ThemeCardsView.CARD_GAP_DP);

            List<AppLook> builtIn = AppLooks.builtIn();
            for (AppLook look : builtIn) {
                addCard(context, row, look, false, cardWidth, thumbHeight, cardGap);
                if (AppLooks.REDDIT_ID.equals(look.id)) {
                    addCard(context, row, null, true, cardWidth, thumbHeight, cardGap);
                }
            }
        } catch (Exception ex) {
            Log.e(TAG, "AppLookCardsView build failure", ex);
        }
        this.hintView = hint;
        this.scrollView = scroll;
        refresh();
    }

    private void addCard(
            Context context,
            LinearLayout row,
            AppLook look,
            boolean mineSlot,
            int cardWidth,
            int thumbHeight,
            int cardGap) {
        ThumbnailView thumbnail = new ThumbnailView(context);
        View thumbSlot;
        RemoveBadgeView removeBadge = null;
        TextView updateButton = null;
        if (mineSlot) {
            FrameLayout frame = new FrameLayout(context);
            frame.addView(thumbnail, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            removeBadge = new RemoveBadgeView(context);
            removeBadge.setContentDescription(
                    BinocularsMods.getString(context, "bin0culars_app_look_remove_mine"));
            removeBadge.setOnClickListener(v -> onRemoveMine());
            int badgeTouch = ThemeCardsView.dp(context, 40);
            FrameLayout.LayoutParams badgeParams = new FrameLayout.LayoutParams(
                    badgeTouch, badgeTouch, Gravity.TOP | Gravity.END);
            frame.addView(removeBadge, badgeParams);

            updateButton = buildUpdateButton(context);
            int margin = ThemeCardsView.dp(context, 8);
            FrameLayout.LayoutParams updateParams = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ThemeCardsView.dp(context, 30),
                    Gravity.BOTTOM);
            updateParams.setMargins(margin, 0, margin, margin);
            frame.addView(updateButton, updateParams);
            thumbSlot = frame;
        } else {
            thumbSlot = thumbnail;
        }

        TextView label = ThemeCardsView.buildCardLabel(context, "");
        LinearLayout card = ThemeCardsView.buildCardContainer(
                context, thumbSlot, label, cardWidth, thumbHeight, "", CHECKABLE_DELEGATE);

        CardEntry entry = new CardEntry(look, mineSlot, card, thumbnail, removeBadge, updateButton, label);
        card.setOnClickListener(v -> onCardClick(entry));

        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                cardWidth, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (!cardEntries.isEmpty()) {
            cardParams.setMarginStart(cardGap);
        }
        row.addView(card, cardParams);
        cardEntries.add(entry);
    }

    public void refresh() {
        try {
            Context context = getContext();
            boolean darkMode = isNightMode(context);
            Typeface medium = Typeface.create("sans-serif-medium", Typeface.NORMAL);
            AppLook mine = AppLooks.mine();
            AppLook current = AppLooks.current();
            String currentId = current != null ? current.id : null;

            if (hintView != null) {
                hintView.setText(current != null
                        ? current.getName(context)
                        : BinocularsMods.getString(context, "bin0culars_app_look_custom"));
            }

            View selectedCard = null;
            for (CardEntry entry : cardEntries) {
                if (entry.mineSlot) {
                    entry.look = mine;
                    if (mine == null) {
                        String saveLabel = BinocularsMods.getString(context, "bin0culars_app_look_save_mine");
                        entry.card.setSelected(false);
                        entry.card.setAccessibilityDelegate(null);
                        entry.card.setContentDescription(saveLabel);
                        entry.label.setText(saveLabel);
                        entry.label.setTextColor(secondaryColor);
                        entry.label.setTypeface(Typeface.DEFAULT);
                        entry.thumbnail.setSaveMine(dividerColor, secondaryColor);
                        if (entry.removeBadge != null) {
                            entry.removeBadge.setVisibility(View.GONE);
                        }
                        if (entry.updateButton != null) {
                            entry.updateButton.setVisibility(View.GONE);
                        }
                        continue;
                    }
                    entry.card.setAccessibilityDelegate(CHECKABLE_DELEGATE);
                    if (entry.removeBadge != null) {
                        entry.removeBadge.setVisibility(View.VISIBLE);
                    }
                    if (entry.updateButton != null) {
                        entry.updateButton.setVisibility(
                                AppLooks.isMineChanged(mine, current) ? View.VISIBLE : View.GONE);
                    }
                }

                AppLook look = entry.look;
                boolean selected = currentId != null && currentId.equals(look.id);
                if (selected) {
                    selectedCard = entry.card;
                }
                String name = look.getName(context);
                String cardName = look.getCardName(context);
                entry.card.setSelected(selected);
                entry.card.setContentDescription(
                        look.isMine() || cdFormat.isEmpty()
                                ? name
                                : String.format(Locale.getDefault(), cdFormat, name));
                entry.label.setText(cardName);
                entry.label.setTextColor(selected ? textColor : secondaryColor);
                entry.label.setTypeface(selected ? medium : Typeface.DEFAULT);

                PreviewColors colors = look.usesOwnColors()
                        ? ThemePatch.getPreviewColors(look.values, darkMode)
                        : ThemePatch.getPreviewColors(darkMode);
                entry.thumbnail.setLook(look, colors, darkMode, selected, textColor, dividerColor);
            }
            if (!Objects.equals(lastSelectedId, currentId)) {
                lastSelectedId = currentId;
                if (selectedCard != null) {
                    if (isLaidOut()) {
                        revealCard(selectedCard, true);
                    } else {
                        revealPending = true;
                    }
                }
            }
        } catch (Exception ex) {
            Log.e(TAG, "AppLookCardsView refresh failure", ex);
        }
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        if (revealPending) {
            revealPending = false;
            for (CardEntry entry : cardEntries) {
                if (entry.card.isSelected()) {
                    revealCard(entry.card, false);
                    break;
                }
            }
        }
    }

    private void revealCard(View card, boolean smooth) {
        if (scrollView == null || scrollView.getWidth() <= 0) {
            return;
        }
        int scrollX = scrollView.getScrollX();
        int visibleWidth = scrollView.getWidth();
        int left = card.getLeft();
        int right = card.getRight();
        if (left >= scrollX && right <= scrollX + visibleWidth) {
            return;
        }
        int targetX = left + card.getWidth() / 2 - visibleWidth / 2;
        if (smooth) {
            scrollView.smoothScrollTo(targetX, 0);
        } else {
            scrollView.scrollTo(targetX, 0);
        }
    }

    private void onCardClick(CardEntry entry) {
        try {
            if (entry.mineSlot && entry.look == null) {
                if (AppLooks.saveMine()) {
                    BinocularsMods.notifyChanged(AppLooks.MINE_KEY);
                    showToast("bin0culars_app_look_saved_mine");
                }
                return;
            }
            if (entry.look != null) {
                AppLookSheet.show(getContext(), entry.look);
            }
        } catch (Exception ex) {
            Log.e(TAG, "AppLookCardsView click failure", ex);
        }
    }

    private TextView buildUpdateButton(Context context) {
        TextView button = new TextView(context);
        button.setText(BinocularsMods.getString(context, "bin0culars_app_look_update"));
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        button.setTextColor(ThemeColorMath.calculateLuminance(textColor) < DARK_LUMINANCE
                ? Color.WHITE
                : Color.BLACK);
        button.setGravity(Gravity.CENTER);
        button.setSingleLine(true);
        button.setEllipsize(TextUtils.TruncateAt.END);
        int padH = ThemeCardsView.dp(context, 4);
        button.setPadding(padH, 0, padH, 0);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(textColor);
        bg.setCornerRadius(ThemeCardsView.dp(context, 15));
        button.setBackground(bg);
        button.setContentDescription(
                BinocularsMods.getString(context, "bin0culars_app_look_update_mine"));
        button.setClickable(true);
        button.setFocusable(true);
        button.setVisibility(View.GONE);
        button.setOnClickListener(v -> onUpdateMine());
        return button;
    }

    private void onUpdateMine() {
        try {
            if (AppLooks.saveMine()) {
                BinocularsMods.notifyChanged(AppLooks.MINE_KEY);
                showToast("bin0culars_app_look_updated_mine");
            }
        } catch (Exception ex) {
            Log.e(TAG, "AppLookCardsView update failure", ex);
        }
    }

    private void onRemoveMine() {
        try {
            if (AppLooks.removeMine()) {
                BinocularsMods.notifyChanged(AppLooks.KEY);
                showToast("bin0culars_app_look_removed_mine_reset");
            } else {
                BinocularsMods.notifyChanged(AppLooks.MINE_KEY);
                showToast("bin0culars_app_look_removed_mine");
            }
        } catch (Exception ex) {
            Log.e(TAG, "AppLookCardsView remove failure", ex);
        }
    }

    private void showToast(String stringKey) {
        Context context = getContext();
        String msg = BinocularsMods.getString(context, stringKey);
        if (!msg.isEmpty()) {
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show();
        }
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

    private static final class RemoveBadgeView extends View {
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint xPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float density;
        private float cx;
        private float cy;
        private float radius;
        private float arm;

        RemoveBadgeView(Context context) {
            super(context);
            density = context.getResources().getDisplayMetrics().density;
            fillPaint.setColor(0xCC1A1A1A);
            xPaint.setColor(Color.WHITE);
            xPaint.setStyle(Paint.Style.STROKE);
            xPaint.setStrokeCap(Paint.Cap.ROUND);
            xPaint.setStrokeWidth(1.8f * density);
            setClickable(true);
            setFocusable(true);
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            radius = 10f * density;
            float inset = 14f * density;
            cx = getLayoutDirection() == LAYOUT_DIRECTION_RTL ? inset : w - inset;
            cy = inset;
            arm = 3.6f * density;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            canvas.drawCircle(cx, cy, radius, fillPaint);
            canvas.drawLine(cx - arm, cy - arm, cx + arm, cy + arm, xPaint);
            canvas.drawLine(cx + arm, cy - arm, cx - arm, cy + arm, xPaint);
        }
    }

    private static final class ThumbnailView extends View {
        private static final int TAB_DEFAULT = 0;
        private static final int TAB_FILLED = 1;
        private static final int TAB_GLASS = 2;
        private static final int TAB_GLASS_FILLED = 3;

        private static final int CARD_REDDIT = 0;
        private static final int CARD_FADE = 1;
        private static final int CARD_MATCH = 2;
        private static final int CARD_FULL = 3;

        private static final int BTN_DEFAULT = 0;
        private static final int BTN_JOINED = 1;
        private static final int BTN_JOINED_TONAL = 2;

        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dashPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint plusPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fadePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        private final Path clipPath = new Path();
        private final Path sheetPath = new Path();
        private final Path cardPath = new Path();
        private final Path picClipPath = new Path();
        private final Path backHillPath = new Path();
        private final Path frontHillPath = new Path();
        private final Path btnLeftPath = new Path();
        private final Path btnMidPath = new Path();
        private final Path btnRightPath = new Path();

        private final float[] sheetRadii = new float[8];
        private final float[] btnLeftRadii = new float[8];
        private final float[] btnMidRadii = new float[8];
        private final float[] btnRightRadii = new float[8];

        private final RectF outerRect = new RectF();
        private final RectF borderRect = new RectF();
        private final RectF avatarRect = new RectF();
        private final RectF tabCapsuleRect = new RectF();
        private final RectF[] tabRects = {new RectF(), new RectF(), new RectF()};
        private final RectF tabUnderlineRect = new RectF();
        private final RectF sheetRect = new RectF();
        private final RectF cardRect = new RectF();
        private final RectF titleRect = new RectF();
        private final RectF picRect = new RectF();
        private final RectF[] btnRects = {new RectF(), new RectF(), new RectF()};
        private final RectF navRect = new RectF();
        private final RectF navPillRect = new RectF();
        private final RectF searchRect = new RectF();

        private final float density;
        private final float outerCorner;
        private final float selectedStroke;
        private final float defaultStroke;

        private boolean saveMineMode;
        private PreviewColors colors;
        private boolean darkMode;
        private boolean selected;
        private int selectedBorderColor;
        private int defaultBorderColor;
        private int plusColor;

        private int tabMode;
        private int cornerMode;
        private int cardStyle;
        private int buttonStyle;
        private int avatarPercent;
        private boolean floatingBar;
        private boolean barFrosted;
        private boolean barSearch;
        private boolean barSlidingPill;
        private int barOpacity;
        private int cardFillColor;
        private int skyColor;
        private int sunColor;
        private int hillBackColor;
        private int hillFrontColor;
        private int titleColor;
        private int navFillColor;
        private int navEdgeColor;
        private int searchCx;
        private int searchCy;
        private float searchRadius;
        private float sunCx;
        private float sunCy;
        private float sunR;
        private float cardRadius;
        private float picRadius;
        private float avatarRadius;
        private float[] dotCx = new float[4];
        private float dotCy;
        private float dotR;
        private float plusCx;
        private float plusCy;
        private float plusArm;
        private boolean rtl;
        private Shader fadeShader;

        ThumbnailView(Context context) {
            super(context);
            density = context.getResources().getDisplayMetrics().density;
            outerCorner = ThemeCardsView.OUTER_CORNER_DP * density;
            selectedStroke = ThemeCardsView.SELECTED_BORDER_DP * density;
            defaultStroke = ThemeCardsView.DEFAULT_BORDER_DP * density;

            strokePaint.setStyle(Paint.Style.STROKE);
            dashPaint.setStyle(Paint.Style.STROKE);
            dashPaint.setStrokeWidth(1.5f * density);
            dashPaint.setPathEffect(new DashPathEffect(new float[]{6f * density, 4f * density}, 0f));
            plusPaint.setStyle(Paint.Style.STROKE);
            plusPaint.setStrokeCap(Paint.Cap.ROUND);
            plusPaint.setStrokeWidth(2f * density);
        }

        void setSaveMine(int borderColor, int iconColor) {
            saveMineMode = true;
            selected = false;
            defaultBorderColor = borderColor;
            plusColor = iconColor;
            invalidate();
        }

        void setLook(
                AppLook look,
                PreviewColors colors,
                boolean darkMode,
                boolean selected,
                int selectedBorderColor,
                int defaultBorderColor) {
            saveMineMode = false;
            this.colors = colors;
            this.darkMode = darkMode;
            this.selected = selected;
            this.selectedBorderColor = selectedBorderColor;
            this.defaultBorderColor = defaultBorderColor;

            String tabs = stringOrDefault(look, AppLooks.TAB_STYLE_KEY, "app_default");
            if ("glass_filled".equals(tabs)) {
                tabMode = TAB_GLASS_FILLED;
            } else if ("glass".equals(tabs)) {
                tabMode = TAB_GLASS;
            } else if ("filled".equals(tabs)) {
                tabMode = TAB_FILLED;
            } else {
                tabMode = TAB_DEFAULT;
            }

            String corners = stringOrDefault(look, AppLooks.CORNER_STYLE_KEY, "app_default");
            if ("expressive".equals(corners)) {
                cornerMode = CornerStylePatch.MODE_EXPRESSIVE;
            } else if ("rounder".equals(corners)) {
                cornerMode = CornerStylePatch.MODE_ROUNDER;
            } else {
                cornerMode = CornerStylePatch.MODE_DEFAULT;
            }

            String card = stringOrDefault(look, AppLooks.POST_CARD_STYLE_KEY, "reddit");
            if ("full".equals(card)) {
                cardStyle = CARD_FULL;
            } else if ("match".equals(card)) {
                cardStyle = CARD_MATCH;
            } else if ("fade".equals(card)) {
                cardStyle = CARD_FADE;
            } else {
                cardStyle = CARD_REDDIT;
            }

            String buttons = stringOrDefault(look, AppLooks.POST_BUTTON_STYLE_KEY, "app_default");
            if ("joined_tonal".equals(buttons)) {
                buttonStyle = BTN_JOINED_TONAL;
            } else if ("joined".equals(buttons)) {
                buttonStyle = BTN_JOINED;
            } else {
                buttonStyle = BTN_DEFAULT;
            }

            String avatar = stringOrDefault(look, AppLooks.AVATAR_SHAPE_KEY, "app_default");
            if ("soft_square".equals(avatar)) {
                avatarPercent = 36;
            } else if ("square".equals(avatar)) {
                avatarPercent = 22;
            } else {
                avatarPercent = -1;
            }

            floatingBar = boolOrDefault(look, AppLooks.BAR_KEY, false);
            barFrosted = "frosted".equals(stringOrDefault(look, "glass_navigation_style", "tinted"));
            barSearch = floatingBar && boolOrDefault(look, AppLooks.SEARCH_KEY, false);
            barSlidingPill = boolOrDefault(look, "glass_navigation_sliding_pill", false);
            barOpacity = intOrDefault(look, "glass_navigation_opacity_percent", 75);

            skyColor = darkMode ? SKY_DARK : SKY_LIGHT;
            sunColor = darkMode ? SUN_DARK : SUN_LIGHT;
            hillBackColor = darkMode ? HILL_BACK_DARK : HILL_BACK_LIGHT;
            hillFrontColor = darkMode ? HILL_FRONT_DARK : HILL_FRONT_LIGHT;

            if (cardStyle == CARD_MATCH) {
                cardFillColor = ThemeColorMath.blendARGB(
                        colors.boxes, hillFrontColor, darkMode ? 0.42f : 0.28f);
            } else {
                cardFillColor = colors.boxes;
            }

            titleColor = cardStyle == CARD_FULL
                    ? Color.WHITE
                    : ThemeColorMath.setAlphaComponent(colors.foreground, TITLE_ALPHA);

            int alpha = Math.round(Math.max(40, Math.min(100, barOpacity)) * 2.55f);
            int barBase = ThemeColorMath.blendARGB(
                    colors.canvas, darkMode ? Color.WHITE : Color.BLACK, darkMode ? 0.14f : 0.04f);
            navFillColor = floatingBar
                    ? ThemeColorMath.setAlphaComponent(barBase, Math.min(245, alpha))
                    : colors.canvas;
            navEdgeColor = barFrosted
                    ? ThemeColorMath.setAlphaComponent(darkMode ? Color.WHITE : Color.BLACK, darkMode ? 70 : 36)
                    : colors.outline;

            layoutGeometry(getWidth(), getHeight());
            invalidate();
        }

        private static String stringOrDefault(AppLook look, String key, String fallback) {
            Object raw = look.values.get(key);
            if (raw instanceof String) {
                return (String) raw;
            }
            Object def = BinocularsMods.getDefaultValue(key);
            return def instanceof String && !((String) def).isEmpty() ? (String) def : fallback;
        }

        private static boolean boolOrDefault(AppLook look, String key, boolean fallback) {
            Object raw = look.values.get(key);
            if (raw instanceof Boolean) {
                return (Boolean) raw;
            }
            Object def = BinocularsMods.getDefaultValue(key);
            return def instanceof Boolean ? (Boolean) def : fallback;
        }

        private static int intOrDefault(AppLook look, String key, int fallback) {
            Object raw = look.values.get(key);
            if (raw instanceof Integer) {
                return (Integer) raw;
            }
            Object def = BinocularsMods.getDefaultValue(key);
            return def instanceof Integer ? (Integer) def : fallback;
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            layoutGeometry(w, h);
        }

        private void layoutGeometry(int w, int h) {
            if (w <= 0 || h <= 0) {
                return;
            }
            rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;

            outerRect.set(0, 0, w, h);
            clipPath.rewind();
            clipPath.addRoundRect(outerRect, outerCorner, outerCorner, Path.Direction.CW);

            plusCx = w / 2f;
            plusCy = h / 2f;
            plusArm = 9f * density;

            float bandH = 26f * density;
            float pad = 6f * density;
            float avatarSize = 10f * density;
            float avatarTop = (bandH - avatarSize) / 2f;
            avatarRect.set(pad, avatarTop, pad + avatarSize, avatarTop + avatarSize);
            avatarRadius = avatarPercent < 0
                    ? avatarSize / 2f
                    : avatarSize * (avatarPercent / 100f);

            float capLeft = avatarRect.right + 4f * density;
            float capRight = w - pad;
            float capTop = 7f * density;
            float capBottom = 19f * density;
            tabCapsuleRect.set(capLeft, capTop, capRight, capBottom);

            float tabGap = 2f * density;
            float innerPad = (tabMode == TAB_GLASS || tabMode == TAB_GLASS_FILLED) ? 2f * density : 0f;
            float tabAvailW = (tabCapsuleRect.width() - 2f * innerPad - 2f * tabGap) / 3f;
            float tabTop = tabCapsuleRect.top + innerPad;
            float tabBottom = tabCapsuleRect.bottom - innerPad;
            for (int i = 0; i < 3; i++) {
                float left = tabCapsuleRect.left + innerPad + i * (tabAvailW + tabGap);
                tabRects[i].set(left, tabTop, left + tabAvailW, tabBottom);
            }
            tabUnderlineRect.set(
                    tabRects[0].left + density,
                    tabCapsuleRect.bottom - 1.5f * density,
                    tabRects[0].right - density,
                    tabCapsuleRect.bottom);

            sheetRect.set(0, bandH, w, h);
            float sheetCorner = CornerStylePatch.cornerDp(8f, cornerMode) * density;
            sheetRadii[0] = sheetCorner;
            sheetRadii[1] = sheetCorner;
            sheetRadii[2] = sheetCorner;
            sheetRadii[3] = sheetCorner;
            sheetPath.rewind();
            sheetPath.addRoundRect(sheetRect, sheetRadii, Path.Direction.CW);

            cardRadius = Math.min(14f * density, CornerStylePatch.cornerDp(6f, cornerMode) * density);
            float cardTop = bandH + 6f * density;
            float cardBottom = h - 25f * density;
            cardRect.set(pad, cardTop, w - pad, cardBottom);
            cardPath.rewind();
            cardPath.addRoundRect(cardRect, cardRadius, cardRadius, Path.Direction.CW);

            if (cardStyle == CARD_REDDIT) {
                float titleTop = cardRect.top + 5f * density;
                titleRect.set(cardRect.left + 5f * density, titleTop, cardRect.right - 14f * density, titleTop + 4f * density);
                float picPad = 5f * density;
                picRect.set(cardRect.left + picPad, titleRect.bottom + 4f * density,
                        cardRect.right - picPad, cardRect.bottom - 14f * density);
                picRadius = Math.max(2f * density, cardRadius * 0.45f);
            } else if (cardStyle == CARD_FULL) {
                picRect.set(cardRect);
                picRadius = cardRadius;
                titleRect.set(cardRect.left + 6f * density, cardRect.bottom - 20f * density,
                        cardRect.right - 14f * density, cardRect.bottom - 16f * density);
            } else {
                picRect.set(cardRect.left, cardRect.top, cardRect.right, cardRect.bottom - 12f * density);
                picRadius = cardRadius;
                titleRect.set(cardRect.left + 6f * density, cardRect.bottom - 21f * density,
                        cardRect.right - 14f * density, cardRect.bottom - 17f * density);
            }

            picClipPath.rewind();
            picClipPath.addRoundRect(picRect, picRadius, picRadius, Path.Direction.CW);

            sunR = Math.max(2.5f * density, Math.min(picRect.width(), picRect.height()) * 0.14f);
            sunCx = picRect.right - picRect.width() * 0.24f;
            sunCy = picRect.top + picRect.height() * 0.28f;

            backHillPath.rewind();
            backHillPath.moveTo(picRect.left - density, picRect.bottom + density);
            backHillPath.lineTo(picRect.left - density, picRect.top + picRect.height() * 0.7f);
            backHillPath.quadTo(
                    picRect.left + picRect.width() * 0.34f,
                    picRect.top + picRect.height() * 0.32f,
                    picRect.left + picRect.width() * 0.72f,
                    picRect.top + picRect.height() * 0.72f);
            backHillPath.lineTo(picRect.right + density, picRect.top + picRect.height() * 0.56f);
            backHillPath.lineTo(picRect.right + density, picRect.bottom + density);
            backHillPath.close();

            frontHillPath.rewind();
            frontHillPath.moveTo(picRect.left - density, picRect.bottom + density);
            frontHillPath.lineTo(picRect.left - density, picRect.top + picRect.height() * 0.82f);
            frontHillPath.quadTo(
                    picRect.left + picRect.width() * 0.62f,
                    picRect.top + picRect.height() * 0.42f,
                    picRect.right + density,
                    picRect.top + picRect.height() * 0.84f);
            frontHillPath.lineTo(picRect.right + density, picRect.bottom + density);
            frontHillPath.close();

            float btnBottom = cardRect.bottom - 3.5f * density;
            float btnTop = btnBottom - 7.5f * density;
            float btnLeftStart = cardRect.left + 5f * density;
            float btnGap = buttonStyle == BTN_DEFAULT ? 3.5f * density : 1.5f * density;
            float w0 = 18f * density;
            float w1 = 14f * density;
            float w2 = 12f * density;
            btnRects[0].set(btnLeftStart, btnTop, btnLeftStart + w0, btnBottom);
            btnRects[1].set(btnRects[0].right + btnGap, btnTop, btnRects[0].right + btnGap + w1, btnBottom);
            btnRects[2].set(btnRects[1].right + btnGap, btnTop, btnRects[1].right + btnGap + w2, btnBottom);

            if (floatingBar) {
                float barH = 14f * density;
                float barBottom = h - 6f * density;
                float barTop = barBottom - barH;
                if (barSearch) {
                    float searchSize = barH;
                    float searchLeft = w - pad - searchSize;
                    searchRect.set(searchLeft, barTop, searchLeft + searchSize, barBottom);
                    navRect.set(pad, barTop, searchRect.left - 3f * density, barBottom);
                } else {
                    navRect.set(pad + 2f * density, barTop, w - pad - 2f * density, barBottom);
                }
            } else {
                navRect.set(0, h - 16f * density, w, h);
            }

            int dotCount = dotCx.length;
            float navSpan = navRect.width() - 10f * density;
            float dotStart = navRect.left + 5f * density;
            for (int i = 0; i < dotCount; i++) {
                float t = (i + 0.5f) / dotCount;
                dotCx[i] = dotStart + t * navSpan;
            }
            dotCy = navRect.centerY();
            dotR = 2f * density;

            float pillW = navRect.width() / dotCount + 2f * density;
            navPillRect.set(
                    dotCx[0] - pillW / 2f,
                    navRect.top + 2f * density,
                    dotCx[0] + pillW / 2f,
                    navRect.bottom - 2f * density);

            if (rtl) {
                mirror(avatarRect, w);
                mirror(tabCapsuleRect, w);
                for (RectF r : tabRects) {
                    mirror(r, w);
                }
                mirror(tabUnderlineRect, w);
                mirror(titleRect, w);
                for (RectF r : btnRects) {
                    mirror(r, w);
                }
                mirror(navRect, w);
                mirror(navPillRect, w);
                mirror(searchRect, w);
                sunCx = w - sunCx;
                for (int i = 0; i < dotCx.length; i++) {
                    dotCx[i] = w - dotCx[i];
                }
            }

            searchCx = Math.round(searchRect.centerX());
            searchCy = Math.round(searchRect.centerY());
            searchRadius = 2.6f * density;

            float outerBtnR = (btnRects[0].height()) / 2f;
            float innerBtnR = 1.5f * density;
            setCornerRadii(btnLeftRadii, rtl ? innerBtnR : outerBtnR, rtl ? outerBtnR : innerBtnR);
            setCornerRadii(btnMidRadii, innerBtnR, innerBtnR);
            setCornerRadii(btnRightRadii, rtl ? outerBtnR : innerBtnR, rtl ? innerBtnR : outerBtnR);
            btnLeftPath.rewind();
            btnLeftPath.addRoundRect(btnRects[0], btnLeftRadii, Path.Direction.CW);
            btnMidPath.rewind();
            btnMidPath.addRoundRect(btnRects[1], btnMidRadii, Path.Direction.CW);
            btnRightPath.rewind();
            btnRightPath.addRoundRect(btnRects[2], btnRightRadii, Path.Direction.CW);

            if (cardStyle == CARD_FULL) {
                fadeShader = new LinearGradient(
                        0, picRect.top + picRect.height() * 0.35f,
                        0, picRect.bottom,
                        Color.TRANSPARENT, 0xCC000000,
                        Shader.TileMode.CLAMP);
            } else if (cardStyle == CARD_FADE || cardStyle == CARD_MATCH) {
                int endColor = cardFillColor;
                int startColor = ThemeColorMath.setAlphaComponent(endColor, 0);
                fadeShader = new LinearGradient(
                        0, picRect.top + picRect.height() * 0.42f,
                        0, picRect.bottom,
                        startColor, endColor,
                        Shader.TileMode.CLAMP);
            } else {
                fadeShader = null;
            }
            fadePaint.setShader(fadeShader);
        }

        private static void setCornerRadii(float[] out, float leftR, float rightR) {
            out[0] = leftR;
            out[1] = leftR;
            out[2] = rightR;
            out[3] = rightR;
            out[4] = rightR;
            out[5] = rightR;
            out[6] = leftR;
            out[7] = leftR;
        }

        private static void mirror(RectF rect, float width) {
            rect.set(width - rect.right, rect.top, width - rect.left, rect.bottom);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) {
                return;
            }

            if (saveMineMode) {
                float inset = 1f * density;
                borderRect.set(inset, inset, w - inset, h - inset);
                dashPaint.setColor(defaultBorderColor);
                float dashR = Math.max(0f, outerCorner - inset);
                canvas.drawRoundRect(borderRect, dashR, dashR, dashPaint);
                plusPaint.setColor(plusColor);
                canvas.drawLine(plusCx - plusArm, plusCy, plusCx + plusArm, plusCy, plusPaint);
                canvas.drawLine(plusCx, plusCy - plusArm, plusCx, plusCy + plusArm, plusPaint);
                return;
            }

            PreviewColors c = colors;
            if (c == null) {
                return;
            }

            int saveCount = canvas.save();
            try {
                canvas.clipPath(clipPath);

                // Top band
                fillPaint.setColor(c.canvas);
                canvas.drawRect(outerRect, fillPaint);

                fillPaint.setColor(STOCK_LOGO_ORANGE);
                canvas.drawRoundRect(avatarRect, avatarRadius, avatarRadius, fillPaint);

                drawTabs(canvas, c);

                // Sheet background
                fillPaint.setColor(c.background);
                canvas.drawPath(sheetPath, fillPaint);

                // Post card
                fillPaint.setColor(cardFillColor);
                canvas.drawPath(cardPath, fillPaint);

                drawPicture(canvas);

                // Title bar
                fillPaint.setColor(titleColor);
                float titleR = titleRect.height() / 2f;
                canvas.drawRoundRect(titleRect, titleR, titleR, fillPaint);

                // Post buttons
                drawButtons(canvas, c);

                // Navigation bar
                drawNavBar(canvas, c);
            } catch (Exception ex) {
                Log.e(TAG, "AppLookCardsView onDraw failure", ex);
            } finally {
                canvas.restoreToCount(saveCount);
            }

            float strokeWidth = selected ? selectedStroke : defaultStroke;
            float inset = strokeWidth / 2f;
            borderRect.set(inset, inset, w - inset, h - inset);
            float borderR = Math.max(0f, outerCorner - inset);
            strokePaint.setStrokeWidth(strokeWidth);
            strokePaint.setColor(selected ? selectedBorderColor : defaultBorderColor);
            canvas.drawRoundRect(borderRect, borderR, borderR, strokePaint);
        }

        private void drawTabs(Canvas canvas, PreviewColors c) {
            float tabR = tabRects[0].height() / 2f;
            if (tabMode == TAB_GLASS || tabMode == TAB_GLASS_FILLED) {
                float capR = tabCapsuleRect.height() / 2f;
                int glassFill = ThemeColorMath.setAlphaComponent(
                        darkMode ? Color.WHITE : Color.BLACK, darkMode ? 30 : 18);
                fillPaint.setColor(glassFill);
                canvas.drawRoundRect(tabCapsuleRect, capR, capR, fillPaint);
                strokePaint.setStrokeWidth(0.75f * density);
                strokePaint.setColor(ThemeColorMath.setAlphaComponent(
                        darkMode ? Color.WHITE : Color.BLACK, darkMode ? 65 : 35));
                canvas.drawRoundRect(tabCapsuleRect, capR, capR, strokePaint);

                fillPaint.setColor(tabMode == TAB_GLASS_FILLED
                        ? c.accentContent
                        : ThemeColorMath.setAlphaComponent(darkMode ? Color.WHITE : Color.BLACK, darkMode ? 55 : 28));
                canvas.drawRoundRect(tabRects[0], tabR, tabR, fillPaint);
                fillPaint.setColor(ThemeColorMath.setAlphaComponent(c.foreground, 80));
                canvas.drawRoundRect(tabRects[1], tabR, tabR, fillPaint);
                canvas.drawRoundRect(tabRects[2], tabR, tabR, fillPaint);
            } else if (tabMode == TAB_FILLED) {
                fillPaint.setColor(c.accentContent);
                canvas.drawRoundRect(tabRects[0], tabR, tabR, fillPaint);
                fillPaint.setColor(c.boxes);
                canvas.drawRoundRect(tabRects[1], tabR, tabR, fillPaint);
                canvas.drawRoundRect(tabRects[2], tabR, tabR, fillPaint);
            } else {
                fillPaint.setColor(ThemeColorMath.setAlphaComponent(c.foreground, 140));
                float midY = tabCapsuleRect.centerY();
                float lineH = 2.5f * density;
                for (int i = 0; i < 3; i++) {
                    canvas.drawRoundRect(
                            tabRects[i].left + density,
                            midY - lineH / 2f,
                            tabRects[i].right - density,
                            midY + lineH / 2f,
                            lineH / 2f, lineH / 2f, fillPaint);
                }
                fillPaint.setColor(c.accentContent);
                canvas.drawRect(tabUnderlineRect, fillPaint);
            }
        }

        private void drawPicture(Canvas canvas) {
            int save = canvas.save();
            canvas.clipPath(picClipPath);
            fillPaint.setColor(skyColor);
            canvas.drawRect(picRect, fillPaint);
            fillPaint.setColor(sunColor);
            canvas.drawCircle(sunCx, sunCy, sunR, fillPaint);
            fillPaint.setColor(hillBackColor);
            canvas.drawPath(backHillPath, fillPaint);
            fillPaint.setColor(hillFrontColor);
            canvas.drawPath(frontHillPath, fillPaint);
            if (fadeShader != null) {
                canvas.drawRect(picRect, fadePaint);
            }
            canvas.restoreToCount(save);
        }

        private void drawButtons(Canvas canvas, PreviewColors c) {
            int borderCol = cardStyle == CARD_FULL ? 0xAAFFFFFF : c.outline;
            if (buttonStyle == BTN_DEFAULT) {
                strokePaint.setStrokeWidth(0.9f * density);
                strokePaint.setColor(borderCol);
                float r = btnRects[0].height() / 2f;
                for (RectF rect : btnRects) {
                    if (cardStyle == CARD_FULL) {
                        fillPaint.setColor(0x55000000);
                        canvas.drawRoundRect(rect, r, r, fillPaint);
                    }
                    canvas.drawRoundRect(rect, r, r, strokePaint);
                }
                return;
            }
            if (buttonStyle == BTN_JOINED_TONAL) {
                fillPaint.setColor(ThemeColorMath.setAlphaComponent(
                        c.upvote, darkMode ? 0x66 : 0x40));
                canvas.drawPath(btnLeftPath, fillPaint);
                canvas.drawPath(btnMidPath, fillPaint);
                canvas.drawPath(btnRightPath, fillPaint);
            } else {
                if (cardStyle == CARD_FULL) {
                    fillPaint.setColor(0x55000000);
                    canvas.drawPath(btnLeftPath, fillPaint);
                    canvas.drawPath(btnMidPath, fillPaint);
                    canvas.drawPath(btnRightPath, fillPaint);
                }
                strokePaint.setStrokeWidth(0.9f * density);
                strokePaint.setColor(borderCol);
                canvas.drawPath(btnLeftPath, strokePaint);
                canvas.drawPath(btnMidPath, strokePaint);
                canvas.drawPath(btnRightPath, strokePaint);
            }
        }

        private void drawNavBar(Canvas canvas, PreviewColors c) {
            if (floatingBar) {
                float r = navRect.height() / 2f;
                fillPaint.setColor(navFillColor);
                canvas.drawRoundRect(navRect, r, r, fillPaint);
                strokePaint.setStrokeWidth(0.9f * density);
                strokePaint.setColor(navEdgeColor);
                canvas.drawRoundRect(navRect, r, r, strokePaint);

                if (barSlidingPill) {
                    fillPaint.setColor(ThemeColorMath.setAlphaComponent(
                            darkMode ? Color.WHITE : Color.BLACK, darkMode ? 45 : 22));
                    float pillR = navPillRect.height() / 2f;
                    canvas.drawRoundRect(navPillRect, pillR, pillR, fillPaint);
                }
                if (barSearch) {
                    float sr = searchRect.height() / 2f;
                    fillPaint.setColor(navFillColor);
                    canvas.drawRoundRect(searchRect, sr, sr, fillPaint);
                    strokePaint.setStrokeWidth(0.9f * density);
                    strokePaint.setColor(navEdgeColor);
                    canvas.drawRoundRect(searchRect, sr, sr, strokePaint);

                    strokePaint.setStrokeWidth(1.1f * density);
                    strokePaint.setColor(c.foreground);
                    canvas.drawCircle(searchCx - 0.6f * density, searchCy - 0.6f * density, searchRadius, strokePaint);
                    canvas.drawLine(
                            searchCx + 1.2f * density, searchCy + 1.2f * density,
                            searchCx + 3.2f * density, searchCy + 3.2f * density,
                            strokePaint);
                }
            } else {
                fillPaint.setColor(navFillColor);
                canvas.drawRect(navRect, fillPaint);
                strokePaint.setStrokeWidth(0.75f * density);
                strokePaint.setColor(c.outline);
                canvas.drawLine(navRect.left, navRect.top, navRect.right, navRect.top, strokePaint);
            }

            for (int i = 0; i < dotCx.length; i++) {
                fillPaint.setColor(i == 0 ? c.accentContent : ThemeColorMath.setAlphaComponent(c.foreground, 120));
                canvas.drawCircle(dotCx[i], dotCy, dotR, fillPaint);
            }
        }
    }
}
