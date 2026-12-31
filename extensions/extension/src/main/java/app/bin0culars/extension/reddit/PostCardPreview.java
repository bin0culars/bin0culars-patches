package app.bin0culars.extension.reddit;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;

import app.bin0culars.extension.reddit.settings.BinocularsMods;

final class PostCardPreview {

    private static final int SKY_TOP_COLOR = 0xFF8FB2D6;
    private static final int SKY_MID_COLOR = 0xFFE9C9B4;
    private static final int SKY_HORIZON_COLOR = 0xFFF7D9AE;
    private static final int SUN_HALO_COLOR = 0x44FFF6DF;
    private static final int SUN_CORE_COLOR = 0xF2FFF7E0;
    private static final int RIDGE_FAR_COLOR = 0xFF8C9DBB;
    private static final int RIDGE_NEAR_COLOR = 0xFF56708F;
    private static final int WATER_TOP_COLOR = 0xFFE3B99B;
    private static final int WATER_BOTTOM_COLOR = 0xFF23405A;
    private static final int WATER_GLINT_COLOR = 0x44FFF0D4;

    private static final int FULL_TOP_COLOR = 0xC7000000;
    private static final int FULL_MID_COLOR = 0xA8000000;

    private static final int PILL_FROSTED_LIGHT = 0x8FFAFBFE;
    private static final int PILL_FROSTED_DARK = 0x8016191E;
    private static final int PILL_CLEAR = 0x420C1622;
    private static final int PILL_COLOUR = 0xB0234A70;

    private static final float OVERLAP_DP = 24f;
    private static final float MATCH_OVERLAP_DP = 40f;
    private static final float FADE_INSET_DP = 28f;
    private static final float FULL_MID_INSET_DP = 12f;
    private static final float FULL_OVERLAP_DP = 48f;
    private static final float IMAGE_CORNER_DP = 12f;

    private static final int[] SKY_COLORS = {SKY_TOP_COLOR, SKY_MID_COLOR, SKY_HORIZON_COLOR};
    private static final float[] SKY_POSITIONS = {0f, 0.58f, 1f};
    private static final int[] FULL_COLORS = {FULL_TOP_COLOR, FULL_MID_COLOR, 0x00000000};
    private final float[] fullPositions = new float[3];

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint skyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint waterPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint overlayPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pillFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pillRimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pillTopLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Path imageClipPath = new Path();
    private final Path farRidgePath = new Path();
    private final Path nearRidgePath = new Path();
    private final Path pillPath = new Path();
    private final RectF imageRect = new RectF();
    private final RectF rimRect = new RectF();
    private final float[] insetRadii = new float[8];

    private int style = PostCardStylePatch.STYLE_REDDIT;
    private int glass = PostCardStylePatch.GLASS_FROSTED;
    private int background = Color.WHITE;
    private boolean darkMode;
    private float sceneWidth;
    private float sheetTop;
    private float density = 1f;
    private float horizonY;
    private float sunX;
    private float sunY;
    private float sunRadius;
    private float sunHaloRadius;
    private float overlayEndY;

    private float cachedLeft = Float.NaN;
    private float cachedTop = Float.NaN;
    private float cachedRight = Float.NaN;
    private float cachedBottom = Float.NaN;
    private float cachedDensity = Float.NaN;
    private float cachedSheetTop = Float.NaN;
    private float cachedImageCornerDp = Float.NaN;
    private int cachedStyle = -1;
    private int cachedBackground;

    PostCardPreview() {
        fillPaint.setStyle(Paint.Style.FILL);
        skyPaint.setStyle(Paint.Style.FILL);
        waterPaint.setStyle(Paint.Style.FILL);
        overlayPaint.setStyle(Paint.Style.FILL);
        pillFillPaint.setStyle(Paint.Style.FILL);
        pillRimPaint.setStyle(Paint.Style.STROKE);
        pillTopLinePaint.setStyle(Paint.Style.STROKE);
        pillTopLinePaint.setStrokeCap(Paint.Cap.ROUND);
    }

    static int readStyle() {
        String choice = BinocularsMods.getChoice("post_card_style");
        if ("fade".equals(choice)) {
            return PostCardStylePatch.STYLE_FADE;
        }
        if ("match".equals(choice)) {
            return PostCardStylePatch.STYLE_MATCH;
        }
        if ("full".equals(choice)) {
            return PostCardStylePatch.STYLE_FULL;
        }
        return PostCardStylePatch.STYLE_REDDIT;
    }

