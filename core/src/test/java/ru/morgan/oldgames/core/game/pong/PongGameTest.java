package ru.morgan.oldgames.core.game.pong;

import java.util.Set;

import org.junit.jupiter.api.Test;

import ru.morgan.oldgames.core.game.BasicGameContext;
import ru.morgan.oldgames.core.game.LevelConfig;
import ru.morgan.oldgames.core.game.LevelOutcome;
import ru.morgan.oldgames.core.input.InputState;
import ru.morgan.oldgames.core.platform.Clock;
import ru.morgan.oldgames.core.platform.SilentAudio;
import ru.morgan.oldgames.core.progress.LevelRules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PongGameTest {

    private static final double STEP = 1d / 60d;

    @Test
    void levelConfigIsDeterministicAndMatchesLevelRules() {
        PongGame game = new PongGame();
        LevelConfig first = game.levelConfig(1234L, 4);
        LevelConfig second = game.levelConfig(1234L, 4);
        assertEquals(first, second);
        assertEquals(LevelRules.target(4), first.scoreTarget());
        assertEquals(LevelRules.multiplier(4), first.scoreMultiplier());
        assertNotEquals(first.seed(), game.levelConfig(1235L, 4).seed());
        assertNotEquals(first.seed(), game.levelConfig(1234L, 5).seed());
    }

    @Test
    void threeFactorScoreCalibratesThreshold() {
        for (int level = 1; level <= LevelRules.LEVEL_COUNT; level++) {
            long baseTarget = LevelRules.baseTarget(level);
            long shutout = PongGame.baseScore(baseTarget, 10, 180_000L);
            assertTrue(shutout >= Math.round(1.15d * baseTarget),
                    "10:0 за 3 минуты должен уверенно проходить порог на уровне " + level);
            long comfortable = PongGame.baseScore(baseTarget, 5, 270_000L);
            assertTrue(comfortable >= baseTarget,
                    "10:5 за 4:30 должен добирать порог на уровне " + level);
            long narrow = PongGame.baseScore(baseTarget, 1, 360_000L);
            assertTrue(narrow < baseTarget,
                    "10:9 за 6 минут не должен добирать порог на уровне " + level);
        }
    }

    @Test
    void laterLevelsAreFasterAndTheAiIsStronger() {
        PongGame game = new PongGame();
        for (int level = 1; level < LevelRules.LEVEL_COUNT; level++) {
            LevelConfig current = game.levelConfig(1L, level);
            LevelConfig next = game.levelConfig(1L, level + 1);
            assertTrue(next.floatParam("ballSpeed", 0f) > current.floatParam("ballSpeed", 0f),
                    "мяч должен ускоряться с уровнем " + level);
            assertTrue(next.floatParam("aiSpeed", 0f) > current.floatParam("aiSpeed", 0f),
                    "ИИ должен ускоряться с уровнем " + level);
            assertTrue(next.floatParam("aiError", 0f) < current.floatParam("aiError", 0f),
                    "ошибка прицела ИИ должна падать с уровнем " + level);
        }
    }

    @Test
    void fastBallDoesNotTunnelThroughPaddle() {
        PongGame game = new PongGame();
        TestClock clock = new TestClock();
        LevelConfig config = game.levelConfig(9L, 10);
        BasicGameContext context = start(game, config, clock);
        game.debugBeginRally(PongArena.PADDLE_X - 1.2f, 0f, 80f, 0f);
        game.debugPlaceAi(0f);
        game.update(STEP, InputState.IDLE);
        assertTrue(game.debugVelocityX() < 0f, "мяч должен отскочить, а не пройти сквозь ракетку");
        assertTrue(context.score() == 0L);
    }

    @Test
    void fastBallDoesNotTunnelOnLongFrame() {
        PongGame game = new PongGame();
        TestClock clock = new TestClock();
        LevelConfig config = game.levelConfig(9L, 10);
        start(game, config, clock);
        game.debugBeginRally(PongArena.PADDLE_X - 5f, 0f, 120f, 0f);
        game.debugPlaceAi(0f);
        game.update(0.1d, InputState.IDLE);
        assertTrue(game.debugVelocityX() < 0f);
    }

    @Test
    void aiMovesTowardsBallAndStaysInsideCourt() {
        PongGame game = new PongGame();
        TestClock clock = new TestClock();
        LevelConfig config = game.levelConfig(5L, 10);
        start(game, config, clock);
        game.debugBeginRally(0f, 4.5f, 10f, 0f);
        game.debugPlaceAi(0f);
        for (int tick = 0; tick < 60; tick++) {
            tick(game, clock, InputState.IDLE);
        }
        assertTrue(game.debugAiY() > 0.2f, "ИИ должен двигаться к мячу");
        assertTrue(Math.abs(game.debugAiY()) <= PongArena.HALF_WIDTH);
    }

    @Test
    void idlePlayerLosesMatch() {
        PongGame game = new PongGame();
        TestClock clock = new TestClock();
        LevelConfig config = game.levelConfig(17L, 1);
        BasicGameContext context = start(game, config, clock);
        for (int tick = 0; tick < 60 * 120 && !game.outcome().finished(); tick++) {
            tick(game, clock, InputState.IDLE);
        }
        LevelOutcome outcome = game.outcome();
        assertTrue(outcome.finished(), "матч должен завершиться");
        assertEquals(LevelOutcome.Status.FAILED, outcome.status());
        assertTrue(outcome.timeMs() > 0L);
        assertEquals(context.score(), outcome.score());
    }

    @Test
    void keyboardDirectionMatchesScreen() {
        PongGame game = new PongGame();
        TestClock clock = new TestClock();
        start(game, game.levelConfig(31L, 1), clock);

        game.debugPlacePlayer(0f);
        tick(game, clock, move(0f, -1f));
        assertTrue(game.debugPlayerY() > 0f, "MOVE_DOWN должен опускать ракетку по экрану");

        game.debugPlacePlayer(0f);
        tick(game, clock, move(0f, 1f));
        assertTrue(game.debugPlayerY() < 0f, "MOVE_UP должен поднимать ракетку по экрану");
    }

    @Test
    void pointerFollowsCursorVertically() {
        PongGame game = new PongGame();
        TestClock clock = new TestClock();
        start(game, game.levelConfig(31L, 1), clock);

        tick(game, clock, pointer(0f));
        assertTrue(game.debugPlayerY() < 0f, "курсор вверху окна — ракетка вверху арены");

        tick(game, clock, pointer(1f));
        assertTrue(game.debugPlayerY() > 0f, "курсор внизу окна — ракетка внизу арены");
    }

    @Test
    void trackingPlayerCompletesMatch() {
        PongGame game = new PongGame();
        TestClock clock = new TestClock();
        LevelConfig config = game.levelConfig(21L, 1);
        BasicGameContext context = start(game, config, clock);
        for (int tick = 0; tick < 60 * 600 && !game.outcome().finished(); tick++) {
            // pointerY и courtY обе растут вниз по экрану.
            float pointerY = 0.5f + game.debugBallY() / (2f * PongArena.HALF_WIDTH);
            InputState input = new InputState(0f, 0f, 0.5f, pointerY,
                    false, false, false, Set.of(), Set.of());
            tick(game, clock, input);
        }
        LevelOutcome outcome = game.outcome();
        assertTrue(outcome.finished(), "матч должен завершиться");
        assertEquals(LevelOutcome.Status.COMPLETED, outcome.status());
        assertTrue(outcome.score() > 0L);
        assertTrue(context.score() == outcome.score());
    }

    @Test
    void simulationIsDeterministicForSameSeed() {
        long[][] first = simulate(77L, 3, 900);
        long[][] second = simulate(77L, 3, 900);
        for (int row = 0; row < first.length; row++) {
            for (int column = 0; column < first[row].length; column++) {
                assertEquals(first[row][column], second[row][column]);
            }
        }
    }

    private long[][] simulate(long seed, int level, int ticks) {
        PongGame game = new PongGame();
        TestClock clock = new TestClock();
        LevelConfig config = game.levelConfig(seed, level);
        start(game, config, clock);
        for (int tick = 0; tick < ticks && !game.outcome().finished(); tick++) {
            float pointerY = 0.5f + 0.4f * (float) Math.sin(tick / 17d);
            InputState input = new InputState(0f, 0f, 0.5f, pointerY,
                    false, false, false, Set.of(), Set.of());
            tick(game, clock, input);
        }
        LevelOutcome outcome = game.outcome();
        return new long[][]{
                {outcome.status().ordinal(), outcome.score(), outcome.timeMs()},
                {Float.floatToIntBits(game.debugBallX()), Float.floatToIntBits(game.debugBallY())},
                {Float.floatToIntBits(game.debugVelocityX()),
                        Float.floatToIntBits(game.debugVelocityY())}
        };
    }

    private static InputState move(float axisX, float axisY) {
        return new InputState(axisX, axisY, 0.5f, 0.5f,
                false, false, false, Set.of(), Set.of());
    }

    private static InputState pointer(float pointerY) {
        return new InputState(0f, 0f, 0.5f, pointerY,
                false, false, false, Set.of(), Set.of());
    }

    private static BasicGameContext start(PongGame game, LevelConfig config, TestClock clock) {
        BasicGameContext context = new BasicGameContext(new SilentAudio(),
                config.scoreTarget(), config.scoreMultiplier(), config.seed(), clock);
        context.markStarted();
        game.start(config, context);
        return context;
    }

    private static void tick(PongGame game, TestClock clock, InputState input) {
        game.update(STEP, input);
        clock.now += STEP;
    }

    private static final class TestClock implements Clock {

        private double now;

        @Override
        public double nowSeconds() {
            return now;
        }
    }
}
