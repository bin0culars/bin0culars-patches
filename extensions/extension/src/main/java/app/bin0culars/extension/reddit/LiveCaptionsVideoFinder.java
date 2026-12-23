package app.bin0culars.extension.reddit;

import android.app.Activity;
import android.graphics.Rect;
import android.graphics.SurfaceTexture;
import android.os.SystemClock;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import java.lang.ref.WeakReference;
import java.util.Locale;
import java.util.WeakHashMap;

final class LiveCaptionsVideoFinder {

    private static final float MIN_VISIBLE_FRACTION = 0.40f;
    private static final long SEARCH_INTERVAL_MS = 250L;
    private static final long PREV_SAMPLE_MAX_AGE_MS = 1000L;
    private static final long CHOSEN_STALE_MS = 3000L;

    private final WeakHashMap<TextureView, TimestampSample> lastTimestamps = new WeakHashMap<>();
    private final int[] location = new int[2];
    private final Rect frameRect = new Rect();

    private WeakReference<View> videoRef;
    private long lastWalkMs;
    private long chosenVideoTimestamp = Long.MIN_VALUE;
    private long chosenLastChangedMs;

    static boolean isFullScreen(Activity activity) {
        return activity != null
                && activity.getClass().getName().toLowerCase(Locale.ROOT).contains("fullbleed");
    }

    void reset() {
        videoRef = null;
        lastWalkMs = 0L;
        chosenVideoTimestamp = Long.MIN_VALUE;
        chosenLastChangedMs = 0L;
    }

    View resolve(View decor, boolean allowSearch, boolean fullScreen, Rect outRect) {
        if (decor == null) {
            return null;
        }
        long now = SystemClock.elapsedRealtime();
        View video = videoRef != null ? videoRef.get() : null;
        boolean videoValid = isVideoCandidateValid(video, fullScreen, outRect);
        boolean chosenFresh = false;
        if (videoValid) {
            if (video instanceof TextureView) {
                SurfaceTexture st = ((TextureView) video).getSurfaceTexture();
                if (st != null) {
                    long ts = st.getTimestamp();
                    if (ts != chosenVideoTimestamp) {
                        chosenVideoTimestamp = ts;
                        chosenLastChangedMs = now;
                    }
                    chosenFresh = chosenLastChangedMs > 0L && (now - chosenLastChangedMs) <= CHOSEN_STALE_MS;
                }
            } else {
                chosenFresh = true;
            }
        }

        if (allowSearch) {
            if (now - lastWalkMs >= SEARCH_INTERVAL_MS) {
                lastWalkMs = now;
                View found = findPlayingVideo(decor, fullScreen, now);
                if (found != null) {
                    video = found;
                    videoRef = new WeakReference<>(found);
                    if (found instanceof TextureView) {
                        TimestampSample sample = lastTimestamps.get((TextureView) found);
                        chosenVideoTimestamp = sample != null ? sample.timestamp : Long.MIN_VALUE;
                        chosenLastChangedMs = now;
                    } else {
                        chosenVideoTimestamp = Long.MIN_VALUE;
                        chosenLastChangedMs = now;
                    }
                    videoValid = isVideoCandidateValid(video, fullScreen, outRect);
                } else if (!videoValid || !chosenFresh) {
                    video = null;
                    videoRef = null;
                    chosenVideoTimestamp = Long.MIN_VALUE;
                    chosenLastChangedMs = 0L;
                    videoValid = false;
                }
            } else if (!videoValid || !chosenFresh) {
                if (!videoValid) {
                    video = null;
                    videoRef = null;
                    chosenVideoTimestamp = Long.MIN_VALUE;
                    chosenLastChangedMs = 0L;
                }
                videoValid = false;
            }
        }

        return videoValid ? video : null;
    }

    private View findPlayingVideo(View root, boolean fullScreen, long now) {
        VideoSearch search = new VideoSearch();
        walkViews(root, fullScreen, now, search);
        if (search.bestChanged != null) {
            return search.bestChanged;
        }
        return search.sawTextureView ? null : search.bestSurface;
    }

    private void walkViews(View node, boolean fullScreen, long now, VideoSearch search) {
        if (node == null || !node.isShown()) {
            return;
        }
        if (node instanceof TextureView) {
            search.sawTextureView = true;
            TextureView tv = (TextureView) node;
            if (tv.isAvailable() && isVideoCandidateValid(tv, fullScreen, search.rect)) {
                long area = (long) search.rect.width() * search.rect.height();
                boolean changed = false;
                SurfaceTexture st = tv.getSurfaceTexture();
                if (st != null) {
                    long ts = st.getTimestamp();
                    TimestampSample prev = lastTimestamps.get(tv);
                    if (prev != null) {
                        boolean recent = (now - prev.sampleTimeMs) <= PREV_SAMPLE_MAX_AGE_MS;
                        if (recent && ts != prev.timestamp) {
                            changed = true;
                        }
                        prev.timestamp = ts;
                        prev.sampleTimeMs = now;
                    } else {
                        lastTimestamps.put(tv, new TimestampSample(ts, now));
                    }
                }
                if (changed && area > search.bestChangedArea) {
                    search.bestChangedArea = area;
                    search.bestChanged = tv;
                }
            }
            return;
        }
        if (node instanceof SurfaceView) {
            if (isVideoCandidateValid(node, fullScreen, search.rect)) {
                long area = (long) search.rect.width() * search.rect.height();
                if (area > search.bestSurfaceArea) {
                    search.bestSurfaceArea = area;
                    search.bestSurface = node;
                }
            }
            return;
        }
        if (node instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) node;
            int count = vg.getChildCount();
            for (int i = 0; i < count; i++) {
                walkViews(vg.getChildAt(i), fullScreen, now, search);
            }
        }
    }

    private boolean isVideoCandidateValid(View v, boolean fullScreen, Rect outRect) {
        if (v == null || !v.isAttachedToWindow() || !v.isShown()) {
            return false;
        }
        if (v instanceof TextureView && !((TextureView) v).isAvailable()) {
            return false;
        }
        int w = v.getWidth();
        int h = v.getHeight();
        if (w <= 0 || h <= 0) {
            return false;
        }
        if (!v.getGlobalVisibleRect(outRect)) {
            return false;
        }
        long totalArea = (long) w * h;
        // Compose crops tall feed videos to a centred 3:4 frame without reporting it to the View.
        if (!fullScreen) {
            int maxFrameH = (int) ((long) w * 4 / 3);
            if (h > maxFrameH) {
                v.getLocationInWindow(location);
                int frameTop = location[1] + (h - maxFrameH) / 2;
                frameRect.set(location[0], frameTop, location[0] + w, frameTop + maxFrameH);
                if (!outRect.intersect(frameRect)) {
                    return false;
                }
                totalArea = (long) w * maxFrameH;
            }
        }
        long visArea = (long) outRect.width() * outRect.height();
        return visArea > 0 && visArea >= totalArea * MIN_VISIBLE_FRACTION;
    }

    private static final class TimestampSample {
        long timestamp;
        long sampleTimeMs;

        TimestampSample(long timestamp, long sampleTimeMs) {
            this.timestamp = timestamp;
            this.sampleTimeMs = sampleTimeMs;
        }
    }

    private static final class VideoSearch {
        final Rect rect = new Rect();
        boolean sawTextureView;
        View bestChanged;
        long bestChangedArea;
        View bestSurface;
        long bestSurfaceArea;
    }
}
