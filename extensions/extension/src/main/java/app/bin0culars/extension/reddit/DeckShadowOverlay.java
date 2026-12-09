package app.bin0culars.extension.reddit;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.WeakHashMap;

public final class DeckShadowOverlay extends Drawable {

    private static final int MAX_RECTS = 3;
    private static final float BLUR_DP = 10f;
    private static final float OFFSET_DP = 3f;
    private static final int ALPHA_LIGHT = 70;
    private static final int ALPHA_NIGHT = 170;
    private static final float DENSITY = Resources.getSystem().getDisplayMetrics().density;
    private static final BlurMaskFilter BLUR_FILTER =
            new BlurMaskFilter(BLUR_DP * DENSITY, BlurMaskFilter.Blur.NORMAL);

    private static WeakReference<Object> cachedRoot = new WeakReference<>(null);
    private static WeakReference<View> cachedOwner = new WeakReference<>(null);
    private static WeakReference<View> lastHost = new WeakReference<>(null);
    private static final WeakHashMap<View, DeckShadowOverlay> OVERLAYS = new WeakHashMap<>();
    private static int backdropId;
    private static boolean backdropResolved;

    private final WeakReference<View> hostRef;
    private final ViewTreeObserver.OnGlobalLayoutListener layoutListener;
    private WeakReference<ViewTreeObserver> observerRef = new WeakReference<>(null);
    private boolean modalVisible;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path cardPath = new Path();
    private final RectF rect = new RectF();
    private final float[] rects = new float[MAX_RECTS * 3];
    private int count;
    private float cornerPx;

    private DeckShadowOverlay(View host) {
        this.hostRef = new WeakReference<>(host);
        paint.setStyle(Paint.Style.FILL);
        paint.setMaskFilter(BLUR_FILTER);
        this.modalVisible = isModalShown(host);
        this.layoutListener = this::updateModalState;
        ViewTreeObserver vto = host.getViewTreeObserver();
        if (vto.isAlive()) {
            vto.addOnGlobalLayoutListener(layoutListener);
            this.observerRef = new WeakReference<>(vto);
        }
    }

    private void detach(View host) {
        if (host instanceof ViewGroup) {
            ((ViewGroup) host).getOverlay().remove(this);
        }
        ViewTreeObserver registered = observerRef.get();
        if (registered != null && registered.isAlive()) {
            registered.removeOnGlobalLayoutListener(layoutListener);
        }
        ViewTreeObserver current = host.getViewTreeObserver();
        if (current != registered && current.isAlive()) {
            current.removeOnGlobalLayoutListener(layoutListener);
        }
    }

    private void updateModalState() {
        try {
            View host = hostRef.get();
            if (host == null) {
                return;
            }
            boolean modal = isModalShown(host);
            if (modal != modalVisible) {
                modalVisible = modal;
                invalidateSelf();
            }
        } catch (Throwable ignored) {}
    }

    private static boolean isModalShown(View host) {
        int id = resolveBackdropId(host);
        View root = host.getRootView();
        View v;
        return id != 0 && root != null && (v = root.findViewById(id)) != null && v.isShown();
    }

    private static int resolveBackdropId(View host) {
        if (backdropResolved) {
            return backdropId;
        }
        Context context = host.getContext();
        Resources res = host.getResources();
        if (context == null || res == null) {
            return 0;
        }
        int id = res.getIdentifier("screen_modal_backdrop", "id", context.getPackageName());
        if (id == 0) {
            id = res.getIdentifier("screen_modal_backdrop", "id", "com.reddit.frontpage");
        }
        backdropId = id;
        backdropResolved = true;
        return id;
    }

