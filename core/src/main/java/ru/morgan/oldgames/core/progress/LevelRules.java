package ru.morgan.oldgames.core.progress;

/**
 * Пороги и множители уровней — единственный источник чисел (docs/07-levels.md).
 * Игры и экраны не дублируют таблицу.
 */
public final class LevelRules {

    public static final int LEVEL_COUNT = 10;

    private static final long[] TARGET = {
            100L, 1_000L, 5_000L, 10_000L, 20_000L,
            50_000L, 100_000L, 200_000L, 500_000L, 1_000_000L
    };

    private static final int[] MULTIPLIER = {
            1, 2, 4, 10, 10, 10, 100, 100, 100, 100
    };

    private LevelRules() {
    }

    public static long target(int levelNo) {
        requireLevel(levelNo);
        return TARGET[levelNo - 1];
    }

    public static int multiplier(int levelNo) {
        requireLevel(levelNo);
        return MULTIPLIER[levelNo - 1];
    }

    /** Базовая цель: сколько базовых очков нужно набрать за уровень ({@code T_n / M_n}). */
    public static long baseTarget(int levelNo) {
        return target(levelNo) / multiplier(levelNo);
    }

    private static void requireLevel(int levelNo) {
        if (levelNo < 1 || levelNo > LEVEL_COUNT) {
            throw new IllegalArgumentException("levelNo должен быть в диапазоне 1.." + LEVEL_COUNT);
        }
    }
}
