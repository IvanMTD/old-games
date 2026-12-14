package ru.morgan.oldgames.core.game.pong;

import java.util.List;

import org.junit.jupiter.api.Test;

import ru.morgan.oldgames.core.game.BasicGameContext;
import ru.morgan.oldgames.core.game.LevelConfig;
import ru.morgan.oldgames.core.game.LevelOutcome;
import ru.morgan.oldgames.core.input.InputState;
import ru.morgan.oldgames.core.platform.Clock;
import ru.morgan.oldgames.core.platform.SilentAudio;
import ru.morgan.oldgames.core.progress.ScorePart;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Понг считает очки только в конце матча и раскладывает их на три фактора:
 * победа, перевес и время. Голы во время игры очков не дают, а HUD показывает
 * только голы — мои слева, соперника справа.
 */
class PongScoringTest {

    private static final double STEP = 1d / 60d;

    @Test
    void hudShowsGoalsLeftAndRightWithoutScoreScale() {
        PongGame game = new PongGame();
        TestClock clock = new TestClock();
        LevelConfig config = game.levelConfig(1L, 1);
        BasicGameContext context = start(game, config, clock);

        assertEquals("0", context.hud().left(), "мои голы — слева");
        assertEquals("", context.hud().center(), "шкалы 0/10 больше нет");
        assertEquals("0", context.hud().right(), "голы соперника — справа");
    }

    @Test
    void goalsDoNotAddPointsDuringMatch() {
        PongGame game = new PongGame();
        TestClock clock = new TestClock();
        LevelConfig config = game.levelConfig(1L, 1);
        BasicGameContext context = start(game, config, clock);

        for (int goal = 0; goal < 5; goal++) {
            game.debugPlacePlayer(-PongArena.HALF_WIDTH + 2f);
            game.debugBeginRally(0f, 0f, -80f, 0f);
            runUntilGoal(game, context, clock);
        }

        assertEquals(0L, context.score(), "голы во время матча очков не начисляют");
        assertEquals("0", context.hud().left());
        assertEquals("5", context.hud().right());
    }

    @Test
    void winIsScoredOnceFromVictoryMarginAndTime() {
        PongGame game = new PongGame();
        TestClock clock = new TestClock();
        LevelConfig config = game.levelConfig(1L, 1);
        BasicGameContext context = start(game, config, clock);

        for (int goal = 0; goal < 5; goal++) {
            game.debugPlacePlayer(-PongArena.HALF_WIDTH + 2f);
            game.debugBeginRally(0f, 0f, -80f, 0f);
            runUntilGoal(game, context, clock);
        }
        for (int goal = 0; goal < 10; goal++) {
            game.debugPlaceAi(PongArena.HALF_WIDTH - 2f);
            game.debugBeginRally(0f, 0f, 80f, 0f);
            runUntilGoal(game, context, clock);
        }
        // Десятый гол сначала долетает до HUD, и только потом матч завершается:
        // сцена вручения очка доигрывает до конца.
        for (int tick = 0; tick < 240 && !game.outcome().finished(); tick++) {
            game.update(STEP, InputState.IDLE);
            clock.now += STEP;
        }

        LevelOutcome outcome = game.outcome();
        assertEquals(LevelOutcome.Status.COMPLETED, outcome.status());
        assertEquals("10", context.hud().left(), "десятый гол заканчивает матч");
        assertEquals("5", context.hud().right());
        assertEquals(0L, outcome.bonus(), "отдельного бонуса больше нет — счёт весь из факторов");

        long baseTarget = config.scoreTarget() / config.scoreMultiplier();
        int multiplier = config.scoreMultiplier();
        List<ScorePart> parts = outcome.scoreParts();
        assertEquals(3, parts.size(), "победа, перевес и время");
        assertEquals("game.PONG.score.victory", parts.get(0).labelKey());
        assertEquals("10:5", parts.get(0).value());
        assertEquals(PongGame.victoryBase(baseTarget) * multiplier, parts.get(0).points());
        assertEquals("game.PONG.score.margin", parts.get(1).labelKey());
        assertEquals("5", parts.get(1).value());
        assertEquals(PongGame.marginBase(baseTarget, 5) * multiplier, parts.get(1).points());
        assertEquals("game.PONG.score.time", parts.get(2).labelKey());
        assertEquals(PongGame.timeBase(baseTarget, outcome.timeMs()) * multiplier,
                parts.get(2).points());

        long sum = parts.stream().mapToLong(ScorePart::points).sum();
        assertEquals(outcome.score(), sum, "слагаемые дают ровно итоговый счёт");
        assertTrue(outcome.score() >= config.scoreTarget(), "10:5 засчитывается на 1-м уровне");
    }

    private static BasicGameContext start(PongGame game, LevelConfig config, TestClock clock) {
        BasicGameContext context = new BasicGameContext(new SilentAudio(),
                config.scoreTarget(), config.scoreMultiplier(), config.seed(), clock);
        context.markStarted();
        game.start(config, context);
        return context;
    }

    private static void runUntilGoal(PongGame game, BasicGameContext context, TestClock clock) {
        String playerBefore = context.hud().left();
        String opponentBefore = context.hud().right();
        for (int tick = 0; tick < 600; tick++) {
            game.update(STEP, InputState.IDLE);
            clock.now += STEP;
            if (game.outcome().finished()
                    || !playerBefore.equals(context.hud().left())
                    || !opponentBefore.equals(context.hud().right())) {
                return;
            }
        }
        throw new AssertionError("гол не забит, hud=" + context.hud().left()
                + ":" + context.hud().right());
    }

    private static final class TestClock implements Clock {

        private double now;

        @Override
        public double nowSeconds() {
            return now;
        }
    }
}
