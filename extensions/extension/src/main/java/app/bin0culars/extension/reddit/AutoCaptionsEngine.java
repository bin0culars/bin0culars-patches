package app.bin0culars.extension.reddit;

import android.os.ParcelFileDescriptor;

interface AutoCaptionsEngine {

    enum Availability {
        UNAVAILABLE,
        NEEDS_DOWNLOAD,
        DOWNLOADING,
        READY
    }

    interface StatusCallback {
        void onStatus(Availability availability);
    }

    interface DownloadCallback {
        void onComplete();

        void onError();
    }

    interface Listener {
        void onPartial(String text);

        void onFinal(String text);

        void onDone();

        void onError(String text);
    }

    void checkStatus(String language, StatusCallback callback);

    void download(String language, DownloadCallback callback);

    void start(ParcelFileDescriptor audioReadFd, String language, Listener listener);

    void stop();

    void close();
}