    static void update(
            Object rootCoords, float rootW, float rootH, float[] rects, int count, float cornerPx) {
        try {
            if (rootCoords == null || rootW <= 0f || rootH <= 0f) {
                return;
            }
            View owner = cachedOwner.get();
            if (rootCoords != cachedRoot.get() || owner == null) {
                owner = findOwnerView(rootCoords);
                cachedRoot = new WeakReference<>(rootCoords);
                cachedOwner = new WeakReference<>(owner);
            }
            if (owner == null) {
                return;
            }
            ViewParent parent = owner.getParent();
            View host = parent instanceof ViewGroup ? (ViewGroup) parent : owner;
            if (!(host instanceof ViewGroup)) {
                return;
            }
            View prev = lastHost.get();
            if (prev != null && prev != host) {
                DeckShadowOverlay prevOverlay = OVERLAYS.remove(prev);
                if (prevOverlay != null) {
                    prevOverlay.detach(prev);
                }
            }
            lastHost = new WeakReference<>(host);
            DeckShadowOverlay overlay = OVERLAYS.get(host);
            if (overlay == null) {
                overlay = new DeckShadowOverlay(host);
                ((ViewGroup) host).getOverlay().add(overlay);
                OVERLAYS.put(host, overlay);
            }
            overlay.setBounds(0, 0, host.getWidth(), host.getHeight());
            overlay.setRects(rects, count, cornerPx);
        } catch (Throwable ignored) {}
    }

    private void setRects(float[] src, int newCount, float newCornerPx) {
        int clamped = src == null ? 0 : Math.max(0, Math.min(newCount, MAX_RECTS));
        if (src != null && clamped * 3 > src.length) {
            clamped = src.length / 3;
        }
        boolean changed = clamped != count || newCornerPx != cornerPx;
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
        cornerPx = newCornerPx;
        if (clamped > 0) {
            System.arraycopy(src, 0, rects, 0, clamped * 3);
        }
        invalidateSelf();
    }

    private static View findOwnerView(Object rootCoords) {
        if (rootCoords == null) {
            return null;
        }
        try {
            for (Class<?> c1 = rootCoords.getClass();
                    c1 != null && c1 != Object.class;
                    c1 = c1.getSuperclass()) {
                for (Field f1 : c1.getDeclaredFields()) {
                    if (f1.getType().isPrimitive() || Modifier.isStatic(f1.getModifiers())) {
                        continue;
                    }
                    f1.setAccessible(true);
                    Object a = f1.get(rootCoords);
                    if (!isTraversable(a)) {
                        continue;
                    }
                    if (a instanceof View) {
                        return (View) a;
                    }
                    for (Class<?> c2 = a.getClass();
                            c2 != null && c2 != Object.class;
                            c2 = c2.getSuperclass()) {
                        for (Field f2 : c2.getDeclaredFields()) {
                            if (f2.getType().isPrimitive() || Modifier.isStatic(f2.getModifiers())) {
                                continue;
                            }
                            f2.setAccessible(true);
                            Object b = f2.get(a);
                            if (b instanceof View) {
                                return (View) b;
                            }
                        }
                    }
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static boolean isTraversable(Object value) {
        return value != null
                && !(value instanceof String)
                && !(value instanceof Number)
                && !value.getClass().isArray();
    }

    @Override
    public void draw(Canvas canvas) {
        try {
            if (modalVisible) {
                return;
            }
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
            paint.setColor(Color.argb(night ? ALPHA_NIGHT : ALPHA_LIGHT, 0, 0, 0));
            float r = cornerPx;
            float blur = BLUR_DP * DENSITY;
            float offset = OFFSET_DP * DENSITY;
            float inset = 2f * DENSITY;
            float hostHeight = host.getHeight();
            for (int i = 0; i < count; i++) {
                int base = i * 3;
                float left = rects[base];
                float top = rects[base + 1];
                float right = rects[base + 2];
                if (right - inset <= left + inset) {
                    continue;
                }
                int saveCount = canvas.save();
                try {
                    canvas.clipRect(
                            left - blur * 2f,
                            top - blur * 3f,
                            right + blur * 2f,
                            top + r + blur);
                    cardPath.reset();
                    rect.set(left, top, right, top + hostHeight);
                    cardPath.addRoundRect(rect, r, r, Path.Direction.CW);
                    canvas.clipOutPath(cardPath);
                    rect.set(left + inset, top - offset, right - inset, top + r * 2f + blur);
                    canvas.drawRoundRect(rect, r, r, paint);
                } finally {
                    canvas.restoreToCount(saveCount);
                }
            }
        } catch (Throwable ignored) {}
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
