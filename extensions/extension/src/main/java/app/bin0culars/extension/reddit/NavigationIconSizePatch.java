package app.bin0culars.extension.reddit;

import app.bin0culars.extension.reddit.settings.BinocularsMods;

public final class NavigationIconSizePatch {

    private static final int DEFAULT_PERCENT = 100;
    private static final int PERCENT = loadPercent();

    private NavigationIconSizePatch() {}

    private static int loadPercent() {
        try {
            return BinocularsMods.getInt("navigation_icon_size");
        } catch (Throwable ignored) {
            return DEFAULT_PERCENT;
        }
    }

    private static boolean isDefault() {
        return PERCENT == DEFAULT_PERCENT || PERCENT <= 0;
    }

    public static float scale() {
        return isDefault() ? 1f : PERCENT / 100f;
    }

    public static float iconSize(float original) {
        return isDefault() ? original : original * PERCENT / 100f;
    }
}
