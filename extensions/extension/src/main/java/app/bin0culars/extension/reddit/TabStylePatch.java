package app.bin0culars.extension.reddit;

import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import app.bin0culars.extension.reddit.settings.BinocularsMods;
import kotlin.jvm.functions.Function1;

public final class TabStylePatch {

    private static final String KEY_TAB_STYLE = "tab_style";
    private static final String KEY_TAB_STYLE_MIGRATED = "tab_style_migrated";
    private static final String CHOICE_DEFAULT = "app_default";
    private static final String CHOICE_FILLED = "filled";
    private static final String CHOICE_GLASS = "glass";
    private static final String CHOICE_GLASS_FILLED = "glass_filled";

    static final float SHAPE_HEIGHT_FRACTION = 0.7f;
    static final float HOME_ROW_EXTRA_HEIGHT_DP = 10f;

    private static final boolean FILLED;
    private static final boolean GLASS;
    private static final long COLOR_WHITE = 0xFFFFFFFF00000000L;
    private static final long COLOR_BLACK = 0xFF00000000000000L;
    private static final float DENSITY = Resources.getSystem().getDisplayMetrics().density;
    private static final float BOX_INSET_X_DP = 3f;
    private static final float BOX_CORNER_DP = 10f;
    private static final float TEXT_HEIGHT_DP = 20f;
    private static final float TEXT_PAD_DP = 4f;
    private static final float MIN_INSET_Y_DP = 2f;
    private static final float HOME_ROW_PADDING_Y_DP = 3f;
    private static final float TOP_BAR_CIRCLE_DP = 48f;
    private static final float TOP_BAR_ROW_THRESHOLD_DP = 44f;
    private static final float TOP_BAR_MATCH_EPSILON_PX = 1.5f;
    private static final int TOP_BAR_HEIGHT_PERCENT = readTopBarHeightPercent();
    private static final Paint BOX_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Path CLIP_PATH = new Path();
    private static final RectF CLIP_RECT = new RectF();
    private static final PostCardStylePatch.WeakIdentityMap<Boolean> GLASS_TABS =
            new PostCardStylePatch.WeakIdentityMap<>();
    private static final int DRAW_BOX = 0;
    private static final int DRAW_PILL = 1;
    private static final int DRAW_GLASS_PILL = 2;
    private static final Function1<Object, Object> BOX_DRAW =
            new Function1<Object, Object>() {
                @Override
                public Object invoke(Object scope) {
                    drawClipped(scope, DRAW_BOX);
                    return null;
                }
            };
    private static final Function1<Object, Object> PILL_DRAW =
            new Function1<Object, Object>() {
                @Override
                public Object invoke(Object scope) {
                    drawClipped(scope, DRAW_PILL);
                    return null;
                }
            };
    private static final Function1<Object, Object> GLASS_PILL_DRAW =
            new Function1<Object, Object>() {
                @Override
                public Object invoke(Object scope) {
                    drawClipped(scope, DRAW_GLASS_PILL);
                    return null;
                }
            };

    private static volatile long selectedColor;

    static {
        migrateTabStyle();
        FILLED = resolveFilled();
        GLASS = resolveGlass();
    }

    private TabStylePatch() {}

    private static void migrateTabStyle() {
        try {
            if (BinocularsMods.getApplicationContext() == null) {
                return;
            }
            if (BinocularsMods.getStoredBoolean(KEY_TAB_STYLE_MIGRATED, false)) {
                return;
            }
            if (!BinocularsMods.hasChoice(KEY_TAB_STYLE, CHOICE_GLASS)) {
                return;
            }
            if (BinocularsMods.isEnabled("glass_navigation_search")
                    && BinocularsMods.getStoredBoolean("glass_top_tabs", true)) {
                String current = BinocularsMods.getStoredString(KEY_TAB_STYLE, CHOICE_DEFAULT);
                if (current == null || current.isEmpty() || CHOICE_DEFAULT.equals(current)) {
                    BinocularsMods.putStoredString(KEY_TAB_STYLE, CHOICE_GLASS);
                } else if (CHOICE_FILLED.equals(current)) {
                    String target = BinocularsMods.hasChoice(KEY_TAB_STYLE, CHOICE_GLASS_FILLED)
                            ? CHOICE_GLASS_FILLED
                            : CHOICE_GLASS;
                    BinocularsMods.putStoredString(KEY_TAB_STYLE, target);
                }
            }
            BinocularsMods.putStoredBoolean(KEY_TAB_STYLE_MIGRATED, true);
        } catch (Throwable ignored) {
        }
    }

