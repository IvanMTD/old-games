package ru.morgan.oldgames.core.game.pong;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import ru.morgan.oldgames.core.game.BasicGameContext;
import ru.morgan.oldgames.core.game.HudModel;
import ru.morgan.oldgames.core.game.LevelConfig;
import ru.morgan.oldgames.core.game.LevelOutcome;
import ru.morgan.oldgames.core.input.Action;
import ru.morgan.oldgames.core.input.InputState;
import ru.morgan.oldgames.core.platform.Audio;
import ru.morgan.oldgames.core.platform.Clock;
import ru.morgan.oldgames.core.platform.SilentAudio;
import ru.morgan.oldgames.core.progress.LevelRules;
import ru.morgan.oldgames.core.render.Renderer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
    void ballArcsUpFallsToTableAndReturnsToShieldHeight() {
        PongGame game = new PongGame();
        TestClock clock = new TestClock();
        start(game, game.levelConfig(1L, 4), clock);
        // Длинный перелёт от щита игрока к щиту ИИ: дуга успевает взлететь,
        // упасть на стол, отскочить и вернуться на высоту щита.
        float face = -PongArena.PADDLE_X + PongArena.PADDLE_HALF_THICKNESS
                + PongArena.BALL_RADIUS;
        game.debugBeginRally(face, 0f, 12f, 0f);
        game.debugPlaceAi(0f);

        float startHeight = game.debugBallHeight();
        float apex = startHeight;
        float lowest = startHeight;
        for (int tick = 0; tick < 180 && game.debugVelocityX() > 0f; tick++) {
            tick(game, clock, InputState.IDLE);
            apex = Math.max(apex, game.debugBallHeight());
            lowest = Math.min(lowest, game.debugBallHeight());
        }

        assertTrue(game.debugVelocityX() < 0f, "мяч должен вернуться от щита ИИ");
        assertTrue(apex > startHeight + 0.5f,
                "мяч должен взлетать над высотой щита: " + apex);
        assertTrue(lowest < PongArena.BALL_GROUND_Y + 0.12f,
                "мяч должен доходить до стола: " + lowest);
        assertEquals(PongArena.BALL_CENTER_Y, game.debugBallHeight(), 0.12f,
                "к щиту мяч возвращается на высоту щита");
    }

    @Test
    void tableBounceRocksTheBoardInTheBallSector() {
        PongGame game = new PongGame();
        TestClock clock = new TestClock();
        start(game, game.levelConfig(1L, 4), clock);
        float face = -PongArena.PADDLE_X + PongArena.PADDLE_HALF_THICKNESS
                + PongArena.BALL_RADIUS;
        game.debugBeginRally(face, 0f, 12f, 0f);
        game.debugPlaceAi(0f);
        Renderer renderer = silentRenderer();

        boolean rocked = false;
        for (int tick = 0; tick < 180 && game.debugVelocityX() > 0f; tick++) {
            game.update(STEP, InputState.IDLE);
            clock.now += STEP;
            game.render(renderer, 1d);
            if (Math.abs(game.debugTableTiltRoll()) > 1e-3f
                    || Math.abs(game.debugTableTiltPitch()) > 1e-3f) {
                rocked = true;
            }
        }
        assertTrue(rocked, "отскок мяча от столешницы должен наклонять доску");
    }

    /** Заглушка сцены: рендер вызывается ради анимации доски, рисовать нечего. */
    private static Renderer silentRenderer() {
        return (Renderer) Proxy.newProxyInstance(Renderer.class.getClassLoader(),
                new Class<?>[]{Renderer.class}, (proxy, method, args) -> {
                    Class<?> type = method.getReturnType();
                    if (type == boolean.class) {
                        return false;
                    }
                    if (type == int.class) {
                        return 0;
                    }
                    if (type == float.class) {
                        return 0f;
                    }
                    return null;
                });
    }

    @Test
    void missedBallFliesOffScreenDuringPointDelay() {
        PongGame game = new PongGame();
        TestClock clock = new TestClock();
        BasicGameContext context = start(game, game.levelConfig(1L, 4), clock);
        // Мяч у самой линии гола: ИИ стоит в другом углу и пропускает.
        game.debugBeginRally(PongArena.HALF_LENGTH - 0.5f, 0f, 14f, 0f);
        game.debugPlaceAi(-PongArena.HALF_WIDTH);
        for (int tick = 0; tick < 30 && !context.hud().awardActive(); tick++) {
            tick(game, clock, InputState.IDLE);
        }
        assertTrue(context.hud().awardActive(), "мяч влетел в ворота — маг вручает очко");
        assertEquals(0, game.debugPlayerGoals(),
                "счёт прибавляется только когда очко долетает до HUD");
        float atGoal = game.debugBallX();
        for (int tick = 0; tick < 8; tick++) {
            tick(game, clock, InputState.IDLE);
        }
        assertTrue(game.debugBallX() > atGoal + 0.5f,
                "после гола мяч улетает за экран, а не замирает");
        assertTrue(game.debugBallX() > PongArena.HALF_LENGTH + 0.5f,
                "мяч должен уйти за линию гола: " + game.debugBallX());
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
    void spaceOutsideStrikeZoneDoesNotArmSuperStrike() {
        PongGame game = new PongGame();
        TestClock clock = new TestClock();
        start(game, game.levelConfig(1L, 4), clock);

        // Мяч в центре стола: до щита далеко, пробел ничего не готовит.
        game.debugBeginRally(0f, 0f, -10f, 0f);
        game.debugPlacePlayer(0f);
        tick(game, clock, fire());
        assertTrue(!game.debugSuperArmed(), "вне поля удара замах не начинается");

        runUntilPlayerBounce(game, clock);
        assertTrue(!game.debugSuperShot(), "обычный отскок не становится супер-ударом");
        assertTrue(Math.abs(game.debugVelocityY()) > 0.5f,
                "обычный отскок уходит под углом");
    }

    @Test
    void superStrikeFliesStraightAndFaster() {
        PongGame game = new PongGame();
        TestClock clock = new TestClock();
        start(game, game.levelConfig(1L, 4), clock);

        game.debugPlacePlayer(0f);
        game.debugBeginRally(-7f, 0f, -10f, 0f);
        tick(game, clock, fire());
        assertTrue(game.debugSuperArmed(), "в поле удара пробел готовит супер-удар");

        runUntilPlayerBounce(game, clock);
        assertTrue(game.debugSuperShot(), "супер-удар должен уйти в полёт");
        assertTrue(!game.debugSuperArmed(), "после контакта замах сбрасывается");
        assertEquals(0f, game.debugVelocityY(), 1e-4f, "супер-мяч летит строго прямо");
        float speed = (float) Math.hypot(game.debugVelocityX(), game.debugVelocityY());
        assertTrue(speed > 10f * 1.2f, "супер-мяч быстрее обычного: " + speed);
    }

    @Test
    void superStrikeRightAfterBounceAlsoWorks() {
        PongGame game = new PongGame();
        TestClock clock = new TestClock();
        start(game, game.levelConfig(1L, 4), clock);

        game.debugPlacePlayer(0f);
        game.debugBeginRally(-7f, 0f, -10f, 0f);
        runUntilPlayerBounce(game, clock);
        assertTrue(!game.debugSuperShot(), "без пробела отскок обычный");

        // Пробел сразу после отскока: мяч ещё в поле удара, удар выполняется.
        tick(game, clock, fire());
        assertTrue(game.debugSuperShot(), "супер-удар срабатывает и после отскока");
        assertEquals(0f, game.debugVelocityY(), 1e-4f);
    }

    @Test
    void missedSuperStrikeScoresDoubleGoal() {
        PongGame game = new PongGame();
        TestClock clock = new TestClock();
        BasicGameContext context = start(game, game.levelConfig(1L, 10), clock);

        // Быстрый мяч у самой кромки: ИИ не успевает дотянуться до прямой подачи.
        game.debugPlacePlayer(PongArena.HALF_WIDTH - 1.2f);
        game.debugPlaceAi(-PongArena.HALF_WIDTH);
        game.debugBeginRally(-7f, PongArena.HALF_WIDTH - 0.5f, -30f, 0f);
        tick(game, clock, fire());
        for (int tick = 0; tick < 240 && game.debugPlayerGoals() == 0
                && !game.outcome().finished(); tick++) {
            tick(game, clock, InputState.IDLE);
        }

        assertEquals(2, game.debugPlayerGoals(), "пропущенный супер-мяч — два гола");
        assertEquals("2", context.hud().left(), "HUD показывает удвоенные очки");
        assertEquals(0, game.debugAiGoals());
    }

    @Test
    void returnedSuperStrikeScoresSingleGoal() {
        PongGame game = new PongGame();
        TestClock clock = new TestClock();
        start(game, game.levelConfig(1L, 10), clock);

        game.debugPlacePlayer(0f);
        game.debugBeginRally(-7f, 0f, -10f, 0f);
        tick(game, clock, fire());
        runUntilPlayerBounce(game, clock);
        assertTrue(game.debugSuperShot());
        // ИИ стоит ровно на линии мяча и возвращает его — двойной гол отменяется.
        game.debugPlaceAi(0f);
        for (int tick = 0; tick < 120 && game.debugVelocityX() > 0f; tick++) {
            tick(game, clock, InputState.IDLE);
        }
        assertTrue(game.debugVelocityX() < 0f, "ИИ вернул супер-мяч");
        assertTrue(!game.debugSuperShot(), "после возврата супер-статус снят");
        assertEquals(0, game.debugPlayerGoals());
    }

    @Test
    void superStrikeFliesFlatWithoutArc() {
        PongGame game = new PongGame();
        TestClock clock = new TestClock();
        start(game, game.levelConfig(1L, 4), clock);

        game.debugPlacePlayer(0f);
        game.debugPlaceAi(PongArena.HALF_WIDTH);
        game.debugBeginRally(-7f, 0f, -10f, 0f);
        tick(game, clock, fire());
        runUntilPlayerBounce(game, clock);
        assertTrue(game.debugSuperShot(), "супер-удар должен уйти в полёт");

        for (int tick = 0; tick < 20; tick++) {
            tick(game, clock, InputState.IDLE);
            assertEquals(PongArena.BALL_CENTER_Y, game.debugBallHeight(), 1e-3f,
                    "супер-мяч летит прямо, без дуги по высоте");
        }
    }

    @Test
    void superStrikeIgnitesColdBall() {
        PongGame game = new PongGame();
        TestClock clock = new TestClock();
        start(game, game.levelConfig(1L, 4), clock);

        assertFalse(game.debugBallBurning(), "в начале матча мяч ещё не горит");
        game.debugPlacePlayer(0f);
        game.debugBeginRally(-7f, 0f, -10f, 0f);
        tick(game, clock, fire());
        runUntilPlayerBounce(game, clock);

        assertTrue(game.debugSuperShot(), "супер-удар должен уйти в полёт");
        assertTrue(game.debugBallBurning(),
                "первый супер-удар зажигает ещё не горящий мяч");
    }

    @Test
    void ballIgnitesAfterThreeShieldHits() {
        PongGame game = new PongGame();
        TestClock clock = new TestClock();
        start(game, game.levelConfig(1L, 4), clock);

        assertFalse(game.debugBallBurning(), "в начале матча мяч ещё не горит");
        game.debugPlacePlayer(0f);
        game.debugPlaceAi(0f);
        game.debugBeginRally(-7f, 0f, 10f, 0f);
        for (int tick = 0; tick < 600 && game.debugBallHits() < 3
                && !game.outcome().finished(); tick++) {
            tick(game, clock, InputState.IDLE);
        }

        assertEquals(3, game.debugBallHits(), "мяч трижды отскочил от щитов");
        assertTrue(game.debugBallBurning(),
                "после трёх ударов о щиты мяч разгорается");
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

    @Test
    void fightAnnouncementStartsEachRallyWithRussianVoice() {
        PongGame game = new PongGame();
        TestClock clock = new TestClock();
        RecordingAudio audio = new RecordingAudio();
        LevelConfig config = game.levelConfig(1L, 4);
        BasicGameContext context = start(game, config, clock, audio, "ru");

        assertEquals(0, audio.count(Audio.Cue.FIGHT_RU), "до подачи голоса нет");
        for (int tick = 0; tick < 60; tick++) {
            tick(game, clock, InputState.IDLE);
        }
        assertEquals(1, audio.count(Audio.Cue.FIGHT_RU),
                "подача звучит синтетическим голосом «Сражайтесь»");
        assertEquals(0, audio.count(Audio.Cue.FIGHT_EN),
                "в русской версии английский голос не звучит");
        assertTrue(context.hud().announcementAge() >= 0f,
                "в начале розыгрыша показана огненная надпись");
        for (int tick = 0; tick < 100; tick++) {
            tick(game, clock, InputState.IDLE);
        }
        assertTrue(context.hud().announcementAge() < 0f,
                "надпись гаснет через " + HudModel.ANNOUNCEMENT_SECONDS + " с");

        // Гол и следующий розыгрыш: голос и надпись звучат снова.
        game.debugBeginRally(PongArena.HALF_LENGTH - 0.5f, 0f, 14f, 0f);
        game.debugPlaceAi(-PongArena.HALF_WIDTH);
        for (int tick = 0; tick < 30 && !context.hud().awardActive(); tick++) {
            tick(game, clock, InputState.IDLE);
        }
        for (int tick = 0; tick < 400 && audio.count(Audio.Cue.FIGHT_RU) < 2; tick++) {
            tick(game, clock, InputState.IDLE);
        }
        assertEquals(2, audio.count(Audio.Cue.FIGHT_RU),
                "каждый новый розыгрыш начинается с голоса");
        assertTrue(context.hud().announcementAge() >= 0f,
                "и с огненной надписи");
    }

    @Test
    void fightAnnouncementUsesEnglishVoiceInEnglishVersion() {
        PongGame game = new PongGame();
        TestClock clock = new TestClock();
        RecordingAudio audio = new RecordingAudio();
        LevelConfig config = game.levelConfig(1L, 4);
        BasicGameContext context = start(game, config, clock, audio, "en");
        for (int tick = 0; tick < 60; tick++) {
            tick(game, clock, InputState.IDLE);
        }
        assertEquals(1, audio.count(Audio.Cue.FIGHT_EN),
                "в английской версии звучит «Fight»");
        assertEquals(0, audio.count(Audio.Cue.FIGHT_RU),
                "русский голос в английской версии не звучит");
        assertTrue(context.hud().announcementAge() >= 0f);
    }

    @Test
    void mageConjuresNewBallIntoCenterEveryRally() {
        PongGame game = new PongGame();
        TestClock clock = new TestClock();
        RecordingAudio audio = new RecordingAudio();
        BasicGameContext context = start(game, game.levelConfig(1L, 4), clock,
                audio, "ru");

        game.update(STEP, InputState.IDLE);
        assertEquals(1, audio.count(Audio.Cue.FIGHT_RU),
                "розыгрыш начинается с голоса мага");
        assertFalse(game.debugBallVisible(),
                "пока маг вскидывает руку, новый мяч ещё не появился");
        assertEquals(PongArena.CONJURE_X, game.debugBallX(), 1e-3f,
                "мяч создаётся у руки мага");
        assertEquals(PongArena.CONJURE_Z, game.debugBallY(), 1e-3f);

        for (int tick = 0; tick < 17; tick++) {
            game.update(STEP, InputState.IDLE);
        }
        assertTrue(game.debugBallVisible(),
                "мяч появляется в ладони и летит в центр арены");
        assertTrue(game.debugBallY() > PongArena.CONJURE_Z
                        && game.debugBallY() < 0f,
                "мяч летит из руки мага к центру: " + game.debugBallY());
        assertEquals(0f, game.debugVelocityX(),
                "пока мяч не в центре, подача не началась");

        for (int tick = 0; tick < 60 && game.debugVelocityX() == 0f; tick++) {
            game.update(STEP, InputState.IDLE);
        }
        assertNotEquals(0f, game.debugVelocityX(),
                "мяч долетел до центра и разыгрывается");
        assertEquals(0f, game.debugBallX(), 1e-3f,
                "подача стартует из центра арены");
        assertEquals(0f, game.debugBallY(), 1e-3f);
        assertEquals(PongArena.BALL_CENTER_Y, game.debugBallHeight(), 1e-3f);

        // После гола следующий розыгрыш снова начинается с мяча в руке мага.
        game.debugPlaceAi(-PongArena.HALF_WIDTH);
        game.debugBeginRally(PongArena.HALF_LENGTH - 0.5f, 0f, 14f, 0f);
        for (int tick = 0; tick < 400 && audio.count(Audio.Cue.FIGHT_RU) < 2;
             tick++) {
            tick(game, clock, InputState.IDLE);
        }
        assertEquals(2, audio.count(Audio.Cue.FIGHT_RU),
                "каждый новый розыгрыш начинается с голоса мага");
        assertEquals(PongArena.CONJURE_X, game.debugBallX(), 1e-3f,
                "новый мяч снова создаётся у руки мага");
        assertEquals(PongArena.CONJURE_Z, game.debugBallY(), 1e-3f);
    }

    @Test
    void serveGoesToTheSideThatDidNotMiss() {
        PongGame game = new PongGame();
        TestClock clock = new TestClock();
        RecordingAudio audio = new RecordingAudio();
        BasicGameContext context = start(game, game.levelConfig(1L, 4), clock,
                audio, "ru");

        for (int tick = 0; tick < 120 && game.debugVelocityX() == 0f; tick++) {
            tick(game, clock, InputState.IDLE);
        }
        assertNotEquals(0f, game.debugVelocityX(),
                "первая подача разыгрывается");
        assertEquals(1, audio.count(Audio.Cue.FIGHT_RU));

        // Противник пропустил — игрок забил: следующий мяч летит игроку.
        game.debugPlaceAi(-PongArena.HALF_WIDTH);
        game.debugBeginRally(PongArena.HALF_LENGTH - 0.5f, 0f, 14f, 0f);
        for (int tick = 0; tick < 60 && !context.hud().awardActive(); tick++) {
            tick(game, clock, InputState.IDLE);
        }
        assertTrue(context.hud().awardActive(), "противник пропустил мяч");
        waitNextServe(game, clock, audio, 2);
        assertTrue(game.debugVelocityX() < 0f,
                "после пропуска противника мяч летит игроку: "
                        + game.debugVelocityX());

        // Игрок пропустил — противник забил: следующий мяч летит противнику.
        game.debugPlacePlayer(PongArena.HALF_WIDTH);
        game.debugBeginRally(-PongArena.HALF_LENGTH + 0.5f, 0f, -14f, 0f);
        for (int tick = 0; tick < 60 && !context.hud().awardActive(); tick++) {
            tick(game, clock, InputState.IDLE);
        }
        assertTrue(context.hud().awardActive(), "игрок пропустил мяч");
        waitNextServe(game, clock, audio, 3);
        assertTrue(game.debugVelocityX() > 0f,
                "после пропуска игрока мяч летит противнику: "
                        + game.debugVelocityX());
    }

    /** Дожидается следующего розыгрыша: голос мага и отрыв мяча из центра. */
    private static void waitNextServe(PongGame game, TestClock clock,
                                      RecordingAudio audio, int voiceCount) {
        for (int tick = 0; tick < 400 && audio.count(Audio.Cue.FIGHT_RU) < voiceCount;
             tick++) {
            tick(game, clock, InputState.IDLE);
        }
        assertEquals(voiceCount, audio.count(Audio.Cue.FIGHT_RU),
                "новый розыгрыш должен начаться с голоса мага");
        for (int tick = 0; tick < 120 && game.debugVelocityX() == 0f; tick++) {
            tick(game, clock, InputState.IDLE);
        }
        assertNotEquals(0f, game.debugVelocityX(),
                "новая подача должна уйти из центра");
    }

    @Test
    void magePlaysFightClipAtStartOfEachRally() {
        PongGame game = new PongGame();
        TestClock clock = new TestClock();
        start(game, game.levelConfig(1L, 4), clock);
        for (int tick = 0; tick < 60; tick++) {
            tick(game, clock, InputState.IDLE);
        }
        String[] clip = new String[1];
        game.render(recordingClip(clip), 1d);
        assertEquals("fight", clip[0],
                "в начале розыгрыша маг играет клип fight");

        // Клип боя уже доиграл, а розыгрыш ещё идёт (гола не было).
        clock.now += 59d / 30d + 0.2d;
        game.render(recordingClip(clip), 1d);
        assertEquals("siting pose", clip[0],
                "после клипа боя маг снова сидит в покое");
    }

    /** Рендерер, запоминающий клип мага. */
    private static Renderer recordingClip(String[] clip) {
        return (Renderer) Proxy.newProxyInstance(Renderer.class.getClassLoader(),
                new Class<?>[]{Renderer.class}, (proxy, method, args) -> {
                    if ("hasAnimatedModel".equals(method.getName())) {
                        return "dwarf_mage_animated".equals(args[0]);
                    }
                    if ("drawAnimatedModel".equals(method.getName())
                            && "dwarf_mage_animated".equals(args[0])) {
                        clip[0] = (String) args[6];
                    }
                    Class<?> type = method.getReturnType();
                    if (type == boolean.class) {
                        return false;
                    }
                    if (type == int.class) {
                        return 0;
                    }
                    if (type == float.class) {
                        return 0f;
                    }
                    return null;
                });
    }

    @Test
    void scoreIsAddedWhenFirePointReachesHud() {
        PongGame game = new PongGame();
        TestClock clock = new TestClock();
        BasicGameContext context = start(game, game.levelConfig(1L, 4), clock);
        game.debugBeginRally(PongArena.HALF_LENGTH - 0.5f, 0f, 14f, 0f);
        game.debugPlaceAi(-PongArena.HALF_WIDTH);
        for (int tick = 0; tick < 30 && !context.hud().awardActive(); tick++) {
            tick(game, clock, InputState.IDLE);
        }
        assertTrue(context.hud().awardActive(), "гол запускает вручение очка");
        assertEquals(1, context.hud().awardSide(), "очко игроку — слева");
        assertEquals(1, context.hud().awardPoints());
        assertEquals("0", context.hud().left(), "до долёта очка счёт не меняется");
        assertEquals(0, game.debugPlayerGoals());

        while (context.hud().awardAge() < HudModel.AWARD_ARRIVAL_SECONDS - 0.05f) {
            tick(game, clock, InputState.IDLE);
        }
        assertEquals("0", context.hud().left(), "пока очко в полёте, HUD не прибавляет");
        while (context.hud().awardAge() < HudModel.AWARD_ARRIVAL_SECONDS + 0.02f) {
            tick(game, clock, InputState.IDLE);
        }
        assertEquals("1", context.hud().left(), "очко долетело — счёт прибавился");
        assertEquals(1, game.debugPlayerGoals());
        assertTrue(context.hud().awardActive(),
                "после долёта сцена ещё доигрывает вспышку");
    }

    @Test
    void opponentScoreIsAwardedOnTheRightSide() {
        PongGame game = new PongGame();
        TestClock clock = new TestClock();
        BasicGameContext context = start(game, game.levelConfig(1L, 4), clock);
        game.debugBeginRally(-PongArena.HALF_LENGTH + 0.5f, 0f, -14f, 0f);
        game.debugPlacePlayer(PongArena.HALF_WIDTH);
        for (int tick = 0; tick < 30 && !context.hud().awardActive(); tick++) {
            tick(game, clock, InputState.IDLE);
        }
        assertTrue(context.hud().awardActive());
        assertEquals(-1, context.hud().awardSide(), "очко сопернику — справа");
        assertEquals("0", context.hud().right());
        while (context.hud().awardAge() < HudModel.AWARD_ARRIVAL_SECONDS + 0.02f) {
            tick(game, clock, InputState.IDLE);
        }
        assertEquals("1", context.hud().right(), "счёт соперника прибавился в момент долёта");
        assertEquals("0", context.hud().left());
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

    private static InputState fire() {
        return new InputState(0f, 0f, 0.5f, 0.5f,
                false, false, false, Set.of(Action.FIRE), Set.of());
    }

    /** Прокручивает розыгрыш до первого отскока мяча от щита игрока. */
    private static void runUntilPlayerBounce(PongGame game, TestClock clock) {
        for (int tick = 0; tick < 180; tick++) {
            if (game.debugVelocityX() > 0f) {
                return;
            }
            tick(game, clock, InputState.IDLE);
            if (game.debugVelocityX() > 0f) {
                return;
            }
        }
        throw new AssertionError("мяч не отскочил от щита игрока");
    }

    private static BasicGameContext start(PongGame game, LevelConfig config, TestClock clock) {
        return start(game, config, clock, new SilentAudio(), "ru");
    }

    private static BasicGameContext start(PongGame game, LevelConfig config, TestClock clock,
                                          Audio audio, String language) {
        BasicGameContext context = new BasicGameContext(audio,
                config.scoreTarget(), config.scoreMultiplier(), config.seed(), clock,
                language);
        context.markStarted();
        game.start(config, context);
        return context;
    }

    private static final class RecordingAudio implements Audio {
        private final List<Cue> cues = new ArrayList<>();

        @Override
        public void play(Cue cue) {
            cues.add(cue);
        }

        @Override
        public void setMusic(MusicTrack track) {
        }

        @Override
        public void setVolumes(float master, float music, float sfx) {
        }

        @Override
        public void close() {
        }

        private int count(Cue cue) {
            int count = 0;
            for (Cue played : cues) {
                if (played == cue) {
                    count++;
                }
            }
            return count;
        }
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
