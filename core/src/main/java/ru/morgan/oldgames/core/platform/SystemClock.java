package ru.morgan.oldgames.core.platform;

import java.util.Locale;

/** Монотонные часы на {@link System#nanoTime()}. */
public final class SystemClock implements Clock {

    private static final double NANOS_PER_SECOND = 1_000_000_000d;

    private final long originNanos = System.nanoTime();

    @Override
    public double nowSeconds() {
        return (System.nanoTime() - originNanos) / NANOS_PER_SECOND;
    }

    /** Форматирует миллисекунды как {@code mm:ss}. */
    public static String formatDuration(long millis) {
        long totalSeconds = Math.max(0L, millis) / 1000L;
        long minutes = totalSeconds / 60L;
        long seconds = totalSeconds % 60L;
        return String.format(Locale.ROOT, "%02d:%02d", minutes, seconds);
    }
}
