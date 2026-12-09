package com.yudish.flight.fx;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Pure Java synthesized cockpit audio cues (no external audio assets required).
 * Plays non-blocking chimes for unsafe landing alerts, level checkpoints,
 * safe landings, and terrain impacts.
 */
public final class FlightAudioFX {

    private static final float SAMPLE_RATE = 22050f;
    private static final ExecutorService AUDIO_POOL = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "cockpit-audio");
        t.setDaemon(true);
        return t;
    });
    private static final AtomicBoolean muted = new AtomicBoolean(false);
    private static volatile long lastAlertMs = 0L;

    private FlightAudioFX() {}

    public static void setMuted(boolean value) {
        muted.set(value);
    }

    public static boolean isMuted() {
        return muted.get();
    }

    public static void playUnsafeAlert() {
        long now = System.currentTimeMillis();
        if (muted.get() || now - lastAlertMs < 1400) {
            return;
        }
        lastAlertMs = now;
        AUDIO_POOL.submit(() -> {
            playTone(920.0, 110, 0.25);
            playTone(680.0, 130, 0.25);
        });
    }

    public static void playLevelCleared() {
        if (muted.get()) return;
        AUDIO_POOL.submit(() -> {
            playTone(587.33, 75, 0.22);
            playTone(783.99, 85, 0.22);
            playTone(1046.50, 120, 0.22);
        });
    }

    public static void playSafeLanding() {
        if (muted.get()) return;
        AUDIO_POOL.submit(() -> {
            playTone(523.25, 110, 0.24);
            playTone(659.25, 110, 0.24);
            playTone(783.99, 200, 0.24);
        });
    }

    public static void playCrashImpact() {
        if (muted.get()) return;
        AUDIO_POOL.submit(() -> playNoiseBurst(260, 0.35));
    }

    private static void playTone(double freqHz, int durationMs, double volume) {
        try {
            AudioFormat format = new AudioFormat(SAMPLE_RATE, 8, 1, true, false);
            try (SourceDataLine line = AudioSystem.getSourceDataLine(format)) {
                line.open(format);
                line.start();
                int samples = (int) ((durationMs / 1000.0) * SAMPLE_RATE);
                byte[] buf = new byte[samples];
                for (int i = 0; i < samples; i++) {
                    double env = 1.0 - (double) i / samples;
                    double angle = 2.0 * Math.PI * freqHz * i / SAMPLE_RATE;
                    buf[i] = (byte) (Math.sin(angle) * 127.0 * volume * env);
                }
                line.write(buf, 0, buf.length);
                line.drain();
            }
        } catch (Exception ignored) {
            // Audio device unavailable; ignore silently so simulation never stalls
        }
    }

    private static void playNoiseBurst(int durationMs, double volume) {
        try {
            AudioFormat format = new AudioFormat(SAMPLE_RATE, 8, 1, true, false);
            try (SourceDataLine line = AudioSystem.getSourceDataLine(format)) {
                line.open(format);
                line.start();
                int samples = (int) ((durationMs / 1000.0) * SAMPLE_RATE);
                byte[] buf = new byte[samples];
                for (int i = 0; i < samples; i++) {
                    double env = Math.pow(1.0 - (double) i / samples, 1.5);
                    double low = Math.sin(2.0 * Math.PI * 85.0 * i / SAMPLE_RATE);
                    double grit = (Math.random() * 2.0 - 1.0) * 0.6;
                    buf[i] = (byte) ((low * 0.6 + grit) * 127.0 * volume * env);
                }
                line.write(buf, 0, buf.length);
                line.drain();
            }
        } catch (Exception ignored) {
        }
    }
}