    static int readGlass() {
        String choice = BinocularsMods.getChoice("post_card_glass");
        if ("clear".equals(choice)) {
            return PostCardStylePatch.GLASS_CLEAR;
        }
        if ("colour".equals(choice)) {
            return PostCardStylePatch.GLASS_COLOUR;
        }
        return PostCardStylePatch.GLASS_FROSTED;
    }

    static boolean isStyled(int style) {
        return style != PostCardStylePatch.STYLE_REDDIT;
    }

    static int pillContentColor(int glass, int themeForeground) {
        if (glass == PostCardStylePatch.GLASS_CLEAR || glass == PostCardStylePatch.GLASS_COLOUR) {
            return Color.WHITE;
        }
        return themeForeground;
    }

    void prepare(
            int style,
            int glass,
            int background,
            boolean darkMode,
            float sceneWidth,
            float sheetTop,
            RectF rect,
            float density) {
        prepare(style, glass, background, darkMode, sceneWidth, sheetTop, rect, density, IMAGE_CORNER_DP);
    }

    void prepare(
            int style,
            int glass,
            int background,
            boolean darkMode,
            float sceneWidth,
            float sheetTop,
            RectF rect,
            float density,
            float imageCornerDp) {
        this.style = style;
        this.glass = glass;
        this.background = background;
        this.darkMode = darkMode;
        this.sceneWidth = sceneWidth;
        this.sheetTop = sheetTop;
        this.density = density;
        this.imageRect.set(rect);

        if (rect.width() <= 0f || rect.height() <= 0f) {
            return;
        }

        boolean rectChanged = cachedLeft != rect.left
                || cachedTop != rect.top
                || cachedRight != rect.right
                || cachedBottom != rect.bottom
                || cachedDensity != density;
        boolean styleChanged = cachedStyle != style
                || cachedBackground != background
                || cachedSheetTop != sheetTop
                || rectChanged;
        boolean cornerChanged = cachedImageCornerDp != imageCornerDp;

        if (rectChanged || cachedStyle != style || cornerChanged) {
            updateSceneGeometry(rect, style == PostCardStylePatch.STYLE_REDDIT, density, imageCornerDp);
        }
        if (styleChanged) {
            updateOverlayShader(style, background, sheetTop, rect.top, density);
        }

        cachedLeft = rect.left;
        cachedTop = rect.top;
        cachedRight = rect.right;
        cachedBottom = rect.bottom;
        cachedDensity = density;
        cachedSheetTop = sheetTop;
        cachedImageCornerDp = imageCornerDp;
        cachedStyle = style;
        cachedBackground = background;
    }

    private void updateSceneGeometry(RectF rect, boolean rounded, float d, float imageCornerDp) {
        float l = rect.left;
        float t = rect.top;
        float r = rect.right;
        float b = rect.bottom;
        float w = rect.width();
        float h = rect.height();

        imageClipPath.rewind();
        if (rounded) {
            float corner = imageCornerDp * d;
            imageClipPath.addRoundRect(rect, corner, corner, Path.Direction.CW);
        } else {
            imageClipPath.addRect(rect, Path.Direction.CW);
        }

        horizonY = t + h * (2f / 3f);
        sunX = l + w * 0.68f;
        sunY = t + h * 0.42f;
        sunRadius = Math.min(w, h) * 0.085f;
        sunHaloRadius = sunRadius * 2.2f;

        skyPaint.setShader(new LinearGradient(
                0f, t, 0f, horizonY, SKY_COLORS, SKY_POSITIONS, Shader.TileMode.CLAMP));
        waterPaint.setShader(new LinearGradient(
                0f, horizonY, 0f, b, WATER_TOP_COLOR, WATER_BOTTOM_COLOR, Shader.TileMode.CLAMP));

        farRidgePath.rewind();
        farRidgePath.moveTo(l, horizonY + d);
        farRidgePath.lineTo(l, horizonY - h * 0.14f);
        farRidgePath.lineTo(l + w * 0.14f, horizonY - h * 0.25f);
        farRidgePath.lineTo(l + w * 0.28f, horizonY - h * 0.13f);
        farRidgePath.lineTo(l + w * 0.44f, horizonY - h * 0.29f);
        farRidgePath.lineTo(l + w * 0.60f, horizonY - h * 0.16f);
        farRidgePath.lineTo(l + w * 0.78f, horizonY - h * 0.22f);
        farRidgePath.lineTo(l + w * 0.91f, horizonY - h * 0.14f);
        farRidgePath.lineTo(r, horizonY - h * 0.18f);
        farRidgePath.lineTo(r, horizonY + d);
        farRidgePath.close();

        nearRidgePath.rewind();
        nearRidgePath.moveTo(l, horizonY + d);
        nearRidgePath.lineTo(l, horizonY - h * 0.08f);
        nearRidgePath.lineTo(l + w * 0.10f, horizonY - h * 0.16f);
        nearRidgePath.lineTo(l + w * 0.24f, horizonY - h * 0.07f);
        nearRidgePath.lineTo(l + w * 0.36f, horizonY - h * 0.15f);
        nearRidgePath.lineTo(l + w * 0.54f, horizonY - h * 0.06f);
        nearRidgePath.lineTo(l + w * 0.70f, horizonY - h * 0.14f);
        nearRidgePath.lineTo(l + w * 0.86f, horizonY - h * 0.08f);
        nearRidgePath.lineTo(r, horizonY - h * 0.12f);
        nearRidgePath.lineTo(r, horizonY + d);
        nearRidgePath.close();
    }

