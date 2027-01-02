package app.bin0culars.extension.reddit;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;
import android.view.animation.PathInterpolator;
import app.bin0culars.extension.reddit.settings.BinocularsMods;

public final class TabsPreview extends View implements LivePreview {

    public enum Scene {
        HOME,
        SCROLLING,
        COMMUNITY
    }

    private static final float VIRTUAL_WIDTH_DP = 360f;
    private static final float VIRTUAL_HEIGHT_DP = 230f;
    private static final float VIEW_CORNER_DP = 16f;
    private static final float STATUS_BAR_H_DP = 24f;
    private static final float GLASS_ROW_H_DP = 56f;
    private static final float GLASS_CIRCLE_DP = 48f;
    private static final float NORMAL_TOP_BAR_H_DP = 48f;
    private static final float NORMAL_TABS_H_DP = 40f;
    private static final float MINI_BAR_H_DP = 44f;
    private static final float BANNER_EXPANDED_H_DP = 70f;
    private static final float BANNER_COLLAPSED_H_DP = 48f;
    private static final float PADDING_DP = 16f;
    private static final int STOCK_ACCENT_BLUE = 0xFF1870F4;
    private static final int STOCK_BRAND_ORANGE = 0xFFFF4500;
    private static final int BANNER_TOP_COLOR = 0xFF1E4E79;
    private static final int BANNER_BOTTOM_COLOR = 0xFF2B6CB0;
    private static final int NEUTRAL_PILL_LIGHT = 0x12000000;
    private static final int NEUTRAL_PILL_DARK = 0x12FFFFFF;
    private static final int FADE_TOP_ALPHA = 0xEB;
    private static final float MUTED_BLEND = 0.38f;
    private static final float DIVIDER_BLEND = 0.12f;
    private static final long COLLAPSE_DURATION_MS = 250L;
    private static final PathInterpolator COLLAPSE_EASE =
            new PathInterpolator(0.2f, 0f, 0f, 1f);

    private final float density;
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fadePaint = new Paint();
    private final Paint bannerPaint = new Paint();
    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint.FontMetrics fontMetrics = new Paint.FontMetrics();

    private final Path sceneClipPath = new Path();
    private final Path arrowPath = new Path();
    private final RectF sceneBorderRect = new RectF();
    private final RectF feedRect = new RectF();
    private final RectF statusTimeRect = new RectF();
    private final RectF signalRect = new RectF();
    private final RectF batteryRect = new RectF();

    private final RectF menuCircleRect = new RectF();
    private final RectF avatarCircleRect = new RectF();
    private final RectF avatarFillRect = new RectF();
    private final RectF tabsCapsuleRect = new RectF();
    private final RectF[] tabRects = {new RectF(), new RectF(), new RectF()};
    private final RectF tabPillRect = new RectF();
    private final RectF tabUnderlineRect = new RectF();

    private final RectF menuIconRect = new RectF();
    private final RectF logoRect = new RectF();
    private final RectF searchFieldRect = new RectF();
    private final RectF searchIconRect = new RectF();
    private final RectF searchTextRect = new RectF();
    private final RectF topAvatarRingRect = new RectF();
    private final RectF topAvatarFillRect = new RectF();

    private final RectF miniBarRect = new RectF();
    private final RectF miniSearchRect = new RectF();
    private final RectF[] miniIconRects = {
            new RectF(), new RectF(), new RectF(), new RectF(), new RectF()
    };

    private final RectF workRect = new RectF();
    private final RectF commBackRect = new RectF();
    private final RectF commAvatarRect = new RectF();
    private final RectF commAvatarRingRect = new RectF();
    private final RectF commJoinRect = new RectF();
    private final RectF commPost1Rect = new RectF();
    private final RectF commPost2Rect = new RectF();

    private final PostCardPreview feedPreview = new PostCardPreview();
    private final PreviewPostPainter painter = new PreviewPostPainter();

    private final String[] tabLabels;
    private final String searchLabel;
    private final String joinLabel;
    private final String membersLabel;
    private int cachedLogoResId = -1;
    private Drawable logoDrawable;
    private final Drawable searchIcon;
    private final Drawable[] miniIcons;

    private Scene scene = Scene.HOME;
    private PreviewLook look = PreviewLook.stock();
    private boolean darkMode;
    private boolean glassDark;
    private boolean glassNav;
    private boolean searchButtonActive;
    private boolean searchOnLeft;
    private boolean glassTopTabs;
    private int tabsWidthPct = 100;
    private int tabsHeightPct = 100;
    private boolean profileInTopBar;
    private boolean seeThrough;
    private boolean seeThroughFade;
    private boolean bottomBarPinned;
    private boolean collapsedHeaders;
    private boolean layoutRtl;

    private int background;
    private int boxes;
    private int foreground;
    private int muted;
    private int divider;
    private int outline;
    private int accentContent;
    private int accentButton;
    private int accentButtonText;

    private int cachedFadeBg = -1;
    private float cachedBannerH = -1f;
    private float sceneWidth;
    private float sceneHeight;
    private float scale = 1f;
    private float offsetX;
    private float offsetY;

    private float collapseProgress;
    private float animFrom;
    private float animTo;
    private ValueAnimator collapseAnimator;

