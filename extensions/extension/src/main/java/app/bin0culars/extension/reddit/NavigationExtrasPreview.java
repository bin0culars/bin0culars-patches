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
import android.text.TextPaint;
import android.view.View;
import android.view.animation.PathInterpolator;
import app.bin0culars.extension.reddit.settings.BinocularsMods;

public final class NavigationExtrasPreview extends View implements LivePreview {

    public enum Scene {
        COMMUNITY,
        SIDE_MENU
    }

    private static final float VIEW_CORNER_DP = 16f;
    private static final float TOP_BAR_H_DP = 48f;
    private static final float PADDING_DP = 16f;
    private static final int BANNER_TOP_COLOR = 0xFF1E4E79;
    private static final int BANNER_BOTTOM_COLOR = 0xFF2B6CB0;
    private static final float MUTED_BLEND = 0.38f;
    private static final float DIVIDER_BLEND = 0.12f;
    private static final long CREATE_FADE_MS = 200L;
    private static final PathInterpolator FADE_EASE =
            new PathInterpolator(0.2f, 0f, 0f, 1f);

    private final float density;
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bannerPaint = new Paint();
    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint.FontMetrics fontMetrics = new Paint.FontMetrics();

    private final Path viewClipPath = new Path();
    private final Path arrowPath = new Path();
    private final RectF borderRect = new RectF();
    private final RectF backRect = new RectF();
    private final RectF avatarRect = new RectF();
    private final RectF searchRect = new RectF();
    private final RectF createRect = new RectF();
    private final RectF workRect = new RectF();

    private final String communitiesLabel;
    private final String customFeedsLabel;
    private final String feedOneLabel;
    private final String feedTwoLabel;
    private final Drawable searchIcon;
    private final Drawable addIcon;
    private final Drawable customFeedIcon;

    private Scene scene = Scene.COMMUNITY;
    private PreviewLook look = PreviewLook.stock();
    private boolean darkMode;
    private boolean createEnabled;
    private boolean customFeedsSeparate;
    private boolean layoutRtl;

    private int background;
    private int canvasColor;
    private int boxes;
    private int foreground;
    private int muted;
    private int divider;

    private float virtualWidth;
    private float virtualHeight;
    private float scale = 1f;
    private float cachedBannerWidth = -1f;

    private float createAlpha;
    private float animFrom;
    private float animTo;
    private boolean pendingCreateAnim;
    private ValueAnimator createAnimator;

    public NavigationExtrasPreview(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        setClickable(false);
        setFocusable(false);
        setContentDescription(
                BinocularsMods.getString(context, "bin0culars_nav_extras_preview_description"));

        fillPaint.setStyle(Paint.Style.FILL);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        strokePaint.setStrokeJoin(Paint.Join.ROUND);

        communitiesLabel = BinocularsMods.getString(context, "bin0culars_preview_communities");
        customFeedsLabel = ThemePreview.redditString(
                context, "label_custom_feeds", "bin0culars_preview_custom_feeds");
        feedOneLabel = BinocularsMods.getString(context, "bin0culars_preview_feed_one");
        feedTwoLabel = BinocularsMods.getString(context, "bin0culars_preview_feed_two");

        searchIcon = ThemePreview.loadIcon(context, "icon_search");
        addIcon = ThemePreview.loadIcon(context, "icon_add");
        customFeedIcon = ThemePreview.loadIcon(context, "icon_custom_feed");

        createEnabled = BinocularsMods.isEnabled("subreddit_create_button");
        createAlpha = createEnabled ? 1f : 0f;
        refresh();
    }

    public void setScene(Scene next) {
        Scene target = next != null ? next : Scene.COMMUNITY;
        if (this.scene == target) {
            return;
        }
        this.scene = target;
        invalidate();
    }

    @Override
    public void onSettingChanged(String key) {
        if ("subreddit_create_button".equals(key)) {
            boolean next = BinocularsMods.isEnabled("subreddit_create_button");
            if (next != createEnabled) {
                createEnabled = next;
                animateCreateAlpha(next ? 1f : 0f);
            }
        }
    }

