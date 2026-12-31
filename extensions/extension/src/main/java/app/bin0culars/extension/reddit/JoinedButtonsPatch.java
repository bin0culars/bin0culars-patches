package app.bin0culars.extension.reddit;

import app.bin0culars.extension.reddit.settings.BinocularsMods;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

public final class JoinedButtonsPatch {

    static final int FULL = 0;
    static final int START = 1;
    static final int MIDDLE = 2;
    static final int END = 3;

    static final float INNER_DP = 6f;
    static final float GAP_DP = 2f;

    private static final String CHOICE = resolveChoice();
    private static final boolean TONAL = resolveTonal(CHOICE);
    private static final boolean JOINED = resolveJoined(CHOICE);
    private static final float OUTER_DP = 100f;

    private static final PostCardStylePatch.WeakIdentityMap<Integer> POSITIONS =
            new PostCardStylePatch.WeakIdentityMap<>();
    private static final PostCardStylePatch.WeakIdentityMap<Integer> MODIFIERS =
            new PostCardStylePatch.WeakIdentityMap<>();

    private static WeakReference<Object> pillAction;
    private static int current = FULL;
    private static boolean currentKnown;
    private static boolean currentIsPill;
    private static int drawing = FULL;
    private static boolean drawingTonal;
    private static Object startShape;
    private static Object middleShape;
    private static Object endShape;

    private JoinedButtonsPatch() {}

    static String resolveChoice() {
        return BinocularsMods.getChoice("post_button_style");
    }

    static boolean resolveTonal(String choice) {
        return "joined_tonal".equals(choice);
    }

    static boolean resolveJoined(String choice) {
        return "joined".equals(choice) || "joined_tonal".equals(choice);
    }

    static boolean isTonal() {
        return TONAL;
    }

    public static void rowVote(Object vote) {
        if (!JOINED || vote == null) {
            return;
        }
        POSITIONS.put(vote, START);
    }

    public static void rowActions(Object comment, Object repost, Object share, Object mod) {
        if (!JOINED) {
            return;
        }
        if (comment != null) {
            POSITIONS.put(comment, CollapseAllPatch.showsPill(comment) ? MIDDLE : END);
        }
        List<Object> right = new ArrayList<>(3);
        for (Object action : new Object[] {repost, share, mod}) {
            if (action != null) {
                right.add(action);
            }
        }
        int size = right.size();
        for (int i = 0; i < size; i++) {
            int pos = size == 1 ? FULL : (i == 0 ? START : (i == size - 1 ? END : MIDDLE));
            POSITIONS.put(right.get(i), pos);
        }
    }

    static void markCollapsePill(Object action) {
        if (!JOINED || action == null) {
            return;
        }
        pillAction = new WeakReference<>(action);
        POSITIONS.put(action, END);
    }

    public static void enter(Object state) {
        if (!JOINED) {
            return;
        }
        Integer pos = state != null ? POSITIONS.get(state) : null;
        currentKnown = pos != null;
        current = pos != null ? pos : FULL;
        Object pill = pillAction != null ? pillAction.get() : null;
        currentIsPill = state != null && state == pill;
    }

    static int currentPosition() {
        return JOINED ? current : FULL;
    }

    public static Object outerModifier(Object modifier) {
        if (!JOINED || !currentIsPill || modifier == null) {
            return modifier;
        }
        try {
            return padding(modifier, GAP_DP, 0f, 0f, 0f, 0);
        } catch (Throwable ignored) {
            return modifier;
        }
    }

    public static void bind(Object modifier) {
        if (!JOINED) {
            return;
        }
        if (modifier != null && currentKnown) {
            MODIFIERS.put(modifier, current);
        }
        current = FULL;
        currentKnown = false;
        currentIsPill = false;
    }

    public static void beginDraw(Object modifier) {
        if (!JOINED) {
            return;
        }
        Integer pos = modifier != null ? MODIFIERS.get(modifier) : null;
        drawing = pos != null ? pos : FULL;
        drawingTonal = TONAL && pos != null;
    }

    public static long fill(long original) {
        if (!drawingTonal || (original >>> 56) != 0L) {
            return original;
        }
        try {
            return ThemePatch.getTonalColor(GlassNavPatch.isDarkTheme());
        } catch (Throwable ignored) {
            return original;
        }
    }

    public static long outline(long original) {
        return drawingTonal ? 0L : original;
    }

    public static Object border(Object original) {
        return drawingTonal ? null : original;
    }

    public static Object shape(Object original) {
        if (!JOINED) {
            return original;
        }
        int pos = drawing;
        drawing = FULL;
        if (pos == FULL) {
            return original;
        }
        try {
            Object cached = shapeFor(pos);
            return cached != null ? cached : original;
        } catch (Throwable ignored) {
            return original;
        }
    }

    public static float gap(float original) {
        return JOINED ? GAP_DP : original;
    }

    private static Object shapeFor(int pos) {
        switch (pos) {
            case START:
                if (startShape == null) {
                    startShape = keepOriginalShape(OUTER_DP, INNER_DP, INNER_DP, OUTER_DP);
                }
                return startShape;
            case MIDDLE:
                if (middleShape == null) {
                    middleShape = keepOriginalShape(INNER_DP, INNER_DP, INNER_DP, INNER_DP);
                }
                return middleShape;
            case END:
                if (endShape == null) {
                    endShape = keepOriginalShape(INNER_DP, OUTER_DP, OUTER_DP, INNER_DP);
                }
                return endShape;
            default:
                return null;
        }
    }

    private static Object keepOriginalShape(
            float topStart, float topEnd, float bottomEnd, float bottomStart) {
        CornerStylePatch.beginKeepOriginal();
        try {
            return roundedCornerShape(topStart, topEnd, bottomEnd, bottomStart);
        } finally {
            CornerStylePatch.endKeepOriginal();
        }
    }

    static Object padding(
            Object modifier, float start, float top, float end, float bottom, int mask) {
        return modifier;
    }

    static Object roundedCornerShape(
            float topStart, float topEnd, float bottomEnd, float bottomStart) {
        return null;
    }
}
