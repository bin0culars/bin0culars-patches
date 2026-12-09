package app.bin0culars.extension.reddit;

import android.app.Activity;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.Window;
import app.bin0culars.extension.reddit.settings.BinocularsMods;
import java.lang.ref.WeakReference;
import java.util.WeakHashMap;

public final class DeckShadowOverlay extends Drawable {

    private static final int MAX_RECTS = 3;
    private static final float SHADOW_HEIGHT_DP = 14f;
    private static final float SHADOW_INSET_DP = 10f;
    private static final int ALPHA_LIGHT = 46;
    private static final int ALPHA_NIGHT = 140;
    private static final float DENSITY = Resources.getSystem().getDisplayMetrics().density;
    private static final String COMPOSE_VIEW_SUFFIX = "ComposeView";

    private static WeakReference<Activity> currentActivity = new WeakReference<>(null);
    private static WeakReference<View> cachedHost = new WeakReference<>(null);
    private static final WeakHashMap<View, DeckShadowOverlay> OVERLAYS = new WeakHashMap<>();

    private final WeakReference<View> hostRef;
    private final Paint paint = new Paint();
    private final RectF rect = new RectF();
    private final float[] rects = new float[MAX_RECTS * 3];
    private int count;

    private DeckShadowOverlay(View host) {
        this.hostRef = new WeakReference<>(host);
    }

    public static void onActivityResumed(Activity activity) {
        if (activity == null) {
            return;
        }
        Activity previous = currentActivity.get();
        currentActivity = new WeakReference<>(activity);
        if (previous != activity
                && BinocularsMods.isEnabled("feed_cards")
                && BinocularsMods.isEnabled("feed_cards_stacked")) {
            cachedHost = new WeakReference<>(null);
        }
    }

    static void update(float rootW, float rootH, float[] rects, int count) {
        try {
            int targetW = (int) rootW;
            int targetH = (int) rootH;
            View host = (targetW > 0 && targetH > 0) ? cachedHost.get() : null;
            if (targetW > 0
                    && targetH > 0
                    && (host == null
                            || !host.isShown()
                            || host.getWidth() != targetW
                            || host.getHeight() != targetH)) {
                host = findComposeHost(targetW, targetH);
                if (host != null) {
                    cachedHost = new WeakReference<>(host);
                }
            }
            ViewParent p = host != null ? host.getParent() : null;
            if (targetW <= 0 || targetH <= 0 || host == null || !(p instanceof ViewGroup)) {
                return;
            }
            ViewGroup parent = (ViewGroup) p;
            DeckShadowOverlay overlay = OVERLAYS.get(host);
            if (overlay == null) {
                overlay = new DeckShadowOverlay(host);
                parent.getOverlay().add(overlay);
                OVERLAYS.put(host, overlay);
            }
            overlay.setBounds(0, 0, parent.getWidth(), parent.getHeight());
            overlay.setRects(rects, count);
        } catch (Throwable ignored) {}
    }

    private void setRects(float[] src, int newCount) {
        int clamped = src == null ? 0 : Math.max(0, Math.min(newCount, MAX_RECTS));
        if (src != null && clamped * 3 > src.length) {
            clamped = src.length / 3;
        }
        boolean changed = clamped != count;
        if (!changed) {
            for (int i = 0; i < clamped * 3; i++) {
                if (Math.abs(src[i] - rects[i]) >= 0.5f) {
                    changed = true;
                    break;
                }
            }
        }
        if (!changed) {
            return;
        }
        count = clamped;
        if (clamped > 0) {
            System.arraycopy(src, 0, rects, 0, clamped * 3);
        }
        invalidateSelf();
    }

    private static View findComposeHost(int targetW, int targetH) {
        Activity activity = currentActivity.get();
        if (activity == null) {
            activity = NavigationShortcuts.getCurrentActivity();
        }
        if (activity == null) {
            return null;
        }
        Window window = activity.getWindow();
        if (window == null) {
            return null;
        }
        return findComposeView(window.getDecorView(), targetW, targetH);
    }

    private static View findComposeView(View view, int targetW, int targetH) {
        if (view == null) {
            return null;
        }
        if (view.getClass().getName().endsWith(COMPOSE_VIEW_SUFFIX)
                && view.isShown()
                && view.getWidth() == targetW
                && view.getHeight() == targetH) {
            return view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            int childCount = group.getChildCount();
            for (int i = 0; i < childCount; i++) {
                View match = findComposeView(group.getChildAt(i), targetW, targetH);
                if (match != null) {
                    return match;
                }
            }
        }
        return null;
    }

    @Override
    public void draw(Canvas canvas) {
        View host = hostRef.get();
        if (count <= 0) {
            return;
        }
        if (host == null || !host.isShown() || !host.isAttachedToWindow()) {
            return;
        }
        Resources res = host.getResources();
        boolean night = (res.getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        int shadowColor = Color.argb(night ? ALPHA_NIGHT : ALPHA_LIGHT, 0, 0, 0);
        float h = SHADOW_HEIGHT_DP * DENSITY;
        float inset = SHADOW_INSET_DP * DENSITY;
        float ox = host.getLeft() + host.getTranslationX();
        float oy = host.getTop() + host.getTranslationY();
        for (int i = 0; i < count; i++) {
            int base = i * 3;
            float left = rects[base] + ox + inset;
            float top = rects[base + 1] + oy;
            float right = rects[base + 2] + ox - inset;
            if (right <= left) {
                continue;
            }
            rect.set(left, top - h, right, top);
            paint.setShader(new LinearGradient(
                    0f, top - h, 0f, top, Color.TRANSPARENT, shadowColor, Shader.TileMode.CLAMP));
            canvas.drawRect(rect, paint);
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }

    @Override
    public void setAlpha(int alpha) {}

    @Override
    public void setColorFilter(ColorFilter colorFilter) {}
}
