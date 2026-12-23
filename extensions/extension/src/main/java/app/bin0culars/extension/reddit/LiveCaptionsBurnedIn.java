package app.bin0culars.extension.reddit;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.TextureView;
import android.view.View;
import com.google.mlkit.common.MlKitException;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class LiveCaptionsBurnedIn {

    interface Listener {
        void onBurnedInFound(String videoKey);
    }

    private static final long SAMPLE_INTERVAL_MS = 700L;
    private static final long UNAVAILABLE_RETRY_MS = 10000L;
    private static final int MAX_SAMPLES_PER_VIDEO = 40;
    private static final int MAX_BITMAP_WIDTH = 640;
    private static final int MAX_KNOWN_KEYS = 200;

    private final Listener listener;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService ocrExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "live-captions-ocr");
        t.setDaemon(true);
        return t;
    });

    private final Object stateLock = new Object();
    private final LiveCaptionsBurnedInRules rules = new LiveCaptionsBurnedInRules();
    private final Map<String, Boolean> knownBurnedInKeys = new LinkedHashMap<String, Boolean>(
            16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
            return size() > MAX_KNOWN_KEYS;
        }
    };
    private final int[] viewLocation = new int[2];
    private final Rect viewRect = new Rect();
    private final Rect srcCropRect = new Rect();
    private final Rect dstCropRect = new Rect();

    private TextRecognizer recognizer;
    private Bitmap fullBitmap;
    private Bitmap cropBitmap;
    private Canvas cropCanvas;
    private volatile boolean disabledForProcess;
    private volatile boolean closed;

    // Guarded by stateLock.
    private int videoGen;
    private boolean inFlight;
    private boolean reading;
    private int sampleCount;
    private long lastSampleStartMs;
    private long modelRetryAfterMs;
    private String lastVideoKey;

    LiveCaptionsBurnedIn(Listener listener) {
        this.listener = listener;
    }

    boolean isKnownBurnedIn(String videoKey) {
        if (videoKey == null || videoKey.isEmpty()) {
            return false;
        }
        synchronized (stateLock) {
            return knownBurnedInKeys.containsKey(videoKey);
        }
    }

    void onVideoChanged() {
        synchronized (stateLock) {
            videoGen++;
            inFlight = false;
            // Do not clear reading here; ML Kit may still read the reused bitmap.
            sampleCount = 0;
            lastSampleStartMs = 0L;
            lastVideoKey = null;
            rules.reset();
        }
    }

    void onSpokenText(String text) {
        if (text == null || text.isEmpty() || disabledForProcess || closed) {
            return;
        }
        long now = SystemClock.elapsedRealtime();
        String newlyFound = null;
        String videoKey = null;
        synchronized (stateLock) {
            String before = rules.getFoundReason();
            rules.onSpoken(text, now);
            String after = rules.getFoundReason();
            if (LiveCaptionsBurnedInRules.FOUND_NONE.equals(before)
                    && !LiveCaptionsBurnedInRules.FOUND_NONE.equals(after)) {
                newlyFound = after;
                videoKey = lastVideoKey;
                if (videoKey != null && !videoKey.isEmpty()) {
                    knownBurnedInKeys.put(videoKey, Boolean.TRUE);
                }
            }
        }
        if (newlyFound != null) {
            notifyFound(videoKey);
        }
    }

    void onFrameTick(View video, Rect visibleRect, String videoKey) {
        if (closed || disabledForProcess || !(video instanceof TextureView) || visibleRect == null) {
            return;
        }
        TextureView tv = (TextureView) video;
        if (!tv.isAvailable()) {
            return;
        }
        long now = SystemClock.elapsedRealtime();
        int currentGen;
        synchronized (stateLock) {
            if (!LiveCaptionsBurnedInRules.FOUND_NONE.equals(rules.getFoundReason())) {
                return;
            }
            if (inFlight || reading || sampleCount >= MAX_SAMPLES_PER_VIDEO) {
                return;
            }
            if (modelRetryAfterMs > 0L && now < modelRetryAfterMs) {
                return;
            }
            if (lastSampleStartMs > 0L && now - lastSampleStartMs < SAMPLE_INTERVAL_MS) {
                return;
            }
            inFlight = true;
            lastSampleStartMs = now;
            lastVideoKey = videoKey;
            sampleCount++;
            currentGen = videoGen;
        }

        Bitmap bmp;
        try {
            bmp = captureFrame(tv, visibleRect);
        } catch (Throwable t) {
            finishSampleFailure(currentGen, t, false);
            return;
        }
        if (bmp == null) {
            synchronized (stateLock) {
                if (currentGen == videoGen) {
                    inFlight = false;
                }
            }
            return;
        }

        TextRecognizer client;
        try {
            client = ensureRecognizer(tv.getContext());
        } catch (Throwable t) {
            finishSampleFailure(currentGen, t, false);
            return;
        }

        final int frameW = bmp.getWidth();
        final int frameH = bmp.getHeight();
        try {
            InputImage image = InputImage.fromBitmap(bmp, 0);
            synchronized (stateLock) {
                reading = true;
            }
            client.process(image)
                    .addOnSuccessListener(ocrExecutor, result ->
                            onOcrSuccess(currentGen, videoKey, result, frameW, frameH))
                    .addOnFailureListener(ocrExecutor, error ->
                            finishSampleFailure(currentGen, error, true));
        } catch (Throwable t) {
            finishSampleFailure(currentGen, t, true);
        }
    }

    void close() {
        closed = true;
        TextRecognizer client = recognizer;
        recognizer = null;
        if (client != null) {
            try {
                client.close();
            } catch (Throwable ignored) {
            }
        }
        ocrExecutor.shutdownNow();
        boolean canRecycle;
        synchronized (stateLock) {
            canRecycle = !reading;
        }
        if (canRecycle) {
            recycleBitmaps();
        }
    }

    private void recycleBitmaps() {
        if (fullBitmap != null) {
            fullBitmap.recycle();
            fullBitmap = null;
        }
        if (cropBitmap != null) {
            cropBitmap.recycle();
            cropBitmap = null;
        }
        cropCanvas = null;
    }

    private TextRecognizer ensureRecognizer(Context context) {
        if (recognizer == null) {
            MlKitInit.ensure(context);
            recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        }
        return recognizer;
    }

    private Bitmap captureFrame(TextureView tv, Rect visibleRect) {
        int viewW = tv.getWidth();
        int viewH = tv.getHeight();
        if (viewW <= 0 || viewH <= 0) {
            return null;
        }
        int targetW = Math.min(viewW, MAX_BITMAP_WIDTH);
        int targetH = Math.max(1, Math.round((float) viewH * targetW / viewW));
        if (fullBitmap == null
                || fullBitmap.isRecycled()
                || fullBitmap.getWidth() != targetW
                || fullBitmap.getHeight() != targetH) {
            if (fullBitmap != null) {
                fullBitmap.recycle();
            }
            fullBitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888);
        }
        Bitmap captured = tv.getBitmap(fullBitmap);
        if (captured == null) {
            return null;
        }

        tv.getLocationInWindow(viewLocation);
        viewRect.set(viewLocation[0], viewLocation[1], viewLocation[0] + viewW, viewLocation[1] + viewH);
        if (!viewRect.intersect(visibleRect)) {
            return null;
        }
        int cropLeftPx = viewRect.left - viewLocation[0];
        int cropTopPx = viewRect.top - viewLocation[1];
        int cropRightPx = viewRect.right - viewLocation[0];
        int cropBottomPx = viewRect.bottom - viewLocation[1];
        if (cropLeftPx <= 0 && cropTopPx <= 0 && cropRightPx >= viewW && cropBottomPx >= viewH) {
            return captured;
        }

        float scaleX = (float) targetW / viewW;
        float scaleY = (float) targetH / viewH;
        int sx = clamp(Math.round(cropLeftPx * scaleX), 0, targetW - 1);
        int sy = clamp(Math.round(cropTopPx * scaleY), 0, targetH - 1);
        int sr = clamp(Math.round(cropRightPx * scaleX), sx + 1, targetW);
        int sb = clamp(Math.round(cropBottomPx * scaleY), sy + 1, targetH);
        int cw = sr - sx;
        int ch = sb - sy;
        if (cw <= 0 || ch <= 0) {
            return captured;
        }
        if (cropBitmap == null
                || cropBitmap.isRecycled()
                || cropBitmap.getWidth() != cw
                || cropBitmap.getHeight() != ch) {
            if (cropBitmap != null) {
                cropBitmap.recycle();
            }
            cropBitmap = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888);
            cropCanvas = new Canvas(cropBitmap);
        } else if (cropCanvas == null) {
            cropCanvas = new Canvas(cropBitmap);
        }
        srcCropRect.set(sx, sy, sr, sb);
        dstCropRect.set(0, 0, cw, ch);
        cropCanvas.drawBitmap(captured, srcCropRect, dstCropRect, null);
        return cropBitmap;
    }

    private void onOcrSuccess(
            int currentGen,
            String videoKey,
            Text result,
            int frameW,
            int frameH) {
        String newlyFound = null;
        boolean recycleAfter = false;
        synchronized (stateLock) {
            reading = false;
            if (closed) {
                recycleAfter = true;
            }
            if (currentGen != videoGen) {
                if (recycleAfter) {
                    recycleBitmaps();
                }
                return;
            }
            inFlight = false;
            if (!LiveCaptionsBurnedInRules.FOUND_NONE.equals(rules.getFoundReason())) {
                if (recycleAfter) {
                    recycleBitmaps();
                }
                return;
            }

            List<LiveCaptionsBurnedInRules.Line> lines = new ArrayList<>();
            if (result != null && frameW > 0 && frameH > 0) {
                List<Text.TextBlock> blocks = result.getTextBlocks();
                for (int b = 0; b < blocks.size(); b++) {
                    List<Text.Line> textLines = blocks.get(b).getLines();
                    for (int l = 0; l < textLines.size(); l++) {
                        Text.Line line = textLines.get(l);
                        Rect box = line.getBoundingBox();
                        if (box == null) {
                            continue;
                        }
                        lines.add(new LiveCaptionsBurnedInRules.Line(
                                line.getText(),
                                box.exactCenterX() / frameW,
                                box.exactCenterY() / frameH,
                                box.height() / (float) frameH));
                    }
                }
            }

            String outcome = rules.onSample(lines, SystemClock.elapsedRealtime());
            if (!LiveCaptionsBurnedInRules.FOUND_NONE.equals(outcome)) {
                newlyFound = outcome;
                if (videoKey != null && !videoKey.isEmpty()) {
                    knownBurnedInKeys.put(videoKey, Boolean.TRUE);
                }
            }
            if (recycleAfter) {
                recycleBitmaps();
            }
        }

        if (newlyFound != null) {
            notifyFound(videoKey);
        }
    }

    private void finishSampleFailure(
            int currentGen,
            Throwable error,
            boolean clearReading) {
        boolean unavailable = error instanceof MlKitException
                && ((MlKitException) error).getErrorCode() == MlKitException.UNAVAILABLE;
        boolean noPlayServices = !unavailable && isMissingPlayServices(error);
        boolean recycleAfter = false;
        synchronized (stateLock) {
            if (clearReading) {
                reading = false;
                if (closed) {
                    recycleAfter = true;
                }
            }
            if (currentGen != videoGen) {
                if (recycleAfter) {
                    recycleBitmaps();
                }
                return;
            }
            inFlight = false;
            if (unavailable) {
                if (sampleCount > 0) {
                    sampleCount--;
                }
                modelRetryAfterMs = SystemClock.elapsedRealtime() + UNAVAILABLE_RETRY_MS;
            } else if (noPlayServices) {
                disabledForProcess = true;
            }
            if (recycleAfter) {
                recycleBitmaps();
            }
        }
    }

    private void notifyFound(String videoKey) {
        Listener cb = listener;
        if (cb != null) {
            mainHandler.post(() -> cb.onBurnedInFound(videoKey));
        }
    }

    private static boolean isMissingPlayServices(Throwable error) {
        if (error instanceof NoClassDefFoundError
                || error instanceof ClassNotFoundException
                || error instanceof UnsupportedOperationException) {
            return true;
        }
        String msg = error != null ? error.getMessage() : null;
        if (msg == null) {
            return false;
        }
        String lower = msg.toLowerCase(Locale.ROOT);
        return lower.contains("play services")
                || lower.contains("service_missing")
                || lower.contains("service_disabled")
                || lower.contains("service_invalid");
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
