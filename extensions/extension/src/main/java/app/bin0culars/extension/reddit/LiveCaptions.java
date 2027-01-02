package app.bin0culars.extension.reddit;

import android.Manifest;
import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import app.bin0culars.extension.reddit.settings.BinocularsMods;
import java.io.FileOutputStream;
import java.io.IOException;
import java.lang.ref.WeakReference;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

@SuppressWarnings("unused")
public final class LiveCaptions {

    private static final String PREFS_NAME = "bin0culars_mods";
    private static final String SETTING_KEY = "auto_captions";
    private static final String BUTTON_KEY = "auto_captions_button";
    private static final String ENGINE_KEY = "auto_captions_engine";
    private static final String SHOWING_KEY = "auto_captions_showing";
    private static final String ENGINE_ANDROID = "android";
    private static final String ENGINE_NANO = "nano";
    private static final String DEFAULT_LANGUAGE = "en-US";
    private static final int REQ_RECORD_AUDIO = 4104;

    private static final String MSG_DOWNLOADING = "bin0culars_auto_captions_downloading";
    private static final String MSG_NANO_UNAVAILABLE = "bin0culars_auto_captions_nano_unavailable";
    private static final String MSG_UNAVAILABLE = "bin0culars_auto_captions_unavailable";

    private static final long ACTIVE_TRACK_GRACE_MS = 500L;
    private static final long IDLE_STOP_MS = 1500L;
    private static final long IDLE_REARM_MIN_MS = 250L;
    private static final long HIDE_AFTER_IDLE_MS = 2000L;
    private static final long CHECK_STATUS_TIMEOUT_MS = 3000L;
    private static final long STATUS_BANNER_MS = 4000L;
    private static final long PRELOAD_MAX_MS = 1000L;
    private static final long QUEUE_MAX_MS = 5000L;
    private static final long OWN_CAPTIONS_COOLDOWN_MS = 10000L;
    private static final long BUTTON_NOTIFY_MIN_MS = 250L;
    private static final int PRELOAD_MAX_TRACKS = 4;
    private static final int MAX_SILENT_RESTARTS = 3;
    private static final long QUIET_RETRY_MIN_MS = 500L;
    private static final long ERROR_BACKOFF_MS = 5000L;
    private static final float SOUND_PEAK_THRESHOLD = 0.00316f; // ~ -50 dBFS
    private static final int OUT_CHUNK_BYTES = 3200; // 100 ms of 16 kHz mono 16-bit PCM
    private static final long PACE_REFILL_BYTES_PER_MS = 48L; // 1.5x of 32 bytes/ms real time
    private static final long PACE_MAX_BUDGET_BYTES = 9600L; // 300 ms of 16 kHz mono 16-bit PCM

    private static final Map<String, String> NANO_LOCALES = createNanoLocales();
    private static final Set<String> UNAVAILABLE_NANO_LOCALES = new HashSet<>();

    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static final Object STATE_LOCK = new Object();
    private static final Map<AudioTrack, TrackBuffer> PRELOAD_BUFFERS = new WeakHashMap<>();
    private static final LiveCaptionsOverlay OVERLAY = new LiveCaptionsOverlay();
    private static final LiveCaptionsButton BUTTON = new LiveCaptionsButton(LiveCaptions::onButtonTapped);
    private static final LiveCaptionsLines LINES = new LiveCaptionsLines(OVERLAY::measureText);
    private static final LiveCaptionsBurnedIn BURNED_IN = new LiveCaptionsBurnedIn(LiveCaptions::onBurnedInFound);
    private static final Set<String> DOWNLOAD_STARTED_ENGINES = new HashSet<>();
    private static final Set<String> SHOWN_MESSAGES = new HashSet<>();

    private static volatile boolean enabled;
    private static volatile boolean buttonSetting;
    private static volatile boolean showing = true;
    private static volatile String selectedEngineChoice = ENGINE_ANDROID;
    private static volatile boolean lifecycleRegistered;
    private static volatile boolean prefsRegistered;
    private static volatile boolean permissionRequested;
    private static volatile Context appContext;
    private static volatile WeakReference<Activity> currentActivityRef;

    // Strong reference so SharedPreferences does not garbage-collect the listener.
    private static SharedPreferences.OnSharedPreferenceChangeListener prefsListener;

    // Guarded by STATE_LOCK.
    private static WeakReference<AudioTrack> activeTrackRef;
    private static long activeTrackLastWriteMs;
    private static long lastIdleRearmMs;
    private static WeakReference<AudioTrack> pendingStartTrackRef;
    private static TrackBuffer pendingChunks;
    private static WeakReference<AudioTrack> lastTrackRef;
    private static WeakReference<AudioTrack> notReadyTrackRef;
    private static WeakReference<AudioTrack> ownCaptionsTrackRef;
    private static WeakReference<AudioTrack> burnedInTrackRef;
    private static WeakReference<AudioTrack> lastButtonTrackRef;
    private static long ownCaptionsLastCueMs;
    private static long lastButtonNotifyMs;
    private static int engineFailedNoTextCount;
    private static volatile boolean waitingForSound;
    private static long lastSilentEndMs;
    private static long errorBackoffUntilMs;
    private static int sessionGen;
    private static CaptionSession activeSession;

    // Main thread only.
    private static CaptionSession drainingSession;
    private static AutoCaptionsEngine nanoEngine;
    private static AutoCaptionsEngine androidEngine;
    private static boolean nanoUnavailable;
    private static boolean usingNano;
    private static LiveCaptionsLanguage langFilter;
    private static String nanoRawAccumulated = "";
    private static boolean segmentEndsSentence = true;
    private static boolean statusBannerActive;

    static {
        OVERLAY.setWidthListener(width -> {
            LINES.setWidth(width);
            updateOverlayIfVisible();
        });
        OVERLAY.setFrameTickListener((video, visibleRect) -> {
            if (!isCapturing() || !isSessionActiveOnMain()) {
                return;
            }
            BURNED_IN.onFrameTick(video, visibleRect, LiveCaptionsMediaId.currentMediaId());
        });
    }

    private static final Runnable IDLE_RUNNABLE = LiveCaptions::onIdleCheck;
    private static final Runnable HIDE_RUNNABLE = LiveCaptions::onHideTimeout;
    private static final Runnable BANNER_TIMEOUT_RUNNABLE = LiveCaptions::onBannerTimeout;
    private static volatile Runnable checkStatusTimeoutRunnable;

    private LiveCaptions() {}

    static boolean isActive() {
        return enabled;
    }

    private static boolean isButtonActive() {
        return enabled && buttonSetting;
    }

    private static boolean isCapturing() {
        return enabled && (!buttonSetting || showing);
    }

    private static Map<String, String> createNanoLocales() {
        Map<String, String> map = new HashMap<>();
        map.put("ar", "ar-SA");
        map.put("zh", "cmn-Hans-CN");
        map.put("da", "da-DK");
        map.put("de", "de-DE");
        map.put("es", "es-ES");
        map.put("fr", "fr-FR");
        map.put("hi", "hi-IN");
        map.put("id", "id-ID");
        map.put("it", "it-IT");
        map.put("ja", "ja-JP");
        map.put("ko", "ko-KR");
        map.put("nl", "nl-NL");
        map.put("pl", "pl-PL");
        map.put("pt", "pt-PT");
        map.put("ru", "ru-RU");
        map.put("sv", "sv-SE");
        map.put("th", "th-TH");
        map.put("tr", "tr-TR");
        map.put("vi", "vi-VN");
        return map;
    }

