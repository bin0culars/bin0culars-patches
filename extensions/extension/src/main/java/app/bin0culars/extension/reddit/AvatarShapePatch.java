package app.bin0culars.extension.reddit;

import app.bin0culars.extension.reddit.settings.BinocularsMods;

public final class AvatarShapePatch {

    private static final int CORNER_PERCENT = resolveCornerPercent();

    private AvatarShapePatch() {}

    private static int resolveCornerPercent() {
        String choice = BinocularsMods.getChoice("avatar_shape");
        if ("soft_square".equals(choice)) {
            return 36;
        }
        if ("square".equals(choice)) {
            return 22;
        }
        return -1;
    }

    public static int cornerPercent(Enum<?> shape) {
        if (CORNER_PERCENT < 0 || shape == null || !"Circle".equals(shape.name())) {
            return -1;
        }
        return CORNER_PERCENT;
    }
}
