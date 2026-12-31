package app.bin0culars.extension.reddit;

import android.util.Log;
import app.bin0culars.extension.reddit.settings.BinocularsMods;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class TitleStylePatch {

    private static final String TAG = "bin0culars";
    private static final Pattern FONT_SIZE_PATTERN = Pattern.compile("fontSize=([0-9.]+)\\.sp");
    private static final int HEADING_WEIGHT = 700;
    // Set fontSize (bit 1), fontWeight (bit 2) and lineHeight (bit 17); default the rest.
    private static final int COPY_MASK = 0xFDFFF9;
    private static final float FACTOR = resolveFactor();

    private TitleStylePatch() {}

    private static float resolveFactor() {
        String choice = BinocularsMods.getChoice("title_style");
        if ("larger".equals(choice)) {
            return 1.12f;
        }
        if ("expressive".equals(choice)) {
            return 1.25f;
        }
        return 0f;
    }

    public static Object titleStyle(Object style) {
        if (style == null || FACTOR == 0f) {
            return style;
        }
        try {
            Matcher matcher = FONT_SIZE_PATTERN.matcher(style.toString());
            if (!matcher.find()) {
                return style;
            }
            float size = Float.parseFloat(matcher.group(1));
            if (!(size > 0f)) {
                return style;
            }
            float newSize = roundHalf(size * FACTOR);
            // Compute line height from newSize instead of scaling the old one because Reddit builds a second Typography from the first.
            float newLineHeight = roundHalf(newSize * 1.25f);
            Object updated = copyStyle(
                    style,
                    spToTextUnit(newSize),
                    spToTextUnit(newLineHeight),
                    HEADING_WEIGHT,
                    COPY_MASK);
            return updated != null ? updated : style;
        } catch (Throwable ex) {
            Log.e(TAG, "titleStyle failure", ex);
            return style;
        }
    }

    private static float roundHalf(float value) {
        return Math.round(value * 2f) / 2f;
    }

    private static long spToTextUnit(float sp) {
        return 0x100000000L | (Float.floatToRawIntBits(sp) & 0xFFFFFFFFL);
    }

    private static Object copyStyle(Object style, long fontSize, long lineHeight, int weight, int mask) {
        return null;
    }
}
