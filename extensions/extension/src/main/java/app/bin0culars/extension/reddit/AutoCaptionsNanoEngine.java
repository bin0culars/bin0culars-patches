package app.bin0culars.extension.reddit;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import com.google.mlkit.genai.common.DownloadStatus;
import com.google.mlkit.genai.common.FeatureStatus;
import com.google.mlkit.genai.common.GenAiException;
import com.google.mlkit.genai.common.audio.AudioSource;
import com.google.mlkit.genai.speechrecognition.SpeechRecognition;
import com.google.mlkit.genai.speechrecognition.SpeechRecognizer;
import com.google.mlkit.genai.speechrecognition.SpeechRecognizerOptions;
import com.google.mlkit.genai.speechrecognition.SpeechRecognizerRequest;
import com.google.mlkit.genai.speechrecognition.SpeechRecognizerResponse;
import java.util.Locale;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import kotlin.ResultKt;
import kotlin.Unit;
import kotlin.coroutines.Continuation;
import kotlin.coroutines.CoroutineContext;
import kotlin.coroutines.intrinsics.IntrinsicsKt;
import kotlinx.coroutines.CompletableJob;
import kotlinx.coroutines.Dispatchers;
import kotlinx.coroutines.JobKt;
import kotlinx.coroutines.flow.Flow;
import kotlinx.coroutines.flow.FlowCollector;

final class AutoCaptionsNanoEngine implements AutoCaptionsEngine {