    public static void onActivityResumed(Activity activity) {
        if (activity == null) {
            return;
        }
        Context app = activity.getApplicationContext();
        if (app != null) {
            appContext = app;
            registerPrefsListener(app);
        }
        enabled = BinocularsMods.isEnabled(SETTING_KEY);
        buttonSetting = BinocularsMods.isEnabled(BUTTON_KEY);
        showing = BinocularsMods.getStoredBoolean(SHOWING_KEY, true);
        selectedEngineChoice = normalizeEngineChoice(BinocularsMods.getChoice(ENGINE_KEY));
        currentActivityRef = new WeakReference<>(activity);
        registerLifecycle(activity.getApplication());
        syncOverlayAndButton(activity);
    }

    private static void syncOverlayAndButton(Activity activity) {
        BUTTON.setCaptionsEnabled(showing);
        if (isCapturing()) {
            OVERLAY.onActivityResumed(activity);
        } else {
            OVERLAY.detach();
        }
        if (isButtonActive()) {
            BUTTON.onActivityResumed(activity);
        } else {
            BUTTON.detach();
        }
    }

    private static void syncStateOnMain() {
        boolean capturing = isCapturing();
        boolean showBtn = isButtonActive();
        BUTTON.setCaptionsEnabled(showing);
        Activity activity = currentActivityRef != null ? currentActivityRef.get() : null;
        if (capturing) {
            if (activity != null) {
                OVERLAY.onActivityResumed(activity);
            }
        } else {
            stopSessionOnly(true);
            OVERLAY.detach();
        }
        if (showBtn) {
            if (activity != null) {
                BUTTON.onActivityResumed(activity);
            }
        } else {
            BUTTON.hideAndDetach();
        }
    }

    private static void onBurnedInFound(String videoKey) {
        boolean shouldStop = false;
        boolean shouldHideButton = isButtonActive();
        synchronized (STATE_LOCK) {
            if (activeSession != null) {
                burnedInTrackRef = activeSession.trackRef;
                shouldStop = true;
            } else if (pendingStartTrackRef != null) {
                burnedInTrackRef = pendingStartTrackRef;
                shouldStop = true;
            } else if (activeTrackRef != null) {
                burnedInTrackRef = activeTrackRef;
            } else if (lastButtonTrackRef != null) {
                burnedInTrackRef = lastButtonTrackRef;
            }
        }
        if (shouldStop) {
            stopSessionOnly(true);
        }
        if (shouldHideButton) {
            BUTTON.setHiddenByOwnCaptions(true);
        }
    }

    private static boolean isSessionActiveOnMain() {
        synchronized (STATE_LOCK) {
            return activeSession != null && !activeSession.aborted;
        }
    }

    public static void onRedditCues(View view, List<?> cues) {
        if (!enabled || cues == null || cues.isEmpty()) {
            return;
        }
        try {
            if (view == null || !view.isShown()) {
                return;
            }
            long now = SystemClock.elapsedRealtime();
            boolean showBtn = isButtonActive();
            boolean shouldStop = false;
            boolean shouldHideButton = false;
            synchronized (STATE_LOCK) {
                if (activeSession != null) {
                    ownCaptionsTrackRef = activeSession.trackRef;
                    ownCaptionsLastCueMs = now;
                    shouldStop = true;
                    shouldHideButton = showBtn;
                } else if (pendingStartTrackRef != null) {
                    ownCaptionsTrackRef = pendingStartTrackRef;
                    ownCaptionsLastCueMs = now;
                    shouldStop = true;
                    shouldHideButton = showBtn;
                } else if (activeTrackRef != null) {
                    ownCaptionsTrackRef = activeTrackRef;
                    ownCaptionsLastCueMs = now;
                    shouldHideButton = showBtn;
                } else if (lastButtonTrackRef != null) {
                    ownCaptionsTrackRef = lastButtonTrackRef;
                    ownCaptionsLastCueMs = now;
                    shouldHideButton = showBtn;
                } else if (ownCaptionsTrackRef != null) {
                    ownCaptionsLastCueMs = now;
                    shouldHideButton = showBtn;
                }
            }
            if (shouldStop) {
                MAIN_HANDLER.post(() -> stopSessionOnly(true));
            }
            if (shouldHideButton) {
                MAIN_HANDLER.post(() -> BUTTON.setHiddenByOwnCaptions(true));
            }
        } catch (Throwable ignored) {
        }
    }

    public static int write(AudioTrack track, ByteBuffer buffer, int size, int mode) {
        if (!enabled) {
            return track.write(buffer, size, mode);
        }
        boolean showBtn = buttonSetting;
        boolean capture = !showBtn || showing;
        ByteBuffer copy = null;
        ByteOrder order = null;
        if (capture) {
            try {
                if (track != null && buffer != null && size > 0) {
                    order = buffer.order();
                    copy = buffer.duplicate();
                    copy.order(order);
                }
            } catch (Throwable ignored) {
                copy = null;
            }
        }

        int written = track.write(buffer, size, mode);

        if (written > 0) {
            if (showBtn && track != null) {
                try {
                    notifyButtonPlaying(track);
                } catch (Throwable ignored) {
                }
            }
            if (capture && copy != null) {
                try {
                    captureWritten(track, copy, order, written);
                } catch (Throwable ignored) {
                }
            }
        }
        return written;
    }

    private static void notifyButtonPlaying(AudioTrack track) {
        if (track.getPlayState() != AudioTrack.PLAYSTATE_PLAYING || !hasResumedActivity()) {
            return;
        }
        long now = SystemClock.elapsedRealtime();
        boolean hideForOwn;
        synchronized (STATE_LOCK) {
            if (now - lastButtonNotifyMs < BUTTON_NOTIFY_MIN_MS) {
                return;
            }
            lastButtonNotifyMs = now;
            AudioTrack prevBtn = lastButtonTrackRef != null ? lastButtonTrackRef.get() : null;
            if (prevBtn != track) {
                lastButtonTrackRef = new WeakReference<>(track);
            }
            String mediaId = LiveCaptionsMediaId.currentMediaId();
            boolean hasMediaId = mediaId != null && !mediaId.isEmpty();
            AudioTrack burnedTrack = burnedInTrackRef != null ? burnedInTrackRef.get() : null;
            if (hasMediaId ? BURNED_IN.isKnownBurnedIn(mediaId) : burnedTrack == track) {
                hideForOwn = true;
            } else {
                AudioTrack ownTrack = ownCaptionsTrackRef != null ? ownCaptionsTrackRef.get() : null;
                if (ownTrack == track) {
                    if (now - ownCaptionsLastCueMs < OWN_CAPTIONS_COOLDOWN_MS) {
                        hideForOwn = true;
                    } else {
                        ownCaptionsTrackRef = null;
                        ownCaptionsLastCueMs = 0L;
                        hideForOwn = false;
                    }
                } else {
                    hideForOwn = false;
                }
            }
        }
        final long signalMs = now;
        MAIN_HANDLER.post(() -> {
            if (!isButtonActive()) {
                return;
            }
            Activity activity = currentActivityRef != null ? currentActivityRef.get() : null;
            if (activity == null) {
                return;
            }
            BUTTON.setHiddenByOwnCaptions(hideForOwn);
            BUTTON.onSoundPlaying(activity, signalMs);
        });
    }