    static boolean resolveFilled() {
        String style = BinocularsMods.getChoice(KEY_TAB_STYLE);
        return (CHOICE_FILLED.equals(style) || CHOICE_GLASS_FILLED.equals(style))
                && BinocularsMods.hasChoice(KEY_TAB_STYLE, CHOICE_FILLED);
    }

    static boolean resolveGlass() {
        String style = BinocularsMods.getChoice(KEY_TAB_STYLE);
        return (CHOICE_GLASS.equals(style) || CHOICE_GLASS_FILLED.equals(style))
                && BinocularsMods.hasChoice(KEY_TAB_STYLE, CHOICE_GLASS);
    }

    static boolean isFilled() {
        return FILLED;
    }

    static boolean isGlass() {
        return GLASS;
    }

    static long selectedColor() {
        return selectedColor;
    }

    static void markGlassTab(Object modifier) {
        if (modifier == null) {
            return;
        }
        synchronized (GLASS_TABS) {
            GLASS_TABS.put(modifier, Boolean.TRUE);
        }
    }

    public static float indicatorEdge(float original, float full) {
        return FILLED ? full : original;
    }

    public static float indicatorHeight(float original) {
        // Compose clamps this to the row height.
        return FILLED ? 200f : original;
    }

    public static float indicatorCorner(float original) {
        return FILLED ? 100f : original;
    }

    public static long labelColor(long original, boolean selected) {
        if (!FILLED || !selected || (original & 0x3FL) != 0L) {
            return original;
        }
        selectedColor = original;
        int pill = ((int) (original >>> 32)) | 0xFF000000;
        double whiteContrast = ThemeColorMath.calculateContrast(0xFFFFFFFF, pill);
        if (whiteContrast >= 4.5) {
            return COLOR_WHITE;
        }
        double blackContrast = ThemeColorMath.calculateContrast(0xFF000000, pill);
        return whiteContrast >= blackContrast ? COLOR_WHITE : COLOR_BLACK;
    }

    public static Object tabModifier(Object modifier, boolean selected) {
        if (!FILLED || modifier == null) {
            return modifier;
        }
        try {
            boolean isGlass;
            synchronized (GLASS_TABS) {
                isGlass = Boolean.TRUE.equals(GLASS_TABS.get(modifier));
            }
            return isGlass ? modifier : drawWithContent(modifier, selected ? PILL_DRAW : BOX_DRAW);
        } catch (Throwable ignored) {
            return modifier;
        }
    }

    public static Object indicatorModifier(Object modifier) {
        if (!FILLED || modifier == null) {
            return modifier;
        }
        try {
            return drawWithContent(modifier, PILL_DRAW);
        } catch (Throwable ignored) {
            return modifier;
        }
    }

    private static int readTopBarHeightPercent() {
        try {
            int value = BinocularsMods.getInt("glass_top_tabs_height");
            return value > 0 ? value : 100;
        } catch (Throwable ignored) {
            return 100;
        }
    }

    static boolean plainTopBarTabs() {
        return FILLED && GlassTopTabs.isTabsActive() && !GlassTopTabs.isCapsuleActive();
    }

    private static float topBarTabHeightDp() {
        return TOP_BAR_CIRCLE_DP * TOP_BAR_HEIGHT_PERCENT / 100f;
    }

    private static boolean shouldPadHomeRow() {
        return FILLED && !GlassTopTabs.isTabsActive();
    }

    public static float homeRowHeight(float original) {
        try {
            if (plainTopBarTabs()) {
                return topBarTabHeightDp();
            }
            return shouldPadHomeRow() ? original + HOME_ROW_EXTRA_HEIGHT_DP : original;
        } catch (Throwable ignored) {
            return original;
        }
    }