    private final Context appContext;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Object lock = new Object();
    private final ExecutorService stopExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "auto-captions-nano-stop");
        t.setDaemon(true);
        return t;
    });

    private SpeechRecognizer client;
    private String clientLanguage;
    private CompletableJob activeStatusJob;
    private CompletableJob activeDownloadJob;
    private CompletableJob activeRunJob;
    private ParcelFileDescriptor activeReadFd;
    private int runSeq;
    private boolean closed;
    private volatile CountDownLatch pendingStopLatch;

    AutoCaptionsNanoEngine(Context context) {
        this.appContext = context.getApplicationContext();
    }

    @Override
    public void checkStatus(String language, StatusCallback callback) {
        new Thread(() -> {
            if (isClosed()) {
                return;
            }
            SpeechRecognizer sr;
            try {
                sr = getOrCreateClient(language);
            } catch (Throwable t) {
                post(() -> {
                    if (!isClosed()) {
                        callback.onStatus(Availability.UNAVAILABLE);
                    }
                });
                return;
            }
            CompletableJob job = JobKt.Job(null);
            CoroutineContext ctx = Dispatchers.getIO().plus(job);
            CompletableJob old;
            synchronized (lock) {
                if (closed) {
                    job.cancel(null);
                    return;
                }
                old = activeStatusJob;
                activeStatusJob = job;
            }
            cancelQuietly(old);

            AtomicBoolean handled = new AtomicBoolean(false);
            Continuation<Integer> continuation = new Continuation<Integer>() {
                @Override
                public CoroutineContext getContext() {
                    return ctx;
                }

                @Override
                public void resumeWith(Object result) {
                    if (!handled.compareAndSet(false, true) || isClosed()) {
                        return;
                    }
                    try {
                        ResultKt.throwOnFailure(result);
                        int status = result instanceof Integer ? (Integer) result : FeatureStatus.UNAVAILABLE;
                        deliverStatus(status, callback);
                    } catch (CancellationException ignored) {
                    } catch (Throwable t) {
                        post(() -> {
                            if (!isClosed()) {
                                callback.onStatus(Availability.UNAVAILABLE);
                            }
                        });
                    }
                }
            };
            try {
                Object ret = sr.checkStatus(continuation);
                if (ret != IntrinsicsKt.getCOROUTINE_SUSPENDED() && handled.compareAndSet(false, true)) {
                    int status = ret instanceof Integer ? (Integer) ret : FeatureStatus.UNAVAILABLE;
                    deliverStatus(status, callback);
                }
            } catch (Throwable t) {
                if (handled.compareAndSet(false, true) && !isClosed()) {
                    post(() -> {
                        if (!isClosed()) {
                            callback.onStatus(Availability.UNAVAILABLE);
                        }
                    });
                }
            }
        }, "auto-captions-nano-status").start();
    }

    private void deliverStatus(int status, StatusCallback callback) {
        post(() -> {
            if (isClosed()) {
                return;
            }
            if (status == FeatureStatus.AVAILABLE) {
                callback.onStatus(Availability.READY);
            } else if (status == FeatureStatus.DOWNLOADABLE) {
                callback.onStatus(Availability.NEEDS_DOWNLOAD);
            } else if (status == FeatureStatus.DOWNLOADING) {
                callback.onStatus(Availability.DOWNLOADING);
            } else {
                callback.onStatus(Availability.UNAVAILABLE);
            }
        });
    }

    @Override
    public void download(String language, DownloadCallback callback) {
        new Thread(() -> {
            if (isClosed()) {
                return;
            }
            SpeechRecognizer sr;
            try {
                sr = getOrCreateClient(language);
            } catch (Throwable t) {
                post(() -> {
                    if (!isClosed()) {
                        callback.onError();
                    }
                });
                return;
            }
            CompletableJob job = JobKt.Job(null);
            CoroutineContext ctx = Dispatchers.getIO().plus(job);
            CompletableJob old;
            synchronized (lock) {
                if (closed) {
                    job.cancel(null);
                    return;
                }
                old = activeDownloadJob;
                activeDownloadJob = job;
            }
            cancelQuietly(old);

            AtomicBoolean terminal = new AtomicBoolean(false);
            Flow<DownloadStatus> flow;
            try {
                flow = sr.download();
            } catch (Throwable t) {
                post(() -> {
                    if (!isClosed()) {
                        callback.onError();
                    }
                });
                return;
            }

            FlowCollector<DownloadStatus> collector = new FlowCollector<DownloadStatus>() {
                @Override
                public Object emit(DownloadStatus value, Continuation<? super Unit> completion) {
                    if (isClosed() || value == null) {
                        return Unit.INSTANCE;
                    }
                    if (value instanceof DownloadStatus.DownloadCompleted) {
                        if (terminal.compareAndSet(false, true)) {
                            post(() -> {
                                if (!isClosed()) {
                                    callback.onComplete();
                                }
                            });
                        }
                    } else if (value instanceof DownloadStatus.DownloadFailed) {
                        if (terminal.compareAndSet(false, true)) {
                            post(() -> {
                                if (!isClosed()) {
                                    callback.onError();
                                }
                            });
                        }
                    }
                    return Unit.INSTANCE;
                }
            };

            Continuation<Unit> continuation = new Continuation<Unit>() {
                @Override
                public CoroutineContext getContext() {
                    return ctx;
                }

                @Override
                public void resumeWith(Object result) {
                    try {
                        ResultKt.throwOnFailure(result);
                        if (terminal.compareAndSet(false, true) && !isClosed()) {
                            post(() -> {
                                if (!isClosed()) {
                                    callback.onComplete();
                                }
                            });
                        }
                    } catch (CancellationException ignored) {
                    } catch (Throwable t) {
                        if (terminal.compareAndSet(false, true) && !isClosed()) {
                            post(() -> {
                                if (!isClosed()) {
                                    callback.onError();
                                }
                            });
                        }
                    }
                }
            };

            try {
                Object ret = flow.collect(collector, continuation);
                if (ret != IntrinsicsKt.getCOROUTINE_SUSPENDED()
                        && terminal.compareAndSet(false, true)
                        && !isClosed()) {
                    post(() -> {
                        if (!isClosed()) {
                            callback.onComplete();
                        }
                    });
                }
            } catch (CancellationException ignored) {
            } catch (Throwable t) {
                if (terminal.compareAndSet(false, true) && !isClosed()) {
                    post(() -> {
                        if (!isClosed()) {
                            callback.onError();
                        }
                    });
                }
            }
        }, "auto-captions-nano-download").start();
    }

    @Override
    public void start(ParcelFileDescriptor audioReadFd, String language, Listener listener) {
        stop();
        int runId;
        CompletableJob job = JobKt.Job(null);
        synchronized (lock) {
            if (closed) {
                closeQuietly(audioReadFd);
                return;
            }
            runId = ++runSeq;
            activeRunJob = job;
            activeReadFd = audioReadFd;
        }

        new Thread(() -> {
            awaitPendingStop();
            if (!isRunActive(runId)) {
                closeRunFd(runId);
                return;
            }
            SpeechRecognizer sr;
            try {
                sr = getOrCreateClient(language);
            } catch (Throwable t) {
                if (finishRun(runId)) {
                    String msg = formatThrowable(t);
                    post(() -> listener.onError(msg));
                }
                return;
            }

            SpeechRecognizerRequest request;
            try {
                SpeechRecognizerRequest.Builder requestBuilder = new SpeechRecognizerRequest.Builder();
                requestBuilder.setAudioSource(
                        AudioSource.fromPfd(audioReadFd, AudioSource.Mode.STREAMING));
                request = requestBuilder.build();
            } catch (Throwable t) {
                if (finishRun(runId)) {
                    String msg = formatThrowable(t);
                    post(() -> listener.onError(msg));
                }
                return;
            }

            Flow<SpeechRecognizerResponse> flow;
            try {
                flow = sr.startRecognition(request);
            } catch (Throwable t) {
                if (finishRun(runId)) {
                    String msg = formatThrowable(t);
                    post(() -> listener.onError(msg));
                }
                return;
            }

            CoroutineContext ctx = Dispatchers.getIO().plus(job);
            FlowCollector<SpeechRecognizerResponse> collector = new FlowCollector<SpeechRecognizerResponse>() {
                @Override
                public Object emit(SpeechRecognizerResponse response, Continuation<? super Unit> completion) {
                    if (!isRunActive(runId) || response == null) {
                        return Unit.INSTANCE;
                    }
                    if (response instanceof SpeechRecognizerResponse.PartialTextResponse) {
                        String text = ((SpeechRecognizerResponse.PartialTextResponse) response).getText();
                        if (text != null && !text.isEmpty()) {
                            post(() -> {
                                if (isRunActive(runId)) {
                                    listener.onPartial(text);
                                }
                            });
                        }
                    } else if (response instanceof SpeechRecognizerResponse.FinalTextResponse) {
                        SpeechRecognizerResponse.FinalTextResponse fin =
                                (SpeechRecognizerResponse.FinalTextResponse) response;
                        String text = fin.getText();
                        if (text != null && !text.isEmpty()) {
                            post(() -> {
                                if (isRunActive(runId)) {
                                    listener.onFinal(text);
                                }
                            });
                        }
                    } else if (response instanceof SpeechRecognizerResponse.CompletedResponse) {
                        post(() -> {
                            if (finishRun(runId)) {
                                listener.onDone();
                            }
                        });
                    } else if (response instanceof SpeechRecognizerResponse.ErrorResponse) {
                        Throwable e = ((SpeechRecognizerResponse.ErrorResponse) response).getE();
                        String msg = formatThrowable(e);
                        post(() -> {
                            if (finishRun(runId)) {
                                listener.onError(msg);
                            }
                        });
                    }
                    return Unit.INSTANCE;
                }
            };

            Continuation<Unit> continuation = new Continuation<Unit>() {
                @Override
                public CoroutineContext getContext() {
                    return ctx;
                }

                @Override
                public void resumeWith(Object result) {
                    try {
                        ResultKt.throwOnFailure(result);
                        post(() -> {
                            if (finishRun(runId)) {
                                listener.onDone();
                            }
                        });
                    } catch (CancellationException ignored) {
                    } catch (Throwable t) {
                        String msg = formatThrowable(t);
                        post(() -> {
                            if (finishRun(runId)) {
                                listener.onError(msg);
                            }
                        });
                    }
                }
            };

            try {
                Object ret = flow.collect(collector, continuation);
                if (ret != IntrinsicsKt.getCOROUTINE_SUSPENDED()) {
                    post(() -> {
                        if (finishRun(runId)) {
                            listener.onDone();
                        }
                    });
                }
            } catch (CancellationException ignored) {
            } catch (Throwable t) {
                String msg = formatThrowable(t);
                post(() -> {
                    if (finishRun(runId)) {
                        listener.onError(msg);
                    }
                });
            }
        }, "auto-captions-nano-run").start();
    }

    @Override
    public void stop() {
        CompletableJob job;
        ParcelFileDescriptor fd;
        SpeechRecognizer sr;
        synchronized (lock) {
            runSeq++;
            job = activeRunJob;
            activeRunJob = null;
            fd = activeReadFd;
            activeReadFd = null;
            sr = client;
        }
        cancelQuietly(job);
        if (fd != null) {
            closeQuietly(fd);
        }
        if (sr != null) {
            CountDownLatch latch = new CountDownLatch(1);
            pendingStopLatch = latch;
            try {
                stopExecutor.execute(() -> {
                    try {
                        callStopRecognition(sr);
                    } finally {
                        latch.countDown();
                    }
                });
            } catch (Throwable ignored) {
                latch.countDown();
            }
        }
    }

    @Override
    public void close() {
        CompletableJob statusJob;
        CompletableJob downloadJob;
        CompletableJob runJob;
        ParcelFileDescriptor fd;
        SpeechRecognizer sr;
        synchronized (lock) {
            closed = true;
            runSeq++;
            statusJob = activeStatusJob;
            activeStatusJob = null;
            downloadJob = activeDownloadJob;
            activeDownloadJob = null;
            runJob = activeRunJob;
            activeRunJob = null;
            fd = activeReadFd;
            activeReadFd = null;
            sr = client;
            client = null;
            clientLanguage = null;
        }
        cancelQuietly(statusJob);
        cancelQuietly(downloadJob);
        cancelQuietly(runJob);
        if (fd != null) {
            closeQuietly(fd);
        }
        if (sr != null) {
            try {
                stopExecutor.execute(() -> {
                    callStopRecognition(sr);
                    try {
                        sr.close();
                    } catch (Throwable ignored) {
                    }
                });
            } catch (Throwable ignored) {
            }
        }
        stopExecutor.shutdown();
    }

    private void awaitPendingStop() {
        CountDownLatch latch = pendingStopLatch;
        if (latch != null) {
            try {
                latch.await(2, TimeUnit.SECONDS);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private SpeechRecognizer getOrCreateClient(String language) {
        synchronized (lock) {
            if (closed) {
                throw new IllegalStateException("Engine closed");
            }
            MlKitInit.ensure(appContext);
            if (client != null && language.equals(clientLanguage)) {
                return client;
            }
            SpeechRecognizer old = client;
            client = null;
            clientLanguage = null;
            if (old != null) {
                try {
                    old.close();
                } catch (Throwable ignored) {
                }
            }
            SpeechRecognizerOptions.Builder options = SpeechRecognizerOptions.Companion.builder();
            options.setLocale(Locale.forLanguageTag(language));
            options.setPreferredMode(SpeechRecognizerOptions.Mode.MODE_ADVANCED);
            client = SpeechRecognition.INSTANCE.getClient(options.build());
            clientLanguage = language;
            return client;
        }
    }

    private void callStopRecognition(SpeechRecognizer sr) {
        CompletableJob job = JobKt.Job(null);
        CoroutineContext ctx = Dispatchers.getIO().plus(job);
        CountDownLatch done = new CountDownLatch(1);
        Continuation<Unit> cont = new Continuation<Unit>() {
            @Override
            public CoroutineContext getContext() {
                return ctx;
            }

            @Override
            public void resumeWith(Object result) {
                done.countDown();
            }
        };
        try {
            Object ret = sr.stopRecognition(cont);
            if (ret == IntrinsicsKt.getCOROUTINE_SUSPENDED()) {
                done.await(2, TimeUnit.SECONDS);
            }
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        } catch (Throwable ignored) {
        }
    }

    private boolean isClosed() {
        synchronized (lock) {
            return closed;
        }
    }

    private boolean isRunActive(int runId) {
        synchronized (lock) {
            return !closed && runId == runSeq;
        }
    }

    private boolean finishRun(int runId) {
        ParcelFileDescriptor fd = null;
        synchronized (lock) {
            if (closed || runId != runSeq) {
                return false;
            }
            runSeq++;
            activeRunJob = null;
            fd = activeReadFd;
            activeReadFd = null;
        }
        if (fd != null) {
            closeQuietly(fd);
        }
        return true;
    }

    private void closeRunFd(int runId) {
        ParcelFileDescriptor fd = null;
        synchronized (lock) {
            if (runId == runSeq) {
                fd = activeReadFd;
                activeReadFd = null;
            }
        }
        if (fd != null) {
            closeQuietly(fd);
        }
    }

    private void post(Runnable runnable) {
        mainHandler.post(runnable);
    }

    private static void cancelQuietly(CompletableJob job) {
        if (job != null) {
            try {
                job.cancel(null);
            } catch (Throwable ignored) {
            }
        }
    }

    private static void closeQuietly(ParcelFileDescriptor pfd) {
        try {
            pfd.close();
        } catch (Throwable ignored) {
        }
    }

    private static String formatThrowable(Throwable t) {
        if (t == null) {
            return "unknown error";
        }
        String codePrefix = "";
        if (t instanceof GenAiException) {
            codePrefix = "code=" + ((GenAiException) t).getErrorCode() + " ";
        }
        String msg = t.getMessage();
        String detail = msg != null && !msg.isEmpty() ? msg : t.getClass().getSimpleName();
        return codePrefix + detail;
    }
}
