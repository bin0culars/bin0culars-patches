package app.bin0culars.extension.reddit;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.view.animation.PathInterpolator;
import app.bin0culars.extension.reddit.settings.BinocularsMods;

public final class ShapesPreview extends View implements LivePreview {

    private static final float VIRTUAL_WIDTH_DP = 360f;
    private static final float VIRTUAL_HEIGHT_DP = 210f;
    private static final float VIEW_CORNER_DP = 16f;
    private static final float PADDING_DP = 16f;
    private static final float MENU_CARD_WIDTH_DP = 124f;
    private static final float MENU_CARD_HEIGHT_DP = 92f;
    private static final float MENU_CORNER_DP = 16f;
    private static final float IMAGE_CORNER_DP = 12f;
    private static final float AVATAR_SIZE_DP = 40f;
    private static final float PICTURE_W_DP = 72f;
    private static final float PICTURE_H_DP = 56f;
    private static final float LOADER_SIZE_DP = 44f;
    private static final float TITLE_SP = 24f;
    private static final float BODY_DP = 14f;
    private static final float MAX_FONT_SCALE = 1.5f;
    private static final int STOCK_ACCENT_BLUE = 0xFF1870F4;
    private static final float MUTED_BLEND = 0.38f;
    private static final float DIVIDER_BLEND = 0.12f;
    private static final long EXPRESSIVE_DURATION_MS = 4550L;
    private static final float EXPRESSIVE_TOTAL_ROTATION = 720f;
    private static final float DEFAULT_RING_TURNS_PER_CYCLE = 4f;
    private static final float DEFAULT_RING_SWEEP = 270f;
    private static final float[] MENU_BAR_WIDTHS_DP = {68f, 56f, 76f};

    private static final PathInterpolator MORPH_EASE =
            new PathInterpolator(0.4f, 0f, 0.2f, 1f);
    private static final double[][] SHAPE_RADII = buildShapeRadii();

    private final float density;
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint bodyPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint buttonPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint.FontMetrics fontMetrics = new Paint.FontMetrics();

    private final Path sceneClipPath = new Path();
    private final Path morphPath = new Path();
    private final RectF sceneBorderRect = new RectF();
    private final RectF userAvatarRect = new RectF();
    private final RectF userIconRect = new RectF();
    private final RectF communityAvatarRect = new RectF();
    private final RectF communityIconRect = new RectF();
    private final RectF pictureRect = new RectF();
    private final RectF menuCardRect = new RectF();
    private final RectF[] menuDots = {new RectF(), new RectF(), new RectF()};
    private final RectF[] menuBars = {new RectF(), new RectF(), new RectF()};
    private final RectF menuButtonRect = new RectF();
    private final RectF loaderRect = new RectF();

    private final PostCardPreview picturePreview = new PostCardPreview();
    private final PreviewPostPainter painter = new PreviewPostPainter();

    private final String rawTitle;
    private final String bodyText;
    private final String buttonLabel;
    private final Drawable userIcon;
    private final Drawable communityIcon;

    private String drawnTitle = "";
    private StaticLayout bodyLayout;
    private float titleTop;
    private float titleBaseline;
    private float bodyTop;
    private float bodyLeft;
    private boolean layoutRtl;

    private PreviewLook look = PreviewLook.stock();
    private boolean darkMode;
    private boolean expressiveLoader;
    private float fontScale = 1f;
    private int background;
    private int boxes;
    private int foreground;
    private int muted;
    private int divider;
    private int accentButton;
    private int accentButtonText;
    private int loadingColor;

    private float sceneWidth;
    private float sceneHeight;
    private float scale = 1f;
    private float offsetX;
    private float offsetY;

    private ValueAnimator loaderAnimator;
    private float animFraction;

    public ShapesPreview(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        setClickable(false);
        setFocusable(false);
        setContentDescription(
                BinocularsMods.getString(context, "bin0culars_shapes_preview_description"));

        fillPaint.setStyle(Paint.Style.FILL);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        buttonPaint.setTypeface(Typeface.DEFAULT_BOLD);
        buttonPaint.setTextSize(12f * density);
        buttonPaint.setTextAlign(Paint.Align.CENTER);

        rawTitle = ThemePreview.redditString(
                context, "label_popular_communities", "bin0culars_shapes_preview_title");
        bodyText = BinocularsMods.getString(context, "bin0culars_shapes_preview_body");
        buttonLabel = ThemePreview.redditString(
                context, "action_join", "bin0culars_theme_preview_join");
        userIcon = ThemePreview.loadIcon(context, "icon_user");
        communityIcon = ThemePreview.loadIcon(context, "icon_communities");

        refresh();
    }