    public TabsPreview(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        setClickable(false);
        setFocusable(false);
        setContentDescription(
                BinocularsMods.getString(context, "bin0culars_tabs_preview_description"));

        fillPaint.setStyle(Paint.Style.FILL);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        strokePaint.setStrokeJoin(Paint.Join.ROUND);

        tabLabels = new String[]{
                BinocularsMods.getString(context, "bin0culars_tabs_preview_for_you"),
                BinocularsMods.getString(context, "bin0culars_tabs_preview_following"),
                ThemePreview.redditString(
                        context, "popular_feed_label", "bin0culars_tabs_preview_popular")
        };
        searchLabel = ThemePreview.redditString(
                context, "action_search", "bin0culars_theme_preview_search");
        joinLabel = ThemePreview.redditString(
                context, "action_join", "bin0culars_theme_preview_join");
        membersLabel = BinocularsMods.getString(context, "bin0culars_tabs_preview_members");

        searchIcon = ThemePreview.loadIcon(context, "icon_search");
        Drawable homeFill = ThemePreview.loadIcon(context, "icon_home_fill");
        miniIcons = new Drawable[]{
                homeFill != null ? homeFill : ThemePreview.loadIcon(context, "icon_home"),
                ThemePreview.loadIcon(context, "icon_communities"),
                ThemePreview.loadIcon(context, "icon_add"),
                ThemePreview.loadIcon(context, "icon_chat"),
                ThemePreview.loadIcon(context, "icon_user")
        };

        collapsedHeaders = BinocularsMods.isEnabled("collapsed_page_headers");
        collapseProgress = collapsedHeaders ? 1f : 0f;
        refresh();
    }

    public void setScene(Scene next) {
        Scene target = next != null ? next : Scene.HOME;
        if (this.scene == target) {
            return;
        }
        this.scene = target;
        updateLayout();
        invalidate();
    }

    @Override
    public void onSettingChanged(String key) {
        if ("collapsed_page_headers".equals(key)) {
            boolean next = BinocularsMods.isEnabled("collapsed_page_headers");
            if (next != collapsedHeaders) {
                collapsedHeaders = next;
                animateCollapseTo(next ? 1f : 0f);
            }
        }
    }

    @Override
    public void refresh() {
        darkMode = ThemePreview.isNightMode(getContext());
        glassDark = GlassNavPatch.glassIsDark();
        look = PreviewLook.read();

        glassNav = BinocularsMods.isEnabled("glass_navigation");
        searchButtonActive = glassNav && BinocularsMods.isEnabled("glass_navigation_search");
        searchOnLeft = GlassSearch.isButtonOnLeft();
        glassTopTabs = TabStylePatch.resolveGlass();
        int wPct = BinocularsMods.getInt("glass_top_tabs_width");
        tabsWidthPct = wPct > 0 ? Math.max(60, Math.min(100, wPct)) : 100;
        int hPct = BinocularsMods.getInt("glass_top_tabs_height");
        tabsHeightPct = hPct > 0 ? Math.max(80, Math.min(140, hPct)) : 100;
        profileInTopBar = BinocularsMods.isEnabled("nav_profile_top_bar");
        seeThrough = BinocularsMods.isEnabled("see_through_status_bar");
        seeThroughFade = BinocularsMods.isEnabled("see_through_status_bar_fade");
        bottomBarPinned = BinocularsMods.isEnabled("disable_bottom_bar_auto_hide");

        int logoResId = ThemePreview.logoResId(getContext(), false);
        if (logoResId != cachedLogoResId) {
            cachedLogoResId = logoResId;
            logoDrawable = logoResId != 0 ? getContext().getDrawable(logoResId) : null;
        }

        boolean nextCollapsed = BinocularsMods.isEnabled("collapsed_page_headers");
        if (nextCollapsed != collapsedHeaders) {
            collapsedHeaders = nextCollapsed;
            if (collapseAnimator == null || !collapseAnimator.isRunning()) {
                collapseProgress = collapsedHeaders ? 1f : 0f;
            }
        }

        background = ThemePatch.getPreviewBackgroundColor(darkMode);
        boxes = ThemePatch.getPreviewSecondaryColor(darkMode);
        foreground = ThemePatch.getPreviewForeground(background);
        muted = ThemeColorMath.setAlphaComponent(
                ThemeColorMath.blendARGB(foreground, background, MUTED_BLEND), 255);
        divider = ThemeColorMath.setAlphaComponent(
                ThemeColorMath.blendARGB(background, foreground, DIVIDER_BLEND), 255);
        outline = ThemePatch.getPreviewOutline(background, foreground);

        double[][] ramp = ThemePatch.readAccentLab();
        accentContent = ThemePatch.getPreviewAccent(
                foreground,
                darkMode ? ThemePatch.PRIMARY_LIGHT_TARGET_L : ThemePatch.PRIMARY_DARK_TARGET_L,
                ramp);
        accentButton = ThemePatch.getPreviewAccent(
                STOCK_ACCENT_BLUE, ThemePatch.toLab(STOCK_ACCENT_BLUE)[0], ramp);
        accentButtonText = PreviewPostPainter.contrastTextColor(accentButton);

        if (fadePaint.getShader() == null || cachedFadeBg != background) {
            cachedFadeBg = background;
            int rgb = background & 0x00FFFFFF;
            fadePaint.setShader(new LinearGradient(
                    0f, 0f, 0f, STATUS_BAR_H_DP * density,
                    (FADE_TOP_ALPHA << 24) | rgb, rgb, Shader.TileMode.CLAMP));
        }

        updateLayout();
        invalidate();
    }

    private void animateCollapseTo(float target) {
        if (!animatorsEnabled() || !isAttachedToWindow()) {
            cancelCollapseAnimator();
            collapseProgress = target;
            invalidate();
            return;
        }
        animFrom = collapseProgress;
        animTo = target;
        if (collapseAnimator == null) {
            collapseAnimator = ValueAnimator.ofFloat(0f, 1f);
            collapseAnimator.setDuration(COLLAPSE_DURATION_MS);
            collapseAnimator.setInterpolator(COLLAPSE_EASE);
            collapseAnimator.addUpdateListener(a -> {
                float f = a.getAnimatedFraction();
                collapseProgress = animFrom + (animTo - animFrom) * f;
                invalidate();
            });
        }
        collapseAnimator.cancel();
        collapseAnimator.start();
    }

