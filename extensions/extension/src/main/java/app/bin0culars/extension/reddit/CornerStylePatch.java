package app.bin0culars.extension.reddit;

import app.bin0culars.extension.reddit.settings.BinocularsMods;

public final class CornerStylePatch {

    static final int MODE_DEFAULT = 0;
    static final int MODE_ROUNDER = 1;
    static final int MODE_EXPRESSIVE = 2;
    private static final int MODE = resolveMode();
    private static volatile Thread keepOriginalThread;

    private CornerStylePatch() {}

    static int resolveMode() {
        String choice = BinocularsMods.getChoice("corner_style");
        if ("rounder".equals(choice)) {
            return MODE_ROUNDER;
        }
        if ("expressive".equals(choice)) {
            return MODE_EXPRESSIVE;
        }
        return MODE_DEFAULT;
    }

    static void beginKeepOriginal() {
        keepOriginalThread = Thread.currentThread();
    }

    static void endKeepOriginal() {
        keepOriginalThread = null;
    }

    static float cornerDp(float dp, int mode) {
        if (mode == MODE_DEFAULT || Float.isNaN(dp) || dp <= 2f || dp >= 32f) {
            return dp;
        }
        float at4 = mode == MODE_EXPRESSIVE ? 7f : 5.5f;
        float at16 = mode == MODE_EXPRESSIVE ? 28f : 22f;
        if (dp <= 4f) {
            return 2f + (dp - 2f) * (at4 - 2f) / 2f;
        }
        if (dp <= 16f) {
            return at4 + (dp - 4f) * (at16 - at4) / 12f;
        }
        return at16 + (dp - 16f) * (32f - at16) / 16f;
    }

    public static float cornerDp(float dp) {
        if (MODE == MODE_DEFAULT || Float.isNaN(dp) || keepOriginalThread == Thread.currentThread()) {
            return dp;
        }
        return cornerDp(dp, MODE);
    }
}
