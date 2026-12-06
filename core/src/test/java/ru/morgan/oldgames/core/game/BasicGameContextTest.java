package ru.morgan.oldgames.core.game;

import java.util.Random;

import org.junit.jupiter.api.Test;

import ru.morgan.oldgames.core.platform.Clock;
import ru.morgan.oldgames.core.platform.SilentAudio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BasicGameContextTest {

    @Test
    void scoreAppliesLevelMultiplier() {
        BasicGameContext context = new BasicGameContext(new SilentAudio(), 5_000L, 4, 7L,
                fixedClock());
        context.addScore(10L);
        context.addScore(2L);
        assertEquals(48L, context.score());
    }

    @Test
    void rejectsNonPositiveBaseScore() {
        BasicGameContext context = new BasicGameContext(new SilentAudio(), 100L, 1, 1L,
                fixedClock());
        assertThrows(IllegalArgumentException.class, () -> context.addScore(0L));
        assertThrows(IllegalArgumentException.class, () -> context.addScore(-5L));
    }

    @Test
    void timerStartsOnlyAfterMarkStarted() {
        double[] now = {100d};
        Clock clock = () -> now[0];
        BasicGameContext context = new BasicGameContext(new SilentAudio(), 100L, 1, 1L, clock);
        assertEquals(0d, context.elapsedSeconds());
        context.markStarted();
        now[0] += 2.5d;
        assertEquals(2.5d, context.elapsedSeconds());
    }

    @Test
    void randomIsDeterministicFromSeed() {
        BasicGameContext first = new BasicGameContext(new SilentAudio(), 100L, 1, 42L,
                fixedClock());
        BasicGameContext second = new BasicGameContext(new SilentAudio(), 100L, 1, 42L,
                fixedClock());
        Random firstRandom = first.random();
        Random secondRandom = second.random();
        for (int i = 0; i < 20; i++) {
            assertEquals(firstRandom.nextLong(), secondRandom.nextLong());
        }
    }

    private static Clock fixedClock() {
        return () -> 0d;
    }
}
