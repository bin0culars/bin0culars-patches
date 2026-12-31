package app.bin0culars.extension.reddit;

import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RecordingCanvas;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Build;
import android.text.TextPaint;

final class PreviewPostPainter {

    static final float FEED_VIRTUAL_HEIGHT_DP = 400f;
    static final float COMMENTS_VIRTUAL_HEIGHT_DP = 220f;
    static final float FEED_POST_BOTTOM_DP = 300f;
    static final float STRIP_VISIBLE_DP = 22f;
    static final float STACK_SCALE_STEP = 0.06f;

    private static final float SHADOW_BLUR_DP = 10f;
    private static final float SHADOW_OFFSET_DP = 3f;
    private static final int SHADOW_ALPHA_LIGHT = 70;
    private static final int SHADOW_ALPHA_DARK = 170;

    private static final int TAB_BOX_LIGHT = 0x12000000;
    private static final int TAB_BOX_DARK = 0x1FFFFFFF;
    private static final float TAB_BOX_CORNER_DP = 10f;

    private static final int MAX_STACK = 5;
    private static final int[] COMMENT_LEVELS = {0, 1, 2, 3, 1};
    private static final int[] COMMENT_BARS = {2, 2, 1, 2, 1};
    private static final float[] COMMENT_NAME_W_DP = {62f, 54f, 68f, 50f, 60f};
    private static final float[] COMMENT_LINE1_W_DP = {210f, 185f, 165f, 145f, 190f};
    private static final float[] COMMENT_LINE2_W_DP = {148f, 124f, 0f, 110f, 0f};

    private static final String SECOND_SUBREDDIT = "r/design";
    private static final String SECOND_TITLE = "Clean spacing makes every feed calmer";

    private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stripFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stripDotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stripBarPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path cardPath = new Path();
    private final RectF workRect = new RectF();
    private final RectF shadowRect = new RectF();
    private final RectF stripDotRect = new RectF();
    private final RectF stripBarRect = new RectF();

    private final RectF[] commentAvatars = new RectF[COMMENT_LEVELS.length];
    private final RectF[] commentNames = new RectF[COMMENT_LEVELS.length];
    private final RectF[] commentBar1 = new RectF[COMMENT_LEVELS.length];
    private final RectF[] commentBar2 = new RectF[COMMENT_LEVELS.length];
    private final RectF[] commentRowTopBottom = new RectF[COMMENT_LEVELS.length];

    private float shadowBlurDensity = Float.NaN;
    private final float[] cachedBlurPx = new float[MAX_STACK];
    private final BlurMaskFilter[] cachedBlurFilters = new BlurMaskFilter[MAX_STACK];
    private final RectF secondCardRect = new RectF();
    private final RectF secondAvatarRect = new RectF();
    private final RectF secondNameRect = new RectF();
    private final RectF secondTitleRect = new RectF();

    private boolean stripsDirty = true;
    private Object stripNodesHolder;

