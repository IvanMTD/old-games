package ru.morgan.oldgames.core.progress;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LevelRulesTest {

    @Test
    void thresholdsMatchDesignDocument() {
        assertEquals(100L, LevelRules.target(1));
        assertEquals(1_000L, LevelRules.target(2));
        assertEquals(5_000L, LevelRules.target(3));
        assertEquals(10_000L, LevelRules.target(4));
        assertEquals(20_000L, LevelRules.target(5));
        assertEquals(50_000L, LevelRules.target(6));
        assertEquals(100_000L, LevelRules.target(7));
        assertEquals(200_000L, LevelRules.target(8));
        assertEquals(500_000L, LevelRules.target(9));
        assertEquals(1_000_000L, LevelRules.target(10));
    }

    @Test
    void multipliersDoNotStack() {
        assertEquals(1, LevelRules.multiplier(1));
        assertEquals(2, LevelRules.multiplier(2));
        assertEquals(4, LevelRules.multiplier(3));
        assertEquals(10, LevelRules.multiplier(4));
        assertEquals(10, LevelRules.multiplier(6));
        assertEquals(100, LevelRules.multiplier(7));
        assertEquals(100, LevelRules.multiplier(10));
    }

    @Test
    void sumsMatchDesignDocument() {
        long targets = 0L;
        long baseTargets = 0L;
        for (int level = 1; level <= LevelRules.LEVEL_COUNT; level++) {
            targets += LevelRules.target(level);
            baseTargets += LevelRules.baseTarget(level);
        }
        assertEquals(1_886_100L, targets);
        assertEquals(27_850L, baseTargets);
    }

    @Test
    void rejectsOutOfRangeLevels() {
        assertThrows(IllegalArgumentException.class, () -> LevelRules.target(0));
        assertThrows(IllegalArgumentException.class, () -> LevelRules.target(11));
        assertThrows(IllegalArgumentException.class, () -> LevelRules.multiplier(-1));
    }
}
