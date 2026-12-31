package app.bin0culars.extension.reddit;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.RecordingCanvas;
import android.os.Build;
import app.bin0culars.extension.reddit.settings.BinocularsMods;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import kotlin.jvm.functions.Function1;
import kotlin.jvm.functions.Function2;

public final class PostCardStylePatch {

    static final int STYLE_REDDIT = 0;
    static final int STYLE_FADE = 1;
    static final int STYLE_MATCH = 2;
    static final int STYLE_FULL = 3;

    static final int GLASS_FROSTED = 0;
    static final int GLASS_CLEAR = 1;
    static final int GLASS_COLOUR = 2;

    static final int STYLE = readStyle();
    static final int GLASS = readGlass();

    private static final float BOTTOM_PADDING_DP = 4f;
    private static final int COMPOSABLE_KEY = 0x50435344;
    private static final int MAX_BEFORE_PRUNE = 64;

    private static final int ROLE_TOP_FIRST = 1;
    private static final int ROLE_TOP = 2;
    private static final int ROLE_MEDIA = 3;
    private static final int ROLE_ACTIONS = 4;
    private static final int ROLE_TEXT = 5;

    private static final String[] MEDIA_PREFIXES = {
        "gallery_section_",
        "gallery_with_footer_section_",
        "feed_media_content_self_image_",
        "feed_media_content_video_",
        "feed_media_youtube_video_",
    };
    private static final String ACTIONS_PREFIX = "feed_post_score_action_bar_";
    private static final String SELF_PREFIX = "feed_media_content_self_";
    private static final String SELF_IMAGE_PREFIX = "feed_media_content_self_image_";