    private void updateOverlayShader(int style, int bg, float sheetTop, float mediaTop, float d) {
        int bgTransparent = bg & 0x00FFFFFF;
        if (style == PostCardStylePatch.STYLE_FADE) {
            float startY = Math.max(sheetTop, mediaTop - FADE_INSET_DP * d);
            overlayEndY = mediaTop + OVERLAP_DP * d;
            overlayPaint.setShader(new LinearGradient(
                    0f, startY, 0f, overlayEndY, bg, bgTransparent, Shader.TileMode.CLAMP));
        } else if (style == PostCardStylePatch.STYLE_MATCH) {
            overlayEndY = mediaTop + MATCH_OVERLAP_DP * d;
            int tint = PostCardDraw.matchTint(
                    SKY_TOP_COLOR, bg, PostCardStylePatch.isDarkColor(bg));
            overlayPaint.setShader(new LinearGradient(
                    0f, mediaTop, 0f, overlayEndY, tint, tint & 0x00FFFFFF, Shader.TileMode.CLAMP));
        } else if (style == PostCardStylePatch.STYLE_FULL) {
            overlayEndY = mediaTop + FULL_OVERLAP_DP * d;
            float span = overlayEndY - sheetTop;
            float midY = Math.max(sheetTop, mediaTop - FULL_MID_INSET_DP * d);
            fullPositions[0] = 0f;
            fullPositions[1] = span > 0f ? (midY - sheetTop) / span : 0f;
            fullPositions[2] = 1f;
            overlayPaint.setShader(new LinearGradient(
                    0f, sheetTop, 0f, overlayEndY, FULL_COLORS, fullPositions, Shader.TileMode.CLAMP));
        } else {
            overlayEndY = sheetTop;
            overlayPaint.setShader(null);
        }
    }

    void drawTitleSky(Canvas canvas, Path sheetClipPath) {
        if (!isStyled(style) || imageRect.top <= sheetTop || sceneWidth <= 0f) {
            return;
        }
        int saveCount = canvas.save();
        if (sheetClipPath != null) {
            canvas.clipPath(sheetClipPath);
        }
        fillPaint.setColor(SKY_TOP_COLOR);
        canvas.drawRect(0f, sheetTop, sceneWidth, imageRect.top, fillPaint);
        canvas.restoreToCount(saveCount);
    }

    void drawImage(Canvas canvas) {
        if (imageRect.width() <= 0f || imageRect.height() <= 0f) {
            return;
        }
        int saveCount = canvas.save();
        canvas.clipPath(imageClipPath);

        canvas.drawRect(imageRect.left, imageRect.top, imageRect.right, horizonY, skyPaint);

        fillPaint.setColor(SUN_HALO_COLOR);
        canvas.drawCircle(sunX, sunY, sunHaloRadius, fillPaint);
        fillPaint.setColor(SUN_CORE_COLOR);
        canvas.drawCircle(sunX, sunY, sunRadius, fillPaint);

        fillPaint.setColor(RIDGE_FAR_COLOR);
        canvas.drawPath(farRidgePath, fillPaint);
        fillPaint.setColor(RIDGE_NEAR_COLOR);
        canvas.drawPath(nearRidgePath, fillPaint);

        canvas.drawRect(imageRect.left, horizonY, imageRect.right, imageRect.bottom, waterPaint);

        fillPaint.setColor(WATER_GLINT_COLOR);
        float glintY = horizonY + (imageRect.bottom - horizonY) * 0.16f;
        float glintW = sunRadius * 1.35f;
        canvas.drawRect(sunX - glintW, glintY, sunX + glintW, glintY + 2f * density, fillPaint);
        glintY += 6f * density;
        glintW *= 0.65f;
        canvas.drawRect(sunX - glintW, glintY, sunX + glintW, glintY + 1.5f * density, fillPaint);

        canvas.restoreToCount(saveCount);
    }

