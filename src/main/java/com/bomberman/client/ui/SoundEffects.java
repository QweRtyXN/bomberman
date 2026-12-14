package com.bomberman.client.ui;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Pure standard-JDK procedural 8-bit retro sound effect synthesizer using javax.sound.sampled.
 * Zero external audio files or libraries; runs asynchronously on a daemon worker and degrades
 * silently if no audio output line is available on the host OS.
 */
public final class SoundEffects {
    private static final float SAMPLE_RATE = 22050f;
    private static final AudioFormat FORMAT = new AudioFormat(SAMPLE_RATE, 16, 1, true, false);

    private static final AtomicBoolean enabled = new AtomicBoolean(true);
    private static final AtomicBoolean audioUnavailable = new AtomicBoolean(false);
    private static final ExecutorService audioWorker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "retro-sfx-worker");
        t.setDaemon(true);
        return t;
    });

    private SoundEffects() {}

    public static boolean isEnabled() {
        return enabled.get();
    }

    public static void setEnabled(boolean value) {
        enabled.set(value);
    }

    public static boolean toggleEnabled() {
        while (true) {
            boolean cur = enabled.get();
            if (enabled.compareAndSet(cur, !cur)) {
                return !cur;
            }
        }
    }

    public static void playBombPlace() {
        submit(() -> playPcm(synthesizeSquareSweep(280, 150, 75, 0.22)));
    }

    public static void playExplosion() {
        submit(() -> playPcm(synthesizeExplosion(210, 0.28)));
    }

    public static void playBonusPickup() {
        submit(() -> {
            playPcm(synthesizeSquareSweep(523.25, 659.25, 65, 0.20));
            playPcm(synthesizeSquareSweep(783.99, 1046.5, 95, 0.20));
        });
    }

    public static void playRoundWin() {
        submit(() -> {
            playPcm(synthesizeSquareSweep(523.25, 523.25, 80, 0.20));
            playPcm(synthesizeSquareSweep(659.25, 659.25, 80, 0.20));
            playPcm(synthesizeSquareSweep(783.99, 1046.5, 160, 0.22));
        });
    }

    public static void playRoundLoss() {
        submit(() -> {
            playPcm(synthesizeSquareSweep(392.0, 330.0, 110, 0.20));
            playPcm(synthesizeSquareSweep(293.66, 196.0, 180, 0.20));
        });
    }

    public static void playAchievement() {
        submit(() -> {
            playPcm(synthesizeSquareSweep(659.25, 659.25, 60, 0.18));
            playPcm(synthesizeSquareSweep(783.99, 783.99, 60, 0.18));
            playPcm(synthesizeSquareSweep(1046.5, 1318.5, 140, 0.20));
        });
    }

    private static void submit(Runnable task) {
        if (!enabled.get() || audioUnavailable.get() || audioWorker.isShutdown()) {
            return;
        }
        try {
            audioWorker.submit(task);
        } catch (Exception ignored) {
        }
    }

    private static byte[] synthesizeSquareSweep(double startHz, double endHz, int durationMs, double volume) {
        int samples = (int) (SAMPLE_RATE * durationMs / 1000.0);
        byte[] buf = new byte[samples * 2];
        double phase = 0.0;
        for (int i = 0; i < samples; i++) {
            double t = (double) i / samples;
            double freq = startHz + (endHz - startHz) * t;
            phase += 2.0 * Math.PI * freq / SAMPLE_RATE;
            double env = 1.0 - t * 0.85;
            double wave = Math.sin(phase) >= 0 ? 1.0 : -1.0;
            short val = (short) (wave * env * volume * Short.MAX_VALUE);
            buf[i * 2] = (byte) (val & 0xFF);
            buf[i * 2 + 1] = (byte) ((val >>> 8) & 0xFF);
        }
        return buf;
    }

    private static byte[] synthesizeExplosion(int durationMs, double volume) {
        int samples = (int) (SAMPLE_RATE * durationMs / 1000.0);
        byte[] buf = new byte[samples * 2];
        Random rng = new Random(0xB0BB13L);
        double lp = 0.0;
        for (int i = 0; i < samples; i++) {
            double t = (double) i / samples;
            double noise = rng.nextDouble() * 2.0 - 1.0;
            double alpha = 0.35 * (1.0 - t * 0.75);
            lp = lp + alpha * (noise - lp);
            double env = Math.pow(1.0 - t, 1.6);
            short val = (short) (Math.max(-1.0, Math.min(1.0, lp * 2.2)) * env * volume * Short.MAX_VALUE);
            buf[i * 2] = (byte) (val & 0xFF);
            buf[i * 2 + 1] = (byte) ((val >>> 8) & 0xFF);
        }
        return buf;
    }

    private static void playPcm(byte[] pcm) {
        if (!enabled.get() || audioUnavailable.get()) return;
        try (SourceDataLine line = AudioSystem.getSourceDataLine(FORMAT)) {
            line.open(FORMAT, Math.max(4096, pcm.length));
            line.start();
            line.write(pcm, 0, pcm.length);
            line.drain();
        } catch (Throwable t) {
            audioUnavailable.set(true);
        }
    }

    public static void shutdown() {
        audioWorker.shutdownNow();
    }
}