    public static Object homeRowModifier(Object modifier) {
        try {
            if (!shouldPadHomeRow()) {
                return modifier;
            }
            return padding(modifier, 0f, HOME_ROW_PADDING_Y_DP, 0f, HOME_ROW_PADDING_Y_DP, 0);
        } catch (Throwable ignored) {
            return modifier;
        }
    }

    private static float insetY(float h) {
        if (plainTopBarTabs()) {
            float targetPx = topBarTabHeightDp() * DENSITY;
            if (Math.abs(h - targetPx) < TOP_BAR_MATCH_EPSILON_PX
                    || h > TOP_BAR_ROW_THRESHOLD_DP * DENSITY) {
                return Math.max(0f, (h - targetPx) / 2f);
            }
        }
        float fontScale = Resources.getSystem().getConfiguration().fontScale;
        float target = Math.max(
                h * SHAPE_HEIGHT_FRACTION,
                (TEXT_HEIGHT_DP * fontScale + TEXT_PAD_DP) * DENSITY);
        return Math.max(MIN_INSET_Y_DP * DENSITY, (h - target) / 2f);
    }

    private static Canvas getNativeCanvas(Object scope) {
        Object composeC = composeCanvas(scope);
        return composeC != null ? nativeCanvas(composeC) : null;
    }

    static Object clipToGlassPill(Object modifier) {
        if (modifier == null) {
            return null;
        }
        try {
            return drawWithContent(modifier, GLASS_PILL_DRAW);
        } catch (Throwable ignored) {
            return modifier;
        }
    }

    private static void drawClipped(Object scope, int mode) {
        Canvas canvas = null;
        int save = -1;
        try {
            long size = drawScopeSize(scope);
            float w = Float.intBitsToFloat((int) (size >>> 32));
            float h = Float.intBitsToFloat((int) size);
            float radius = 0f;
            boolean hasBounds = false;
            if (mode == DRAW_GLASS_PILL) {
                hasBounds = GlassTabPill.pillBounds(w, h, CLIP_RECT);
                if (hasBounds) {
                    radius = Math.min(CLIP_RECT.width(), CLIP_RECT.height()) / 2f;
                }
            } else {
                float insetX = BOX_INSET_X_DP * DENSITY;
                float insetY = insetY(h);
                if (w > insetX * 2f && h > insetY * 2f) {
                    CLIP_RECT.set(insetX, insetY, w - insetX, h - insetY);
                    radius = mode == DRAW_BOX ? BOX_CORNER_DP * DENSITY : (h - insetY * 2f) / 2f;
                    hasBounds = true;
                }
            }
            if (hasBounds) {
                canvas = getNativeCanvas(scope);
                if (canvas != null) {
                    CLIP_PATH.reset();
                    CLIP_PATH.addRoundRect(CLIP_RECT, radius, radius, Path.Direction.CW);
                    save = canvas.save();
                    canvas.clipPath(CLIP_PATH);
                    if (mode == DRAW_BOX) {
                        BOX_PAINT.setColor(GlassNavPatch.isDarkTheme() ? 0x1FFFFFFF : 0x12000000);
                        canvas.drawRoundRect(CLIP_RECT, radius, radius, BOX_PAINT);
                    }
                }
            }
        } catch (Throwable ignored) {
            if (canvas != null && save != -1) {
                canvas.restoreToCount(save);
                save = -1;
            }
        }
        try {
            drawContent(scope);
        } finally {
            if (canvas != null && save != -1) {
                canvas.restoreToCount(save);
            }
        }
    }

    static Object padding(
            Object modifier, float start, float top, float end, float bottom, int mask) {
        return modifier;
    }

    private static Object drawWithContent(Object modifier, Object block) {
        return modifier;
    }

    private static void drawContent(Object scope) {}

    private static long drawScopeSize(Object scope) {
        return 0L;
    }

    private static Object composeCanvas(Object scope) {
        return null;
    }

    private static Canvas nativeCanvas(Object c) {
        return null;
    }
}