    @Override
    public void refresh() {
        darkMode = ThemePreview.isNightMode(getContext());
        look = PreviewLook.read();
        customFeedsSeparate = BinocularsMods.isEnabled("custom_feeds_drawer_row");

        boolean nextCreate = BinocularsMods.isEnabled("subreddit_create_button");
        if (nextCreate != createEnabled) {
            createEnabled = nextCreate;
            if (createAnimator == null || !createAnimator.isRunning()) {
                createAlpha = createEnabled ? 1f : 0f;
            }
        }

        background = ThemePatch.getPreviewBackgroundColor(darkMode);
        canvasColor = ThemePatch.getPreviewCanvasColor(darkMode);
        boxes = ThemePatch.getPreviewSecondaryColor(darkMode);
        foreground = ThemePatch.getPreviewForeground(background);
        muted = ThemeColorMath.setAlphaComponent(
                ThemeColorMath.blendARGB(foreground, background, MUTED_BLEND), 255);
        divider = ThemeColorMath.setAlphaComponent(
                ThemeColorMath.blendARGB(background, foreground, DIVIDER_BLEND), 255);

        updateGeometry(getWidth(), getHeight());
        invalidate();
    }

    private void animateCreateAlpha(float target) {
        if (!NavigationBarPreview.animatorsEnabled()) {
            cancelCreateAnimator();
            pendingCreateAnim = false;
            createAlpha = target;
            invalidate();
            return;
        }
        if (!isAttachedToWindow()) {
            animFrom = createAlpha;
            animTo = target;
            pendingCreateAnim = true;
            return;
        }
        pendingCreateAnim = false;
        animFrom = createAlpha;
        animTo = target;
        if (createAnimator == null) {
            createAnimator = ValueAnimator.ofFloat(0f, 1f);
            createAnimator.setDuration(CREATE_FADE_MS);
            createAnimator.setInterpolator(FADE_EASE);
            createAnimator.addUpdateListener(a -> {
                float f = a.getAnimatedFraction();
                createAlpha = animFrom + (animTo - animFrom) * f;
                invalidate();
            });
        }
        createAnimator.cancel();
        createAnimator.start();
    }

