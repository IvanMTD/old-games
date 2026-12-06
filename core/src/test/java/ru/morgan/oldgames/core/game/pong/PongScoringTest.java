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
 * Регрессия к плейтесту «112/100 и двойное очко»: 11:5 даёт 88 очков за голы
 * плюс 24 бонуса за перевес, итого 112. Последний гол добавляет 8 + 24 = 32,
 * но бонус начисляется один раз, а не повторно за гол.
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

        for (int goal = 0; goal < 5; goal++) {
            game.debugPlacePlayer(-PongArena.HALF_WIDTH + 2f);
            game.debugBeginRally(0f, 0f, -80f, 0f);
            runUntilGoal(game, context, clock);
        }
        assertEquals(0L, context.score(), "голы ИИ не приносят очков игроку");

        long beforeFinalGoal = 0L;
        for (int goal = 0; goal < 11; goal++) {
            if (goal == 10) {
                beforeFinalGoal = context.score();
            }
            game.debugPlaceAi(PongArena.HALF_WIDTH - 2f);
            game.debugBeginRally(0f, 0f, 80f, 0f);
            runUntilGoal(game, context, clock);
        }

        LevelOutcome outcome = game.outcome();
        assertEquals(LevelOutcome.Status.COMPLETED, outcome.status());
        assertEquals(80L, beforeFinalGoal, "10 голов по 8 очков");
        assertEquals(112L, outcome.score(), "11 голов × 8 + бонус 6 × 8 / 2");
        assertEquals(112L - 80L, outcome.score() - beforeFinalGoal,
                "последний гол добавляет 8 за гол и 24 бонуса, а не два гола");
        assertEquals(24L, outcome.bonus(), "бонус за перевес 6 голов");
    }

    private static void runUntilGoal(PongGame game, BasicGameContext context, TestClock clock) {
        String before = context.hud().left();
        for (int tick = 0; tick < 600; tick++) {
            game.update(STEP, InputState.IDLE);
            clock.now += STEP;
            if (game.outcome().finished() || !before.equals(context.hud().left())) {
                return;
            }
        }
        throw new AssertionError("гол не забит, hud=" + context.hud().left());
    }

    private static final class TestClock implements Clock {

        private double now;

        @Override
        public double nowSeconds() {
            return now;
        }
    }
}