    private static void captureWritten(
            AudioTrack track,
            ByteBuffer copy,
            ByteOrder order,
            int written) {
        int encoding = track.getAudioFormat();
        if (encoding != AudioFormat.ENCODING_PCM_16BIT
                && encoding != AudioFormat.ENCODING_PCM_FLOAT) {
            return;
        }
        int sampleRate = track.getSampleRate();
        int channelCount = track.getChannelCount();
        if (sampleRate <= 0 || channelCount <= 0) {
            return;
        }
        int count = Math.min(written, copy.remaining());
        if (count <= 0) {
            return;
        }
        byte[] data = new byte[count];
        copy.get(data, 0, count);
        AudioChunk chunk = new AudioChunk(
                data,
                order != null ? order : ByteOrder.nativeOrder(),
                sampleRate,
                channelCount,
                encoding);
        int playState = track.getPlayState();
        long now = SystemClock.elapsedRealtime();
        boolean chunkHasSound = waitingForSound && PcmConverter.hasAudioAbove(
                ByteBuffer.wrap(chunk.data).order(chunk.order),
                chunk.data.length,
                chunk.channelCount,
                chunk.encoding,
                SOUND_PEAK_THRESHOLD);

        if (playState != AudioTrack.PLAYSTATE_PLAYING) {
            long maxPreloadBytes = bytesForDuration(sampleRate, channelCount, encoding, PRELOAD_MAX_MS);
            synchronized (STATE_LOCK) {
                if (!isCapturing()) {
                    return;
                }
                TrackBuffer buffer = getOrCreatePreloadBuffer(track);
                buffer.addDropOldest(chunk, maxPreloadBytes);
            }
            return;
        }

        long queueMaxBytes = bytesForDuration(sampleRate, channelCount, encoding, QUEUE_MAX_MS);
        int startGen = 0;
        CaptionSession sessionToStop = null;
        boolean needStart = false;
        boolean needRearmIdle = false;

        synchronized (STATE_LOCK) {
            if (!isCapturing()) {
                return;
            }
            if (activeSession != null && activeSession.matchesTrack(track)) {
                activeSession.enqueue(chunk, queueMaxBytes);
                activeTrackLastWriteMs = now;
                needRearmIdle = shouldRearmIdle(now);
            } else if (pendingStartTrackRef != null && pendingStartTrackRef.get() == track) {
                if (pendingChunks == null) {
                    pendingChunks = new TrackBuffer();
                }
                pendingChunks.addDropNewest(chunk, queueMaxBytes);
                activeTrackLastWriteMs = now;
                needRearmIdle = shouldRearmIdle(now);
            } else {
                AudioTrack currentActive = activeTrackRef != null ? activeTrackRef.get() : null;
                boolean otherActiveRecent = currentActive != null
                        && currentActive != track
                        && (activeSession != null || pendingStartTrackRef != null)
                        && (now - activeTrackLastWriteMs < ACTIVE_TRACK_GRACE_MS);
                if (otherActiveRecent) {
                    return;
                }

                if (!hasResumedActivity()) {
                    return;
                }

                Context ctx = appContext;
                if (ctx == null) {
                    return;
                }
                if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                        != PackageManager.PERMISSION_GRANTED) {
                    if (!permissionRequested) {
                        permissionRequested = true;
                        MAIN_HANDLER.post(LiveCaptions::requestPermissionOnMain);
                    }
                    return;
                }

                AudioTrack notReady = notReadyTrackRef != null ? notReadyTrackRef.get() : null;
                if (notReady == track) {
                    return;
                }

                AudioTrack prevTrack = lastTrackRef != null ? lastTrackRef.get() : null;
                if (prevTrack == track) {
                    if (errorBackoffUntilMs > 0L) {
                        if (now < errorBackoffUntilMs) {
                            long maxPreloadBytes = bytesForDuration(
                                    sampleRate, channelCount, encoding, PRELOAD_MAX_MS);
                            getOrCreatePreloadBuffer(track).addDropOldest(chunk, maxPreloadBytes);
                            return;
                        }
                        errorBackoffUntilMs = 0L;
                    }
                    if (waitingForSound) {
                        if (now - lastSilentEndMs < QUIET_RETRY_MIN_MS || !chunkHasSound) {
                            long maxPreloadBytes = bytesForDuration(
                                    sampleRate, channelCount, encoding, PRELOAD_MAX_MS);
                            getOrCreatePreloadBuffer(track).addDropOldest(chunk, maxPreloadBytes);
                            return;
                        }
                        waitingForSound = false;
                        lastSilentEndMs = 0L;
                    }
                } else {
                    resetRetryStateLocked();
                    lastTrackRef = new WeakReference<>(track);
                    notReadyTrackRef = null;
                    ownCaptionsTrackRef = null;
                    ownCaptionsLastCueMs = 0L;
                    burnedInTrackRef = null;
                }

                String mediaId = LiveCaptionsMediaId.currentMediaId();
                boolean hasMediaId = mediaId != null && !mediaId.isEmpty();
                AudioTrack burnedTrack = burnedInTrackRef != null ? burnedInTrackRef.get() : null;
                if (hasMediaId ? BURNED_IN.isKnownBurnedIn(mediaId) : burnedTrack == track) {
                    return;
                }

                AudioTrack ownTrack = ownCaptionsTrackRef != null ? ownCaptionsTrackRef.get() : null;
                if (ownTrack == track) {
                    if (now - ownCaptionsLastCueMs < OWN_CAPTIONS_COOLDOWN_MS) {
                        return;
                    }
                    ownCaptionsTrackRef = null;
                    ownCaptionsLastCueMs = 0L;
                }

                TrackBuffer preloaded = PRELOAD_BUFFERS.remove(track);
                if (preloaded == null) {
                    preloaded = new TrackBuffer();
                }
                preloaded.addDropNewest(chunk, queueMaxBytes);
                pendingChunks = preloaded;
                pendingStartTrackRef = new WeakReference<>(track);
                activeTrackRef = new WeakReference<>(track);
                activeTrackLastWriteMs = now;
                startGen = ++sessionGen;
                sessionToStop = activeSession;
                activeSession = null;
                needStart = true;
                needRearmIdle = shouldRearmIdle(now);
            }
        }

