/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches/pull/6649
 * Modified for bin0culars-patches.
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.bin0culars.extension.reddit;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;

import app.bin0culars.extension.reddit.settings.BinocularsMods;

public final class ThemePreview extends View implements LivePreview {

    private static final String TAG = "bin0culars";

    public enum Scene {
        FULL,
        FEED,
        COMMENTS
    }

    public enum Part {
        BACKGROUND,
        CANVAS,
        BOXES,
        ACCENT,
        LOGO,
        INDENT
    }

    public interface OnPartClickListener {
        void onPartClick(Part part, boolean dark);
    }

    private static final float VIRTUAL_WIDTH_DP = 360;
    private static final float VIRTUAL_HEIGHT_DP = 600;
    private static final float VIEW_CORNER_DP = 16;
    private static final float MAX_HEIGHT_SCREEN_RATIO = 0.6f;

    private static final float BOTTOM_BAR_HEIGHT_DP = 64;
    private static final float PADDING_DP = 16;

    private static final int STOCK_ACCENT_BLUE = 0xFF1870F4;
    private static final int STOCK_BRAND_ORANGE = 0xFFFF4500;
    private static final int HIGHLIGHT_COLOR = 0xFFF08C00;
    private static final float HIGHLIGHT_STROKE_DP = 2;
    private static final float HIGHLIGHT_OUTSET_DP = 3;
    private static final float HIGHLIGHT_BACKGROUND_INSET_DP = 4;
    private static final float HIGHLIGHT_DASH_ON_DP = 6;
    private static final float HIGHLIGHT_DASH_OFF_DP = 4;

    private static final double DARK_LUMINANCE = 0.5;
    private static final float MUTED_BLEND = 0.38f;
    private static final float DIVIDER_BLEND = 0.12f;

    private static final String SUBREDDIT_TEXT = "r/android";
    private static final String LINK_TEXT = "developer.android.com";
    private static final String UPVOTE_COUNT_TEXT = "1.2k";
    private static final String COMMENT_COUNT_TEXT = "42";

    private static final class Style {
        final int background;
        final int canvas;
        final int boxes;
        final int foreground;
        final int muted;
        final int divider;
        final int outline;
        final int accentContent;
        final int accentButton;
        final int accentButtonText;
        final int upvote;
        final int upvoteText;
        final int[] indent;
        final int logoResId;
        final int postCardStyle;
        final int postCardGlass;

        Style(
                int background,
                int canvas,
                int boxes,
                int foreground,
                int muted,
                int divider,
                int outline,
                int accentContent,
                int accentButton,
                int accentButtonText,
                int upvote,
                int upvoteText,
                int[] indent,
                int logoResId,
                int postCardStyle,
                int postCardGlass) {
            this.background = background;
            this.canvas = canvas;
            this.boxes = boxes;
            this.foreground = foreground;
            this.muted = muted;
            this.divider = divider;
            this.outline = outline;
            this.accentContent = accentContent;
            this.accentButton = accentButton;
            this.accentButtonText = accentButtonText;
            this.upvote = upvote;
            this.upvoteText = upvoteText;
            this.indent = indent;
            this.logoResId = logoResId;
            this.postCardStyle = postCardStyle;
            this.postCardGlass = postCardGlass;
        }
    }

    private final float density;

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint highlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint.FontMetrics fontMetrics = new Paint.FontMetrics();

    private final Path sceneClipPath = new Path();
    private final Path sheetPath = new Path();
    private final Path cardClipPath = new Path();
    private final Path pillPath = new Path();
    private final Path highlightPath = new Path();
    private final Path iconPath = new Path();
    private final float[] topCornerRadii = new float[8];
    private final float[] pillRadii = new float[8];
    private final float[] highlightCornerRadii = new float[8];

    private final RectF sceneBorderRect = new RectF();
    private final RectF postCardRect = new RectF();
    private final RectF menuIconRect = new RectF();
    private final RectF[] menuLineRects = {new RectF(), new RectF(), new RectF()};
    private final RectF logoRect = new RectF();
    private final RectF searchFieldRect = new RectF();
    private final RectF searchIconRect = new RectF();
    private final RectF searchTextRect = new RectF();
    private final RectF avatarRingRect = new RectF();
    private final RectF avatarFillRect = new RectF();

    private final RectF tabHomeRect = new RectF();
    private final RectF tabPopularRect = new RectF();
    private final RectF tabLatestRect = new RectF();
    private final RectF selectedTabRect = new RectF();
    private final RectF selectedTabUnderlineRect = new RectF();
    private final RectF sheetRect = new RectF();

    private final RectF communityIconRect = new RectF();
    private final RectF communityTextRect = new RectF();
    private final RectF joinButtonRect = new RectF();
    private final RectF moreIconRect = new RectF();
    private final RectF imageAreaRect = new RectF();
    private final RectF linkTextRect = new RectF();

    private final RectF upvotePillRect = new RectF();
    private final RectF upvoteIconRect = new RectF();
    private final RectF upvoteTextRect = new RectF();
    private final RectF commentsPillRect = new RectF();
    private final RectF commentsIconRect = new RectF();
    private final RectF commentsTextRect = new RectF();
    private final RectF sharePillRect = new RectF();
    private final RectF shareIconRect = new RectF();
    private final RectF shareTextRect = new RectF();

    private final RectF dividerCommentsRect = new RectF();
    private final RectF commentsRect = new RectF();
    private final RectF[] indentRects = {new RectF(), new RectF(), new RectF()};
    private final RectF[] commentBar1Rects = {new RectF(), new RectF(), new RectF()};
    private final RectF[] commentBar2Rects = {new RectF(), new RectF(), new RectF()};

    private final RectF bottomBarRect = new RectF();
    private final RectF dividerBottomRect = new RectF();
    private final RectF selectedBottomTabRect = new RectF();
    private final RectF[] bottomIconRects = {
            new RectF(), new RectF(), new RectF(), new RectF(), new RectF()
    };

    private final RectF highlightRect = new RectF();
    private final RectF hitRect = new RectF();

    private final String searchLabel;
    private final String homeLabel;
    private final String popularLabel;
    private final String latestLabel;
    private final String joinLabel;
    private final String postTitle;
    private final String shareLabel;

    private final Drawable searchIcon;
    private final Drawable upvoteIcon;
    private final Drawable commentIcon;
    private final Drawable shareIcon;
    private final Drawable[] bottomIcons;
    private final PostCardPreview postCardPreview = new PostCardPreview();
    private final PreviewPostPainter painter = new PreviewPostPainter();

    private int cachedLogoResId = -1;
    private Drawable logoDrawable;

    private StaticLayout titleLayout;
    private float titleTop;
    private float titleLeft;
    private float titleMaxWidth;
    private float postBottom;
    private boolean layoutRtl;

    private Scene scene = Scene.FULL;
    private float maxHeightRatio = MAX_HEIGHT_SCREEN_RATIO;
    private float lastVirtualHeightDp = VIRTUAL_HEIGHT_DP;
    private PreviewLook look = PreviewLook.stock();
    private boolean darkMode;
    private boolean showStock;
    private Style style;
    private Part selectedPart;
    private OnPartClickListener onPartClickListener;