    private static double[][] buildShapeRadii() {
        double[][] table = new double[LoadingAnimations.PAGE_SHAPE_COUNT][];
        for (int i = 0; i < table.length; i++) {
            table[i] = LoadingAnimations.pageShapeRadii(i, 1.0);
        }
        return table;
    }

    @Override
    public void refresh() {
        darkMode = ThemePreview.isNightMode(getContext());
        look = PreviewLook.read();
        float rawScale = getResources().getConfiguration().fontScale;
        fontScale = rawScale > 0f ? Math.min(rawScale, MAX_FONT_SCALE) : 1f;
        expressiveLoader = "expressive".equals(BinocularsMods.getChoice("loading_style"));

        background = ThemePatch.getPreviewBackgroundColor(darkMode);
        boxes = ThemePatch.getPreviewSecondaryColor(darkMode);
        foreground = ThemePatch.getPreviewForeground(background);
        muted = ThemeColorMath.setAlphaComponent(
                ThemeColorMath.blendARGB(foreground, background, MUTED_BLEND), 255);
        divider = ThemeColorMath.setAlphaComponent(
                ThemeColorMath.blendARGB(background, foreground, DIVIDER_BLEND), 255);
        double[][] ramp = ThemePatch.readAccentLab();
        accentButton = ThemePatch.getPreviewAccent(
                STOCK_ACCENT_BLUE, ThemePatch.toLab(STOCK_ACCENT_BLUE)[0], ramp);
        accentButtonText = PreviewPostPainter.contrastTextColor(accentButton);
        loadingColor = ThemePatch.getLoadingColor();

        updateLayout();
        invalidate();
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

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        syncAnimatorState();
    }