    void drawTitleOverlay(Canvas canvas, Path sheetClipPath) {
        if (!isStyled(style) || imageRect.top <= sheetTop || sceneWidth <= 0f) {
            return;
        }
        int saveCount = canvas.save();
        if (sheetClipPath != null) {
            canvas.clipPath(sheetClipPath);
        }
        if (style == PostCardStylePatch.STYLE_MATCH) {
            fillPaint.setColor(PostCardDraw.matchTint(
                    SKY_TOP_COLOR, background, PostCardStylePatch.isDarkColor(background)));
            canvas.drawRect(0f, sheetTop, sceneWidth, imageRect.top, fillPaint);
            canvas.drawRect(0f, imageRect.top, sceneWidth, Math.min(overlayEndY, imageRect.bottom), overlayPaint);
        } else {
            float endY = Math.min(overlayEndY, imageRect.bottom);
            canvas.drawRect(0f, sheetTop, sceneWidth, endY, overlayPaint);
        }
        canvas.restoreToCount(saveCount);
    }

    void drawMoreIcon(Canvas canvas, RectF rect, int color) {
        float cx = rect.centerX();
        float cy = rect.centerY();
        float dotRadius = 1.6f * density;
        float step = 5f * density;
        fillPaint.setColor(color);
        canvas.drawCircle(cx, cy - step, dotRadius, fillPaint);
        canvas.drawCircle(cx, cy, dotRadius, fillPaint);
        canvas.drawCircle(cx, cy + step, dotRadius, fillPaint);
    }

    void drawGlassPill(Canvas canvas, RectF rect) {
        drawGlassPill(canvas, rect, null);
    }

    void drawGlassPill(Canvas canvas, RectF rect, float[] radii) {
        float radius = rect.height() / 2f;
        int fillColor;
        boolean lightFrosted = glass == PostCardStylePatch.GLASS_FROSTED && !darkMode;
        if (glass == PostCardStylePatch.GLASS_CLEAR) {
            fillColor = PILL_CLEAR;
        } else if (glass == PostCardStylePatch.GLASS_COLOUR) {
            fillColor = PILL_COLOUR;
        } else {
            fillColor = darkMode ? PILL_FROSTED_DARK : PILL_FROSTED_LIGHT;
        }

        pillFillPaint.setColor(fillColor);
        if (radii != null) {
            pillPath.rewind();
            pillPath.addRoundRect(rect, radii, Path.Direction.CW);
            canvas.drawPath(pillPath, pillFillPaint);
        } else {
            canvas.drawRoundRect(rect, radius, radius, pillFillPaint);
        }

        float lineInset = radii != null ? Math.max(radii[0], radii[2]) * 0.6f : radius * 0.6f;
        float lineLeft = rect.left + lineInset;
        float lineRight = rect.right - (radii != null ? Math.max(radii[2], radii[0]) * 0.6f : radius * 0.6f);
        if (lineRight > lineLeft) {
            float lineY = rect.top + 1.5f * density;
            pillTopLinePaint.setStrokeWidth(density);
            pillTopLinePaint.setColor(lightFrosted ? 0xB3FFFFFF : 0x80FFFFFF);
            canvas.drawLine(lineLeft, lineY, lineRight, lineY, pillTopLinePaint);
        }

        float halfStroke = 0.5f * density;
        rimRect.set(rect);
        rimRect.inset(halfStroke, halfStroke);
        pillRimPaint.setStrokeWidth(density);
        pillRimPaint.setColor(lightFrosted ? 0xCCFFFFFF : 0x99FFFFFF);
        if (radii != null) {
            pillPath.rewind();
            for (int i = 0; i < 8; i++) {
                insetRadii[i] = Math.max(0f, radii[i] - halfStroke);
            }
            pillPath.addRoundRect(rimRect, insetRadii, Path.Direction.CW);
            canvas.drawPath(pillPath, pillRimPaint);
        } else {
            float rimRadius = Math.max(0f, radius - halfStroke);
            canvas.drawRoundRect(rimRect, rimRadius, rimRadius, pillRimPaint);
        }
    }
}