    private float sceneWidth;
    private float sceneHeight;
    private float scale = 1f;
    private float offsetX;
    private float offsetY;
    private float touchX;
    private float touchY;

    public ThemePreview(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        darkMode = isNightMode(context);

        setContentDescription(BinocularsMods.getString(context, "bin0culars_theme_preview"));
        setClickable(true);

        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        strokePaint.setStrokeJoin(Paint.Join.ROUND);

        highlightPaint.setStyle(Paint.Style.STROKE);
        highlightPaint.setColor(HIGHLIGHT_COLOR);
        highlightPaint.setStrokeWidth(HIGHLIGHT_STROKE_DP * density);
        highlightPaint.setPathEffect(new DashPathEffect(
                new float[]{HIGHLIGHT_DASH_ON_DP * density, HIGHLIGHT_DASH_OFF_DP * density}, 0));

        titlePaint.setTypeface(Typeface.DEFAULT_BOLD);
        titlePaint.setTextSize(16 * density);

        searchLabel = redditString(context, "action_search", "bin0culars_theme_preview_search");
        homeLabel = redditString(context, "home_feed_label", "bin0culars_theme_preview_home");
        popularLabel = redditString(context, "popular_feed_label", "bin0culars_theme_preview_popular");
        latestLabel = redditString(context, "latest_feed_label", "bin0culars_theme_preview_latest");
        joinLabel = redditString(context, "action_join", "bin0culars_theme_preview_join");
        postTitle = BinocularsMods.getString(context, "bin0culars_theme_preview_post_title");
        shareLabel = redditString(context, "action_share", "bin0culars_theme_preview_share");

        searchIcon = loadIcon(context, "icon_search");
        Drawable up = loadIcon(context, "icon_upvote_fill");
        upvoteIcon = up != null ? up : loadIcon(context, "icon_upvote");
        Drawable comment = loadIcon(context, "icon_comment");
        commentIcon = comment != null ? comment : loadIcon(context, "icon_chat");
        shareIcon = loadIcon(context, "icon_share");

        Drawable home = loadIcon(context, "icon_home_fill");
        bottomIcons = new Drawable[]{
                home != null ? home : loadIcon(context, "icon_home"),
                loadIcon(context, "icon_communities"),
                loadIcon(context, "icon_add"),
                loadIcon(context, "icon_chat"),
                loadIcon(context, "icon_notifications")
        };

        refresh();
    }

    static boolean isSupported() {
        return ThemePatch.isPatchIncluded() && !ThemePatch.isUpstreamThemeIncluded();
    }

    public void setScene(Scene scene) {
        Scene next = scene != null ? scene : Scene.FULL;
        if (this.scene == next && style != null) {
            return;
        }
        this.scene = next;
        refresh();
    }

    public void setMaxHeightRatio(float ratio) {
        float next = ratio > 0f ? ratio : MAX_HEIGHT_SCREEN_RATIO;
        if (this.maxHeightRatio == next) {
            return;
        }
        this.maxHeightRatio = next;
        requestLayout();
    }

    public void setDarkMode(boolean dark) {
        if (this.darkMode == dark && style != null) {
            return;
        }
        this.darkMode = dark;
        refresh();
    }

    public void setShowStock(boolean showStock) {
        if (this.showStock == showStock && style != null) {
            return;
        }
        this.showStock = showStock;
        refresh();
    }

    public void setSelectedPart(Part part) {
        if (this.selectedPart == part) {
            return;
        }
        this.selectedPart = part;
        invalidate();
    }

    public int getPartColor(Part part) {
        Style snapshot = style;
        if (snapshot == null) {
            return Color.TRANSPARENT;
        }
        switch (part) {
            case CANVAS:
                return snapshot.canvas;
            case BACKGROUND:
                return snapshot.background;
            case BOXES:
                return snapshot.boxes;
            case ACCENT:
                return snapshot.accentButton;
            default:
                return snapshot.foreground;
        }
    }

    public static int getSecondarySwatchColor(int color, boolean dark) {
        return ThemePatch.getPreviewSecondaryColor(color, null, dark);
    }

    public void setOnPartClickListener(OnPartClickListener listener) {
        this.onPartClickListener = listener;
    }

    public void reveal() {
        post(() -> {
            if (getWidth() > 0 && getHeight() > 0) {
                requestRectangleOnScreen(new Rect(0, 0, getWidth(), getHeight()), false);
            }
        });
    }

    @Override
    public void onSettingChanged(String key) {
        if (key == null) {
            return;
        }
        if (key.startsWith("theme_dark")) {
            setDarkMode(true);
        } else if (key.startsWith("theme_light")) {
            setDarkMode(false);
        }
    }

    @Override
    public void refresh() {
        try {
            look = showStock ? PreviewLook.stock() : PreviewLook.read();
            painter.markStripsDirty();
            Style nextStyle = readStyle();
            if (nextStyle.logoResId != cachedLogoResId) {
                cachedLogoResId = nextStyle.logoResId;
                logoDrawable = nextStyle.logoResId != 0
                        ? getContext().getDrawable(nextStyle.logoResId)
                        : null;
            }
            style = nextStyle;
            float virtualHeightDp = currentVirtualHeightDp();
            boolean heightChanged = virtualHeightDp != lastVirtualHeightDp;
            lastVirtualHeightDp = virtualHeightDp;
            updateLayout();
            if (heightChanged) {
                requestLayout();
            }
            invalidate();
        } catch (Exception ex) {
            Log.e(TAG, "refresh failure", ex);
        }
    }