    @Override
    protected void onDetachedFromWindow() {
        stopAnimator();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE) {
            refresh();
            syncAnimatorState();
        } else {
            stopAnimator();
        }
    }

    @Override
    protected void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        refresh();
    }

    private void syncAnimatorState() {
        boolean shouldRun = isAttachedToWindow()
                && getWindowVisibility() == VISIBLE
                && animatorsEnabled();
        if (shouldRun) {
            if (loaderAnimator == null) {
                loaderAnimator = ValueAnimator.ofFloat(0f, 1f);
                loaderAnimator.setDuration(EXPRESSIVE_DURATION_MS);
                loaderAnimator.setRepeatCount(ValueAnimator.INFINITE);
                loaderAnimator.setRepeatMode(ValueAnimator.RESTART);
                loaderAnimator.setInterpolator(new LinearInterpolator());
                loaderAnimator.addUpdateListener(a -> {
                    animFraction = a.getAnimatedFraction();
                    invalidate();
                });
            }
            if (!loaderAnimator.isStarted()) {
                loaderAnimator.start();
            }
        } else {
            stopAnimator();
        }
    }

    private void stopAnimator() {
        if (loaderAnimator != null) {
            loaderAnimator.cancel();
        }
    }

    private static boolean animatorsEnabled() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ValueAnimator.areAnimatorsEnabled();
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

        float pad = PADDING_DP * density;
        float titleSize = TITLE_SP * density * look.titleFactor * fontScale;
        titlePaint.setTextSize(titleSize);
        titlePaint.setTypeface(look.titleBold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        titlePaint.setColor(foreground);
        titlePaint.setTextAlign(layoutRtl ? Paint.Align.RIGHT : Paint.Align.LEFT);
        titlePaint.getFontMetrics(fontMetrics);

        float titleLineHeight = titleSize * 1.25f;
        titleTop = 14f * density;
        titleBaseline = titleTop + titleLineHeight / 2f - (fontMetrics.ascent + fontMetrics.descent) / 2f;
        float maxTitleW = Math.max(40f * density, sceneWidth - 2f * pad);
        drawnTitle = TextUtils.ellipsize(rawTitle, titlePaint, maxTitleW, TextUtils.TruncateAt.END)
                .toString();

        float loaderSize = LOADER_SIZE_DP * density;
        float loaderRight = sceneWidth - pad;
        float loaderBottom = sceneHeight - 10f * density;
        loaderRect.set(loaderRight - loaderSize, loaderBottom - loaderSize, loaderRight, loaderBottom);

        float menuW = MENU_CARD_WIDTH_DP * density;
        float menuTop = Math.max(56f * density, titleTop + titleLineHeight + 6f * density);
        float maxMenuH = Math.max(0f, loaderRect.top - 6f * density - menuTop);
        float menuH = Math.min(MENU_CARD_HEIGHT_DP * density, maxMenuH);
        float menuLeft = sceneWidth - pad - menuW;
        menuCardRect.set(menuLeft, menuTop, menuLeft + menuW, menuTop + menuH);

        float scaleY = menuH / (MENU_CARD_HEIGHT_DP * density);
        float dotSize = 8f * density * Math.min(1f, scaleY);
        float barH = 6f * density * Math.min(1f, scaleY);
        float innerPad = 10f * density * scaleY;
        float rowPitch = 13f * density * scaleY;
        for (int i = 0; i < 3; i++) {
            float cy = menuTop + innerPad + dotSize / 2f + i * rowPitch;
            float dotLeft = menuLeft + 10f * density;
            menuDots[i].set(dotLeft, cy - dotSize / 2f, dotLeft + dotSize, cy + dotSize / 2f);
            float barLeft = dotLeft + dotSize + 6f * density;
            float barW = Math.min(MENU_BAR_WIDTHS_DP[i] * density, menuCardRect.right - 10f * density - barLeft);
            menuBars[i].set(barLeft, cy - barH / 2f, barLeft + barW, cy + barH / 2f);
        }

        float btnH = 24f * density * Math.min(1f, scaleY);
        float btnBottom = menuCardRect.bottom - innerPad;
        menuButtonRect.set(menuLeft + 10f * density, btnBottom - btnH, menuCardRect.right - 10f * density, btnBottom);

        float bodyMaxW = Math.max(60f * density, menuLeft - pad - 12f * density);
        bodyPaint.setTextSize(BODY_DP * density * fontScale);
        bodyPaint.setTypeface(Typeface.DEFAULT);
        bodyPaint.setColor(foreground);
        bodyTop = Math.max(56f * density, titleTop + titleLineHeight + 6f * density);
        bodyLayout = StaticLayout.Builder.obtain(
                        bodyText, 0, bodyText.length(), bodyPaint, Math.round(bodyMaxW))
                .setAlignment(layoutRtl ? Layout.Alignment.ALIGN_OPPOSITE : Layout.Alignment.ALIGN_NORMAL)
                .setMaxLines(2)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build();
        bodyLeft = layoutRtl ? sceneWidth - pad - bodyMaxW : pad;

        float rowBottom = sceneHeight - 14f * density;
        float picH = PICTURE_H_DP * density;
        float picW = PICTURE_W_DP * density;
        float avatarSize = AVATAR_SIZE_DP * density;
        float avatarTop = rowBottom - picH + (picH - avatarSize) / 2f;
        float gap = 10f * density;

        userAvatarRect.set(pad, avatarTop, pad + avatarSize, avatarTop + avatarSize);
        insetIcon(userIconRect, userAvatarRect, 10f * density);
        float commLeft = userAvatarRect.right + gap;
        communityAvatarRect.set(commLeft, avatarTop, commLeft + avatarSize, avatarTop + avatarSize);
        insetIcon(communityIconRect, communityAvatarRect, 10f * density);
        float picLeft = communityAvatarRect.right + gap;
        pictureRect.set(picLeft, rowBottom - picH, picLeft + picW, rowBottom);

        if (layoutRtl) {
            mirrorRect(userAvatarRect);
            mirrorRect(userIconRect);
            mirrorRect(communityAvatarRect);
            mirrorRect(communityIconRect);
            mirrorRect(pictureRect);
            mirrorRect(menuCardRect);
            for (int i = 0; i < 3; i++) {
                mirrorRect(menuDots[i]);
                mirrorRect(menuBars[i]);
            }
            mirrorRect(menuButtonRect);
            mirrorRect(loaderRect);
        }

        picturePreview.prepare(
                PostCardStylePatch.STYLE_REDDIT,
                PostCardStylePatch.GLASS_FROSTED,
                background,
                darkMode,
                sceneWidth,
                0f,
                pictureRect,
                density,
                look.cornerDp(IMAGE_CORNER_DP));
    }

    private static void insetIcon(RectF out, RectF outer, float inset) {
        out.set(outer.left + inset, outer.top + inset, outer.right - inset, outer.bottom - inset);
    }

    private void mirrorRect(RectF rect) {
        rect.set(sceneWidth - rect.right, rect.top, sceneWidth - rect.left, rect.bottom);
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

            float pad = PADDING_DP * density;
            float titleX = layoutRtl ? sceneWidth - pad : pad;
            titlePaint.setColor(foreground);
            canvas.drawText(drawnTitle, titleX, titleBaseline, titlePaint);

            if (bodyLayout != null) {
                bodyPaint.setColor(foreground);
                canvas.save();
                canvas.translate(bodyLeft, bodyTop);
                bodyLayout.draw(canvas);
                canvas.restore();
            }

            fillPaint.setColor(boxes);
            PreviewPostPainter.drawAvatarShape(canvas, userAvatarRect, look.avatarPercent, fillPaint);
            PreviewPostPainter.drawAvatarShape(canvas, communityAvatarRect, look.avatarPercent, fillPaint);
            drawAvatarIcon(canvas, userIcon, userIconRect, muted, true);
            drawAvatarIcon(canvas, communityIcon, communityIconRect, muted, false);

            picturePreview.drawImage(canvas);

            float menuCorner = look.cornerDp(MENU_CORNER_DP) * density;
            painter.drawCardWithShadow(
                    canvas,
                    menuCardRect,
                    menuCorner,
                    PreviewPostPainter.cardSurfaceColor(background),
                    darkMode,
                    density,
                    fillPaint,
                    false);
            strokePaint.setColor(divider);
            strokePaint.setStrokeWidth(density);
            canvas.drawRoundRect(menuCardRect, menuCorner, menuCorner, strokePaint);

            float barR = 3f * density;
            for (int i = 0; i < 3; i++) {
                fillPaint.setColor(muted);
                canvas.drawOval(menuDots[i], fillPaint);
                fillPaint.setColor(divider);
                canvas.drawRoundRect(menuBars[i], barR, barR, fillPaint);
            }

            fillPaint.setColor(accentButton);
            float btnR = menuButtonRect.height() / 2f;
            canvas.drawRoundRect(menuButtonRect, btnR, btnR, fillPaint);
            buttonPaint.setColor(accentButtonText);
            buttonPaint.getFontMetrics(fontMetrics);
            float btnBaseline = menuButtonRect.centerY()
                    - (fontMetrics.ascent + fontMetrics.descent) / 2f;
            canvas.drawText(buttonLabel, menuButtonRect.centerX(), btnBaseline, buttonPaint);

            drawLoader(canvas);

            strokePaint.setStrokeWidth(density);
            strokePaint.setColor(divider);
            float borderCorner = (VIEW_CORNER_DP - 0.5f) * density;
            canvas.drawRoundRect(sceneBorderRect, borderCorner, borderCorner, strokePaint);
        } finally {
            canvas.restoreToCount(save);
        }
    }

    private void drawAvatarIcon(Canvas canvas, Drawable icon, RectF rect, int tint, boolean isUser) {
        if (icon != null) {
            ThemePreview.drawDrawable(canvas, icon, rect, tint);
            return;
        }
        fillPaint.setColor(tint);
        float cx = rect.centerX();
        if (isUser) {
            float headR = rect.width() * 0.24f;
            canvas.drawCircle(cx, rect.top + headR + density, headR, fillPaint);
            canvas.drawRoundRect(
                    rect.left + 2f * density,
                    rect.centerY() + density,
                    rect.right - 2f * density,
                    rect.bottom,
                    rect.height() * 0.25f,
                    rect.height() * 0.25f,
                    fillPaint);
        } else {
            float r = rect.width() * 0.2f;
            canvas.drawCircle(cx - r * 0.9f, rect.centerY(), r, fillPaint);
            canvas.drawCircle(cx + r * 0.9f, rect.centerY(), r, fillPaint);
        }
    }

    private void drawLoader(Canvas canvas) {
        float cx = loaderRect.centerX();
        float cy = loaderRect.centerY();
        if (expressiveLoader) {
            int count = LoadingAnimations.PAGE_SHAPE_COUNT;
            float pos = animFraction * count;
            int idx = ((int) pos) % count;
            int next = (idx + 1) % count;
            float t = MORPH_EASE.getInterpolation(pos - (int) pos);
            float rotation = (idx + t) * (EXPRESSIVE_TOTAL_ROTATION / count);
            float radius = loaderRect.width() * 0.44f;

            double[] r0 = SHAPE_RADII[idx];
            double[] r1 = SHAPE_RADII[next];
            int points = r0.length;
            morphPath.rewind();
            for (int i = 0; i < points; i++) {
                double angle = 2.0 * Math.PI * i / points;
                float r = (float) ((r0[i] + (r1[i] - r0[i]) * t) * radius);
                float x = r * (float) Math.cos(angle);
                float y = r * (float) Math.sin(angle);
                if (i == 0) {
                    morphPath.moveTo(x, y);
                } else {
                    morphPath.lineTo(x, y);
                }
            }
            morphPath.close();

            canvas.save();
            canvas.translate(cx, cy);
            canvas.rotate(rotation);
            fillPaint.setColor(loadingColor);
            canvas.drawPath(morphPath, fillPaint);
            canvas.restore();
        } else {
            float strokeW = 3f * density;
            float half = loaderRect.width() * 0.36f;
            strokePaint.setColor(muted);
            strokePaint.setStrokeWidth(strokeW);
            float startAngle = animFraction * 360f * DEFAULT_RING_TURNS_PER_CYCLE;
            canvas.drawArc(
                    cx - half,
                    cy - half,
                    cx + half,
                    cy + half,
                    startAngle,
                    DEFAULT_RING_SWEEP,
                    false,
                    strokePaint);
        }
    }
}