        if (needRearmIdle) {
            rearmIdle();
        }
        if (needStart) {
            final int gen = startGen;
            final CaptionSession oldSession = sessionToStop;
            MAIN_HANDLER.post(() -> beginSessionOnMain(
                    gen, track, sampleRate, channelCount, encoding, oldSession));
        }
    }

    // Caller must hold STATE_LOCK.
    private static void resetRetryStateLocked() {
        engineFailedNoTextCount = 0;
        waitingForSound = false;
        lastSilentEndMs = 0L;
        errorBackoffUntilMs = 0L;
    }

    private static boolean shouldRearmIdle(long now) {
        if (now - lastIdleRearmMs >= IDLE_REARM_MIN_MS) {
            lastIdleRearmMs = now;
            return true;
        }
        return false;
    }

    private static void rearmIdle() {
        MAIN_HANDLER.removeCallbacks(IDLE_RUNNABLE);
        MAIN_HANDLER.postDelayed(IDLE_RUNNABLE, IDLE_STOP_MS);
    }

    private static void registerLifecycle(Application app) {
        if (lifecycleRegistered || app == null) {
            return;
        }
        lifecycleRegistered = true;
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override
            public void onActivityResumed(Activity a) {
                currentActivityRef = new WeakReference<>(a);
                syncOverlayAndButton(a);
            }

            @Override
            public void onActivityPaused(Activity a) {
                WeakReference<Activity> ref = currentActivityRef;
                if (ref != null && ref.get() == a) {
                    currentActivityRef = null;
                    OVERLAY.detach();
                    BUTTON.detach();
                    stopSessionOnly(false);
                    MAIN_HANDLER.removeCallbacks(BANNER_TIMEOUT_RUNNABLE);
                    statusBannerActive = false;
                    LINES.reset();
                    segmentEndsSentence = true;
                    OVERLAY.hide();
                }
            }

            @Override
            public void onActivityCreated(Activity a, Bundle b) {}

            @Override
            public void onActivityStarted(Activity a) {}

            @Override
            public void onActivityStopped(Activity a) {}

            @Override
            public void onActivitySaveInstanceState(Activity a, Bundle b) {}

            @Override
            public void onActivityDestroyed(Activity a) {}
        });
    }

    private static void registerPrefsListener(Context context) {
        if (prefsRegistered) {
            return;
        }
        prefsRegistered = true;
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefsListener = (sp, key) -> {
            if (key == null || SETTING_KEY.equals(key)) {
                boolean wasEnabled = enabled;
                boolean nowEnabled = BinocularsMods.isEnabled(SETTING_KEY);
                enabled = nowEnabled;
                buttonSetting = BinocularsMods.isEnabled(BUTTON_KEY);
                if (SETTING_KEY.equals(key) && nowEnabled && !wasEnabled) {
                    showing = true;
                    sp.edit().putBoolean(SHOWING_KEY, true).apply();
                    synchronized (STATE_LOCK) {
                        resetRetryStateLocked();
                        notReadyTrackRef = null;
                    }
                }
                MAIN_HANDLER.post(LiveCaptions::syncStateOnMain);
            }
            if (key == null || BUTTON_KEY.equals(key)) {
                buttonSetting = BinocularsMods.isEnabled(BUTTON_KEY);
                MAIN_HANDLER.post(LiveCaptions::syncStateOnMain);
            }
            if (key == null || SHOWING_KEY.equals(key)) {
                showing = sp.getBoolean(SHOWING_KEY, true);
                MAIN_HANDLER.post(LiveCaptions::syncStateOnMain);
            }
            if (key == null || ENGINE_KEY.equals(key)) {
                String choice = normalizeEngineChoice(BinocularsMods.getChoice(ENGINE_KEY));
                if (!choice.equals(selectedEngineChoice)) {
                    selectedEngineChoice = choice;
                    MAIN_HANDLER.post(LiveCaptions::onEngineChoiceChanged);
                }
            }
        };
        prefs.registerOnSharedPreferenceChangeListener(prefsListener);
    }

    private static void onButtonTapped() {
        boolean next = !showing;
        showing = next;
        Context ctx = appContext;
        if (ctx != null) {
            ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean(SHOWING_KEY, next)
                    .apply();
        }
        if (next) {
            synchronized (STATE_LOCK) {
                resetRetryStateLocked();
                notReadyTrackRef = null;
            }
        }
        syncStateOnMain();
    }

    private static void onEngineChoiceChanged() {
        stopSessionOnly(true);
        synchronized (STATE_LOCK) {
            notReadyTrackRef = null;
            resetRetryStateLocked();
        }
        nanoUnavailable = false;
        closeEngines();
    }

    private static void requestPermissionOnMain() {
        Activity activity = currentActivityRef != null ? currentActivityRef.get() : null;
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            permissionRequested = false;
            return;
        }
        try {
            activity.requestPermissions(
                    new String[]{Manifest.permission.RECORD_AUDIO},
                    REQ_RECORD_AUDIO);
        } catch (Throwable ignored) {
            permissionRequested = false;
        }
    }

    private static void beginSessionOnMain(
            int gen,
            AudioTrack track,
            int sampleRate,
            int channelCount,
            int encoding,
            CaptionSession oldSession) {
        MAIN_HANDLER.removeCallbacks(HIDE_RUNNABLE);
        if (oldSession != null) {
            oldSession.abort(true);
        }
        if (drainingSession != null) {
            CaptionSession draining = drainingSession;
            drainingSession = null;
            draining.abort(true);
        }
        if (!isCapturing() || !hasResumedActivity()) {
            clearPendingIfGen(gen);
            return;
        }
        synchronized (STATE_LOCK) {
            if (gen != sessionGen) {
                return;
            }
        }
        Context ctx = appContext;
        if (ctx == null) {
            clearPendingIfGen(gen);
            return;
        }
        if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            clearPendingIfGen(gen);
            return;
        }

        String choice = selectedEngineChoice;
        if (ENGINE_NANO.equals(choice) && nanoUnavailable) {
            checkAndroidFallback(
                    gen, ctx, track, sampleRate, channelCount, encoding, MSG_NANO_UNAVAILABLE);
            return;
        }

        AutoCaptionsEngine currentEngine = ensureEngine(ctx, choice);
        final Runnable timeout = scheduleCheckStatusTimeout(gen, choice);

        currentEngine.checkStatus(DEFAULT_LANGUAGE, availability -> {
            if (checkStatusTimeoutRunnable == timeout) {
                cancelCheckStatusTimeout();
            }
            if (!isCapturing() || !hasResumedActivity()) {
                clearPendingIfGen(gen);
                return;
            }
            synchronized (STATE_LOCK) {
                if (gen != sessionGen) {
                    return;
                }
            }
            if (availability == AutoCaptionsEngine.Availability.READY) {
                launchSession(
                        gen, track, currentEngine, choice, sampleRate, channelCount, encoding, null);
                return;
            }
            handleEngineNotReady(
                    gen, ctx, choice, currentEngine, availability,
                    track, sampleRate, channelCount, encoding);
        });
    }

    private static void handleEngineNotReady(
            int gen,
            Context ctx,
            String choice,
            AutoCaptionsEngine currentEngine,
            AutoCaptionsEngine.Availability availability,
            AudioTrack track,
            int sampleRate,
            int channelCount,
            int encoding) {
        if (availability == AutoCaptionsEngine.Availability.NEEDS_DOWNLOAD
                || availability == AutoCaptionsEngine.Availability.DOWNLOADING) {
            if (availability == AutoCaptionsEngine.Availability.NEEDS_DOWNLOAD) {
                startDownloadOnce(currentEngine, choice);
            }
            if (ENGINE_NANO.equals(choice)) {
                checkAndroidFallback(
                        gen, ctx, track, sampleRate, channelCount, encoding, MSG_DOWNLOADING);
                return;
            }
            markTrackNotReady(gen, track);
            showStatusOnce(ctx, MSG_DOWNLOADING);
            return;
        }

        if (ENGINE_NANO.equals(choice)) {
            nanoUnavailable = true;
            checkAndroidFallback(
                    gen, ctx, track, sampleRate, channelCount, encoding, MSG_NANO_UNAVAILABLE);
            return;
        }
        markTrackNotReady(gen, track);
        showStatusOnce(ctx, MSG_UNAVAILABLE);
    }

    private static void checkAndroidFallback(
            int gen,
            Context ctx,
            AudioTrack track,
            int sampleRate,
            int channelCount,
            int encoding,
            String fallbackMessageKey) {
        AutoCaptionsEngine fallbackEngine = ensureEngine(ctx, ENGINE_ANDROID);
        final Runnable timeout = scheduleCheckStatusTimeout(gen, ENGINE_ANDROID);
        fallbackEngine.checkStatus(DEFAULT_LANGUAGE, availability -> {
            if (checkStatusTimeoutRunnable == timeout) {
                cancelCheckStatusTimeout();
            }
            if (!isCapturing() || !hasResumedActivity()) {
                clearPendingIfGen(gen);
                return;
            }
            synchronized (STATE_LOCK) {
                if (gen != sessionGen) {
                    return;
                }
            }
            if (availability == AutoCaptionsEngine.Availability.READY) {
                launchSession(
                        gen, track, fallbackEngine, ENGINE_ANDROID,
                        sampleRate, channelCount, encoding, fallbackMessageKey);
                return;
            }
            markTrackNotReady(gen, track);
            if (availability == AutoCaptionsEngine.Availability.NEEDS_DOWNLOAD) {
                if (MSG_NANO_UNAVAILABLE.equals(fallbackMessageKey)) {
                    startDownloadOnce(fallbackEngine, ENGINE_ANDROID);
                    showStatusOnce(ctx, MSG_DOWNLOADING);
                } else {
                    showStatusOnce(ctx, fallbackMessageKey);
                }
            } else if (availability == AutoCaptionsEngine.Availability.DOWNLOADING) {
                showStatusOnce(ctx, MSG_DOWNLOADING);
            } else if (MSG_NANO_UNAVAILABLE.equals(fallbackMessageKey)) {
                showStatusOnce(ctx, MSG_UNAVAILABLE);
            } else {
                showStatusOnce(ctx, fallbackMessageKey);
            }
        });
    }

    private static Runnable scheduleCheckStatusTimeout(int gen, String choiceToClose) {
        cancelCheckStatusTimeout();
        final Runnable timeout = () -> {
            checkStatusTimeoutRunnable = null;
            boolean timedOut = false;
            synchronized (STATE_LOCK) {
                if (gen == sessionGen && pendingStartTrackRef != null) {
                    pendingStartTrackRef = null;
                    pendingChunks = null;
                    activeTrackRef = null;
                    sessionGen++;
                    engineFailedNoTextCount++;
                    timedOut = true;
                }
            }
            if (timedOut) {
                closeEngine(choiceToClose);
            }
        };
        checkStatusTimeoutRunnable = timeout;
        MAIN_HANDLER.postDelayed(timeout, CHECK_STATUS_TIMEOUT_MS);
        return timeout;
    }

    private static void markTrackNotReady(int gen, AudioTrack track) {
        synchronized (STATE_LOCK) {
            if (gen == sessionGen) {
                pendingStartTrackRef = null;
                pendingChunks = null;
                notReadyTrackRef = new WeakReference<>(track);
            }
        }
    }

    private static void startDownloadOnce(AutoCaptionsEngine targetEngine, String choice) {
        if (!DOWNLOAD_STARTED_ENGINES.add(choice)) {
            return;
        }
        targetEngine.download(DEFAULT_LANGUAGE, new AutoCaptionsEngine.DownloadCallback() {
            @Override
            public void onComplete() {}

            @Override
            public void onError() {}
        });
    }

    private static void launchSession(
            int gen,
            AudioTrack track,
            AutoCaptionsEngine currentEngine,
            String actualChoice,
            int sampleRate,
            int channelCount,
            int encoding,
            String statusMessageKey) {
        ParcelFileDescriptor[] pipe;
        try {
            pipe = ParcelFileDescriptor.createPipe();
        } catch (IOException e) {
            synchronized (STATE_LOCK) {
                if (gen == sessionGen) {
                    pendingStartTrackRef = null;
                    pendingChunks = null;
                    engineFailedNoTextCount++;
                }
            }
            return;
        }
        ParcelFileDescriptor readFd = pipe[0];
        ParcelFileDescriptor writeFd = pipe[1];
        long queueMaxBytes = bytesForDuration(sampleRate, channelCount, encoding, QUEUE_MAX_MS);

        CaptionSession session = new CaptionSession(track, currentEngine, writeFd, queueMaxBytes);

        synchronized (STATE_LOCK) {
            if (gen != sessionGen || !isCapturing()) {
                closeQuietly(readFd);
                closeQuietly(writeFd);
                return;
            }
            if (pendingChunks != null) {
                session.drainFrom(pendingChunks);
                pendingChunks = null;
            }
            pendingStartTrackRef = null;
            activeSession = session;
            activeTrackRef = new WeakReference<>(track);
        }

        MAIN_HANDLER.removeCallbacks(HIDE_RUNNABLE);
        MAIN_HANDLER.removeCallbacks(BANNER_TIMEOUT_RUNNABLE);
        statusBannerActive = false;
        closeLangFilter();
        BURNED_IN.onVideoChanged();
        usingNano = ENGINE_NANO.equals(actualChoice);
        nanoRawAccumulated = "";
        LINES.reset();
        segmentEndsSentence = true;
        if (usingNano) {
            langFilter = new LiveCaptionsLanguage(appContext, new LiveCaptionsLanguage.Callback() {
                @Override
                public void onDecided(String primaryTag, boolean confident) {
                    if (!isSessionLive(session)) {
                        return;
                    }
                    LINES.keepCurrentSegmentOnly();
                    updateOverlayIfVisible();
                    if (confident) {
                        maybeRestartForLanguage(session, primaryTag);
                    }
                }

                @Override
                public void onChecked(String text, boolean isFinal, boolean show, String switchedToTag) {
                    if (!isSessionLive(session)) {
                        return;
                    }
                    if (show) {
                        applyFormattedText(text, isFinal);
                    } else {
                        LINES.clearPreviousPartial();
                    }
                    if (switchedToTag != null) {
                        maybeRestartForLanguage(session, switchedToTag);
                    }
                }
            });
        }
        Activity activity = currentActivityRef != null ? currentActivityRef.get() : null;
        if (activity != null) {
            OVERLAY.onActivityResumed(activity);
        }
        LINES.setWidth(OVERLAY.getCaptionAvailableWidth());
        OVERLAY.hide();
        if (statusMessageKey != null && appContext != null) {
            showStatusOnce(appContext, statusMessageKey);
        }

        session.locale = DEFAULT_LANGUAGE;
        int initialRunId = ++session.engineRunId;
        currentEngine.start(readFd, DEFAULT_LANGUAGE, listenerForRun(session, initialRunId));

        session.startWorker();
        rearmIdle();
    }

    private static AutoCaptionsEngine.Listener listenerForRun(CaptionSession session, int runId) {
        return new AutoCaptionsEngine.Listener() {
            @Override
            public void onPartial(String text) {
                if (session.engineRunId != runId) {
                    return;
                }
                handleText(session, text, false);
            }

            @Override
            public void onFinal(String text) {
                if (session.engineRunId != runId) {
                    return;
                }
                handleText(session, text, true);
            }

            @Override
            public void onDone() {
                if (session.engineRunId != runId) {
                    return;
                }
                handleEngineFinished(session, false, null);
            }

            @Override
            public void onError(String text) {
                if (session.engineRunId != runId) {
                    return;
                }
                handleEngineFinished(session, true, text);
            }
        };
    }

    private static void maybeRestartForLanguage(CaptionSession session, String primaryTag) {
        if (!usingNano || session.restartedForLanguage || !isSessionLive(session)) {
            return;
        }
        if (primaryTag == null || primaryTag.isEmpty() || "en".equals(primaryTag)) {
            return;
        }
        String targetLocale = NANO_LOCALES.get(primaryTag);
        if (targetLocale == null
                || targetLocale.equals(session.locale)
                || UNAVAILABLE_NANO_LOCALES.contains(targetLocale)) {
            return;
        }
        session.restartedForLanguage = true;
        int runId = ++session.engineRunId;
        session.beginSwap();
        session.engine.stop();
        restartEngineWithLocale(session, runId, targetLocale, true);
    }

    private static void restartEngineWithLocale(
            CaptionSession session,
            int runId,
            String locale,
            boolean allowFallback) {
        if (!isSessionLive(session) || session.engineRunId != runId) {
            return;
        }
        session.cancelRestartTimeout();
        final Runnable timeout = () -> {
            if (session.engineRunId != runId || !isSessionLive(session)) {
                return;
            }
            session.restartTimeoutRunnable = null;
            handleRestartFailure(session, runId, locale, allowFallback);
        };
        session.restartTimeoutRunnable = timeout;
        MAIN_HANDLER.postDelayed(timeout, CHECK_STATUS_TIMEOUT_MS);

        session.engine.checkStatus(locale, availability -> {
            if (session.restartTimeoutRunnable == timeout) {
                session.cancelRestartTimeout();
            }
            if (!isSessionLive(session) || session.engineRunId != runId) {
                return;
            }
            if (availability != AutoCaptionsEngine.Availability.READY) {
                handleRestartFailure(session, runId, locale, allowFallback);
                return;
            }
            ParcelFileDescriptor[] pipe;
            try {
                pipe = ParcelFileDescriptor.createPipe();
            } catch (IOException e) {
                handleRestartFailure(session, runId, locale, allowFallback);
                return;
            }
            ParcelFileDescriptor readFd = pipe[0];
            ParcelFileDescriptor writeFd = pipe[1];
            if (!isSessionLive(session) || session.engineRunId != runId) {
                closeQuietly(readFd);
                closeQuietly(writeFd);
                return;
            }
            LINES.clearPreviousPartial();
            LINES.endSegment();
            session.locale = locale;
            session.engine.start(readFd, locale, listenerForRun(session, runId));
            session.completeSwap(writeFd);
        });
    }

    private static void handleRestartFailure(
            CaptionSession session,
            int runId,
            String failedLocale,
            boolean allowFallback) {
        if (allowFallback) {
            UNAVAILABLE_NANO_LOCALES.add(failedLocale);
            restartEngineWithLocale(session, runId, DEFAULT_LANGUAGE, false);
            return;
        }
        handleEngineFinished(session, true, "restart failed");
    }

    private static void handleText(CaptionSession session, String text, boolean isFinal) {
        if (!isSessionLive(session)) {
            return;
        }
        String trimmed = text != null ? text.trim() : "";
        if (trimmed.isEmpty()) {
            return;
        }
        if (!session.gotAnyText) {
            session.gotAnyText = true;
            synchronized (STATE_LOCK) {
                if (activeSession == session) {
                    resetRetryStateLocked();
                }
            }
        }

        if (LiveCaptionsText.isFillerOnly(trimmed)) {
            if (isFinal) {
                LINES.clearPreviousPartial();
            }
            return;
        }
        BURNED_IN.onSpokenText(trimmed);

        if (usingNano && langFilter != null && !langFilter.isBypass()) {
            if (!langFilter.isDecided()) {
                feedFormattedText(trimmed, isFinal);
                String combined;
                if (isFinal) {
                    nanoRawAccumulated = nanoRawAccumulated.isEmpty()
                            ? trimmed
                            : nanoRawAccumulated + " " + trimmed;
                    combined = nanoRawAccumulated;
                } else {
                    combined = nanoRawAccumulated.isEmpty()
                            ? trimmed
                            : nanoRawAccumulated + " " + trimmed;
                }
                langFilter.onTextForDecision(combined);
                return;
            }
            langFilter.checkPostDecision(trimmed, isFinal);
            return;
        }

        applyFormattedText(trimmed, isFinal);
    }

    private static void feedFormattedText(String trimmed, boolean isFinal) {
        LINES.setWidth(OVERLAY.getCaptionAvailableWidth());
        long now = SystemClock.elapsedRealtime();
        if (isFinal) {
            String formatted = LiveCaptionsText.formatFinal(trimmed);
            segmentEndsSentence = endsSentence(formatted);
            LINES.onFinal(formatted, now);
        } else {
            String formatted = LiveCaptionsText.formatPartial(trimmed, segmentEndsSentence);
            LINES.onPartial(formatted, now);
        }
    }

    private static void applyFormattedText(String trimmed, boolean isFinal) {
        feedFormattedText(trimmed, isFinal);
        updateOverlayIfVisible();
    }

    private static void updateOverlayIfVisible() {
        if (!statusBannerActive && isCapturing() && hasResumedActivity()) {
            if (usingNano && langFilter != null && !langFilter.isBypass() && !langFilter.isDecided()) {
                return;
            }
            OVERLAY.setCaption(LINES.getLine1(), LINES.getLine2());
        }
    }

    private static boolean endsSentence(String text) {
        if (text.isEmpty()) {
            return true;
        }
        char last = text.charAt(text.length() - 1);
        return last == '.' || last == '!' || last == '?';
    }

    private static boolean isSessionLive(CaptionSession session) {
        return !session.aborted && (session == drainingSession || isActiveSession(session));
    }

    private static void closeLangFilter() {
        LiveCaptionsLanguage old = langFilter;
        langFilter = null;
        if (old != null) {
            old.close();
        }
    }

    private static void handleEngineFinished(CaptionSession session, boolean isError, String errorText) {
        boolean wasActive;
        boolean wasDraining = drainingSession == session;
        synchronized (STATE_LOCK) {
            wasActive = activeSession == session;
            if (wasActive) {
                activeSession = null;
                if (session.gotAnyText) {
                    resetRetryStateLocked();
                } else if (!isError || isQuietError(errorText)) {
                    waitingForSound = true;
                    lastSilentEndMs = SystemClock.elapsedRealtime();
                } else {
                    engineFailedNoTextCount++;
                    if (engineFailedNoTextCount >= MAX_SILENT_RESTARTS) {
                        errorBackoffUntilMs = SystemClock.elapsedRealtime() + ERROR_BACKOFF_MS;
                        engineFailedNoTextCount = 0;
                    }
                }
            }
        }
        if (wasDraining) {
            drainingSession = null;
        }
        if (wasActive || wasDraining) {
            closeLangFilter();
            session.abort(false);
        }
    }

    private static boolean isQuietError(String errorText) {
        if (errorText == null) {
            return false;
        }
        return errorText.contains("NO_SPEECH_DETECTED")
                || errorText.contains("ERROR_NO_MATCH")
                || errorText.contains("ERROR_SPEECH_TIMEOUT");
    }

    private static void onIdleCheck() {
        CaptionSession sessionToDrain;
        long now = SystemClock.elapsedRealtime();
        boolean clearedPending = false;
        synchronized (STATE_LOCK) {
            if (activeSession == null && pendingStartTrackRef == null) {
                return;
            }
            long elapsed = now - activeTrackLastWriteMs;
            if (elapsed < IDLE_STOP_MS) {
                MAIN_HANDLER.postDelayed(IDLE_RUNNABLE, IDLE_STOP_MS - elapsed);
                return;
            }
            if (activeSession == null) {
                pendingStartTrackRef = null;
                pendingChunks = null;
                activeTrackRef = null;
                sessionGen++;
                clearedPending = true;
                sessionToDrain = null;
            } else {
                sessionToDrain = activeSession;
                activeSession = null;
                activeTrackRef = null;
                pendingStartTrackRef = null;
                pendingChunks = null;
            }
        }
        if (clearedPending) {
            cancelCheckStatusTimeout();
            return;
        }
        if (drainingSession != null && drainingSession != sessionToDrain) {
            CaptionSession prev = drainingSession;
            drainingSession = null;
            prev.abort(true);
        }
        drainingSession = sessionToDrain;
        sessionToDrain.finishInput();
        MAIN_HANDLER.removeCallbacks(HIDE_RUNNABLE);
        MAIN_HANDLER.postDelayed(HIDE_RUNNABLE, HIDE_AFTER_IDLE_MS);
    }

    private static void onHideTimeout() {
        if (drainingSession != null) {
            CaptionSession draining = drainingSession;
            drainingSession = null;
            draining.abort(true);
        }
        closeLangFilter();
        nanoRawAccumulated = "";
        LINES.reset();
        segmentEndsSentence = true;
        if (!statusBannerActive) {
            OVERLAY.hide();
        }
    }

    private static void onBannerTimeout() {
        statusBannerActive = false;
        if (isSessionActiveOnMain() && isCapturing() && hasResumedActivity()) {
            updateOverlayIfVisible();
        } else {
            OVERLAY.hide();
        }
    }

    private static void stopSessionOnly(boolean hideOverlay) {
        MAIN_HANDLER.removeCallbacks(IDLE_RUNNABLE);
        cancelCheckStatusTimeout();
        if (hideOverlay || !statusBannerActive) {
            MAIN_HANDLER.removeCallbacks(HIDE_RUNNABLE);
        }
        CaptionSession sessionToStop;
        synchronized (STATE_LOCK) {
            sessionGen++;
            sessionToStop = activeSession;
            activeSession = null;
            pendingStartTrackRef = null;
            pendingChunks = null;
            activeTrackRef = null;
            if (hideOverlay) {
                PRELOAD_BUFFERS.clear();
                notReadyTrackRef = null;
            }
        }
        if (sessionToStop != null) {
            sessionToStop.abort(true);
        }
        if (drainingSession != null) {
            CaptionSession draining = drainingSession;
            drainingSession = null;
            draining.abort(true);
        }
        closeLangFilter();
        nanoRawAccumulated = "";
        if (hideOverlay) {
            MAIN_HANDLER.removeCallbacks(BANNER_TIMEOUT_RUNNABLE);
            statusBannerActive = false;
            LINES.reset();
            segmentEndsSentence = true;
            OVERLAY.hide();
        }
    }

    private static void showStatusOnce(Context ctx, String stringKey) {
        if (!SHOWN_MESSAGES.add(stringKey)) {
            return;
        }
        String message = BinocularsMods.getString(ctx, stringKey);
        if (message == null || message.isEmpty()) {
            return;
        }
        statusBannerActive = true;
        OVERLAY.showStatus(message);
        MAIN_HANDLER.removeCallbacks(BANNER_TIMEOUT_RUNNABLE);
        MAIN_HANDLER.postDelayed(BANNER_TIMEOUT_RUNNABLE, STATUS_BANNER_MS);
    }

    private static AutoCaptionsEngine ensureEngine(Context ctx, String choice) {
        if (ENGINE_NANO.equals(choice)) {
            if (nanoEngine == null) {
                nanoEngine = new AutoCaptionsNanoEngine(ctx);
            }
            return nanoEngine;
        }
        if (androidEngine == null) {
            androidEngine = new AutoCaptionsPlatformEngine(ctx);
        }
        return androidEngine;
    }

    private static void closeEngine(String choice) {
        AutoCaptionsEngine old;
        if (ENGINE_NANO.equals(choice)) {
            old = nanoEngine;
            nanoEngine = null;
        } else {
            old = androidEngine;
            androidEngine = null;
        }
        if (old != null) {
            old.close();
        }
    }

    private static void closeEngines() {
        closeEngine(ENGINE_NANO);
        closeEngine(ENGINE_ANDROID);
    }

    private static void cancelCheckStatusTimeout() {
        Runnable r = checkStatusTimeoutRunnable;
        checkStatusTimeoutRunnable = null;
        if (r != null) {
            MAIN_HANDLER.removeCallbacks(r);
        }
    }

    private static void clearPendingIfGen(int gen) {
        synchronized (STATE_LOCK) {
            if (gen == sessionGen) {
                pendingStartTrackRef = null;
                pendingChunks = null;
                activeTrackRef = null;
            }
        }
    }

    private static boolean isActiveSession(CaptionSession session) {
        synchronized (STATE_LOCK) {
            return activeSession == session;
        }
    }

    private static boolean hasResumedActivity() {
        WeakReference<Activity> ref = currentActivityRef;
        Activity a = ref != null ? ref.get() : null;
        return a != null && !a.isFinishing() && !a.isDestroyed();
    }

    private static TrackBuffer getOrCreatePreloadBuffer(AudioTrack track) {
        TrackBuffer buffer = PRELOAD_BUFFERS.get(track);
        if (buffer != null) {
            return buffer;
        }
        while (PRELOAD_BUFFERS.size() >= PRELOAD_MAX_TRACKS) {
            Iterator<AudioTrack> it = PRELOAD_BUFFERS.keySet().iterator();
            if (it.hasNext()) {
                it.next();
                it.remove();
            } else {
                break;
            }
        }
        buffer = new TrackBuffer();
        PRELOAD_BUFFERS.put(track, buffer);
        return buffer;
    }

    private static String normalizeEngineChoice(String raw) {
        return ENGINE_NANO.equals(raw) ? ENGINE_NANO : ENGINE_ANDROID;
    }

    private static long bytesForDuration(int sampleRate, int channels, int encoding, long durationMs) {
        int bytesPerSample = encoding == AudioFormat.ENCODING_PCM_FLOAT ? 4 : 2;
        long bytesPerSec = (long) sampleRate * channels * bytesPerSample;
        return Math.max(1L, (bytesPerSec * durationMs) / 1000L);
    }

    private static void closeQuietly(ParcelFileDescriptor pfd) {
        try {
            pfd.close();
        } catch (Throwable ignored) {
        }
    }

    private static void closeQuietly(FileOutputStream out) {
        try {
            out.close();
        } catch (Throwable ignored) {
        }
    }

    private static final class AudioChunk {
        final byte[] data;
        final ByteOrder order;
        final int sampleRate;
        final int channelCount;
        final int encoding;

        AudioChunk(byte[] data, ByteOrder order, int sampleRate, int channelCount, int encoding) {
            this.data = data;
            this.order = order;
            this.sampleRate = sampleRate;
            this.channelCount = channelCount;
            this.encoding = encoding;
        }
    }

    private static final class TrackBuffer {
        final ArrayDeque<AudioChunk> chunks = new ArrayDeque<>();
        long bufferedBytes;

        void addDropOldest(AudioChunk chunk, long maxBytes) {
            chunks.addLast(chunk);
            bufferedBytes += chunk.data.length;
            while (bufferedBytes > maxBytes && !chunks.isEmpty()) {
                AudioChunk dropped = chunks.pollFirst();
                if (dropped != null) {
                    bufferedBytes -= dropped.data.length;
                }
            }
        }

        void addDropNewest(AudioChunk chunk, long maxBytes) {
            if (bufferedBytes + chunk.data.length > maxBytes) {
                return;
            }
            chunks.addLast(chunk);
            bufferedBytes += chunk.data.length;
        }
    }

    private static final class CaptionSession {
        final WeakReference<AudioTrack> trackRef;
        final AutoCaptionsEngine engine;
        final long queueMaxBytes;
        final Object queueLock = new Object();
        final ArrayDeque<AudioChunk> queue = new ArrayDeque<>();

        long bufferedBytes;
        boolean inputClosed;
        volatile boolean aborted;
        boolean pausedForRestart;
        Thread worker;
        ParcelFileDescriptor writeFd;
        ParcelFileDescriptor pendingSwapFd;

        volatile int engineRunId;
        volatile boolean restartedForLanguage;
        volatile String locale = DEFAULT_LANGUAGE;
        volatile Runnable restartTimeoutRunnable;
        volatile boolean gotAnyText;

        CaptionSession(
                AudioTrack track,
                AutoCaptionsEngine engine,
                ParcelFileDescriptor writeFd,
                long queueMaxBytes) {
            this.trackRef = new WeakReference<>(track);
            this.engine = engine;
            this.writeFd = writeFd;
            this.queueMaxBytes = queueMaxBytes;
        }

        boolean matchesTrack(AudioTrack track) {
            return !inputClosed && !aborted && trackRef.get() == track;
        }

        void drainFrom(TrackBuffer source) {
            synchronized (queueLock) {
                AudioChunk chunk;
                while ((chunk = source.chunks.pollFirst()) != null) {
                    if (bufferedBytes + chunk.data.length <= queueMaxBytes) {
                        queue.addLast(chunk);
                        bufferedBytes += chunk.data.length;
                    }
                }
                source.bufferedBytes = 0L;
            }
        }

        void enqueue(AudioChunk chunk, long maxBytes) {
            synchronized (queueLock) {
                if (inputClosed || aborted) {
                    return;
                }
                if (bufferedBytes + chunk.data.length > maxBytes) {
                    return;
                }
                queue.addLast(chunk);
                bufferedBytes += chunk.data.length;
                queueLock.notifyAll();
            }
        }

        void startWorker() {
            Thread t = new Thread(this::runWorker, "auto-captions-audio");
            worker = t;
            t.start();
        }

        void finishInput() {
            synchronized (queueLock) {
                inputClosed = true;
                queueLock.notifyAll();
            }
        }

        void beginSwap() {
            ParcelFileDescriptor oldFd;
            synchronized (queueLock) {
                pausedForRestart = true;
                oldFd = writeFd;
                writeFd = null;
                queueLock.notifyAll();
            }
            if (oldFd != null) {
                closeQuietly(oldFd);
            }
        }

        void completeSwap(ParcelFileDescriptor newWriteFd) {
            ParcelFileDescriptor stale;
            synchronized (queueLock) {
                if (aborted) {
                    closeQuietly(newWriteFd);
                    return;
                }
                stale = pendingSwapFd;
                pendingSwapFd = newWriteFd;
                writeFd = newWriteFd;
                pausedForRestart = false;
                queueLock.notifyAll();
            }
            if (stale != null) {
                closeQuietly(stale);
            }
        }

        void cancelRestartTimeout() {
            Runnable r = restartTimeoutRunnable;
            restartTimeoutRunnable = null;
            if (r != null) {
                MAIN_HANDLER.removeCallbacks(r);
            }
        }

        void abort(boolean stopEngine) {
            cancelRestartTimeout();
            aborted = true;
            ParcelFileDescriptor fd;
            ParcelFileDescriptor swapFd;
            Thread t;
            synchronized (queueLock) {
                inputClosed = true;
                pausedForRestart = false;
                queue.clear();
                bufferedBytes = 0L;
                fd = writeFd;
                writeFd = null;
                swapFd = pendingSwapFd;
                pendingSwapFd = null;
                t = worker;
                worker = null;
                queueLock.notifyAll();
            }
            if (fd != null) {
                closeQuietly(fd);
            }
            if (swapFd != null && swapFd != fd) {
                closeQuietly(swapFd);
            }
            if (t != null && t != Thread.currentThread()) {
                t.interrupt();
            }
            if (stopEngine) {
                engine.stop();
            }
        }

        private void runWorker() {
            ParcelFileDescriptor currentFd;
            synchronized (queueLock) {
                currentFd = writeFd;
            }
            if (currentFd == null) {
                return;
            }
            FileOutputStream[] outRef = new FileOutputStream[]{
                new FileOutputStream(currentFd.getFileDescriptor())
            };
            byte[] outChunk = new byte[OUT_CHUNK_BYTES];
            int[] outLen = new int[1];
            long[] paceState = new long[]{
                PACE_MAX_BUDGET_BYTES,
                SystemClock.elapsedRealtime()
            };
            PcmConverter.SampleSink sink = sample -> {
                if (aborted) {
                    return;
                }
                short pcm = PcmConverter.toPcm16(sample);
                outChunk[outLen[0]++] = (byte) (pcm & 0xFF);
                outChunk[outLen[0]++] = (byte) ((pcm >>> 8) & 0xFF);
                if (outLen[0] >= outChunk.length) {
                    flushChunk(outRef, outChunk, outLen, paceState);
                }
            };
            int currentRate = 0;
            PcmConverter converter = null;

            try {
                while (!aborted) {
                    AudioChunk chunk;
                    ParcelFileDescriptor swapFd = null;
                    synchronized (queueLock) {
                        while (!aborted && (pausedForRestart || (queue.isEmpty() && !inputClosed))) {
                            queueLock.wait();
                        }
                        if (aborted) {
                            break;
                        }
                        if (pendingSwapFd != null) {
                            swapFd = pendingSwapFd;
                            pendingSwapFd = null;
                        }
                        chunk = queue.pollFirst();
                        if (chunk == null) {
                            if (inputClosed) {
                                break;
                            }
                            continue;
                        }
                        bufferedBytes -= chunk.data.length;
                    }
                    if (swapFd != null) {
                        closeQuietly(outRef[0]);
                        outRef[0] = new FileOutputStream(swapFd.getFileDescriptor());
                        outLen[0] = 0;
                        paceState[0] = PACE_MAX_BUDGET_BYTES;
                        paceState[1] = SystemClock.elapsedRealtime();
                    }
                    if (converter == null || currentRate != chunk.sampleRate) {
                        currentRate = chunk.sampleRate;
                        converter = new PcmConverter(currentRate, sink);
                    }
                    ByteBuffer buf = ByteBuffer.wrap(chunk.data).order(chunk.order);
                    converter.push(buf, chunk.data.length, chunk.channelCount, chunk.encoding);
                }
                if (!aborted && outLen[0] > 0) {
                    flushChunk(outRef, outChunk, outLen, paceState);
                }
            } catch (IOException ignored) {
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            } catch (Throwable ignored) {
            } finally {
                closeQuietly(outRef[0]);
                ParcelFileDescriptor toClose;
                ParcelFileDescriptor swapToClose;
                synchronized (queueLock) {
                    toClose = writeFd;
                    writeFd = null;
                    swapToClose = pendingSwapFd;
                    pendingSwapFd = null;
                    worker = null;
                }
                if (toClose != null) {
                    closeQuietly(toClose);
                }
                if (swapToClose != null && swapToClose != toClose) {
                    closeQuietly(swapToClose);
                }
            }
        }

        private void flushChunk(
                FileOutputStream[] outRef,
                byte[] buf,
                int[] lenRef,
                long[] paceState) throws IOException, InterruptedException {
            int len = lenRef[0];
            lenRef[0] = 0;
            if (len <= 0 || aborted) {
                return;
            }
            while (!aborted) {
                long now = SystemClock.elapsedRealtime();
                long elapsed = Math.max(0L, now - paceState[1]);
                if (elapsed > 0L) {
                    paceState[0] = Math.min(
                            PACE_MAX_BUDGET_BYTES,
                            paceState[0] + elapsed * PACE_REFILL_BYTES_PER_MS);
                    paceState[1] = now;
                }
                if (paceState[0] >= len) {
                    break;
                }
                long deficit = len - paceState[0];
                long waitMs = Math.max(1L, (deficit + PACE_REFILL_BYTES_PER_MS - 1L) / PACE_REFILL_BYTES_PER_MS);
                synchronized (queueLock) {
                    if (aborted || pausedForRestart) {
                        return;
                    }
                    queueLock.wait(waitMs);
                }
            }
            if (aborted) {
                return;
            }
            synchronized (queueLock) {
                if (pausedForRestart) {
                    return;
                }
            }
            try {
                outRef[0].write(buf, 0, len);
                paceState[0] -= len;
            } catch (IOException e) {
                boolean swapping;
                synchronized (queueLock) {
                    swapping = pausedForRestart || pendingSwapFd != null;
                }
                if (!swapping) {
                    throw e;
                }
            }
        }
    }
}
