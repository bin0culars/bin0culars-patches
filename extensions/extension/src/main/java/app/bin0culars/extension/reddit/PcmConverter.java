package app.bin0culars.extension.reddit;

import android.media.AudioFormat;
import java.io.IOException;
import java.nio.ByteBuffer;

final class PcmConverter {

    interface SampleSink {
        void onSample(float sample) throws IOException, InterruptedException;
    }

    static final int TARGET_SAMPLE_RATE = 16000;
    private static final int TAPS = 96;
    private static final int HISTORY = TAPS - 1;
    private static final int MAX_PHASES = 512;

    private final boolean passthrough;
    private final int up;
    private final int down;
    private final int phaseCount;
    private final float[][] phaseTable;
    private final SampleSink sink;
    private float[] monoScratch = new float[0];
    private float[] workBuf = new float[HISTORY];
    private int samplePos;
    private int num;

    PcmConverter(int srcRate, SampleSink sink) {
        this.sink = sink;
        int targetRate = TARGET_SAMPLE_RATE;
        if (srcRate <= 0 || srcRate == targetRate) {
            this.passthrough = true;
            this.up = 1;
            this.down = 1;
            this.phaseCount = 1;
            this.phaseTable = null;
            return;
        }
        this.passthrough = false;
        int g = gcd(srcRate, targetRate);
        this.down = srcRate / g;
        this.up = targetRate / g;
        this.phaseCount = Math.min(this.up, MAX_PHASES);
        double cutoffHz = srcRate > targetRate ? 7200.0 : 0.45 * srcRate;
        double fc = cutoffHz / srcRate;
        this.phaseTable = buildPhaseTable(this.phaseCount, fc);
    }

    void push(ByteBuffer buffer, int byteCount, int channels, int pcmEncoding)
            throws IOException, InterruptedException {
        int frames = frameCount(byteCount, channels, pcmEncoding);
        if (frames <= 0) {
            return;
        }
        monoScratch = decodeMono(buffer, byteCount, channels, pcmEncoding, monoScratch);
        if (passthrough) {
            for (int i = 0; i < frames; i++) {
                sink.onSample(monoScratch[i]);
            }
            return;
        }
        int needed = HISTORY + frames;
        if (workBuf.length < needed) {
            float[] grown = new float[needed];
            System.arraycopy(workBuf, 0, grown, 0, HISTORY);
            workBuf = grown;
        }
        System.arraycopy(monoScratch, 0, workBuf, HISTORY, frames);

        while (samplePos < frames) {
            int phase;
            if (phaseCount == up) {
                phase = num;
            } else {
                phase = (int) ((((long) num * phaseCount) + (up / 2)) / up);
                if (phase >= phaseCount) {
                    phase = phaseCount - 1;
                }
            }
            float[] coeffs = phaseTable[phase];
            float sum = 0f;
            int base = samplePos;
            for (int t = 0; t < TAPS; t++) {
                sum += workBuf[base + t] * coeffs[t];
            }
            sink.onSample(sum);

            long total = (long) num + down;
            samplePos += (int) (total / up);
            num = (int) (total % up);
        }

        System.arraycopy(workBuf, frames, workBuf, 0, HISTORY);
        samplePos -= frames;
    }

    private static float[][] buildPhaseTable(int phases, double fc) {
        float[][] table = new float[phases][TAPS];
        double center = (TAPS - 1) * 0.5;
        double twoFc = 2.0 * fc;
        for (int p = 0; p < phases; p++) {
            double frac = (double) p / phases;
            double sum = 0.0;
            for (int t = 0; t < TAPS; t++) {
                double x = t - center - frac;
                double sinc = Math.abs(x) < 1e-9
                        ? twoFc
                        : Math.sin(Math.PI * twoFc * x) / (Math.PI * x);
                double window = 0.54 - 0.46 * Math.cos(2.0 * Math.PI * t / (TAPS - 1));
                double v = sinc * window;
                table[p][t] = (float) v;
                sum += v;
            }
            if (sum != 0.0) {
                float inv = (float) (1.0 / sum);
                for (int t = 0; t < TAPS; t++) {
                    table[p][t] *= inv;
                }
            }
        }
        return table;
    }

    private static int gcd(int a, int b) {
        int x = Math.abs(a);
        int y = Math.abs(b);
        while (y != 0) {
            int r = x % y;
            x = y;
            y = r;
        }
        return x == 0 ? 1 : x;
    }

    static short toPcm16(float sample) {
        float clamped = Math.max(-1f, Math.min(1f, sample));
        return (short) Math.round(clamped * 32767f);
    }

    static int frameCount(int byteCount, int channels, int pcmEncoding) {
        int bytesPerSample = pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT ? 4 : 2;
        return byteCount / (bytesPerSample * channels);
    }

    static boolean hasAudioAbove(
            ByteBuffer buffer,
            int byteCount,
            int channels,
            int pcmEncoding,
            float threshold) {
        int frames = frameCount(byteCount, channels, pcmEncoding);
        if (frames <= 0) {
            return false;
        }
        int totalSamples = frames * channels;
        if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
            for (int i = 0; i < totalSamples; i++) {
                if (Math.abs(buffer.getFloat()) > threshold) {
                    return true;
                }
            }
        } else {
            int intThreshold = (int) (threshold * 32768f);
            for (int i = 0; i < totalSamples; i++) {
                int s = buffer.getShort();
                if (s == Short.MIN_VALUE || Math.abs(s) > intThreshold) {
                    return true;
                }
            }
        }
        return false;
    }

    static float[] decodeMono(
            ByteBuffer buffer,
            int byteCount,
            int channels,
            int pcmEncoding,
            float[] scratch) {
        int frames = frameCount(byteCount, channels, pcmEncoding);
        if (scratch.length < frames) {
            scratch = new float[frames];
        }
        if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
            for (int f = 0; f < frames; f++) {
                float sum = 0f;
                for (int c = 0; c < channels; c++) {
                    sum += buffer.getFloat();
                }
                scratch[f] = sum / channels;
            }
        } else {
            for (int f = 0; f < frames; f++) {
                float sum = 0f;
                for (int c = 0; c < channels; c++) {
                    sum += buffer.getShort() / 32768f;
                }
                scratch[f] = sum / channels;
            }
        }
        return scratch;
    }
}