    private Style readStyle() {
        int background = showStock
                ? ThemePatch.getPreviewBackgroundColor(null, darkMode)
                : ThemePatch.getPreviewBackgroundColor(darkMode);
        int canvas = showStock
                ? ThemePatch.getPreviewCanvasColor(null, null, darkMode)
                : ThemePatch.getPreviewCanvasColor(darkMode);
        int boxes = showStock
                ? ThemePatch.getPreviewSecondaryColor(null, null, darkMode)
                : ThemePatch.getPreviewSecondaryColor(darkMode);
        int foreground = ThemePatch.getPreviewForeground(background);
        int muted = ThemeColorMath.setAlphaComponent(
                ThemeColorMath.blendARGB(foreground, background, MUTED_BLEND), 255);
        int divider = ThemeColorMath.setAlphaComponent(
                ThemeColorMath.blendARGB(background, foreground, DIVIDER_BLEND), 255);
        int outline = ThemePatch.getPreviewOutline(background, foreground);

        double[][] ramp = showStock ? null : ThemePatch.readAccentLab();
        int accentContent = ThemePatch.getPreviewAccent(
                foreground,
                darkMode ? ThemePatch.PRIMARY_LIGHT_TARGET_L : ThemePatch.PRIMARY_DARK_TARGET_L,
                ramp);
        int accentButton = ThemePatch.getPreviewAccent(
                STOCK_ACCENT_BLUE, ThemePatch.toLab(STOCK_ACCENT_BLUE)[0], ramp);
        int accentButtonText = ThemeColorMath.calculateLuminance(accentButton) < DARK_LUMINANCE
                ? Color.WHITE
                : Color.BLACK;
        int upvote = ThemePatch.getPreviewAccent(
                STOCK_BRAND_ORANGE,
                darkMode ? ThemePatch.BRAND_DARK_L : ThemePatch.BRAND_LIGHT_L,
                ramp);
        int upvoteText = ThemeColorMath.calculateLuminance(upvote) < DARK_LUMINANCE
                ? Color.WHITE
                : Color.BLACK;

        int[] indent = new int[indentRects.length];
        boolean usePalette = !showStock
                && BinocularsMods.hasSetting("comment_line_colors")
                && BinocularsMods.isEnabled("comment_line_colors");
        int[] palette = usePalette ? CommentLineColorsPatch.getPalette() : null;
        for (int i = 0; i < indent.length; i++) {
            indent[i] = palette != null ? palette[i % palette.length] : divider;
        }

        int logoResId = logoResId(getContext(), showStock);
        int postCardStyle = showStock ? PostCardStylePatch.STYLE_REDDIT : PostCardPreview.readStyle();
        int postCardGlass = showStock ? PostCardStylePatch.GLASS_FROSTED : PostCardPreview.readGlass();

        return new Style(
                background, canvas, boxes, foreground, muted, divider, outline,
                accentContent, accentButton, accentButtonText, upvote, upvoteText,
                indent, logoResId, postCardStyle, postCardGlass
        );
    }

    static int logoResId(Context context, boolean stock) {
        String logoName = !stock
                && isSupported()
                && BinocularsMods.isEnabled(ThemePatch.KEY_LOGO)
                && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                ? ThemePatch.ACCENT_LOGO_PREFIX + ThemePatch.getAccent().getLogoPalette() + "_icon_snoo_logo"
                : "icon_snoo_logo";
        return context.getResources().getIdentifier(logoName, "drawable", context.getPackageName());
    }

