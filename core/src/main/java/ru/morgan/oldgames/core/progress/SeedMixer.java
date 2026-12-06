package ru.morgan.oldgames.core.progress;

/**
 * Детерминированный seed уровня: {@code mix(runSeed, levelNo)}. Продолжение игры
 * не требует сериализации состояния — уровень собирается заново из конфигурации.
 */
public final class SeedMixer {

    private static final long GOLDEN = 0x9E3779B97F4A7C15L;
    private static final long MIX_A = 0xBF58476D1CE4E5B9L;
    private static final long MIX_B = 0x94D049BB133111EBL;

    private SeedMixer() {
    }

    public static long mix(long runSeed, int levelNo) {
        long z = runSeed + GOLDEN * levelNo;
        z = (z ^ (z >>> 30)) * MIX_A;
        z = (z ^ (z >>> 27)) * MIX_B;
        return z ^ (z >>> 31);
    }
}