    PreviewPostPainter() {
        shadowPaint.setStyle(Paint.Style.FILL);
        shadowPaint.setColor(Color.BLACK);
        stripFillPaint.setStyle(Paint.Style.FILL);
        stripDotPaint.setStyle(Paint.Style.FILL);
        stripBarPaint.setStyle(Paint.Style.FILL);
        dimPaint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < COMMENT_LEVELS.length; i++) {
            commentAvatars[i] = new RectF();
            commentNames[i] = new RectF();
            commentBar1[i] = new RectF();
            commentBar2[i] = new RectF();
            commentRowTopBottom[i] = new RectF();
        }
    }

    void markStripsDirty() {
        stripsDirty = true;
    }

    static void drawAvatarShape(Canvas canvas, RectF rect, int avatarPercent, Paint paint) {
        if (avatarPercent < 0) {
            canvas.drawOval(rect, paint);
        } else {
            float radius = Math.min(rect.width(), rect.height()) * (avatarPercent / 100f);
            canvas.drawRoundRect(rect, radius, radius, paint);
        }
    }

    static int contrastTextColor(int bg) {
        int opaque = bg | 0xFF000000;
        double whiteContrast = ThemeColorMath.calculateContrast(Color.WHITE, opaque);
        if (whiteContrast >= 4.5) {
            return Color.WHITE;
        }
        double blackContrast = ThemeColorMath.calculateContrast(Color.BLACK, opaque);
        return whiteContrast >= blackContrast ? Color.WHITE : Color.BLACK;
    }

    static int tonalPillColor(boolean darkMode, int fallback) {
        try {
            int raw = (int) (ThemePatch.getTonalColor(darkMode) >>> 32);
            return (raw >>> 24) != 0 ? raw : fallback;
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    static int cardSurfaceColor(int background) {
        int a = (background >>> 24) & 0xFF;
        if (a == 0) {
            return background;
        }
        int r = (background >>> 16) & 0xFF;
        int g = (background >>> 8) & 0xFF;
        int b = background & 0xFF;
        double luminance = (0.2126 * r + 0.7152 * g + 0.0722 * b) / 255.0;
        if (luminance > 0.5) {
            r = Math.round(r * 0.95f);
            g = Math.round(g * 0.95f);
            b = Math.round(b * 0.95f);
        } else {
            r = Math.round(r + (255 - r) * 0.09f);
            g = Math.round(g + (255 - g) * 0.09f);
            b = Math.round(b + (255 - b) * 0.09f);
        }
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    static void fillPillRadii(float[] radii, float height, int position, boolean rtl, float density) {
        float outer = height / 2f;
        float inner = Math.min(outer, JoinedButtonsPatch.INNER_DP * density);
        float left = outer;
        float right = outer;
        if (position == JoinedButtonsPatch.START) {
            if (rtl) {
                left = inner;
            } else {
                right = inner;
            }
        } else if (position == JoinedButtonsPatch.END) {
            if (rtl) {
                right = inner;
            } else {
                left = inner;
            }
        } else if (position == JoinedButtonsPatch.MIDDLE) {
            left = inner;
            right = inner;
        }
        radii[0] = left;
        radii[1] = left;
        radii[2] = right;
        radii[3] = right;
        radii[4] = right;
        radii[5] = right;
        radii[6] = left;
        radii[7] = left;
    }

    void drawTabShape(Canvas canvas, RectF rect, boolean selected, int accentColor, boolean darkMode,
            float density, Paint fillPaint) {
        if (selected) {
            fillPaint.setColor(accentColor);
            float radius = rect.height() / 2f;
            canvas.drawRoundRect(rect, radius, radius, fillPaint);
        } else {
            fillPaint.setColor(darkMode ? TAB_BOX_DARK : TAB_BOX_LIGHT);
            float radius = TAB_BOX_CORNER_DP * density;
            canvas.drawRoundRect(rect, radius, radius, fillPaint);
        }
    }

    void ensureShadowFilter(float density) {
        if (shadowBlurDensity != density) {
            shadowBlurDensity = density;
            shadowPaint.setMaskFilter(
                    new BlurMaskFilter(SHADOW_BLUR_DP * density, BlurMaskFilter.Blur.NORMAL));
        }
    }

    void drawCardWithShadow(
            Canvas canvas,
            RectF rect,
            float cornerPx,
            int cardColor,
            boolean darkMode,
            float density,
            Paint fillPaint,
            boolean upwardShadow) {
        ensureShadowFilter(density);
        float offset = SHADOW_OFFSET_DP * density;
        shadowPaint.setAlpha(darkMode ? SHADOW_ALPHA_DARK : SHADOW_ALPHA_LIGHT);
        shadowRect.set(rect.left, rect.top + (upwardShadow ? -offset : offset),
                rect.right, rect.bottom + (upwardShadow ? 0f : offset));
        canvas.drawRoundRect(shadowRect, cornerPx, cornerPx, shadowPaint);

        fillPaint.setColor(cardColor);
        canvas.drawRoundRect(rect, cornerPx, cornerPx, fillPaint);
    }

    void layoutSecondPost(
            float sceneWidth,
            float postBottom,
            PreviewLook look,
            float density,
            boolean rtl) {
        float spacing = look.cards ? look.cardSpacingDp * density : 0f;
        float top = postBottom + (look.cards ? spacing : density);
        float cardLeft = spacing;
        float cardRight = sceneWidth - spacing;
        float cardBottom = FEED_VIRTUAL_HEIGHT_DP * density + 40f * density;
        secondCardRect.set(cardLeft, top, cardRight, cardBottom);

        float innerPad = look.cards ? 12f * density : 16f * density;
        float avatarSize = 20f * density;
        float ax = cardLeft + innerPad;
        float ay = top + 12f * density;
        secondAvatarRect.set(ax, ay, ax + avatarSize, ay + avatarSize);
        secondNameRect.set(ax + avatarSize + 8f * density, ay - 2f * density,
                cardRight - innerPad, ay + avatarSize + 2f * density);
        secondTitleRect.set(ax, ay + avatarSize + 10f * density,
                cardRight - innerPad, ay + avatarSize + 32f * density);

        if (rtl) {
            mirror(secondAvatarRect, sceneWidth);
            mirror(secondNameRect, sceneWidth);
            mirror(secondTitleRect, sceneWidth);
        }
    }

    void drawSecondPost(
            Canvas canvas,
            PreviewLook look,
            int background,
            int boxes,
            int foreground,
            int divider,
            boolean darkMode,
            float density,
            boolean rtl,
            Paint fillPaint,
            TextPaint textPaint,
            Paint.FontMetrics fm) {
        if (look.cards) {
            float corner = look.cardCornerDp * density;
            drawCardWithShadow(canvas, secondCardRect, corner,
                    cardSurfaceColor(background), darkMode, density, fillPaint, false);
        } else {
            fillPaint.setColor(divider);
            canvas.drawRect(0f, secondCardRect.top - density,
                    secondCardRect.right, secondCardRect.top, fillPaint);
        }

        fillPaint.setColor(boxes);
        drawAvatarShape(canvas, secondAvatarRect, look.avatarPercent, fillPaint);

        textPaint.setTextAlign(rtl ? Paint.Align.RIGHT : Paint.Align.LEFT);
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setTextSize(13f * density);
        textPaint.setColor(foreground);
        textPaint.getFontMetrics(fm);
        float nameX = rtl ? secondNameRect.right : secondNameRect.left;
        float nameY = secondNameRect.centerY() - (fm.ascent + fm.descent) / 2f;
        canvas.drawText(SECOND_SUBREDDIT, nameX, nameY, textPaint);

        textPaint.setTextSize(15f * density);
        textPaint.getFontMetrics(fm);
        float titleX = rtl ? secondTitleRect.right : secondTitleRect.left;
        float titleY = secondTitleRect.top - fm.ascent;
        canvas.drawText(SECOND_TITLE, titleX, titleY, textPaint);
    }

    void drawStackedStrips(
            Canvas canvas,
            float sceneWidth,
            float sceneHeight,
            PreviewLook look,
            int background,
            int boxes,
            int divider,
            boolean darkMode,
            float density,
            boolean rtl,
            Paint fillPaint) {
        int count = Math.max(1, Math.min(MAX_STACK, look.stackCount));
        float spacing = look.cardSpacingDp * density;
        float baseWidth = Math.max(40f * density, sceneWidth - 2f * spacing);
        float cornerPx = look.cardCornerDp * density;
        int cardColor = cardSurfaceColor(background);
        int dimColor = darkMode ? Color.BLACK : Color.WHITE;
        boolean useRenderNode = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && canvas.isHardwareAccelerated();

        for (int i = count - 1; i >= 0; i--) {
            float depth = count <= 1 ? 0f : (float) i / (count - 1);
            float scale = 1f - STACK_SCALE_STEP * depth;
            float stripWidth = baseWidth * scale;
            float stripLeft = (sceneWidth - stripWidth) / 2f;
            float stripTop = sceneHeight - (i + 1) * STRIP_VISIBLE_DP * density;
            float stripHeight = sceneHeight - stripTop + cornerPx + 8f * density;
            workRect.set(stripLeft, stripTop, stripLeft + stripWidth, stripTop + stripHeight);

            float blurPx = look.stackBlurDp * depth * density;
            int dimAlpha = Math.round(255f * look.stackDim * depth);

            ensureShadowFilter(density);
            float offset = SHADOW_OFFSET_DP * density;
            shadowPaint.setAlpha(darkMode ? SHADOW_ALPHA_DARK : SHADOW_ALPHA_LIGHT);
            shadowRect.set(workRect.left + 2f * density, workRect.top - offset,
                    workRect.right - 2f * density, workRect.top + 2f * cornerPx + SHADOW_BLUR_DP * density);
            int shadowSave = canvas.save();
            canvas.clipRect(0f, Math.max(0f, workRect.top - SHADOW_BLUR_DP * 2f * density),
                    sceneWidth, sceneHeight);
            cardPath.rewind();
            cardPath.addRoundRect(workRect, cornerPx, cornerPx, Path.Direction.CW);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                canvas.clipOutPath(cardPath);
            }
            canvas.drawRoundRect(shadowRect, cornerPx, cornerPx, shadowPaint);
            canvas.restoreToCount(shadowSave);

            if (useRenderNode && blurPx > 0.5f) {
                drawStripWithRenderNode(
                        canvas, i, workRect, cornerPx, cardColor, boxes, divider,
                        dimColor, dimAlpha, blurPx, look.avatarPercent, density, rtl);
            } else {
                int save = canvas.save();
                canvas.clipPath(cardPath);
                drawStripContent(
                        canvas, i, workRect.left, workRect.top, stripWidth, stripHeight,
                        cornerPx, cardColor, boxes, divider, dimColor, dimAlpha,
                        blurPx, look.avatarPercent, density, rtl, fillPaint);
                canvas.restoreToCount(save);
            }
        }
        stripsDirty = false;
    }

    private void drawStripWithRenderNode(
            Canvas canvas,
            int index,
            RectF rect,
            float cornerPx,
            int cardColor,
            int boxes,
            int divider,
            int dimColor,
            int dimAlpha,
            float blurPx,
            int avatarPercent,
            float density,
            boolean rtl) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return;
        }
        if (stripNodesHolder == null) {
            stripNodesHolder = new RenderNodeHost();
        }
        RenderNodeHost host = (RenderNodeHost) stripNodesHolder;
        host.draw(
                canvas, index, rect, cornerPx, cardColor, boxes, divider,
                dimColor, dimAlpha, blurPx, avatarPercent, density, rtl,
                stripsDirty, this);
    }

    private void drawStripContent(
            Canvas canvas,
            int index,
            float left,
            float top,
            float width,
            float height,
            float cornerPx,
            int cardColor,
            int boxes,
            int divider,
            int dimColor,
            int dimAlpha,
            float blurPx,
            int avatarPercent,
            float density,
            boolean rtl,
            Paint fillPaint) {
        fillPaint.setColor(cardColor);
        canvas.drawRoundRect(left, top, left + width, top + height, cornerPx, cornerPx, fillPaint);

        BlurMaskFilter filter = blurPx > 0.5f ? blurFilterFor(index, blurPx) : null;
        stripDotPaint.setColor(boxes);
        stripDotPaint.setMaskFilter(filter);
        stripBarPaint.setColor(divider);
        stripBarPaint.setMaskFilter(filter);

        float dotSize = 12f * density;
        float dotY = top + (STRIP_VISIBLE_DP * density - dotSize) / 2f;
        float dotX = rtl ? left + width - 12f * density - dotSize : left + 12f * density;
        stripDotRect.set(dotX, dotY, dotX + dotSize, dotY + dotSize);
        drawAvatarShape(canvas, stripDotRect, avatarPercent, stripDotPaint);

        float barH = 6f * density;
        float barW = Math.min(120f * density, width - 52f * density);
        float barY = top + (STRIP_VISIBLE_DP * density - barH) / 2f;
        float barX = rtl ? dotX - 8f * density - barW : dotX + dotSize + 8f * density;
        stripBarRect.set(barX, barY, barX + barW, barY + barH);
        canvas.drawRoundRect(stripBarRect, 3f * density, 3f * density, stripBarPaint);

        if (dimAlpha > 0) {
            dimPaint.setColor(dimColor);
            dimPaint.setAlpha(dimAlpha);
            canvas.drawRoundRect(left, top, left + width, top + height, cornerPx, cornerPx, dimPaint);
        }
    }

    private BlurMaskFilter blurFilterFor(int index, float blurPx) {
        if (Math.abs(cachedBlurPx[index] - blurPx) > 0.25f || cachedBlurFilters[index] == null) {
            cachedBlurPx[index] = blurPx;
            cachedBlurFilters[index] = new BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL);
        }
        return cachedBlurFilters[index];
    }

    void layoutCommentsScene(float sceneWidth, float density, boolean rtl) {
        float baseX = 16f * density;
        float indentStep = 14f * density;
        float avatarSize = 18f * density;
        float barH = 6f * density;
        float y = 12f * density;

        for (int i = 0; i < COMMENT_LEVELS.length; i++) {
            int level = COMMENT_LEVELS[i];
            int bars = COMMENT_BARS[i];
            float rowHeight = (bars == 2 ? 44f : 34f) * density;
            commentRowTopBottom[i].set(0f, y, 0f, y + rowHeight);

            float ax = baseX + level * indentStep;
            float ay = y + 4f * density;
            commentAvatars[i].set(ax, ay, ax + avatarSize, ay + avatarSize);

            float barLeft = ax + avatarSize + 8f * density;
            float maxRight = sceneWidth - 16f * density;
            float nameRight = Math.min(maxRight, barLeft + COMMENT_NAME_W_DP[i] * density);
            float nameY = ay + (avatarSize - barH) / 2f;
            commentNames[i].set(barLeft, nameY, nameRight, nameY + barH);

            float l1Top = ay + avatarSize + 3f * density;
            float l1Right = Math.min(maxRight, barLeft + COMMENT_LINE1_W_DP[i] * density);
            commentBar1[i].set(barLeft, l1Top, l1Right, l1Top + barH);

            if (bars == 2) {
                float l2Top = l1Top + barH + 4f * density;
                float l2Right = Math.min(maxRight, barLeft + COMMENT_LINE2_W_DP[i] * density);
                commentBar2[i].set(barLeft, l2Top, l2Right, l2Top + barH);
            } else {
                commentBar2[i].setEmpty();
            }

            if (rtl) {
                mirror(commentAvatars[i], sceneWidth);
                mirror(commentNames[i], sceneWidth);
                mirror(commentBar1[i], sceneWidth);
                mirror(commentBar2[i], sceneWidth);
            }
            y += rowHeight;
        }
    }

    void drawCommentsScene(
            Canvas canvas,
            float sceneWidth,
            float sceneHeight,
            PreviewLook look,
            int background,
            int boxes,
            int muted,
            int divider,
            int[] indentColors,
            float density,
            boolean rtl,
            Paint fillPaint) {
        fillPaint.setColor(background);
        canvas.drawRect(0f, 0f, sceneWidth, sceneHeight, fillPaint);

        float baseX = 16f * density;
        float indentStep = 14f * density;
        float lineW = 2f * density;
        float lineRadius = density;
        float barRadius = 3f * density;

        for (int i = 0; i < COMMENT_LEVELS.length; i++) {
            int level = COMMENT_LEVELS[i];
            float rowTop = commentRowTopBottom[i].top;
            float rowBottom = commentRowTopBottom[i].bottom;
            for (int k = 0; k < level; k++) {
                float lx = baseX + k * indentStep;
                if (rtl) {
                    lx = sceneWidth - lx - lineW;
                }
                workRect.set(lx, rowTop, lx + lineW, rowBottom - 2f * density);
                fillPaint.setColor(indentColors[k % indentColors.length]);
                canvas.drawRoundRect(workRect, lineRadius, lineRadius, fillPaint);
            }

            fillPaint.setColor(boxes);
            drawAvatarShape(canvas, commentAvatars[i], look.avatarPercent, fillPaint);

            fillPaint.setColor(muted);
            canvas.drawRoundRect(commentNames[i], barRadius, barRadius, fillPaint);

            fillPaint.setColor(divider);
            canvas.drawRoundRect(commentBar1[i], barRadius, barRadius, fillPaint);
            if (!commentBar2[i].isEmpty()) {
                canvas.drawRoundRect(commentBar2[i], barRadius, barRadius, fillPaint);
            }
        }
    }

    private static void mirror(RectF rect, float sceneWidth) {
        if (!rect.isEmpty()) {
            rect.set(sceneWidth - rect.right, rect.top, sceneWidth - rect.left, rect.bottom);
        }
    }

    private static final class RenderNodeHost {
        private final RenderNode[] nodes = new RenderNode[MAX_STACK];
        private final float[] nodeBlur = new float[MAX_STACK];
        private final int[] nodeW = new int[MAX_STACK];
        private final int[] nodeH = new int[MAX_STACK];
        private final Path clipPath = new Path();

        void draw(
                Canvas canvas,
                int index,
                RectF rect,
                float cornerPx,
                int cardColor,
                int boxes,
                int divider,
                int dimColor,
                int dimAlpha,
                float blurPx,
                int avatarPercent,
                float density,
                boolean rtl,
                boolean dirty,
                PreviewPostPainter painter) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                return;
            }
            int w = Math.max(1, (int) Math.ceil(rect.width()));
            int h = Math.max(1, (int) Math.ceil(rect.height()));
            RenderNode node = nodes[index];
            if (node == null) {
                node = new RenderNode("preview_strip_" + index);
                nodes[index] = node;
                dirty = true;
            }
            if (nodeW[index] != w || nodeH[index] != h) {
                node.setPosition(0, 0, w, h);
                nodeW[index] = w;
                nodeH[index] = h;
                dirty = true;
            }
            if (dirty) {
                RecordingCanvas rc = node.beginRecording(w, h);
                try {
                    painter.drawStripContent(
                            rc, index, 0f, 0f, rect.width(), rect.height(),
                            cornerPx, cardColor, boxes, divider, dimColor, dimAlpha,
                            0f, avatarPercent, density, rtl, painter.stripFillPaint);
                } finally {
                    node.endRecording();
                }
            }
            if (Math.abs(nodeBlur[index] - blurPx) > 0.25f) {
                nodeBlur[index] = blurPx;
                node.setRenderEffect(
                        RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP));
            }
            int save = canvas.save();
            clipPath.rewind();
            clipPath.addRoundRect(rect, cornerPx, cornerPx, Path.Direction.CW);
            canvas.clipPath(clipPath);
            canvas.translate(rect.left, rect.top);
            canvas.drawRenderNode(node);
            canvas.restoreToCount(save);
        }
    }
}