    private void cancelCollapseAnimator() {
        if (collapseAnimator != null) {
            collapseAnimator.cancel();
        }
    }

    private static boolean animatorsEnabled() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ValueAnimator.areAnimatorsEnabled();
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelCollapseAnimator();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        float vw = VIRTUAL_WIDTH_DP * density;
        float vh = VIRTUAL_HEIGHT_DP * density;
        int width = getDefaultSize(Math.round(vw), widthMeasureSpec);
        int heightMode = MeasureSpec.getMode(heightMeasureSpec);
        float fitScale = width / vw;
        if (heightMode == MeasureSpec.AT_MOST || heightMode == MeasureSpec.EXACTLY) {
            fitScale = Math.min(fitScale, MeasureSpec.getSize(heightMeasureSpec) / vh);
        }
        int desiredHeight = Math.max(0, Math.round(vh * fitScale));
        setMeasuredDimension(width, resolveSize(desiredHeight, heightMeasureSpec));
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        updateLayout();
    }

    private void updateLayout() {
        sceneWidth = VIRTUAL_WIDTH_DP * density;
        sceneHeight = VIRTUAL_HEIGHT_DP * density;

        int w = getWidth();
        int h = getHeight();
        if (w > 0 && h > 0) {
            scale = Math.min(w / sceneWidth, h / sceneHeight);
            offsetX = (w - sceneWidth * scale) / 2f;
            offsetY = (h - sceneHeight * scale) / 2f;
        } else {
            scale = 1f;
            offsetX = 0f;
            offsetY = 0f;
        }

        float corner = VIEW_CORNER_DP * density;
        sceneClipPath.rewind();
        sceneClipPath.addRoundRect(0f, 0f, sceneWidth, sceneHeight, corner, corner, Path.Direction.CW);
        float halfBorder = 0.5f * density;
        sceneBorderRect.set(halfBorder, halfBorder, sceneWidth - halfBorder, sceneHeight - halfBorder);

        layoutRtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;

        layoutStatusBar();
        layoutHomeTopBar();
        layoutMiniBottomBar();

        float feedTop;
        if (scene == Scene.HOME && !searchButtonActive) {
            feedTop = (STATUS_BAR_H_DP + NORMAL_TOP_BAR_H_DP + normalTabsHeightDp()) * density;
        } else {
            feedTop = seeThrough ? 0f : STATUS_BAR_H_DP * density;
        }
        feedRect.set(0f, feedTop, sceneWidth, sceneHeight);
        feedPreview.prepare(
                PostCardStylePatch.STYLE_REDDIT,
                PostCardStylePatch.GLASS_FROSTED,
                background,
                darkMode,
                sceneWidth,
                0f,
                feedRect,
                density,
                0f);
    }

    private void layoutStatusBar() {
        float statusH = STATUS_BAR_H_DP * density;
        float pad = 16f * density;
        statusTimeRect.set(pad, 0f, pad + 52f * density, statusH);
        float batW = 16f * density;
        float batH = 9f * density;
        float batRight = sceneWidth - pad;
        batteryRect.set(batRight - batW, (statusH - batH) / 2f, batRight, (statusH + batH) / 2f);
        float sigW = 13f * density;
        signalRect.set(batteryRect.left - 6f * density - sigW, (statusH - batH) / 2f,
                batteryRect.left - 6f * density, (statusH + batH) / 2f);

        if (layoutRtl) {
            mirror(statusTimeRect);
            mirror(batteryRect);
            mirror(signalRect);
        }
    }

    private void layoutHomeTopBar() {
        float statusH = STATUS_BAR_H_DP * density;
        if (searchButtonActive) {
            float rowH = GLASS_ROW_H_DP * density;
            float circle = GLASS_CIRCLE_DP * density;
            float circleTop = statusH + (rowH - circle) / 2f;
            float sidePad = 12f * density;
            menuCircleRect.set(sidePad, circleTop, sidePad + circle, circleTop + circle);
            avatarCircleRect.set(sceneWidth - sidePad - circle, circleTop,
                    sceneWidth - sidePad, circleTop + circle);
            float inset = 9f * density;
            avatarFillRect.set(avatarCircleRect.left + inset, avatarCircleRect.top + inset,
                    avatarCircleRect.right - inset, avatarCircleRect.bottom - inset);

            float gap = 8f * density;
            float availLeft = menuCircleRect.right + gap;
            float availRight = avatarCircleRect.left - gap;
            float availW = Math.max(60f * density, availRight - availLeft);
            float tabsW = availW * (tabsWidthPct / 100f);
            float tabsH;
            if (glassTopTabs) {
                tabsH = Math.min(rowH, GLASS_CIRCLE_DP * density * (tabsHeightPct / 100f));
            } else {
                float fontScale = getResources().getConfiguration().fontScale;
                float tabsHDp = GlassTopTabs.scaleRowHeight(
                        GLASS_CIRCLE_DP, tabsHeightPct, true, look.tabsFilled, fontScale);
                tabsH = Math.min(rowH, tabsHDp * density);
            }
            float tabsLeft = (availLeft + availRight - tabsW) / 2f;
            float tabsTop = statusH + (rowH - tabsH) / 2f;
            tabsCapsuleRect.set(tabsLeft, tabsTop, tabsLeft + tabsW, tabsTop + tabsH);

            float slotW = tabsW / 3f;
            for (int i = 0; i < 3; i++) {
                float x = tabsLeft + i * slotW;
                tabRects[i].set(x, tabsTop, x + slotW, tabsTop + tabsH);
            }
            float pillInset = glassTopTabs ? 3f * density : 0f;
            tabPillRect.set(
                    tabRects[0].left + pillInset,
                    tabsTop + pillInset,
                    tabRects[0].right - pillInset,
                    tabsTop + tabsH - pillInset);
            tabUnderlineRect.set(
                    tabRects[0].left + 8f * density,
                    tabsTop + tabsH - 2.5f * density,
                    tabRects[0].right - 8f * density,
                    tabsTop + tabsH);

            if (layoutRtl) {
                mirror(menuCircleRect);
                mirror(avatarCircleRect);
                mirror(avatarFillRect);
                mirror(tabsCapsuleRect);
                for (RectF r : tabRects) {
                    mirror(r);
                }
                mirror(tabPillRect);
                mirror(tabUnderlineRect);
            }
            return;
        }

        float pad = PADDING_DP * density;
        float topBarH = NORMAL_TOP_BAR_H_DP * density;
        float barTop = statusH;
        menuIconRect.set(pad, barTop + 12f * density, pad + 24f * density, barTop + 36f * density);
        logoRect.set(48f * density, barTop + 10f * density, 76f * density, barTop + 38f * density);

        float searchRight;
        if (profileInTopBar) {
            float avSize = 28f * density;
            float avRight = sceneWidth - pad;
            topAvatarRingRect.set(avRight - avSize, barTop + 10f * density,
                    avRight, barTop + 10f * density + avSize);
            float ring = 2f * density;
            topAvatarFillRect.set(topAvatarRingRect.left + ring, topAvatarRingRect.top + ring,
                    topAvatarRingRect.right - ring, topAvatarRingRect.bottom - ring);
            searchRight = topAvatarRingRect.left - 8f * density;
        } else {
            topAvatarRingRect.setEmpty();
            topAvatarFillRect.setEmpty();
            searchRight = sceneWidth - pad;
        }

        searchFieldRect.set(logoRect.right + 8f * density, barTop + 7f * density,
                searchRight, barTop + topBarH - 7f * density);
        float sIconSize = 16f * density;
        float sIconCy = searchFieldRect.centerY();
        searchIconRect.set(searchFieldRect.left + 10f * density, sIconCy - sIconSize / 2f,
                searchFieldRect.left + 10f * density + sIconSize, sIconCy + sIconSize / 2f);
        searchTextRect.set(searchIconRect.right + 6f * density, searchFieldRect.top,
                searchFieldRect.right - 10f * density, searchFieldRect.bottom);

        float tabsTop = barTop + topBarH;
        float tabsRowH = normalTabsHeightDp() * density;
        float tabsBottom = tabsTop + tabsRowH;
        boolean filled = look.tabsFilled;
        float gap = (filled ? 6f : 22f) * density;
        float padH = filled ? 12f * density : 0f;
        float shapeH = tabsRowH * TabStylePatch.SHAPE_HEIGHT_FRACTION;
        float pillTop = filled ? (tabsTop + tabsBottom - shapeH) / 2f : tabsTop;
        float pillBottom = filled ? (tabsTop + tabsBottom + shapeH) / 2f : tabsBottom;

        textPaint.setTextSize(13f * density);
        float x = pad;
        for (int i = 0; i < 3; i++) {
            textPaint.setTypeface(i == 0 ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            float w = textPaint.measureText(tabLabels[i]) + padH * 2f;
            tabRects[i].set(x, pillTop, x + w, pillBottom);
            x += w + gap;
        }
        tabUnderlineRect.set(tabRects[0].left, tabsBottom - 3f * density,
                tabRects[0].right, tabsBottom);

        if (layoutRtl) {
            mirror(menuIconRect);
            mirror(logoRect);
            mirror(searchFieldRect);
            mirror(searchIconRect);
            mirror(searchTextRect);
            mirror(topAvatarRingRect);
            mirror(topAvatarFillRect);
            for (RectF r : tabRects) {
                mirror(r);
            }
            mirror(tabUnderlineRect);
        }
    }

    private void layoutMiniBottomBar() {
        float barH = MINI_BAR_H_DP * density;
        if (glassNav) {
            float sideGap = 12f * density;
            float bottom = sceneHeight - 10f * density;
            float top = bottom - barH;
            float left = sideGap;
            float width = sceneWidth - 2f * sideGap;
            if (searchButtonActive) {
                float gap = 8f * density;
                width -= barH + gap;
                if (searchOnLeft) {
                    left += barH + gap;
                    miniSearchRect.set(sideGap, top, sideGap + barH, bottom);
                } else {
                    miniSearchRect.set(sceneWidth - sideGap - barH, top,
                            sceneWidth - sideGap, bottom);
                }
            } else {
                miniSearchRect.setEmpty();
            }
            miniBarRect.set(left, top, left + width, bottom);
        } else {
            miniBarRect.set(0f, sceneHeight - barH, sceneWidth, sceneHeight);
            miniSearchRect.setEmpty();
        }

        int count = profileInTopBar ? 4 : 5;
        float slotW = miniBarRect.width() / count;
        float iconSize = 20f * density;
        float cy = miniBarRect.centerY();
        for (int i = 0; i < miniIconRects.length; i++) {
            if (i < count) {
                float cx = miniBarRect.left + (i + 0.5f) * slotW;
                miniIconRects[i].set(cx - iconSize / 2f, cy - iconSize / 2f,
                        cx + iconSize / 2f, cy + iconSize / 2f);
            } else {
                miniIconRects[i].setEmpty();
            }
        }

        if (layoutRtl) {
            mirror(miniBarRect);
            mirror(miniSearchRect);
            for (RectF r : miniIconRects) {
                mirror(r);
            }
        }
    }

    private void mirror(RectF rect) {
        if (!rect.isEmpty()) {
            rect.set(sceneWidth - rect.right, rect.top, sceneWidth - rect.left, rect.bottom);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (sceneWidth <= 0f || sceneHeight <= 0f) {
            return;
        }
        int save = canvas.save();
        try {
            canvas.translate(offsetX, offsetY);
            canvas.scale(scale, scale);
            canvas.clipPath(sceneClipPath);

            fillPaint.setColor(background);
            canvas.drawRect(0f, 0f, sceneWidth, sceneHeight, fillPaint);

            if (scene == Scene.COMMUNITY) {
                drawCommunityScene(canvas);
            } else if (scene == Scene.SCROLLING) {
                drawScrollingScene(canvas);
            } else {
                drawHomeScene(canvas);
            }

            strokePaint.setStrokeWidth(density);
            strokePaint.setColor(divider);
            float corner = (VIEW_CORNER_DP - 0.5f) * density;
            canvas.drawRoundRect(sceneBorderRect, corner, corner, strokePaint);
        } finally {
            canvas.restoreToCount(save);
        }
    }

    private void drawHomeScene(Canvas canvas) {
        feedPreview.drawImage(canvas);

        float statusH = STATUS_BAR_H_DP * density;
        if (searchButtonActive) {
            if (seeThrough) {
                if (seeThroughFade) {
                    canvas.drawRect(0f, 0f, sceneWidth, statusH, fadePaint);
                }
            } else {
                fillPaint.setColor(background);
                canvas.drawRect(0f, 0f, sceneWidth, statusH, fillPaint);
            }
            drawStatusBarContent(canvas, foreground);
            drawGlassTopBar(canvas);
        } else {
            fillPaint.setColor(background);
            canvas.drawRect(0f, 0f, sceneWidth, statusH, fillPaint);
            drawStatusBarContent(canvas, foreground);
            drawNormalTopBar(canvas, statusH);
        }

        drawMiniBottomBar(canvas);
    }

    private void drawScrollingScene(Canvas canvas) {
        feedPreview.drawImage(canvas);

        float statusH = STATUS_BAR_H_DP * density;
        if (seeThrough) {
            if (seeThroughFade) {
                canvas.drawRect(0f, 0f, sceneWidth, statusH, fadePaint);
            }
        } else {
            fillPaint.setColor(background);
            canvas.drawRect(0f, 0f, sceneWidth, statusH, fillPaint);
        }

        drawStatusBarContent(canvas, foreground);

        if (bottomBarPinned) {
            drawMiniBottomBar(canvas);
        }
    }

    private void drawStatusBarContent(Canvas canvas, int color) {
        textPaint.setTextSize(11f * density);
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setColor(color);
        textPaint.setTextAlign(layoutRtl ? Paint.Align.RIGHT : Paint.Align.LEFT);
        textPaint.getFontMetrics(fontMetrics);
        float timeX = layoutRtl ? statusTimeRect.right : statusTimeRect.left;
        float timeY = statusTimeRect.centerY() - (fontMetrics.ascent + fontMetrics.descent) / 2f;
        canvas.drawText("12:30", timeX, timeY, textPaint);

        fillPaint.setColor(color);
        float barW = 2.6f * density;
        float barGap = 1.6f * density;
        for (int i = 0; i < 3; i++) {
            float h = (3.5f + i * 2.5f) * density;
            float left = signalRect.left + i * (barW + barGap);
            canvas.drawRoundRect(left, signalRect.bottom - h, left + barW, signalRect.bottom,
                    density * 0.8f, density * 0.8f, fillPaint);
        }

        float bodyRight = batteryRect.right - 2f * density;
        strokePaint.setColor(color);
        strokePaint.setStrokeWidth(density);
        workRect.set(batteryRect.left, batteryRect.top, bodyRight, batteryRect.bottom);
        canvas.drawRoundRect(workRect, 2f * density, 2f * density, strokePaint);
        workRect.inset(2f * density, 2f * density);
        workRect.right = workRect.left + workRect.width() * 0.72f;
        canvas.drawRoundRect(workRect, density * 0.5f, density * 0.5f, fillPaint);
        canvas.drawRect(bodyRight + 0.5f * density, batteryRect.centerY() - 2f * density,
                batteryRect.right, batteryRect.centerY() + 2f * density, fillPaint);
    }

    private void drawGlassTopBar(Canvas canvas) {
        drawGlassShape(canvas, menuCircleRect, menuCircleRect.height() / 2f);
        drawGlassShape(canvas, avatarCircleRect, avatarCircleRect.height() / 2f);

        int iconColor = glassDark ? Color.WHITE : Color.BLACK;
        drawMenuLines(canvas, menuCircleRect.centerX(), menuCircleRect.centerY(), iconColor);

        fillPaint.setColor(accentContent);
        PreviewPostPainter.drawAvatarShape(canvas, avatarFillRect, look.avatarPercent, fillPaint);
        fillPaint.setColor(boxes);
        workRect.set(avatarFillRect);
        workRect.inset(2f * density, 2f * density);
        PreviewPostPainter.drawAvatarShape(canvas, workRect, look.avatarPercent, fillPaint);

        if (glassTopTabs) {
            drawGlassShape(canvas, tabsCapsuleRect, tabsCapsuleRect.height() / 2f);
            int pillColor = look.tabsFilled
                    ? accentContent
                    : (glassDark ? NEUTRAL_PILL_DARK : NEUTRAL_PILL_LIGHT);
            fillPaint.setColor(pillColor);
            float pillR = tabPillRect.height() / 2f;
            canvas.drawRoundRect(tabPillRect, pillR, pillR, fillPaint);
        } else if (look.tabsFilled) {
            float inset = 3f * density;
            for (int i = 0; i < 3; i++) {
                workRect.set(tabRects[i]);
                workRect.inset(inset, 0f);
                painter.drawTabShape(
                        canvas, workRect, i == 0, accentContent, darkMode, density, fillPaint);
            }
        } else {
            fillPaint.setColor(accentContent);
            canvas.drawRoundRect(tabUnderlineRect, 1.2f * density, 1.2f * density, fillPaint);
        }

        textPaint.setTextSize(11.5f * density);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.getFontMetrics(fontMetrics);
        float baseline = tabsCapsuleRect.centerY() - (fontMetrics.ascent + fontMetrics.descent) / 2f;
        int selectedText = look.tabsFilled
                ? PreviewPostPainter.contrastTextColor(accentContent)
                : (glassTopTabs ? iconColor : accentContent);
        int unselectedText = glassTopTabs
                ? ThemeColorMath.setAlphaComponent(iconColor, 0xB8)
                : muted;

        for (int i = 0; i < 3; i++) {
            textPaint.setTypeface(i == 0 ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            textPaint.setColor(i == 0 ? selectedText : unselectedText);
            float maxW = Math.max(0f, tabRects[i].width() - 6f * density);
            CharSequence label = TextUtils.ellipsize(
                    tabLabels[i], textPaint, maxW, TextUtils.TruncateAt.END);
            canvas.drawText(label, 0, label.length(), tabRects[i].centerX(), baseline, textPaint);
        }
    }

    private float normalTabsHeightDp() {
        boolean filled = look.tabsFilled;
        float base = NORMAL_TABS_H_DP + (filled ? TabStylePatch.HOME_ROW_EXTRA_HEIGHT_DP : 0f);
        float fontScale = getResources().getConfiguration().fontScale;
        return GlassTopTabs.scaleRowHeight(base, tabsHeightPct, false, filled, fontScale);
    }

    private void drawNormalTopBar(Canvas canvas, float statusH) {
        fillPaint.setColor(background);
        canvas.drawRect(0f, statusH, sceneWidth,
                statusH + (NORMAL_TOP_BAR_H_DP + normalTabsHeightDp()) * density, fillPaint);

        drawMenuLines(canvas, menuIconRect.centerX(), menuIconRect.centerY(), accentContent);

        if (logoDrawable != null) {
            logoDrawable.setBounds(Math.round(logoRect.left), Math.round(logoRect.top),
                    Math.round(logoRect.right), Math.round(logoRect.bottom));
            logoDrawable.draw(canvas);
        } else {
            fillPaint.setColor(STOCK_BRAND_ORANGE);
            canvas.drawOval(logoRect, fillPaint);
        }

        strokePaint.setColor(outline);
        strokePaint.setStrokeWidth(density);
        float sRadius = searchFieldRect.height() / 2f;
        canvas.drawRoundRect(searchFieldRect, sRadius, sRadius, strokePaint);
        if (searchIcon != null) {
            ThemePreview.drawDrawable(canvas, searchIcon, searchIconRect, muted);
        } else {
            drawSearchGlyph(canvas, searchIconRect.centerX(), searchIconRect.centerY(), 0.72f, muted);
        }
        textPaint.setTextSize(13f * density);
        textPaint.setTypeface(Typeface.DEFAULT);
        textPaint.setColor(muted);
        textPaint.setTextAlign(layoutRtl ? Paint.Align.RIGHT : Paint.Align.LEFT);
        textPaint.getFontMetrics(fontMetrics);
        float sx = layoutRtl ? searchTextRect.right : searchTextRect.left;
        float sy = searchTextRect.centerY() - (fontMetrics.ascent + fontMetrics.descent) / 2f;
        canvas.drawText(searchLabel, sx, sy, textPaint);

        if (profileInTopBar && !topAvatarRingRect.isEmpty()) {
            fillPaint.setColor(accentContent);
            PreviewPostPainter.drawAvatarShape(canvas, topAvatarRingRect, look.avatarPercent, fillPaint);
            fillPaint.setColor(boxes);
            PreviewPostPainter.drawAvatarShape(canvas, topAvatarFillRect, look.avatarPercent, fillPaint);
        }

        textPaint.setTextSize(13f * density);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.getFontMetrics(fontMetrics);
        if (look.tabsFilled) {
            painter.drawTabShape(canvas, tabRects[0], true, accentContent, darkMode, density, fillPaint);
            painter.drawTabShape(canvas, tabRects[1], false, accentContent, darkMode, density, fillPaint);
            painter.drawTabShape(canvas, tabRects[2], false, accentContent, darkMode, density, fillPaint);
            textPaint.setTypeface(Typeface.DEFAULT_BOLD);
            textPaint.setColor(PreviewPostPainter.contrastTextColor(accentContent));
            drawCentered(canvas, tabLabels[0], tabRects[0]);
            textPaint.setTypeface(Typeface.DEFAULT);
            textPaint.setColor(muted);
            drawCentered(canvas, tabLabels[1], tabRects[1]);
            drawCentered(canvas, tabLabels[2], tabRects[2]);
        } else {
            textPaint.setTypeface(Typeface.DEFAULT_BOLD);
            textPaint.setColor(accentContent);
            drawCentered(canvas, tabLabels[0], tabRects[0]);
            fillPaint.setColor(accentContent);
            canvas.drawRoundRect(tabUnderlineRect, 1.5f * density, 1.5f * density, fillPaint);
            textPaint.setTypeface(Typeface.DEFAULT);
            textPaint.setColor(muted);
            drawCentered(canvas, tabLabels[1], tabRects[1]);
            drawCentered(canvas, tabLabels[2], tabRects[2]);
        }
    }

    private void drawMiniBottomBar(Canvas canvas) {
        int selColor;
        int unselColor;
        if (glassNav) {
            float radius = miniBarRect.height() / 2f;
            drawGlassShape(canvas, miniBarRect, radius);
            if (!miniSearchRect.isEmpty()) {
                drawGlassShape(canvas, miniSearchRect, radius);
            }
            int glassFg = glassDark ? Color.WHITE : Color.BLACK;
            selColor = glassFg;
            unselColor = ThemeColorMath.setAlphaComponent(glassFg, 0xB3);
        } else {
            int surface = ThemePatch.getGlassColor(0, darkMode);
            fillPaint.setColor(surface != 0 ? surface : background);
            canvas.drawRect(miniBarRect, fillPaint);
            fillPaint.setColor(divider);
            canvas.drawRect(0f, miniBarRect.top, sceneWidth, miniBarRect.top + density, fillPaint);
            selColor = accentContent;
            unselColor = muted;
        }

        for (int i = 0; i < miniIconRects.length; i++) {
            RectF r = miniIconRects[i];
            if (r.isEmpty()) {
                continue;
            }
            int tint = i == 0 ? selColor : unselColor;
            Drawable icon = miniIcons[i];
            if (icon != null) {
                ThemePreview.drawDrawable(canvas, icon, r, tint);
            } else {
                strokePaint.setColor(tint);
                strokePaint.setStrokeWidth(1.8f * density);
                workRect.set(r);
                workRect.inset(3f * density, 3f * density);
                canvas.drawRoundRect(workRect, 4f * density, 4f * density, strokePaint);
            }
        }

        if (glassNav && !miniSearchRect.isEmpty()) {
            drawSearchGlyph(canvas, miniSearchRect.centerX(), miniSearchRect.centerY(), 1f, selColor);
        }
    }

    private void drawCommunityScene(Canvas canvas) {
        float statusH = STATUS_BAR_H_DP * density;
        fillPaint.setColor(background);
        canvas.drawRect(0f, 0f, sceneWidth, statusH, fillPaint);
        drawStatusBarContent(canvas, foreground);

        float p = collapseProgress;
        float headerH = (BANNER_EXPANDED_H_DP + (BANNER_COLLAPSED_H_DP - BANNER_EXPANDED_H_DP) * p)
                * density;
        float headerBottom = statusH + headerH;
        if (Math.abs(cachedBannerH - headerH) > 0.5f) {
            cachedBannerH = headerH;
            bannerPaint.setShader(new LinearGradient(
                    0f, statusH, sceneWidth, headerBottom,
                    BANNER_TOP_COLOR, BANNER_BOTTOM_COLOR, Shader.TileMode.CLAMP));
        }
        canvas.drawRect(0f, statusH, sceneWidth, headerBottom, bannerPaint);

        float pad = PADDING_DP * density;
        float backTop = statusH + 12f * density;
        commBackRect.set(pad, backTop, pad + 24f * density, backTop + 24f * density);
        if (layoutRtl) {
            mirror(commBackRect);
        }
        drawBackArrow(canvas, commBackRect, Color.WHITE);

        float expandedAlpha = Math.max(0f, Math.min(1f, 1f - p * 1.6f));
        if (expandedAlpha > 0.01f) {
            int ea = Math.round(255f * expandedAlpha);
            float avSize = 48f * density;
            float avTop = headerBottom - 20f * density;
            commAvatarRect.set(pad, avTop, pad + avSize, avTop + avSize);
            commAvatarRingRect.set(commAvatarRect);
            commAvatarRingRect.inset(-2.5f * density, -2.5f * density);
            float joinW = 60f * density;
            float joinH = 26f * density;
            float joinTop = headerBottom + 8f * density;
            commJoinRect.set(sceneWidth - pad - joinW, joinTop, sceneWidth - pad, joinTop + joinH);
            if (layoutRtl) {
                mirror(commAvatarRect);
                mirror(commAvatarRingRect);
                mirror(commJoinRect);
            }

            fillPaint.setColor(ThemeColorMath.setAlphaComponent(background, ea));
            PreviewPostPainter.drawAvatarShape(canvas, commAvatarRingRect, look.avatarPercent, fillPaint);
            fillPaint.setColor(ThemeColorMath.setAlphaComponent(boxes, ea));
            PreviewPostPainter.drawAvatarShape(canvas, commAvatarRect, look.avatarPercent, fillPaint);

            float textLeft = layoutRtl ? commAvatarRect.left - 10f * density : commAvatarRect.right + 10f * density;
            textPaint.setTextAlign(layoutRtl ? Paint.Align.RIGHT : Paint.Align.LEFT);
            textPaint.setTypeface(Typeface.DEFAULT_BOLD);
            textPaint.setTextSize(15f * density);
            textPaint.setColor(ThemeColorMath.setAlphaComponent(foreground, ea));
            canvas.drawText("r/android", textLeft, headerBottom + 20f * density, textPaint);

            textPaint.setTypeface(Typeface.DEFAULT);
            textPaint.setTextSize(11f * density);
            textPaint.setColor(ThemeColorMath.setAlphaComponent(muted, ea));
            canvas.drawText(membersLabel, textLeft, headerBottom + 36f * density, textPaint);

            fillPaint.setColor(ThemeColorMath.setAlphaComponent(accentButton, ea));
            canvas.drawRoundRect(commJoinRect, commJoinRect.height() / 2f,
                    commJoinRect.height() / 2f, fillPaint);
            textPaint.setTypeface(Typeface.DEFAULT_BOLD);
            textPaint.setTextSize(11.5f * density);
            textPaint.setColor(ThemeColorMath.setAlphaComponent(accentButtonText, ea));
            textPaint.setTextAlign(Paint.Align.CENTER);
            drawCentered(canvas, joinLabel, commJoinRect);
        }

        float collapsedAlpha = Math.max(0f, Math.min(1f, (p - 0.35f) / 0.65f));
        if (collapsedAlpha > 0.01f) {
            int ca = Math.round(255f * collapsedAlpha);
            float avSize = 26f * density;
            float cy = statusH + headerH / 2f;
            float avLeft = pad + 32f * density;
            commAvatarRect.set(avLeft, cy - avSize / 2f, avLeft + avSize, cy + avSize / 2f);
            if (layoutRtl) {
                mirror(commAvatarRect);
            }
            fillPaint.setColor(ThemeColorMath.setAlphaComponent(boxes, ca));
            PreviewPostPainter.drawAvatarShape(canvas, commAvatarRect, look.avatarPercent, fillPaint);

            textPaint.setTextAlign(layoutRtl ? Paint.Align.RIGHT : Paint.Align.LEFT);
            textPaint.setTypeface(Typeface.DEFAULT_BOLD);
            textPaint.setTextSize(15f * density);
            textPaint.setColor(ThemeColorMath.setAlphaComponent(Color.WHITE, ca));
            textPaint.getFontMetrics(fontMetrics);
            float baseline = cy - (fontMetrics.ascent + fontMetrics.descent) / 2f;
            float titleX = layoutRtl
                    ? commAvatarRect.left - 8f * density
                    : commAvatarRect.right + 8f * density;
            canvas.drawText("r/android", titleX, baseline, textPaint);
        }

        float postsTop = (146f + (78f - 146f) * p) * density;
        commPost1Rect.set(pad, postsTop, sceneWidth - pad, postsTop + 62f * density);
        commPost2Rect.set(pad, commPost1Rect.bottom + 8f * density,
                sceneWidth - pad, commPost1Rect.bottom + 70f * density);
        drawMiniPost(canvas, commPost1Rect);
        if (commPost2Rect.top < sceneHeight) {
            drawMiniPost(canvas, commPost2Rect);
        }
    }

    private void drawMiniPost(Canvas canvas, RectF card) {
        fillPaint.setColor(PreviewPostPainter.cardSurfaceColor(background));
        float r = look.cornerDp(12f) * density;
        canvas.drawRoundRect(card, r, r, fillPaint);
        strokePaint.setColor(divider);
        strokePaint.setStrokeWidth(density);
        canvas.drawRoundRect(card, r, r, strokePaint);

        float pad = 10f * density;
        float av = 16f * density;
        float ax = layoutRtl ? card.right - pad - av : card.left + pad;
        workRect.set(ax, card.top + pad, ax + av, card.top + pad + av);
        fillPaint.setColor(boxes);
        PreviewPostPainter.drawAvatarShape(canvas, workRect, look.avatarPercent, fillPaint);

        float barLeft = layoutRtl ? card.left + pad + 40f * density : workRect.right + 8f * density;
        float barRight = layoutRtl ? workRect.left - 8f * density : card.right - pad - 40f * density;
        fillPaint.setColor(muted);
        canvas.drawRoundRect(barLeft, card.top + pad + 4f * density,
                barRight, card.top + pad + 11f * density, 3f * density, 3f * density, fillPaint);

        float l1Left = card.left + pad;
        float l1Right = card.right - pad;
        fillPaint.setColor(divider);
        canvas.drawRoundRect(l1Left, card.top + 34f * density,
                l1Right, card.top + 41f * density, 3f * density, 3f * density, fillPaint);
        float l2W = card.width() * 0.62f;
        float l2Left = layoutRtl ? card.right - pad - l2W : card.left + pad;
        canvas.drawRoundRect(l2Left, card.top + 46f * density,
                l2Left + l2W, card.top + 53f * density, 3f * density, 3f * density, fillPaint);
    }

    private void drawGlassShape(Canvas canvas, RectF rect, float radius) {
        int raw = (int) (GlassNavPatch.getCapsuleColor() >>> 32);
        if ((raw >>> 24) == 0) {
            raw = glassDark ? 0x991C1C1E : 0xB3F2F2F7;
        }
        fillPaint.setColor(raw);
        canvas.drawRoundRect(rect, radius, radius, fillPaint);
        strokePaint.setColor(glassDark ? 0x44FFFFFF : 0x88FFFFFF);
        strokePaint.setStrokeWidth(density);
        canvas.drawRoundRect(rect, radius, radius, strokePaint);
        GlassShine.drawFinish(canvas, rect.left, rect.top, rect.width(), rect.height(), radius);
    }

    private void drawMenuLines(Canvas canvas, float cx, float cy, int color) {
        fillPaint.setColor(color);
        float halfW = 8f * density;
        float lineH = 2f * density;
        for (int i = -1; i <= 1; i++) {
            float y = cy + i * 5f * density;
            canvas.drawRoundRect(cx - halfW, y - lineH / 2f, cx + halfW, y + lineH / 2f,
                    density, density, fillPaint);
        }
    }

    private void drawSearchGlyph(Canvas canvas, float cx, float cy, float glyphScale, int color) {
        float s = density * glyphScale;
        strokePaint.setColor(color);
        strokePaint.setStrokeWidth(1.8f * s);
        float r = 5.5f * s;
        float lx = cx - 1.5f * s;
        float ly = cy - 1.5f * s;
        canvas.drawCircle(lx, ly, r, strokePaint);
        float off = r * 0.707f;
        canvas.drawLine(lx + off, ly + off, cx + 6.5f * s, cy + 6.5f * s, strokePaint);
    }

    private void drawBackArrow(Canvas canvas, RectF rect, int color) {
        strokePaint.setColor(color);
        strokePaint.setStrokeWidth(2f * density);
        float cy = rect.centerY();
        float tip = layoutRtl ? rect.right - 5f * density : rect.left + 5f * density;
        float tail = layoutRtl ? rect.left + 5f * density : rect.right - 5f * density;
        float wing = layoutRtl ? tip - 6f * density : tip + 6f * density;
        arrowPath.rewind();
        arrowPath.moveTo(wing, cy - 6f * density);
        arrowPath.lineTo(tip, cy);
        arrowPath.lineTo(wing, cy + 6f * density);
        arrowPath.moveTo(tip, cy);
        arrowPath.lineTo(tail, cy);
        canvas.drawPath(arrowPath, strokePaint);
    }

    private void drawCentered(Canvas canvas, String text, RectF rect) {
        textPaint.getFontMetrics(fontMetrics);
        float y = rect.centerY() - (fontMetrics.ascent + fontMetrics.descent) / 2f;
        canvas.drawText(text, rect.centerX(), y, textPaint);
    }
}
