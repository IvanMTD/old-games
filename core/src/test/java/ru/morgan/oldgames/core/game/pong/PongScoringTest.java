package ru.morgan.oldgames.core.game.pong;

import org.junit.jupiter.api.Test;

import ru.morgan.oldgames.core.game.BasicGameContext;
import ru.morgan.oldgames.core.game.LevelConfig;
import ru.morgan.oldgames.core.game.LevelOutcome;
import ru.morgan.oldgames.core.input.InputState;
import ru.morgan.oldgames.core.platform.Clock;
import ru.morgan.oldgames.core.platform.SilentAudio;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Регрессия к плейтесту «112/100 и двойное очко»: голы и бонус за перевес
 * начисляются по одному разу, а матч идёт до 10 голов. 10:5 на 1-м уровне —
 * 80 очков за голы плюс 20 бонуса за перевес, итого 100. Последний гол
 * добавляет 8 + 20 = 28, а не два гола.
 */
class PongScoringTest {

    private static final double STEP = 1d / 60d;

    @Test
    void winBonusIsAddedOnceAndReportedInOutcome() {
        PongGame game = new PongGame();
        TestClock clock = new TestClock();
        LevelConfig config = game.levelConfig(1L, 1);
        BasicGameContext context = new BasicGameContext(new SilentAudio(),
                config.scoreTarget(), config.scoreMultiplier(), config.seed(), clock);
        context.markStarted();
        game.start(config, context);
        assertEquals("0 / 10", context.hud().left(), "счёт стартует с 0 из 10 голов");

        for (int goal = 0; goal < 5; goal++) {
            game.debugPlacePlayer(-PongArena.HALF_WIDTH + 2f);
            game.debugBeginRally(0f, 0f, -80f, 0f);
            runUntilGoal(game, context, clock);
        }
        assertEquals(0L, context.score(), "голы ИИ не приносят очков игроку");
        assertEquals("Соперник: 5", context.hud().center(), "голы соперника видны отдельно");

        long beforeFinalGoal = 0L;
        for (int goal = 0; goal < 10; goal++) {
            if (goal == 9) {
                beforeFinalGoal = context.score();
            }
            game.debugPlaceAi(PongArena.HALF_WIDTH - 2f);
            game.debugBeginRally(0f, 0f, 80f, 0f);
            runUntilGoal(game, context, clock);
        }

        LevelOutcome outcome = game.outcome();
        assertEquals(LevelOutcome.Status.COMPLETED, outcome.status());
        assertEquals("10 / 10", context.hud().left(), "десятый гол заканчивает матч");
        assertEquals(72L, beforeFinalGoal, "9 голов по 8 очков");
        assertEquals(100L, outcome.score(), "10 голов × 8 + бонус 5 × 8 / 2");
        assertEquals(28L, outcome.score() - beforeFinalGoal,
                "последний гол добавляет 8 за гол и 20 бонуса, а не два гола");
        assertEquals(20L, outcome.bonus(), "бонус за перевес 5 голов");
    }

    private static void runUntilGoal(PongGame game, BasicGameContext context, TestClock clock) {
        String playerBefore = context.hud().left();
        String opponentBefore = context.hud().center();
        for (int tick = 0; tick < 600; tick++) {
            game.update(STEP, InputState.IDLE);
            clock.now += STEP;
            if (game.outcome().finished()
                    || !playerBefore.equals(context.hud().left())
                    || !opponentBefore.equals(context.hud().center())) {
                return;
            }
        }
        throw new AssertionError("гол не забит, hud=" + context.hud().left()
                + ", " + context.hud().center());
    }

    private static final class TestClock implements Clock {

        private double now;

        @Override
        public double nowSeconds() {
            return now;
        }
    }
}