    private void cancelCreateAnimator() {
        if (createAnimator != null) {
            createAnimator.cancel();
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (pendingCreateAnim) {
            pendingCreateAnim = false;
            animateCreateAlpha(animTo);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        pendingCreateAnim = false;
        cancelCreateAnimator();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int widthMode = MeasureSpec.getMode(widthMeasureSpec);
        int widthSize = MeasureSpec.getSize(widthMeasureSpec);
        int width = widthMode == MeasureSpec.UNSPECIFIED
                ? getResources().getDisplayMetrics().widthPixels
                : widthSize;
        boolean isTablet = GlassSearch.isTablet(getContext());
        int desiredHeight;
        if (isTablet) {
            desiredHeight = Math.round(NavigationBarPreview.TABLET_MEASURED_HEIGHT_DP * density);
        } else {
            float dw = Math.max(1f, getResources().getDisplayMetrics().widthPixels);
            float fitScale = width > 0 ? width / dw : 1f;
            desiredHeight = Math.round(NavigationBarPreview.PHONE_VIRTUAL_HEIGHT_DP * density * fitScale);
        }
        setMeasuredDimension(width, resolveSize(Math.max(1, desiredHeight), heightMeasureSpec));
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        updateGeometry(w, h);
    }

    private void updateGeometry(int viewWidth, int viewHeight) {
        virtualHeight = NavigationBarPreview.PHONE_VIRTUAL_HEIGHT_DP * density;
        if (viewWidth > 0 && viewHeight > 0) {
            scale = viewHeight / virtualHeight;
            virtualWidth = scale > 0f ? viewWidth / scale : viewWidth;
        } else {
            scale = 1f;
            virtualWidth = Math.max(360f * density, viewWidth);
        }

        float clipRadius = VIEW_CORNER_DP * density;
        viewClipPath.rewind();
        viewClipPath.addRoundRect(0f, 0f, viewWidth, viewHeight, clipRadius, clipRadius, Path.Direction.CW);
        float halfBorder = 0.5f * density;
        borderRect.set(halfBorder, halfBorder, virtualWidth - halfBorder, virtualHeight - halfBorder);

        layoutRtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;

        if (Math.abs(cachedBannerWidth - virtualWidth) > 0.5f) {
            cachedBannerWidth = virtualWidth;
            bannerPaint.setShader(new LinearGradient(
                    0f, 0f, virtualWidth, TOP_BAR_H_DP * density,
                    BANNER_TOP_COLOR, BANNER_BOTTOM_COLOR, Shader.TileMode.CLAMP));
        }

        float barH = TOP_BAR_H_DP * density;
        float cy = barH / 2f;
        float pad = PADDING_DP * density;
        float iconSize = 22f * density;
        backRect.set(pad, cy - iconSize / 2f, pad + iconSize, cy + iconSize / 2f);
        float avSize = 26f * density;
        float avLeft = backRect.right + 10f * density;
        avatarRect.set(avLeft, cy - avSize / 2f, avLeft + avSize, cy + avSize / 2f);
        float rightIconLeft = virtualWidth - pad - iconSize;
        searchRect.set(rightIconLeft, cy - iconSize / 2f, rightIconLeft + iconSize, cy + iconSize / 2f);
        float createLeft = searchRect.left - 12f * density - iconSize;
        createRect.set(createLeft, cy - iconSize / 2f, createLeft + iconSize, cy + iconSize / 2f);

        if (layoutRtl) {
            mirror(backRect);
            mirror(avatarRect);
            mirror(searchRect);
            mirror(createRect);
        }
    }

    private void mirror(RectF rect) {
        rect.set(virtualWidth - rect.right, rect.top, virtualWidth - rect.left, rect.bottom);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (getWidth() <= 0 || getHeight() <= 0 || scale <= 0f) {
            return;
        }
        int save = canvas.save();
        try {
            canvas.clipPath(viewClipPath);
            canvas.scale(scale, scale);

            fillPaint.setColor(background);
            canvas.drawRect(0f, 0f, virtualWidth, virtualHeight, fillPaint);

            if (scene == Scene.SIDE_MENU) {
                drawSideMenuScene(canvas);
            } else {
                drawCommunityScene(canvas);
            }

            strokePaint.setStrokeWidth(density);
            strokePaint.setColor(divider);
            float corner = (VIEW_CORNER_DP - 0.5f) * density;
            canvas.drawRoundRect(borderRect, corner, corner, strokePaint);
        } finally {
            canvas.restoreToCount(save);
        }
    }

    private void drawCommunityScene(Canvas canvas) {
        float barH = TOP_BAR_H_DP * density;
        canvas.drawRect(0f, 0f, virtualWidth, barH, bannerPaint);

        drawBackArrow(canvas, backRect, Color.WHITE);
        fillPaint.setColor(boxes);
        PreviewPostPainter.drawAvatarShape(canvas, avatarRect, look.avatarPercent, fillPaint);

        textPaint.setTextSize(15f * density);
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setColor(Color.WHITE);
        textPaint.setTextAlign(layoutRtl ? Paint.Align.RIGHT : Paint.Align.LEFT);
        textPaint.getFontMetrics(fontMetrics);
        float baseline = barH / 2f - (fontMetrics.ascent + fontMetrics.descent) / 2f;
        float titleX = layoutRtl ? avatarRect.left - 8f * density : avatarRect.right + 8f * density;
        canvas.drawText("r/android", titleX, baseline, textPaint);

        if (searchIcon != null) {
            ThemePreview.drawDrawable(canvas, searchIcon, searchRect, Color.WHITE);
        } else {
            drawSearchGlyph(canvas, searchRect.centerX(), searchRect.centerY(), Color.WHITE);
        }

        if (createAlpha > 0.01f) {
            int color = ThemeColorMath.setAlphaComponent(Color.WHITE, Math.round(255f * createAlpha));
            if (addIcon != null) {
                ThemePreview.drawDrawable(canvas, addIcon, createRect, color);
            } else {
                strokePaint.setColor(color);
                strokePaint.setStrokeWidth(2.2f * density);
                float cx = createRect.centerX();
                float cy = createRect.centerY();
                float arm = 7f * density;
                canvas.drawLine(cx - arm, cy, cx + arm, cy, strokePaint);
                canvas.drawLine(cx, cy - arm, cx, cy + arm, strokePaint);
            }
        }

        float pad = PADDING_DP * density;
        float cardTop = barH + 12f * density;
        workRect.set(pad, cardTop, virtualWidth - pad, cardTop + 66f * density);
        fillPaint.setColor(PreviewPostPainter.cardSurfaceColor(background));
        float r = look.cornerDp(12f) * density;
        canvas.drawRoundRect(workRect, r, r, fillPaint);
        strokePaint.setColor(divider);
        strokePaint.setStrokeWidth(density);
        canvas.drawRoundRect(workRect, r, r, strokePaint);

        float linePad = 12f * density;
        float bar1Left = workRect.left + linePad;
        float bar1Right = workRect.right - linePad;
        fillPaint.setColor(divider);
        canvas.drawRoundRect(bar1Left, workRect.top + 16f * density,
                bar1Right, workRect.top + 24f * density, 3f * density, 3f * density, fillPaint);
        float shortW = workRect.width() * 0.58f;
        float bar2Left = layoutRtl ? workRect.right - linePad - shortW : bar1Left;
        canvas.drawRoundRect(bar2Left, workRect.top + 32f * density,
                bar2Left + shortW, workRect.top + 40f * density, 3f * density, 3f * density, fillPaint);
        fillPaint.setColor(muted);
        float pillW = 64f * density;
        float pillLeft = layoutRtl ? workRect.right - linePad - pillW : bar1Left;
        canvas.drawRoundRect(pillLeft, workRect.top + 48f * density,
                pillLeft + pillW, workRect.top + 56f * density, 4f * density, 4f * density, fillPaint);
    }

    private void drawSideMenuScene(Canvas canvas) {
        fillPaint.setColor(canvasColor);
        canvas.drawRect(0f, 0f, virtualWidth, virtualHeight, fillPaint);

        float drawerW = Math.min(virtualWidth * 0.72f, 270f * density);
        float dLeft = layoutRtl ? virtualWidth - drawerW : 0f;
        float dRight = dLeft + drawerW;
        fillPaint.setColor(background);
        canvas.drawRect(dLeft, 0f, dRight, virtualHeight, fillPaint);

        float edgeX = layoutRtl ? dLeft : dRight;
        fillPaint.setColor(divider);
        canvas.drawRect(edgeX - 0.5f * density, 0f, edgeX + 0.5f * density, virtualHeight, fillPaint);

        float pad = 16f * density;
        float y = 10f * density;
        textPaint.setTextAlign(layoutRtl ? Paint.Align.RIGHT : Paint.Align.LEFT);
        textPaint.setTextSize(10.5f * density);
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setColor(muted);
        float startX = layoutRtl ? dRight - pad : dLeft + pad;
        textPaint.getFontMetrics(fontMetrics);
        canvas.drawText(communitiesLabel, startX, y - fontMetrics.ascent, textPaint);
        y += 15f * density;

        y = drawDrawerRow(canvas, dLeft, dRight, pad, y, "r/android", false);
        if (customFeedsSeparate) {
            y = drawDrawerRow(canvas, dLeft, dRight, pad, y, "r/design", false);
            y += 4f * density;
            fillPaint.setColor(divider);
            canvas.drawRect(dLeft + pad, y, dRight - pad, y + density, fillPaint);
            y += 7f * density;

            textPaint.setTextSize(10.5f * density);
            textPaint.setTypeface(Typeface.DEFAULT_BOLD);
            textPaint.setColor(muted);
            textPaint.getFontMetrics(fontMetrics);
            canvas.drawText(customFeedsLabel, startX, y - fontMetrics.ascent, textPaint);
            y += 15f * density;

            y = drawDrawerRow(canvas, dLeft, dRight, pad, y, feedOneLabel, true);
            drawDrawerRow(canvas, dLeft, dRight, pad, y, feedTwoLabel, true);
        } else {
            y = drawDrawerRow(canvas, dLeft, dRight, pad, y, "r/design", false);
            drawDrawerRow(canvas, dLeft, dRight, pad, y, customFeedsLabel, true);
        }
    }

    private float drawDrawerRow(
            Canvas canvas, float dLeft, float dRight, float pad, float y,
            String label, boolean isCustomFeed) {
        float rowH = 19f * density;
        float iconSize = 14f * density;
        float cy = y + rowH / 2f;
        float iconLeft = layoutRtl ? dRight - pad - iconSize : dLeft + pad;
        workRect.set(iconLeft, cy - iconSize / 2f, iconLeft + iconSize, cy + iconSize / 2f);

        if (isCustomFeed) {
            if (customFeedIcon != null) {
                ThemePreview.drawDrawable(canvas, customFeedIcon, workRect, foreground);
            } else {
                strokePaint.setColor(foreground);
                strokePaint.setStrokeWidth(1.5f * density);
                canvas.drawRoundRect(workRect, 3f * density, 3f * density, strokePaint);
            }
        } else {
            fillPaint.setColor(boxes);
            PreviewPostPainter.drawAvatarShape(canvas, workRect, look.avatarPercent, fillPaint);
        }

        textPaint.setTextSize(11.5f * density);
        textPaint.setTypeface(Typeface.DEFAULT);
        textPaint.setColor(foreground);
        textPaint.setTextAlign(layoutRtl ? Paint.Align.RIGHT : Paint.Align.LEFT);
        textPaint.getFontMetrics(fontMetrics);
        float textX = layoutRtl ? workRect.left - 8f * density : workRect.right + 8f * density;
        float baseline = cy - (fontMetrics.ascent + fontMetrics.descent) / 2f;
        canvas.drawText(label, textX, baseline, textPaint);
        return y + rowH;
    }

    private void drawBackArrow(Canvas canvas, RectF rect, int color) {
        strokePaint.setColor(color);
        strokePaint.setStrokeWidth(2f * density);
        float cy = rect.centerY();
        float tip = layoutRtl ? rect.right - 4f * density : rect.left + 4f * density;
        float tail = layoutRtl ? rect.left + 4f * density : rect.right - 4f * density;
        float wing = layoutRtl ? tip - 6f * density : tip + 6f * density;
        arrowPath.rewind();
        arrowPath.moveTo(wing, cy - 6f * density);
        arrowPath.lineTo(tip, cy);
        arrowPath.lineTo(wing, cy + 6f * density);
        arrowPath.moveTo(tip, cy);
        arrowPath.lineTo(tail, cy);
        canvas.drawPath(arrowPath, strokePaint);
    }

    private void drawSearchGlyph(Canvas canvas, float cx, float cy, int color) {
        strokePaint.setColor(color);
        strokePaint.setStrokeWidth(1.8f * density);
        float r = 5.5f * density;
        float lx = cx - 1.5f * density;
        float ly = cy - 1.5f * density;
        canvas.drawCircle(lx, ly, r, strokePaint);
        float off = r * 0.707f;
        canvas.drawLine(lx + off, ly + off, cx + 6.5f * density, cy + 6.5f * density, strokePaint);
    }
}
