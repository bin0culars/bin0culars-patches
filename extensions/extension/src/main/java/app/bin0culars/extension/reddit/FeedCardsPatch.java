package app.bin0culars.extension.reddit;

import app.bin0culars.extension.reddit.settings.BinocularsMods;

public final class FeedCardsPatch {

    private static final boolean ENABLED = BinocularsMods.isEnabled("feed_cards");
    private static final int CORNER_DP = ENABLED ? BinocularsMods.getInt("feed_cards_corner") : 0;
    private static final int SPACING_DP = ENABLED ? BinocularsMods.getInt("feed_cards_spacing") : 0;
    private static volatile Object cachedShape;

    private FeedCardsPatch() {}

    public static Object outerModifier(Object modifier) {
        if (!ENABLED || SPACING_DP <= 0 || modifier == null) {
            return modifier;
        }
        try {
            float horizontal = (float) SPACING_DP;
            float vertical = horizontal / 2f;
            Object padded = padding(modifier, horizontal, vertical);
            return padded != null ? padded : modifier;
        } catch (Throwable ignored) {
            return modifier;
        }
    }

    public static Object cardShape(Object rect) {
        if (!ENABLED || CORNER_DP <= 0) {
            return rect;
        }
        try {
            Object shape = getShape();
            return shape != null ? shape : rect;
        } catch (Throwable ignored) {
            return rect;
        }
    }

    public static Object clipCard(Object modifier) {
        if (!ENABLED || CORNER_DP <= 0 || modifier == null) {
            return modifier;
        }
        try {
            Object shape = getShape();
            if (shape == null) {
                return modifier;
            }
            Object clipped = clip(modifier, shape);
            return clipped != null ? clipped : modifier;
        } catch (Throwable ignored) {
            return modifier;
        }
    }

    public static long cardColor(long color) {
        if (!ENABLED || (color & 0x3FL) != 0L) {
            return color;
        }
        int argb = (int) (color >>> 32);
        int a = (argb >>> 24) & 0xFF;
        if (a == 0) {
            return color;
        }
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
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
        int out = (a << 24) | (r << 16) | (g << 8) | b;
        return ((long) out) << 32;
    }

    public static boolean hideDivider() {
        return ENABLED;
    }

    private static Object getShape() {
        Object shape = cachedShape;
        if (shape == null) {
            shape = roundedShape((float) CORNER_DP, 0);
            if (shape != null) {
                cachedShape = shape;
            }
        }
        return shape;
    }

    // Mask is passed as 0 so the bridge needs no local registers.
    private static Object roundedShape(float r, int mask) {
        return null;
    }

    private static Object clip(Object modifier, Object shape) {
        return modifier;
    }

    private static Object padding(Object modifier, float horizontal, float vertical) {
        return modifier;
    }
}