    private static final Set<String> PILL_TAGS = STYLE == STYLE_REDDIT
            ? Collections.emptySet()
            : Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
                    "actionBar_vote_button_group",
                    "voteButtonGroup",
                    "actionBar_comment_button",
                    "actionBar_repost_button",
                    "actionBar_share_button",
                    "actionBar_mod_button")));

    private static final WeakIdentityMap<CardState> CARD_STATES = new WeakIdentityMap<>();
    private static final WeakIdentityMap<SectionPlan> SECTION_PLANS = new WeakIdentityMap<>();
    private static final WeakIdentityMap<CardState> ACTIONS_COORDS = new WeakIdentityMap<>();
    private static final WeakIdentityMap<PillState> PILL_COORDS = new WeakIdentityMap<>();

    private static long lastCardColor;
    private static Object cachedBottomAlign;
    private static Context appContext;
    private static boolean youtubeInRepost;

    private PostCardStylePatch() {}

    private static int readStyle() {
        try {
            String choice = BinocularsMods.getChoice("post_card_style");
            if ("fade".equals(choice)) {
                return STYLE_FADE;
            }
            if ("match".equals(choice)) {
                return STYLE_MATCH;
            }
            if ("full".equals(choice)) {
                return STYLE_FULL;
            }
            return STYLE_REDDIT;
        } catch (Throwable ignored) {
            return STYLE_REDDIT;
        }
    }

    private static int readGlass() {
        try {
            String choice = BinocularsMods.getChoice("post_card_glass");
            if ("clear".equals(choice)) {
                return GLASS_CLEAR;
            }
            if ("colour".equals(choice)) {
                return GLASS_COLOUR;
            }
            return GLASS_FROSTED;
        } catch (Throwable ignored) {
            return GLASS_FROSTED;
        }
    }

    public static void observeCardColor(long color) {
        if (STYLE == STYLE_REDDIT) {
            return;
        }
        lastCardColor = color;
    }

    public static boolean insetMedia(boolean inset) {
        if (STYLE == STYLE_REDDIT) {
            return inset;
        }
        return false;
    }

    public static void beginYoutube(Object section) {
        if (STYLE == STYLE_REDDIT) {
            return;
        }
        try {
            SectionPlan plan = section != null ? SECTION_PLANS.get(section) : null;
            youtubeInRepost = plan != null && plan.state.repostInner;
        } catch (Throwable ignored) {
            youtubeInRepost = false;
        }
    }

    public static float youtubeInset(float inset) {
        return STYLE == STYLE_REDDIT ? inset : 0f;
    }

    // Reddit sizes the video from window width, so subtract card spacing and repost padding.
    public static float youtubeWidthInset(float inset) {
        if (STYLE == STYLE_REDDIT) {
            return inset;
        }
        return 2f * FeedCardsPatch.SPACING_DP + (youtubeInRepost ? inset : 0f);
    }

    public static Object youtubeShape(Object modifier) {
        return STYLE == STYLE_REDDIT ? roundMedia(modifier) : modifier;
    }

    public static boolean beginCard(Object self, boolean own) {
        if (STYLE == STYLE_REDDIT) {
            return own;
        }
        try {
            return beginCard(self, cardSections(self), own);
        } catch (Throwable ignored) {
            return own;
        }
    }

    public static boolean beginCard(Object self, List<?> sections, boolean own) {
        if (STYLE == STYLE_REDDIT || sections == null) {
            return own;
        }
        try {
            int count = sections.size();
            int mediaIndex = findEligibleMediaIndex(sections, count);
            if (mediaIndex < 0) {
                for (int i = 0; i < count; i++) {
                    Object section = sections.get(i);
                    if (section != null) {
                        SECTION_PLANS.remove(section);
                    }
                }
                return own;
            }

            String mediaKey = sectionKey(sections.get(mediaIndex));
            if (mediaKey == null) {
                return own;
            }
            int textIndex = -1;
            if (mediaIndex + 1 < count) {
                Object next = sections.get(mediaIndex + 1);
                String nextKey = next != null ? sectionKey(next) : null;
                if (nextKey != null && isTextKey(nextKey)) {
                    textIndex = mediaIndex + 1;
                }
            }
            int actionsIndex = -1;
            int afterMedia = textIndex >= 0 ? textIndex + 1 : mediaIndex + 1;
            if (afterMedia < count) {
                Object next = sections.get(afterMedia);
                String nextKey = next != null ? sectionKey(next) : null;
                if (nextKey != null && nextKey.startsWith(ACTIONS_PREFIX)) {
                    actionsIndex = afterMedia;
                }
            }

            boolean hasText = textIndex >= 0;
            boolean stripBelow = hasText || !mediaKey.startsWith(SELF_IMAGE_PREFIX);
            boolean repostInner = actionsIndex < 0;
            CardState state = CARD_STATES.get(sections);
            if (state == null) {
                Object topState = newFloatState(0f);
                Object widthState = newFloatState(0f);
                Object heightState = newFloatState(0f);
                Object textHeightState = newFloatState(0f);
                Object actionsHeightState = newFloatState(0f);
                if (topState == null || widthState == null || heightState == null
                        || textHeightState == null || actionsHeightState == null) {
                    return own;
                }
                state = new CardState(
                        topState, widthState, heightState, textHeightState, actionsHeightState,
                        stripBelow, hasText, repostInner);
                CARD_STATES.put(sections, state);
            } else {
                state.stripBelow = stripBelow;
                state.hasText = hasText;
                state.repostInner = repostInner;
                if (!hasText && state.textHeight != 0f) {
                    state.textHeight = 0f;
                    setStateValue(state.textHeightState, Float.valueOf(0f));
                }
            }
            state.updateColor(lastCardColor);

            for (int i = 0; i < count; i++) {
                Object section = sections.get(i);
                if (section == null) {
                    continue;
                }
                int role;
                if (i == 0) {
                    role = ROLE_TOP_FIRST;
                } else if (i < mediaIndex) {
                    role = ROLE_TOP;
                } else if (i == mediaIndex) {
                    role = ROLE_MEDIA;
                } else if (i == textIndex) {
                    role = ROLE_TEXT;
                } else if (i == actionsIndex) {
                    role = ROLE_ACTIONS;
                } else {
                    SECTION_PLANS.remove(section);
                    continue;
                }
                SECTION_PLANS.put(section, new SectionPlan(state, role));
            }
            return true;
        } catch (Throwable ignored) {
            return own;
        }
    }

    private static int findEligibleMediaIndex(List<?> sections, int count) {
        int mediaCount = 0;
        int mediaIndex = -1;
        int textIndex = -1;
        int lastKeyedIndex = -1;
        boolean hasActions = false;
        boolean actionsFollowsMedia = false;

        for (int i = 0; i < count; i++) {
            Object section = sections.get(i);
            String key = section != null ? sectionKey(section) : null;
            if (key == null) {
                continue;
            }
            lastKeyedIndex = i;
            if (key.startsWith(ACTIONS_PREFIX)) {
                hasActions = true;
                if (mediaCount == 1
                        && (i == mediaIndex + 1 || (textIndex == mediaIndex + 1 && i == textIndex + 1))) {
                    actionsFollowsMedia = true;
                }
            }
            if (mediaCount == 1 && i == mediaIndex + 1 && isTextKey(key)) {
                textIndex = i;
            }
            if (isMediaKey(key)) {
                mediaCount++;
                mediaIndex = i;
            }
        }

        if (mediaCount != 1 || mediaIndex <= 0) {
            return -1;
        }
        // Style normal cards with an action bar after media (or media + text),
        // and repost inner cards without one.
        int tailIndex = textIndex == mediaIndex + 1 ? textIndex : mediaIndex;
        boolean repostInner = !hasActions && tailIndex == lastKeyedIndex;
        return (actionsFollowsMedia || repostInner) ? mediaIndex : -1;
    }

    public static Object sectionModifier(Object modifier, Object section) {
        if (STYLE == STYLE_REDDIT || modifier == null || section == null) {
            return modifier;
        }
        try {
            SectionPlan plan = SECTION_PLANS.get(section);
            if (plan == null) {
                return modifier;
            }
            CardState state = plan.state;
            switch (plan.role) {
                case ROLE_TOP_FIRST: {
                    Object drawn = drawWithContent(modifier, new TopBackgroundDraw(state));
                    return drawn != null ? drawn : modifier;
                }
                case ROLE_MEDIA: {
                    Object positioned = onPositioned(modifier, new MediaPositioned(state));
                    if (positioned == null) {
                        return modifier;
                    }
                    Object drawn = drawWithContent(positioned, new MediaRecordDraw(state));
                    return drawn != null ? drawn : modifier;
                }
                case ROLE_TEXT: {
                    Object positioned = onPositioned(modifier, new TextPositioned(state));
                    if (positioned == null) {
                        return modifier;
                    }
                    Object drawn = drawWithContent(positioned, new BottomBackgroundDraw(state));
                    return drawn != null ? drawn : positioned;
                }
                case ROLE_ACTIONS: {
                    if (state.stripBelow) {
                        Object positioned = onPositioned(modifier, new ActionsPositioned(state));
                        if (positioned == null) {
                            return modifier;
                        }
                        if (state.hasText) {
                            return positioned;
                        }
                        Object drawn = drawWithContent(positioned, new BottomBackgroundDraw(state));
                        return drawn != null ? drawn : positioned;
                    }
                    Object align = getBottomAlign();
                    if (align == null) {
                        return modifier;
                    }
                    Object zeroH = requiredHeight(modifier, 0f);
                    if (zeroH == null) {
                        return modifier;
                    }
                    Object wrapped = wrapContentHeight(zeroH, align, true);
                    if (wrapped == null) {
                        return modifier;
                    }
                    Object padded = padding(wrapped, 0f, 0f, 0f, BOTTOM_PADDING_DP, 0);
                    Object chain = padded != null ? padded : wrapped;
                    // Put onPositioned last so parentCoords from pills reaches the registered inner coords.
                    Object positioned = onPositioned(chain, new ActionsPositioned(state));
                    return positioned != null ? positioned : chain;
                }
                default:
                    return modifier;
            }
        } catch (Throwable ignored) {
            return modifier;
        }
    }

    public static void drawSection(Object section, Object context, Object composer, int flags) {
        if (STYLE == STYLE_REDDIT) {
            callSection(section, context, composer, flags);
            return;
        }
        Object dark = null;
        Object lambda = null;
        try {
            SectionPlan plan = section != null ? SECTION_PLANS.get(section) : null;
            if (plan != null && needsDarkColors(plan)) {
                dark = darkColors(composer, null, null, null, 0);
                if (dark != null) {
                    lambda = newComposableLambda(
                            COMPOSABLE_KEY, false, new SectionContent(section, context), null);
                }
            }
        } catch (Throwable ignored) {
            dark = null;
            lambda = null;
        }
        if (dark != null && lambda != null) {
            withColors(dark, null, null, null, lambda, composer, 24576, 14);
            return;
        }
        callSection(section, context, composer, flags);
    }

    public static Object tagModifier(Object modifier, String tag) {
        if (STYLE == STYLE_REDDIT || tag == null || modifier == null) {
            return modifier;
        }
        if (!PILL_TAGS.contains(tag)) {
            return modifier;
        }
        try {
            PillState pill = new PillState(JoinedButtonsPatch.currentPosition());
            Object positioned = onPositioned(modifier, pill.onPositioned);
            if (positioned == null) {
                return modifier;
            }
            Object drawn = drawWithContent(positioned, pill.draw);
            return drawn != null ? drawn : modifier;
        } catch (Throwable ignored) {
            return modifier;
        }
    }

    private static boolean needsDarkColors(SectionPlan plan) {
        int role = plan.role;
        if (role == ROLE_TOP_FIRST || role == ROLE_TOP) {
            return STYLE == STYLE_FULL;
        }
        if (role == ROLE_TEXT) {
            return STYLE == STYLE_FULL && Build.VERSION.SDK_INT >= 31;
        }
        if (role == ROLE_ACTIONS) {
            if (JoinedButtonsPatch.isTonal()) {
                return false;
            }
            if (GLASS == GLASS_CLEAR) {
                if (STYLE == STYLE_MATCH && plan.state.stripBelow && !plan.state.draw.isCardDark()) {
                    return false;
                }
                return true;
            }
            return GLASS == GLASS_COLOUR;
        }
        return false;
    }

    private static boolean isTextKey(String key) {
        return key.startsWith(SELF_PREFIX) && !key.startsWith(SELF_IMAGE_PREFIX);
    }

    private static boolean isMediaKey(String key) {
        for (int i = 0; i < MEDIA_PREFIXES.length; i++) {
            if (key.startsWith(MEDIA_PREFIXES[i])) {
                return true;
            }
        }
        return false;
    }

    private static Object getBottomAlign() {
        Object align = cachedBottomAlign;
        if (align == null) {
            align = newBiasVertical(1f, null);
            if (align != null) {
                cachedBottomAlign = align;
            }
        }
        return align;
    }

    private static float readFloatState(Object state) {
        Object raw = stateValue(state);
        return raw instanceof Number ? ((Number) raw).floatValue() : 0f;
    }

    private static boolean coordsAttachedSafe(Object coords) {
        if (coords == null) {
            return false;
        }
        try {
            return coordsAttached(coords);
        } catch (Throwable ignored) {
            return false;
        }
    }

    static boolean isDarkColor(int argb) {
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        return (0.2126 * r + 0.7152 * g + 0.0722 * b) <= 127.5;
    }

    static boolean isAppNightMode() {
        try {
            Context ctx = appContext;
            if (ctx == null) {
                ctx = (Context) Class.forName("android.app.ActivityThread")
                        .getMethod("currentApplication")
                        .invoke(null);
                appContext = ctx;
            }
            Resources res = ctx != null ? ctx.getResources() : Resources.getSystem();
            int uiMode = res.getConfiguration().uiMode;
            return (uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void pruneDetached(WeakIdentityMap<?> map) {
        if (map.size() <= MAX_BEFORE_PRUNE) {
            return;
        }
        map.pruneIf(key -> !coordsAttachedSafe(key));
    }

    private static final class SectionPlan {
        final CardState state;
        final int role;

        SectionPlan(CardState state, int role) {
            this.state = state;
            this.role = role;
        }
    }

    static final class CardState {
        final Object mediaTopState;
        final Object mediaWidthState;
        final Object mediaHeightState;
        final Object textHeightState;
        final Object actionsHeightState;
        final PostCardDraw draw = new PostCardDraw();
        boolean stripBelow;
        boolean hasText;
        boolean repostInner;
        float mediaTop;
        float mediaWidth;
        float mediaHeight;
        float textHeight;
        float actionsWidth;
        float actionsHeight;
        WeakReference<Object> mediaCoords;
        WeakReference<Object> actionsCoords;

        CardState(
                Object mediaTopState,
                Object mediaWidthState,
                Object mediaHeightState,
                Object textHeightState,
                Object actionsHeightState,
                boolean stripBelow,
                boolean hasText,
                boolean repostInner) {
            this.mediaTopState = mediaTopState;
            this.mediaWidthState = mediaWidthState;
            this.mediaHeightState = mediaHeightState;
            this.textHeightState = textHeightState;
            this.actionsHeightState = actionsHeightState;
            this.stripBelow = stripBelow;
            this.hasText = hasText;
            this.repostInner = repostInner;
            boolean dark = isAppNightMode();
            this.draw.setCardColor(dark ? 0xFF121212 : 0xFFFFFFFF, dark);
        }

        void updateColor(long color) {
            if (color == 0L || (color & 0x3FL) != 0L) {
                return;
            }
            int argb = (int) (color >>> 32);
            if ((argb >>> 24) == 0) {
                return;
            }
            argb |= 0xFF000000;
            draw.setCardColor(argb, isDarkColor(argb));
        }

        void setMediaCoords(Object coords) {
            mediaCoords = new WeakReference<>(coords);
        }

        void setActionsCoords(Object coords) {
            Object old = actionsCoords != null ? actionsCoords.get() : null;
            if (old != null && old != coords) {
                ACTIONS_COORDS.remove(old);
            }
            actionsCoords = new WeakReference<>(coords);
            ACTIONS_COORDS.put(coords, this);
            pruneDetached(ACTIONS_COORDS);
        }
    }

    private static final class SectionContent implements Function2<Object, Object, Object> {
        private final Object section;
        private final Object context;

        SectionContent(Object section, Object context) {
            this.section = section;
            this.context = context;
        }

        @Override
        public Object invoke(Object composer, Object changed) {
            callSection(section, context, composer, 0);
            return kotlinUnit(null);
        }
    }

    private static final class TopBackgroundDraw implements Function1<Object, Object> {
        private final CardState state;

        TopBackgroundDraw(CardState state) {
            this.state = state;
        }

        @Override
        public Object invoke(Object scope) {
            try {
                // Reading these states subscribes the top section to media layout updates.
                float mediaTop = readFloatState(state.mediaTopState);
                float mediaW = readFloatState(state.mediaWidthState);
                float mediaH = readFloatState(state.mediaHeightState);
                long size = drawScopeSize(scope);
                float w = Float.intBitsToFloat((int) (size >>> 32));
                if (w <= 0f) {
                    w = mediaW;
                }
                Canvas canvas = nativeCanvas(composeCanvas(scope));
                if (canvas != null && w > 0f && mediaTop > 0f) {
                    state.draw.drawTitleBackground(canvas, w, mediaTop, mediaW, mediaH);
                }
            } catch (Throwable ignored) {
            } finally {
                drawContent(scope);
            }
            return null;
        }
    }

    private static final class MediaPositioned implements Function1<Object, Object> {
        private final CardState state;

        MediaPositioned(CardState state) {
            this.state = state;
        }

        @Override
        public Object invoke(Object coords) {
            if (coords == null) {
                return null;
            }
            try {
                state.setMediaCoords(coords);
                long pos = positionInParent(coords, null);
                float top = Float.intBitsToFloat((int) (pos & 0xFFFFFFFFL));
                long size = coordsSize(coords, null);
                float w = (float) (int) (size >>> 32);
                float h = (float) (int) (size & 0xFFFFFFFFL);
                if (Math.abs(top - state.mediaTop) >= 0.5f) {
                    state.mediaTop = top;
                    setStateValue(state.mediaTopState, Float.valueOf(top));
                }
                if (Math.abs(w - state.mediaWidth) >= 0.5f) {
                    state.mediaWidth = w;
                    setStateValue(state.mediaWidthState, Float.valueOf(w));
                }
                if (Math.abs(h - state.mediaHeight) >= 0.5f) {
                    state.mediaHeight = h;
                    setStateValue(state.mediaHeightState, Float.valueOf(h));
                }
            } catch (Throwable ignored) {
            }
            return null;
        }
    }

    private static final class MediaRecordDraw implements Function1<Object, Object> {
        private final CardState state;

        MediaRecordDraw(CardState state) {
            this.state = state;
        }

        @Override
        public Object invoke(Object scope) {
            boolean drawn = false;
            try {
                float mediaTop = readFloatState(state.mediaTopState);
                // Subscribe to strip heights so the bottom seam draws once known.
                float textH = state.hasText ? readFloatState(state.textHeightState) : 0f;
                float actionsH = state.stripBelow ? readFloatState(state.actionsHeightState) : 0f;
                float stripH = textH + actionsH;
                float stripW = state.stripBelow ? state.actionsWidth : 0f;
                Object cc = composeCanvas(scope);
                Canvas real = cc != null ? nativeCanvas(cc) : null;
                long size = drawScopeSize(scope);
                float wFloat = Float.intBitsToFloat((int) (size >>> 32));
                float hFloat = Float.intBitsToFloat((int) size);
                int w = (int) Math.ceil(wFloat);
                int h = (int) Math.ceil(hFloat);
                if (real == null || !real.isHardwareAccelerated() || w <= 0 || h <= 0) {
                    drawn = true;
                    drawContent(scope);
                    if (real != null && wFloat > 0f && hFloat > 0f) {
                        state.draw.drawMediaOverlay(
                                real, wFloat, hFloat, mediaTop, state.stripBelow, state.hasText, stripW, stripH);
                    }
                    return null;
                }

                RecordingCanvas rec = state.draw.beginMediaRecording(w, h);
                setNativeCanvas(cc, rec);
                try {
                    drawn = true;
                    drawContent(scope);
                } finally {
                    setNativeCanvas(cc, real);
                    state.draw.endMediaRecording();
                }
                state.draw.drawMediaAndOverlay(
                        real, wFloat, hFloat, mediaTop, state.stripBelow, state.hasText, stripW, stripH);
            } catch (Throwable ignored) {
                if (!drawn) {
                    try {
                        drawContent(scope);
                    } catch (Throwable ignored2) {
                    }
                }
            }
            return null;
        }
    }

    private static final class TextPositioned implements Function1<Object, Object> {
        private final CardState state;

        TextPositioned(CardState state) {
            this.state = state;
        }

        @Override
        public Object invoke(Object coords) {
            if (coords == null) {
                return null;
            }
            try {
                long size = coordsSize(coords, null);
                float w = (float) (int) (size >>> 32);
                float h = (float) (int) (size & 0xFFFFFFFFL);
                if (w > 0f && h > 0f) {
                    if (state.actionsWidth <= 0f) {
                        state.actionsWidth = w;
                    }
                    if (Math.abs(h - state.textHeight) >= 0.5f) {
                        state.textHeight = h;
                        setStateValue(state.textHeightState, Float.valueOf(h));
                    }
                }
            } catch (Throwable ignored) {
            }
            return null;
        }
    }

    private static final class ActionsPositioned implements Function1<Object, Object> {
        private final CardState state;

        ActionsPositioned(CardState state) {
            this.state = state;
        }

        @Override
        public Object invoke(Object coords) {
            if (coords == null) {
                return null;
            }
            try {
                state.setActionsCoords(coords);
                if (state.stripBelow) {
                    long size = coordsSize(coords, null);
                    float w = (float) (int) (size >>> 32);
                    float h = (float) (int) (size & 0xFFFFFFFFL);
                    if (w > 0f && h > 0f) {
                        state.actionsWidth = w;
                        if (Math.abs(h - state.actionsHeight) >= 0.5f) {
                            state.actionsHeight = h;
                            setStateValue(state.actionsHeightState, Float.valueOf(h));
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
            return null;
        }
    }

    private static final class BottomBackgroundDraw implements Function1<Object, Object> {
        private final CardState state;

        BottomBackgroundDraw(CardState state) {
            this.state = state;
        }

        @Override
        public Object invoke(Object scope) {
            try {
                // Subscribe to media height and strip heights so bottom blur updates if any resizes.
                readFloatState(state.mediaHeightState);
                float textH = state.hasText ? readFloatState(state.textHeightState) : 0f;
                float actionsH = state.hasText ? readFloatState(state.actionsHeightState) : 0f;
                long size = drawScopeSize(scope);
                float w = Float.intBitsToFloat((int) (size >>> 32));
                float h = state.hasText ? (textH + actionsH) : Float.intBitsToFloat((int) size);
                Canvas canvas = nativeCanvas(composeCanvas(scope));
                if (canvas != null && w > 0f && h > 0f) {
                    state.draw.drawBottomBackground(canvas, w, h, state.hasText, textH);
                }
            } catch (Throwable ignored) {
            } finally {
                drawContent(scope);
            }
            return null;
        }
    }

    static final class PillState {
        final PostCardDraw.PillDraw drawState = new PostCardDraw.PillDraw();
        final int position;
        WeakReference<Object> coordsRef;
        WeakReference<CardState> cardRef;
        boolean lookupDone;
        boolean nested;

        PillState(int position) {
            this.position = position;
        }

        final Function1<Object, Object> onPositioned = coords -> {
            if (coords == null) {
                return null;
            }
            try {
                Object old = coordsRef != null ? coordsRef.get() : null;
                if (old != null && old != coords) {
                    PILL_COORDS.remove(old);
                    lookupDone = false;
                    cardRef = null;
                    nested = false;
                }
                coordsRef = new WeakReference<>(coords);
                PILL_COORDS.put(coords, PillState.this);
                pruneDetached(PILL_COORDS);
            } catch (Throwable ignored) {
            }
            return null;
        };

        final Function1<Object, Object> draw = scope -> {
            try {
                drawGlass(scope);
            } catch (Throwable ignored) {
            } finally {
                drawContent(scope);
            }
            return null;
        };

        private void drawGlass(Object scope) {
            Object pillCoords = coordsRef != null ? coordsRef.get() : null;
            if (!coordsAttachedSafe(pillCoords)) {
                return;
            }
            CardState card = resolveCard(pillCoords);
            if (card == null || nested) {
                return;
            }
            long size = drawScopeSize(scope);
            float w = Float.intBitsToFloat((int) (size >>> 32));
            float h = Float.intBitsToFloat((int) size);
            if (w <= 0f || h <= 0f) {
                return;
            }
            Canvas canvas = nativeCanvas(composeCanvas(scope));
            if (canvas == null) {
                return;
            }
            float textH = card.hasText ? readFloatState(card.textHeightState) : 0f;
            float srcX = 0f;
            float srcY = 0f;
            boolean hasSrc = false;
            Object refCoords = card.stripBelow
                    ? (card.actionsCoords != null ? card.actionsCoords.get() : null)
                    : (card.mediaCoords != null ? card.mediaCoords.get() : null);
            if (coordsAttachedSafe(refCoords)) {
                long pos = localPositionOf(refCoords, pillCoords, 0L);
                srcX = Float.intBitsToFloat((int) (pos >>> 32));
                srcY = Float.intBitsToFloat((int) (pos & 0xFFFFFFFFL));
                hasSrc = true;
            }
            card.draw.drawPillGlass(canvas, drawState, w, h, position, card.stripBelow, textH, srcX, srcY, hasSrc);
        }

        private CardState resolveCard(Object pillCoords) {
            if (lookupDone) {
                CardState cached = cardRef != null ? cardRef.get() : null;
                if (cached == null) {
                    return null;
                }
                Object actionsCoords = cached.actionsCoords != null ? cached.actionsCoords.get() : null;
                if (coordsAttachedSafe(actionsCoords)) {
                    return cached;
                }
                lookupDone = false;
                cardRef = null;
                nested = false;
            }
            boolean isNested = false;
            CardState found = null;
            Object cur = parentCoords(pillCoords);
            int depth = 0;
            while (cur != null && depth < 64) {
                if (!isNested && PILL_COORDS.get(cur) != null) {
                    isNested = true;
                }
                CardState candidate = ACTIONS_COORDS.get(cur);
                if (candidate != null) {
                    found = candidate;
                    break;
                }
                cur = parentCoords(cur);
                depth++;
            }
            nested = isNested;
            cardRef = found != null ? new WeakReference<>(found) : null;
            lookupDone = true;
            return found;
        }
    }

    private interface KeyPredicate {
        boolean test(Object key);
    }

    static final class WeakIdentityMap<V> {
        private final HashMap<IdentityWeakKey, V> map = new HashMap<>();
        private final ReferenceQueue<Object> queue = new ReferenceQueue<>();

        V get(Object key) {
            drain();
            if (key == null) {
                return null;
            }
            return map.get(new IdentityWeakKey(key));
        }

        void put(Object key, V value) {
            drain();
            if (key == null) {
                return;
            }
            map.put(new IdentityWeakKey(key, queue), value);
        }

        void remove(Object key) {
            drain();
            if (key == null) {
                return;
            }
            map.remove(new IdentityWeakKey(key));
        }

        int size() {
            return map.size();
        }

        void pruneIf(KeyPredicate predicate) {
            drain();
            Iterator<Map.Entry<IdentityWeakKey, V>> it = map.entrySet().iterator();
            while (it.hasNext()) {
                Object ref = it.next().getKey().get();
                if (ref == null || predicate.test(ref)) {
                    it.remove();
                }
            }
        }

        private void drain() {
            IdentityWeakKey ref;
            while ((ref = (IdentityWeakKey) queue.poll()) != null) {
                map.remove(ref);
            }
        }
    }

    private static final class IdentityWeakKey extends WeakReference<Object> {
        private final int hash;

        IdentityWeakKey(Object referent) {
            super(referent);
            this.hash = System.identityHashCode(referent);
        }

        IdentityWeakKey(Object referent, ReferenceQueue<Object> queue) {
            super(referent, queue);
            this.hash = System.identityHashCode(referent);
        }

        @Override
        public int hashCode() {
            return hash;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) {
                return true;
            }
            if (!(obj instanceof IdentityWeakKey)) {
                return false;
            }
            Object mine = get();
            return mine != null && mine == ((IdentityWeakKey) obj).get();
        }
    }

    private static List<?> cardSections(Object self) {
        return null;
    }

    private static String sectionKey(Object section) {
        return null;
    }

    private static void callSection(Object section, Object context, Object composer, int flags) {}

    private static Object darkColors(Object composer, Object null1, Object null2, Object null3, int mask) {
        return null;
    }

    private static void withColors(
            Object colors,
            Object null1,
            Object null2,
            Object null3,
            Object content,
            Object composer,
            int flags,
            int mask) {}

    private static Object newComposableLambda(int key, boolean tracked, Object block, Object scratch) {
        return null;
    }

    private static Object kotlinUnit(Object scratch) {
        return null;
    }

    private static Object onPositioned(Object modifier, Object callback) {
        return modifier;
    }

    private static Object wrapContentHeight(Object modifier, Object align, boolean unbounded) {
        return modifier;
    }

    private static Object newBiasVertical(float bias, Object scratch) {
        return null;
    }

    private static Object requiredHeight(Object modifier, float dp) {
        return modifier;
    }

    private static Object padding(
            Object modifier, float start, float top, float end, float bottom, int mask) {
        return modifier;
    }

    private static Object roundMedia(Object modifier) {
        return modifier;
    }

    private static Object parentCoords(Object coords) {
        return null;
    }

    private static long localPositionOf(Object root, Object coords, long zero) {
        return 0L;
    }

    private static long positionInParent(Object coords, Object scratch) {
        return 0L;
    }

    private static boolean coordsAttached(Object coords) {
        return false;
    }

    private static long coordsSize(Object coords, Object scratch) {
        return 0L;
    }

    private static Object newFloatState(float value) {
        return null;
    }

    private static Object stateValue(Object state) {
        return null;
    }

    private static void setStateValue(Object state, Object value) {}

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

    private static Canvas nativeCanvas(Object composeCanvas) {
        return null;
    }

    private static void setNativeCanvas(Object composeCanvas, Canvas canvas) {}
}