    static boolean isNightMode(Context context) {
        return (context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    static String redditString(Context context, String redditKey, String fallbackKey) {
        int id = context.getResources().getIdentifier(redditKey, "string", context.getPackageName());
        return id != 0 ? context.getString(id) : BinocularsMods.getString(context, fallbackKey);
    }

    static Drawable loadIcon(Context context, String drawableName) {
        int id = context.getResources().getIdentifier(drawableName, "drawable", context.getPackageName());
        if (id == 0) {
            return null;
        }
        Drawable drawable = context.getDrawable(id);
        return drawable == null ? null : drawable.mutate();
    }

    // region Layout.

    private float currentVirtualHeightDp() {
        if (scene == Scene.FEED) {
            return PreviewPostPainter.FEED_VIRTUAL_HEIGHT_DP;
        }
        if (scene == Scene.COMMENTS) {
            return PreviewPostPainter.COMMENTS_VIRTUAL_HEIGHT_DP;
        }
        return VIRTUAL_HEIGHT_DP;
    }

    private float getMaxPreviewHeightPx() {
        return getResources().getDisplayMetrics().heightPixels * maxHeightRatio;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        float virtualWidth = VIRTUAL_WIDTH_DP * density;
        float virtualHeight = currentVirtualHeightDp() * density;
        int width = getDefaultSize(Math.round(virtualWidth), widthMeasureSpec);

        float maxHeight = getMaxPreviewHeightPx();
        int heightMode = MeasureSpec.getMode(heightMeasureSpec);
        if (heightMode == MeasureSpec.AT_MOST || heightMode == MeasureSpec.EXACTLY) {
            maxHeight = Math.min(maxHeight, MeasureSpec.getSize(heightMeasureSpec));
        }

        float fitScale = Math.min(width / virtualWidth, maxHeight / virtualHeight);
        int desiredHeight = Math.max(0, Math.round(virtualHeight * fitScale));
        setMeasuredDimension(width, resolveSize(desiredHeight, heightMeasureSpec));
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        updateLayout();
    }

    private void updateLayout() {
        sceneWidth = VIRTUAL_WIDTH_DP * density;
        sceneHeight = currentVirtualHeightDp() * density;

        int width = getWidth();
        int height = getHeight();
        if (width > 0 && height > 0) {
            scale = Math.min(width / sceneWidth, height / sceneHeight);
            offsetX = (width - sceneWidth * scale) / 2f;
            offsetY = (height - sceneHeight * scale) / 2f;
        } else {
            scale = 1f;
            offsetX = 0f;
            offsetY = 0f;
        }

        sceneClipPath.rewind();
        float corner = VIEW_CORNER_DP * density;
        sceneClipPath.addRoundRect(0, 0, sceneWidth, sceneHeight, corner, corner, Path.Direction.CW);
        float halfBorder = 0.5f * density;
        sceneBorderRect.set(halfBorder, halfBorder, sceneWidth - halfBorder, sceneHeight - halfBorder);

        layoutRtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;

        if (scene == Scene.COMMENTS) {
            painter.layoutCommentsScene(sceneWidth, density, layoutRtl);
            return;
        }

        if (scene == Scene.FEED) {
            sheetRect.set(0, 0, sceneWidth, sceneHeight);
            sheetPath.rewind();
            sheetPath.addRect(sheetRect, Path.Direction.CW);
            layoutPost(true);
            painter.layoutSecondPost(sceneWidth, postBottom, look, density, layoutRtl);
        } else {
            layoutTopBar();
            layoutTopTabs();
            layoutPost(false);
            layoutComments();
            layoutBottomBar();

            sheetPath.rewind();
            topCornerRadii[0] = corner;
            topCornerRadii[1] = corner;
            topCornerRadii[2] = corner;
            topCornerRadii[3] = corner;
            sheetPath.addRoundRect(sheetRect, topCornerRadii, Path.Direction.CW);
        }

        if (layoutRtl) {
            mirrorAllRects();
        }

        Style snapshot = style;
        boolean cardsOn = look.cards && !showStock;
        float overlayTop = cardsOn ? postCardRect.top : sheetRect.top;
        postCardPreview.prepare(
                snapshot != null ? snapshot.postCardStyle : PostCardStylePatch.STYLE_REDDIT,
                snapshot != null ? snapshot.postCardGlass : PostCardStylePatch.GLASS_FROSTED,
                snapshot != null ? snapshot.background : Color.WHITE,
                darkMode,
                cardsOn ? postCardRect.right : sceneWidth,
                overlayTop,
                imageAreaRect,
                density,
                look.cornerDp(12f));
    }

    private void layoutTopBar() {
        float pad = PADDING_DP * density;
        menuIconRect.set(pad, 16 * density, pad + 24 * density, 40 * density);
        menuLineRects[0].set(19 * density, 21 * density, 37 * density, 23 * density);
        menuLineRects[1].set(19 * density, 27 * density, 37 * density, 29 * density);
        menuLineRects[2].set(19 * density, 33 * density, 37 * density, 35 * density);

        logoRect.set(48 * density, 12 * density, 80 * density, 44 * density);

        float avatarSize = 32 * density;
        float avatarRight = sceneWidth - pad;
        avatarRingRect.set(avatarRight - avatarSize, 12 * density, avatarRight, 44 * density);
        float ring = 2 * density;
        avatarFillRect.set(avatarRingRect.left + ring, avatarRingRect.top + ring,
                avatarRingRect.right - ring, avatarRingRect.bottom - ring);

        float gap = 8 * density;
        searchFieldRect.set(logoRect.right + gap, 8 * density, avatarRingRect.left - gap, 48 * density);
        searchIconRect.set(searchFieldRect.left + 12 * density, 19 * density,
                searchFieldRect.left + 30 * density, 37 * density);
        searchTextRect.set(searchIconRect.right + 8 * density, searchFieldRect.top,
                searchFieldRect.right - 12 * density, searchFieldRect.bottom);
    }

    private void layoutTopTabs() {
        float top = 56 * density;
        float bottom = 96 * density;
        boolean filled = look.tabsFilled && !showStock;
        float gap = (filled ? 6 : 24) * density;
        float padH = filled ? 12 * density : 0f;
        float pillTop = filled ? (top + bottom - 28 * density) / 2f : top;
        float pillBottom = filled ? (top + bottom + 28 * density) / 2f : bottom;

        textPaint.setTextSize(14 * density);
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        float homeWidth = textPaint.measureText(homeLabel) + padH * 2f;
        textPaint.setTypeface(Typeface.DEFAULT);
        float popularWidth = textPaint.measureText(popularLabel) + padH * 2f;
        float latestWidth = textPaint.measureText(latestLabel) + padH * 2f;

        float x = PADDING_DP * density;
        tabHomeRect.set(x, pillTop, x + homeWidth, pillBottom);
        if (filled) {
            selectedTabUnderlineRect.setEmpty();
            selectedTabRect.set(tabHomeRect);
        } else {
            selectedTabUnderlineRect.set(x, bottom - 3 * density, x + homeWidth, bottom);
            selectedTabRect.set(x, top + 9 * density, x + homeWidth, bottom);
        }

        x += homeWidth + gap;
        tabPopularRect.set(x, pillTop, x + popularWidth, pillBottom);

        x += popularWidth + gap;
        tabLatestRect.set(x, pillTop, x + latestWidth, pillBottom);

        sheetRect.set(0, bottom, sceneWidth, sceneHeight);
    }

    private void layoutPost(boolean feedScene) {
        boolean cards = look.cards && !showStock;
        boolean styled = style != null && PostCardPreview.isStyled(style.postCardStyle);
        float spacing = cards ? look.cardSpacingDp * density : 0f;
        float cardLeft = spacing;
        float cardRight = sceneWidth - spacing;
        float cardTop = feedScene ? spacing : (96 * density + spacing);
        float innerPad = cards ? 12 * density : PADDING_DP * density;
        float contentLeft = cardLeft + innerPad;
        float contentRight = cardRight - innerPad;

        boolean legacyFull = !feedScene && !cards;

        float headerIconTop;
        float joinTop;
        if (legacyFull) {
            headerIconTop = 113 * density;
            joinTop = 110 * density;
            titleTop = 146 * density;
            postBottom = 416 * density;
        } else {
            headerIconTop = cardTop + (feedScene ? 12 : 16) * density;
            joinTop = headerIconTop - 3 * density;
            titleTop = headerIconTop + 30 * density;
            postBottom = feedScene ? PreviewPostPainter.FEED_POST_BOTTOM_DP * density : 416 * density;
        }

        communityIconRect.set(contentLeft, headerIconTop, contentLeft + 20 * density, headerIconTop + 20 * density);

        textPaint.setTextSize(12 * density);
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        float joinWidth = Math.max(52 * density, textPaint.measureText(joinLabel) + 24 * density);
        if (styled) {
            moreIconRect.set(contentRight - 20 * density, joinTop + density,
                    contentRight, joinTop + 25 * density);
            float joinRight = moreIconRect.left - 4 * density;
            joinButtonRect.set(joinRight - joinWidth, joinTop, joinRight, joinTop + 26 * density);
            communityTextRect.set(communityIconRect.right + 8 * density, joinTop - density,
                    joinButtonRect.left - 8 * density, joinTop + 27 * density);
        } else {
            moreIconRect.setEmpty();
            joinButtonRect.set(contentRight - joinWidth, joinTop, contentRight, joinTop + 26 * density);
            communityTextRect.set(communityIconRect.right + 8 * density, joinTop - density,
                    contentRight - 80 * density, joinTop + 27 * density);
        }

        titleMaxWidth = Math.max(40 * density, contentRight - contentLeft);
        titleLeft = layoutRtl ? sceneWidth - contentRight : contentLeft;
        titleLayout = StaticLayout.Builder.obtain(
                        postTitle, 0, postTitle.length(), titlePaint, Math.round(titleMaxWidth))
                .setAlignment(layoutRtl ? Layout.Alignment.ALIGN_OPPOSITE : Layout.Alignment.ALIGN_NORMAL)
                .setMaxLines(2)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build();

        postCardRect.set(cardLeft, cardTop, cardRight, postBottom);
        cardClipPath.rewind();
        if (cards) {
            float cardCorner = look.cardCornerDp * density;
            cardClipPath.addRoundRect(postCardRect, cardCorner, cardCorner, Path.Direction.CW);
        } else {
            cardClipPath.addRect(postCardRect, Path.Direction.CW);
        }

        float rowBottom = legacyFull
                ? (styled ? 408 * density : 416 * density)
                : postBottom - (styled ? 8 : 10) * density;
        float rowTop = rowBottom - 32 * density;

        if (legacyFull) {
            if (styled) {
                imageAreaRect.set(0, 198 * density, sceneWidth, 416 * density);
                linkTextRect.setEmpty();
            } else {
                imageAreaRect.set(contentLeft, 198 * density, contentRight, 348 * density);
                textPaint.setTypeface(Typeface.DEFAULT);
                float linkWidth = textPaint.measureText(LINK_TEXT);
                linkTextRect.set(contentLeft, 356 * density,
                        Math.min(contentRight, contentLeft + linkWidth), 374 * density);
            }
        } else {
            float imageTop = titleTop + titleLayout.getHeight() + 8 * density;
            if (styled) {
                imageAreaRect.set(cardLeft, imageTop, cardRight, postBottom);
                linkTextRect.setEmpty();
            } else {
                float linkTop = rowTop - 22 * density;
                float imageBottom = Math.max(imageTop + 24 * density, linkTop - 6 * density);
                imageAreaRect.set(contentLeft, imageTop, contentRight, imageBottom);
                textPaint.setTypeface(Typeface.DEFAULT);
                float linkWidth = textPaint.measureText(LINK_TEXT);
                linkTextRect.set(contentLeft, linkTop,
                        Math.min(contentRight, contentLeft + linkWidth), linkTop + 18 * density);
            }
        }

        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        float voteCommentGap = (look.buttonsJoined && !showStock
                ? JoinedButtonsPatch.GAP_DP
                : 8f) * density;
        float commentShareGap = 8 * density;

        float x = contentLeft;
        x = layoutActionPill(x, rowTop, rowBottom, UPVOTE_COUNT_TEXT,
                upvotePillRect, upvoteIconRect, upvoteTextRect) + voteCommentGap;
        x = layoutActionPill(x, rowTop, rowBottom, COMMENT_COUNT_TEXT,
                commentsPillRect, commentsIconRect, commentsTextRect) + commentShareGap;
        layoutActionPill(x, rowTop, rowBottom, shareLabel,
                sharePillRect, shareIconRect, shareTextRect);
    }

    private float layoutActionPill(float left, float top, float bottom, String text,
                                   RectF pillRect, RectF iconRect, RectF textRect) {
        float padH = 10 * density;
        float iconSize = 16 * density;
        float iconTextGap = 4 * density;
        float textWidth = textPaint.measureText(text);
        float width = padH + iconSize + iconTextGap + textWidth + padH;
        float iconTop = (top + bottom - iconSize) / 2f;

        pillRect.set(left, top, left + width, bottom);
        iconRect.set(left + padH, iconTop, left + padH + iconSize, iconTop + iconSize);
        textRect.set(iconRect.right + iconTextGap, top, left + width - padH, bottom);
        return left + width;
    }

    private void layoutComments() {
        float dividerTop = 428 * density;
        dividerCommentsRect.set(0, dividerTop, sceneWidth, dividerTop + density);

        float pad = PADDING_DP * density;
        float bottomDividerTop = sceneHeight - BOTTOM_BAR_HEIGHT_DP * density;
        commentsRect.set(pad, dividerCommentsRect.bottom + 4 * density,
                sceneWidth - pad, bottomDividerTop - 4 * density);

        float startY = 440 * density;
        float rowStep = 32 * density;
        float baseX = PADDING_DP * density;
        float indentStep = 12 * density;
        float lineWidth = 2 * density;

        for (int i = 0; i < indentRects.length; i++) {
            float rowTop = startY + i * rowStep;
            float lineX = baseX + i * indentStep;
            indentRects[i].set(lineX, rowTop + 2 * density, lineX + lineWidth, rowTop + 22 * density);

            float barLeft = lineX + 10 * density;
            commentBar1Rects[i].set(barLeft, rowTop + 3 * density, barLeft + 64 * density, rowTop + 9 * density);
            commentBar2Rects[i].set(barLeft, rowTop + 13 * density,
                    barLeft + (156 - i * 18) * density, rowTop + 20 * density);
        }
    }

    private void layoutBottomBar() {
        float top = sceneHeight - BOTTOM_BAR_HEIGHT_DP * density;
        bottomBarRect.set(0, top, sceneWidth, sceneHeight);
        dividerBottomRect.set(0, top, sceneWidth, top + density);

        float slotWidth = sceneWidth / bottomIconRects.length;
        float iconSize = 24 * density;
        float highlightSize = 36 * density;
        float cy = (top + density + sceneHeight) / 2f;

        for (int i = 0; i < bottomIconRects.length; i++) {
            float cx = (i + 0.5f) * slotWidth;
            bottomIconRects[i].set(cx - iconSize / 2f, cy - iconSize / 2f,
                    cx + iconSize / 2f, cy + iconSize / 2f);
            if (i == 0) {
                selectedBottomTabRect.set(cx - highlightSize / 2f, cy - highlightSize / 2f,
                        cx + highlightSize / 2f, cy + highlightSize / 2f);
            }
        }
    }

    private void mirrorAllRects() {
        mirror(menuIconRect);
        for (RectF rect : menuLineRects) {
            mirror(rect);
        }
        mirror(logoRect);
        mirror(searchFieldRect);
        mirror(searchIconRect);
        mirror(searchTextRect);
        mirror(avatarRingRect);
        mirror(avatarFillRect);

        mirror(tabHomeRect);
        mirror(tabPopularRect);
        mirror(tabLatestRect);
        mirror(selectedTabRect);
        mirror(selectedTabUnderlineRect);

        mirror(communityIconRect);
        mirror(communityTextRect);
        mirror(joinButtonRect);
        mirror(moreIconRect);
        mirror(imageAreaRect);
        mirror(linkTextRect);

        mirror(upvotePillRect);
        mirror(upvoteIconRect);
        mirror(upvoteTextRect);
        mirror(commentsPillRect);
        mirror(commentsIconRect);
        mirror(commentsTextRect);
        mirror(sharePillRect);
        mirror(shareIconRect);
        mirror(shareTextRect);

        mirror(commentsRect);
        for (int i = 0; i < indentRects.length; i++) {
            mirror(indentRects[i]);
            mirror(commentBar1Rects[i]);
            mirror(commentBar2Rects[i]);
        }

        mirror(selectedBottomTabRect);
        for (RectF rect : bottomIconRects) {
            mirror(rect);
        }
    }

    private void mirror(RectF rect) {
        if (!rect.isEmpty()) {
            rect.set(sceneWidth - rect.right, rect.top, sceneWidth - rect.left, rect.bottom);
        }
    }

    // endregion

    // region Drawing.

    @Override
    protected void onDraw(Canvas canvas) {
        Style snapshot = style;
        if (snapshot == null || sceneWidth <= 0 || sceneHeight <= 0) {
            return;
        }

        int saveCount = canvas.save();
        try {
            canvas.translate(offsetX, offsetY);
            canvas.scale(scale, scale);
            canvas.clipPath(sceneClipPath);

            boolean cards = look.cards && !showStock;
            if (scene == Scene.COMMENTS) {
                painter.drawCommentsScene(
                        canvas, sceneWidth, sceneHeight, look,
                        snapshot.background, snapshot.boxes, snapshot.muted, snapshot.divider,
                        snapshot.indent, density, layoutRtl, fillPaint);
            } else if (scene == Scene.FEED) {
                fillPaint.setColor(cards ? snapshot.canvas : snapshot.background);
                canvas.drawRect(0, 0, sceneWidth, sceneHeight, fillPaint);
                drawPost(canvas, snapshot);
                if (cards && look.stacked) {
                    painter.drawStackedStrips(
                            canvas, sceneWidth, sceneHeight, look,
                            snapshot.background, snapshot.boxes, snapshot.divider,
                            darkMode, density, layoutRtl, fillPaint);
                } else {
                    painter.drawSecondPost(
                            canvas, look, snapshot.background, snapshot.boxes,
                            snapshot.foreground, snapshot.divider, darkMode,
                            density, layoutRtl, fillPaint, textPaint, fontMetrics);
                }
            } else {
                fillPaint.setColor(snapshot.canvas);
                canvas.drawRect(0, 0, sceneWidth, sceneHeight, fillPaint);

                fillPaint.setColor(cards ? snapshot.canvas : snapshot.background);
                canvas.drawPath(sheetPath, fillPaint);

                if (cards) {
                    fillPaint.setColor(snapshot.background);
                    canvas.drawRect(0, dividerCommentsRect.top, sceneWidth, sceneHeight, fillPaint);
                }

                drawTopBar(canvas, snapshot);
                drawTopTabs(canvas, snapshot);
                drawPost(canvas, snapshot);
                drawComments(canvas, snapshot);
                drawBottomBar(canvas, snapshot);
            }

            strokePaint.setStrokeWidth(density);
            strokePaint.setColor(snapshot.divider);
            float corner = (VIEW_CORNER_DP - 0.5f) * density;
            canvas.drawRoundRect(sceneBorderRect, corner, corner, strokePaint);

            if (scene == Scene.FULL && selectedPart != null) {
                drawHighlight(canvas, selectedPart);
            }
        } catch (Exception ex) {
            Log.e(TAG, "onDraw failure", ex);
        } finally {
            canvas.restoreToCount(saveCount);
        }
    }

    private void drawTopBar(Canvas canvas, Style s) {
        fillPaint.setColor(s.accentContent);
        float lineRadius = density;
        for (RectF line : menuLineRects) {
            canvas.drawRoundRect(line, lineRadius, lineRadius, fillPaint);
        }

        if (logoDrawable != null) {
            logoDrawable.setBounds(
                    Math.round(logoRect.left), Math.round(logoRect.top),
                    Math.round(logoRect.right), Math.round(logoRect.bottom));
            logoDrawable.draw(canvas);
        } else {
            fillPaint.setColor(STOCK_BRAND_ORANGE);
            canvas.drawOval(logoRect, fillPaint);
        }

        strokePaint.setColor(s.outline);
        strokePaint.setStrokeWidth(density);
        float searchRadius = searchFieldRect.height() / 2f;
        canvas.drawRoundRect(searchFieldRect, searchRadius, searchRadius, strokePaint);

        if (searchIcon != null) {
            drawDrawable(canvas, searchIcon, searchIconRect, s.muted);
        } else {
            drawFallbackSearchIcon(canvas, searchIconRect, s.muted);
        }
        textPaint.setTextSize(14 * density);
        textPaint.setTypeface(Typeface.DEFAULT);
        textPaint.setColor(s.muted);
        drawAlignedText(canvas, searchLabel, searchTextRect, textPaint);

        int avatarPercent = showStock ? -1 : look.avatarPercent;
        fillPaint.setColor(s.accentContent);
        PreviewPostPainter.drawAvatarShape(canvas, avatarRingRect, avatarPercent, fillPaint);
        fillPaint.setColor(s.boxes);
        PreviewPostPainter.drawAvatarShape(canvas, avatarFillRect, avatarPercent, fillPaint);
    }

    private void drawTopTabs(Canvas canvas, Style s) {
        textPaint.setTextSize(14 * density);
        if (look.tabsFilled && !showStock) {
            painter.drawTabShape(canvas, tabHomeRect, true, s.accentContent, darkMode, density, fillPaint);
            textPaint.setTypeface(Typeface.DEFAULT_BOLD);
            textPaint.setColor(PreviewPostPainter.contrastTextColor(s.accentContent));
            drawCenteredText(canvas, homeLabel, tabHomeRect, textPaint);

            painter.drawTabShape(canvas, tabPopularRect, false, s.accentContent, darkMode, density, fillPaint);
            painter.drawTabShape(canvas, tabLatestRect, false, s.accentContent, darkMode, density, fillPaint);
            textPaint.setTypeface(Typeface.DEFAULT);
            textPaint.setColor(s.muted);
            drawCenteredText(canvas, popularLabel, tabPopularRect, textPaint);
            drawCenteredText(canvas, latestLabel, tabLatestRect, textPaint);
            return;
        }

        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setColor(s.accentContent);
        drawCenteredText(canvas, homeLabel, tabHomeRect, textPaint);

        fillPaint.setColor(s.accentContent);
        canvas.drawRoundRect(selectedTabUnderlineRect, 1.5f * density, 1.5f * density, fillPaint);

        textPaint.setTypeface(Typeface.DEFAULT);
        textPaint.setColor(s.muted);
        drawCenteredText(canvas, popularLabel, tabPopularRect, textPaint);
        drawCenteredText(canvas, latestLabel, tabLatestRect, textPaint);
    }

    private void drawPost(Canvas canvas, Style s) {
        boolean cards = look.cards && !showStock;
        boolean styled = PostCardPreview.isStyled(s.postCardStyle);
        boolean fullStyle = s.postCardStyle == PostCardStylePatch.STYLE_FULL;
        int headerTextColor = fullStyle ? Color.WHITE : s.foreground;

        if (cards) {
            painter.drawCardWithShadow(
                    canvas, postCardRect, look.cardCornerDp * density,
                    PreviewPostPainter.cardSurfaceColor(s.background), darkMode,
                    density, fillPaint, false);
        }

        if (styled) {
            int mediaSave = cards ? canvas.save() : -1;
            if (cards) {
                canvas.clipPath(cardClipPath);
            }
            Path overlayClip = cards ? cardClipPath : sheetPath;
            postCardPreview.drawTitleSky(canvas, overlayClip);
            postCardPreview.drawImage(canvas);
            postCardPreview.drawTitleOverlay(canvas, overlayClip);
            if (mediaSave != -1) {
                canvas.restoreToCount(mediaSave);
            }
        }

        fillPaint.setColor(s.boxes);
        PreviewPostPainter.drawAvatarShape(
                canvas, communityIconRect, showStock ? -1 : look.avatarPercent, fillPaint);

        textPaint.setTextSize(13 * density);
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setColor(headerTextColor);
        drawAlignedText(canvas, SUBREDDIT_TEXT, communityTextRect, textPaint);

        fillPaint.setColor(s.accentButton);
        float joinRadius = joinButtonRect.height() / 2f;
        canvas.drawRoundRect(joinButtonRect, joinRadius, joinRadius, fillPaint);
        textPaint.setTextSize(12 * density);
        textPaint.setColor(s.accentButtonText);
        drawCenteredText(canvas, joinLabel, joinButtonRect, textPaint);

        if (styled) {
            postCardPreview.drawMoreIcon(canvas, moreIconRect, headerTextColor);
        }

        if (titleLayout != null) {
            titlePaint.setColor(headerTextColor);
            canvas.save();
            canvas.translate(titleLeft, titleTop);
            titleLayout.draw(canvas);
            canvas.restore();
        }

        if (!styled) {
            int imgSave = cards ? canvas.save() : -1;
            if (cards) {
                canvas.clipPath(cardClipPath);
            }
            postCardPreview.drawImage(canvas);
            if (imgSave != -1) {
                canvas.restoreToCount(imgSave);
            }

            textPaint.setTextSize(12 * density);
            textPaint.setTypeface(Typeface.DEFAULT);
            textPaint.setColor(s.accentButton);
            drawAlignedText(canvas, LINK_TEXT, linkTextRect, textPaint);
        }

        boolean joined = look.buttonsJoined && !showStock;
        boolean tonal = look.buttonsTonal && !showStock;
        int votePos = joined ? JoinedButtonsPatch.START : JoinedButtonsPatch.FULL;
        int commentPos = joined ? JoinedButtonsPatch.END : JoinedButtonsPatch.FULL;
        int tonalColor = tonal ? PreviewPostPainter.tonalPillColor(darkMode, s.boxes) : 0;
        int tonalText = tonal ? PreviewPostPainter.contrastTextColor(tonalColor) : 0;

        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        if (styled) {
            int pillContent = PostCardPreview.pillContentColor(s.postCardGlass, s.foreground);
            drawGlassActionPill(canvas, upvotePillRect, upvoteIconRect, upvoteTextRect,
                    pillContent, upvoteIcon, UPVOTE_COUNT_TEXT, 0, votePos, false, 0);
            drawGlassActionPill(canvas, commentsPillRect, commentsIconRect, commentsTextRect,
                    tonal ? tonalText : pillContent, commentIcon, COMMENT_COUNT_TEXT, 1,
                    commentPos, tonal, tonalColor);
            drawGlassActionPill(canvas, sharePillRect, shareIconRect, shareTextRect,
                    tonal ? tonalText : pillContent, shareIcon, shareLabel, 2,
                    JoinedButtonsPatch.FULL, tonal, tonalColor);
        } else {
            drawActionPill(canvas, upvotePillRect, upvoteIconRect, upvoteTextRect,
                    s.upvote, s.upvoteText, false, upvoteIcon, UPVOTE_COUNT_TEXT, 0, votePos);
            drawActionPill(canvas, commentsPillRect, commentsIconRect, commentsTextRect,
                    tonal ? tonalColor : s.outline, tonal ? tonalText : s.foreground,
                    !tonal, commentIcon, COMMENT_COUNT_TEXT, 1, commentPos);
            drawActionPill(canvas, sharePillRect, shareIconRect, shareTextRect,
                    tonal ? tonalColor : s.outline, tonal ? tonalText : s.foreground,
                    !tonal, shareIcon, shareLabel, 2, JoinedButtonsPatch.FULL);
        }
    }

    private void drawGlassActionPill(Canvas canvas, RectF pillRect, RectF iconRect, RectF textRect,
                                     int contentColor, Drawable icon, String text, int fallbackType,
                                     int position, boolean tonalFill, int tonalColor) {
        PreviewPostPainter.fillPillRadii(pillRadii, pillRect.height(), position, layoutRtl, density);
        if (tonalFill) {
            fillPaint.setColor(tonalColor);
            pillPath.rewind();
            pillPath.addRoundRect(pillRect, pillRadii, Path.Direction.CW);
            canvas.drawPath(pillPath, fillPaint);
        } else {
            postCardPreview.drawGlassPill(canvas, pillRect, pillRadii);
        }
        if (icon != null) {
            drawDrawable(canvas, icon, iconRect, contentColor);
        } else {
            drawFallbackActionIcon(canvas, iconRect, contentColor, fallbackType);
        }
        textPaint.setColor(contentColor);
        drawCenteredText(canvas, text, textRect, textPaint);
    }

    private void drawActionPill(Canvas canvas, RectF pillRect, RectF iconRect, RectF textRect,
                                int pillColor, int contentColor,
                                boolean outlined, Drawable icon, String text, int fallbackType,
                                int position) {
        PreviewPostPainter.fillPillRadii(pillRadii, pillRect.height(), position, layoutRtl, density);
        pillPath.rewind();
        pillPath.addRoundRect(pillRect, pillRadii, Path.Direction.CW);
        if (outlined) {
            strokePaint.setColor(pillColor);
            strokePaint.setStrokeWidth(density);
            canvas.drawPath(pillPath, strokePaint);
        } else {
            fillPaint.setColor(pillColor);
            canvas.drawPath(pillPath, fillPaint);
        }

        if (icon != null) {
            drawDrawable(canvas, icon, iconRect, contentColor);
        } else {
            drawFallbackActionIcon(canvas, iconRect, contentColor, fallbackType);
        }

        textPaint.setColor(contentColor);
        drawCenteredText(canvas, text, textRect, textPaint);
    }

    private void drawComments(Canvas canvas, Style s) {
        fillPaint.setColor(s.divider);
        canvas.drawRect(dividerCommentsRect, fillPaint);

        float lineRadius = density;
        float barRadius = 3 * density;

        for (int i = 0; i < indentRects.length; i++) {
            fillPaint.setColor(s.indent[i]);
            canvas.drawRoundRect(indentRects[i], lineRadius, lineRadius, fillPaint);

            fillPaint.setColor(s.divider);
            canvas.drawRoundRect(commentBar1Rects[i], barRadius, barRadius, fillPaint);
            canvas.drawRoundRect(commentBar2Rects[i], barRadius, barRadius, fillPaint);
        }
    }

    private void drawBottomBar(Canvas canvas, Style s) {
        fillPaint.setColor(s.background);
        canvas.drawRect(bottomBarRect, fillPaint);

        fillPaint.setColor(s.divider);
        canvas.drawRect(dividerBottomRect, fillPaint);

        for (int i = 0; i < bottomIconRects.length; i++) {
            int tint = i == 0 ? s.accentContent : s.muted;
            Drawable icon = bottomIcons[i];
            if (icon != null) {
                drawDrawable(canvas, icon, bottomIconRects[i], tint);
            } else {
                drawFallbackBoxIcon(canvas, bottomIconRects[i], tint);
            }
        }
    }

    static void drawDrawable(Canvas canvas, Drawable drawable, RectF rect, int tint) {
        drawable.setBounds(Math.round(rect.left), Math.round(rect.top),
                Math.round(rect.right), Math.round(rect.bottom));
        drawable.setTint(tint);
        drawable.draw(canvas);
    }

    private void drawFallbackSearchIcon(Canvas canvas, RectF rect, int color) {
        strokePaint.setColor(color);
        strokePaint.setStrokeWidth(1.8f * density);
        float r = rect.width() * 0.3f;
        float cx = rect.left + rect.width() * 0.42f;
        float cy = rect.top + rect.height() * 0.42f;
        canvas.drawCircle(cx, cy, r, strokePaint);
        canvas.drawLine(cx + r * 0.7f, cy + r * 0.7f, rect.right - 2 * density, rect.bottom - 2 * density, strokePaint);
    }

    private void drawFallbackActionIcon(Canvas canvas, RectF rect, int color, int type) {
        strokePaint.setColor(color);
        strokePaint.setStrokeWidth(1.6f * density);
        float cx = rect.centerX();
        float cy = rect.centerY();
        iconPath.rewind();
        if (type == 0) {
            iconPath.moveTo(cx, rect.top + 2 * density);
            iconPath.lineTo(rect.right - 2 * density, cy + density);
            iconPath.lineTo(cx + 2 * density, cy + density);
            iconPath.lineTo(cx + 2 * density, rect.bottom - 2 * density);
            iconPath.lineTo(cx - 2 * density, rect.bottom - 2 * density);
            iconPath.lineTo(cx - 2 * density, cy + density);
            iconPath.lineTo(rect.left + 2 * density, cy + density);
            iconPath.close();
            fillPaint.setColor(color);
            canvas.drawPath(iconPath, fillPaint);
        } else if (type == 1) {
            float inset = 2 * density;
            canvas.drawRoundRect(rect.left + inset, rect.top + inset,
                    rect.right - inset, rect.bottom - 3 * density, 3 * density, 3 * density, strokePaint);
        } else {
            iconPath.moveTo(rect.left + 3 * density, rect.bottom - 3 * density);
            iconPath.lineTo(cx, rect.top + 3 * density);
            iconPath.lineTo(rect.right - 3 * density, rect.bottom - 3 * density);
            canvas.drawPath(iconPath, strokePaint);
        }
    }

    private void drawFallbackBoxIcon(Canvas canvas, RectF rect, int color) {
        float inset = 3 * density;
        float radius = 4 * density;
        strokePaint.setColor(color);
        strokePaint.setStrokeWidth(2 * density);
        canvas.drawRoundRect(rect.left + inset, rect.top + inset,
                rect.right - inset, rect.bottom - inset, radius, radius, strokePaint);
    }

    private void drawAlignedText(Canvas canvas, String text, RectF rect, TextPaint paint) {
        paint.setTextAlign(layoutRtl ? Paint.Align.RIGHT : Paint.Align.LEFT);
        paint.getFontMetrics(fontMetrics);
        float x = layoutRtl ? rect.right : rect.left;
        float y = rect.centerY() - (fontMetrics.ascent + fontMetrics.descent) / 2f;
        canvas.drawText(text, x, y, paint);
    }

    private void drawCenteredText(Canvas canvas, String text, RectF rect, TextPaint paint) {
        paint.setTextAlign(Paint.Align.CENTER);
        paint.getFontMetrics(fontMetrics);
        float y = rect.centerY() - (fontMetrics.ascent + fontMetrics.descent) / 2f;
        canvas.drawText(text, rect.centerX(), y, paint);
    }

    private void drawHighlight(Canvas canvas, Part part) {
        switch (part) {
            case BACKGROUND: {
                highlightRect.set(sheetRect);
                float inset = HIGHLIGHT_BACKGROUND_INSET_DP * density;
                highlightRect.inset(inset, inset);
                float radius = (VIEW_CORNER_DP - HIGHLIGHT_BACKGROUND_INSET_DP) * density;
                canvas.drawRoundRect(highlightRect, radius, radius, highlightPaint);
                break;
            }
            case CANVAS: {
                highlightRect.set(0, 0, sceneWidth, sheetRect.top);
                float inset = HIGHLIGHT_BACKGROUND_INSET_DP * density;
                highlightRect.inset(inset, inset);
                float radius = (VIEW_CORNER_DP - HIGHLIGHT_BACKGROUND_INSET_DP) * density;
                highlightCornerRadii[0] = radius;
                highlightCornerRadii[1] = radius;
                highlightCornerRadii[2] = radius;
                highlightCornerRadii[3] = radius;
                highlightPath.rewind();
                highlightPath.addRoundRect(highlightRect, highlightCornerRadii, Path.Direction.CW);
                canvas.drawPath(highlightPath, highlightPaint);
                break;
            }
            case BOXES:
                drawPartOutline(canvas, avatarFillRect);
                drawPartOutline(canvas, communityIconRect);
                drawPartOutline(canvas, imageAreaRect);
                break;
            case ACCENT:
                drawPartOutline(canvas, menuIconRect);
                drawPartOutline(canvas, avatarRingRect);
                drawPartOutline(canvas, selectedTabRect);
                drawPartOutline(canvas, joinButtonRect);
                if (!linkTextRect.isEmpty()) {
                    drawPartOutline(canvas, linkTextRect);
                }
                drawPartOutline(canvas, upvotePillRect);
                drawPartOutline(canvas, selectedBottomTabRect);
                break;
            case LOGO:
                drawPartOutline(canvas, logoRect);
                break;
            case INDENT:
                drawPartOutline(canvas, commentsRect);
                break;
            default:
                break;
        }
    }

    private void drawPartOutline(Canvas canvas, RectF rect) {
        highlightRect.set(rect);
        float outset = HIGHLIGHT_OUTSET_DP * density;
        highlightRect.inset(-outset, -outset);
        float radius = 6 * density;
        canvas.drawRoundRect(highlightRect, radius, radius, highlightPaint);
    }

    // endregion

    // region Interaction.

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        touchX = event.getX();
        touchY = event.getY();
        return super.onTouchEvent(event);
    }

    @Override
    public boolean performClick() {
        if (!isClickable() || scene != Scene.FULL) {
            return super.performClick();
        }
        try {
            float x = (touchX - offsetX) / scale;
            float y = (touchY - offsetY) / scale;
            if (scale > 0 && x >= 0 && x <= sceneWidth && y >= 0 && y <= sceneHeight) {
                Part tapped = hitTest(x, y);
                selectedPart = tapped;
                invalidate();
                if (onPartClickListener != null) {
                    onPartClickListener.onPartClick(tapped, darkMode);
                }
            }
        } catch (Exception ex) {
            Log.e(TAG, "performClick failure", ex);
        }
        return super.performClick();
    }

    private Part hitTest(float x, float y) {
        boolean accentTappable = ThemePatch.isAccentSupported();
        boolean logoTappable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S;
        boolean indentTappable = BinocularsMods.hasSetting("comment_line_colors");

        // Check in reverse drawing order (smallest / topmost first).
        if (accentTappable && selectedBottomTabRect.contains(x, y)) {
            return Part.ACCENT;
        }
        if (indentTappable && commentsRect.contains(x, y)) {
            return Part.INDENT;
        }
        if (accentTappable && upvotePillRect.contains(x, y)) {
            return Part.ACCENT;
        }
        if (accentTappable && !linkTextRect.isEmpty() && hitWithSlop(linkTextRect, x, y, 4 * density)) {
            return Part.ACCENT;
        }
        if (imageAreaRect.contains(x, y)) {
            return Part.BOXES;
        }
        if (accentTappable && joinButtonRect.contains(x, y)) {
            return Part.ACCENT;
        }
        if (communityIconRect.contains(x, y)) {
            return Part.BOXES;
        }
        if (accentTappable && hitWithSlop(selectedTabRect, x, y, 4 * density)) {
            return Part.ACCENT;
        }
        if (avatarFillRect.contains(x, y)) {
            return Part.BOXES;
        }
        if (accentTappable && avatarRingRect.contains(x, y)) {
            return Part.ACCENT;
        }
        if (logoTappable && logoRect.contains(x, y)) {
            return Part.LOGO;
        }
        if (accentTappable && menuIconRect.contains(x, y)) {
            return Part.ACCENT;
        }
        return y < sheetRect.top ? Part.CANVAS : Part.BACKGROUND;
    }

    private boolean hitWithSlop(RectF rect, float x, float y, float slop) {
        hitRect.set(rect);
        hitRect.inset(-slop, -slop);
        return hitRect.contains(x, y);
    }

    // endregion
}
