package ru.morgan.oldgames.core.game.pong;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import ru.morgan.oldgames.core.game.Difficulty;
import ru.morgan.oldgames.core.game.Game;
import ru.morgan.oldgames.core.game.GameContext;
import ru.morgan.oldgames.core.game.HudModel;
import ru.morgan.oldgames.core.game.LevelConfig;
import ru.morgan.oldgames.core.game.LevelOutcome;
import ru.morgan.oldgames.core.input.Action;
import ru.morgan.oldgames.core.input.InputState;
import ru.morgan.oldgames.core.platform.Audio;
import ru.morgan.oldgames.core.progress.LevelRules;
import ru.morgan.oldgames.core.progress.ScorePart;
import ru.morgan.oldgames.core.progress.SeedMixer;
import ru.morgan.oldgames.core.render.Renderer;
import ru.morgan.oldgames.core.util.Format;

/**
 * Понг — вертикальный срез базы: фикс-шаг, ввод, AABB/CCD-коллизии, HUD, проверка
 * порога, чекпойнт и продолжение. Механика плоская, сцена — 2.5D.
 */
public final class PongGame implements Game {

    public static final String CODE = "PONG";
    public static final int LEVEL_COUNT = 10;

    private static final float MAX_BALL_SPEED_FACTOR = 1.6f;
    private static final float BALL_SPEEDUP_PER_HIT = 0.45f;
    /**
     * Дуга полёта мяча: после удара он поднимается над щитом на 0,9 единицы,
     * пролетает над столом, падает, отскакивает от стола и возвращается на
     * высоту щита к следующему щиту. Замедление подбирается под время
     * перелёта (см. {@link #resetArc()}), поэтому дуга всегда одна на перелёт.
     */
    private static final float ARC_LIFT = 0.9f;
    private static final float MAX_BOUNCE_ANGLE = (float) Math.toRadians(60);
    private static final float MIN_BOUNCE_OFFSET = 0.09f;
    private static final float MAX_STEP_DISTANCE = PongArena.BALL_RADIUS * 0.5f;
    /**
     * Пауза после гола: маг указывает рукой в сторону забившего, огненное очко
     * появляется на ладони, летит в HUD и только тогда прибавляется счёт.
     * Длительность совпадает с клипом указания, поэтому рука не обрывается на
     * смене клипа.
     */
    private static final float POINT_DELAY = HudModel.AWARD_TOTAL_SECONDS;
    /**
     * Подготовка розыгрыша: маг вскидывает руку, из ладони вырывается пламя,
     * в ней вспыхивает новый мяч и за остаток паузы влетает в центр арены,
     * где и начинается подача.
     */
    private static final float SERVE_DELAY = 0.9f;
    /** Сколько длится вспышка в руке до отрыва мяча от ладони. */
    private static final float CONJURE_CAST_SECONDS = 0.25f;
    /** Небольшая дуга полёта созданного мяча над прямой ладонь → центр. */
    private static final float CONJURE_ARC_LIFT = 0.55f;
    private static final String LANGUAGE_EN = "en";
    private static final String LANGUAGE_RU = "ru";
    /**
     * Поле удара: мяч в паре клеток до и после плоскости щита. В этом окне
     * пробел готовит супер-удар, в том числе сразу после отскока от щита.
     */
    private static final float STRIKE_ZONE = 2.6f;
    /** Супер-мяч быстрее обычного отскока примерно на четверть. */
    private static final float SUPER_STRIKE_SPEED_FACTOR = 1.25f;
    /**
     * Сколько ударов о щиты нужно, чтобы мяч разгорелся. До этого он тёмное
     * ядро с тлеющим следом; первый супер-удар зажигает его сразу.
     */
    private static final int BALL_IGNITION_HITS = 3;
    /** Пропущенный супер-мяч — «удвоенные очки»: гол засчитывается за два. */
    private static final int SUPER_GOAL_GOALS = 2;
    /**
     * Матч идёт до десяти голов: побеждает тот, кто первым забьёт десять.
     * Очки за голы во время матча не начисляются.
     */
    private static final int MATCH_GOALS = 10;
    /**
     * Итоговый счёт Понга складывается из трёх факторов (docs/games/PONG.md):
     * победы, перевеса в голах и времени матча. Доли — от базового порога
     * уровня {@code T_n / M_n}; сумма максимумов — 1,25× порога.
     */
    private static final double VICTORY_SHARE = 0.75d;
    private static final double MARGIN_SHARE_PER_GOAL = 0.03d;
    private static final double TIME_SHARE = 0.20d;
    /** За матч дольше десяти минут бонус за время обнуляется. */
    private static final long TIME_BONUS_ZERO_MS = 10L * 60L * 1000L;

    private enum Phase {
        SERVE,
        RALLY,
        POINT,
        DONE
    }

    private LevelConfig config;
    private GameContext context;
    private PongScene scene;

    private Phase phase = Phase.SERVE;
    private float ballX;
    private float ballY;
    private float previousBallX;
    private float previousBallY;
    private float velocityX;
    private float velocityY;
    private float speed;
    /**
     * Высота центра мяча над сценой. Геймплей считается в плоскости X/Z,
     * высота — это дуга полёта: она видна и даёт тень на столе.
     */
    private float ballHeight;
    private float previousBallHeight;
    private float velocityHeight;
    /** Замедление вертикального полёта текущей дуги. */
    private float gravity;

    private float playerY;
    private float previousPlayerY;
    private float aiY;
    private float previousAiY;

    private float paddleHalfHeight;
    private float playerSpeed;
    private float aiSpeed;
    private float aiError;
    private float aiReaction;
    private float aiMistakeChance;
    private float maxSpeed;

    private int playerGoals;
    private int aiGoals;
    private int lastScorer;
    private float phaseTimer;
    /** Гол забит, но в HUD ещё не засчитан: очко летит к счёту. */
    private int pendingScorer;
    private int pendingGoals;
    private float pointElapsed;
    private boolean scoreApplied = true;

    private float aiTarget = Float.NaN;
    private float aiTargetTimer;
    private int aiLastDirection;
    private boolean ballTouchedByPlayer;
    private boolean aiMistakeActive;
    private float aiMistakeTarget;
    /** Пробел нажат в поле удара: следующий контакт со щитом станет супер-ударом. */
    private boolean superArmed;
    /** В полёте супер-мяч: он летит строго прямо, а пропущенный гол — двойной. */
    private boolean superShot;
    /** Сколько раз мяч отскочил от щитов в этом матче. */
    private int ballHits;
    /** Мяч разгорелся: удары о щиты или первый супер-удар. */
    private boolean ballBurning;
    /** Пропущенный мяч улетает за экран, пока идёт пауза перед раундом. */
    private boolean ballLeaving;
    /** Подготовка розыгрыша началась: маг уже создаёт мяч. */
    private boolean serveCastStarted;
    /** Длительность и прошедшее время подготовки подачи. */
    private float serveDuration = SERVE_DELAY;
    private float serveElapsed;
    /** Мяч виден: создан в ладони мага, летит в центр или уже в розыгрыше. */
    private boolean ballVisible;

    private float lastPointerY = 0.5f;
    private LevelOutcome outcome = LevelOutcome.running();

    @Override
    public String code() {
        return CODE;
    }

    @Override
    public int levelCount() {
        return LEVEL_COUNT;
    }

    @Override
    public LevelConfig levelConfig(long runSeed, int levelNo) {
        if (levelNo < 1 || levelNo > LEVEL_COUNT) {
            throw new IllegalArgumentException("levelNo должен быть в диапазоне 1..10");
        }
        long seed = SeedMixer.mix(runSeed, levelNo);
        Map<String, String> params = new HashMap<>();
        params.put("matchGoals", Integer.toString(MATCH_GOALS));
        params.put("ballSpeed", Float.toString(9.5f + levelNo * 0.7f));
        params.put("maxBallSpeed", Float.toString((9.5f + levelNo * 0.7f) * MAX_BALL_SPEED_FACTOR));
        params.put("paddleHalfHeight", Float.toString(2.2f - levelNo * 0.11f));
        params.put("playerSpeed", Float.toString(12f + levelNo * 0.3f));
        params.put("aiSpeed", Float.toString(5.5f + levelNo * 0.75f));
        // Ошибка прицела больше высоты ракетки на ранних уровнях, иначе ИИ
        // возвращает всё и матч не может закончиться.
        params.put("aiError", Float.toString(Math.max(0.6f, 3.2f - levelNo * 0.26f)));
        params.put("aiReaction", Float.toString(0.05f + (LEVEL_COUNT - levelNo) * 0.02f));
        params.put("aiMistake", Float.toString(0.22f - (levelNo - 1) * 0.013f));
        params.put("serveDelay", Float.toString(SERVE_DELAY));
        params.put("pointDelay", Float.toString(POINT_DELAY));
        return new LevelConfig(levelNo, seed, Difficulty.forLevel(levelNo),
                LevelRules.target(levelNo), LevelRules.multiplier(levelNo), params);
    }

    /** Очки за саму победу: 75 % базового порога уровня. */
    static long victoryBase(long baseTarget) {
        return Math.round(baseTarget * VICTORY_SHARE);
    }

    /** Очки за перевес: 3 % базового порога за каждый гол перевеса. */
    static long marginBase(long baseTarget, int margin) {
        return Math.round(baseTarget * MARGIN_SHARE_PER_GOAL) * margin;
    }

    /** Очки за время: до 20 % базового порога, линейно к нулю за 10 минут. */
    static long timeBase(long baseTarget, long timeMs) {
        return Math.round(baseTarget * TIME_SHARE * timeFactor(timeMs));
    }

    /** Доля бонуса за время: 1 при мгновенной победе, 0 за 10 минут и дольше. */
    static double timeFactor(long timeMs) {
        double left = 1d - (double) Math.max(0L, timeMs) / (double) TIME_BONUS_ZERO_MS;
        return Math.max(0d, Math.min(1d, left));
    }

    /** Базовый счёт победы из трёх факторов (без множителя уровня). */
    static long baseScore(long baseTarget, int margin, long timeMs) {
        return victoryBase(baseTarget) + marginBase(baseTarget, margin)
                + timeBase(baseTarget, timeMs);
    }

    @Override
    public void start(LevelConfig levelConfig, GameContext gameContext) {
        this.config = levelConfig;
        this.context = gameContext;
        this.scene = new PongScene();

        this.paddleHalfHeight = levelConfig.floatParam("paddleHalfHeight", 1.8f);
        this.playerSpeed = levelConfig.floatParam("playerSpeed", 13f);
        this.aiSpeed = levelConfig.floatParam("aiSpeed", 9f);
        this.aiError = levelConfig.floatParam("aiError", 1f);
        this.aiReaction = levelConfig.floatParam("aiReaction", 0.12f);
        this.aiMistakeChance = levelConfig.floatParam("aiMistake", 0.15f);
        this.speed = levelConfig.floatParam("ballSpeed", 12f);
        this.maxSpeed = levelConfig.floatParam("maxBallSpeed", speed * MAX_BALL_SPEED_FACTOR);

        this.playerGoals = 0;
        this.aiGoals = 0;
        this.lastScorer = 0;
        this.outcome = LevelOutcome.running();
        this.playerY = 0f;
        this.aiY = 0f;
        this.previousPlayerY = 0f;
        this.previousAiY = 0f;
        this.lastPointerY = 0.5f;
        this.aiTarget = Float.NaN;
        this.aiTargetTimer = 0f;
        this.aiLastDirection = 0;
        this.superArmed = false;
        this.superShot = false;
        this.ballHits = 0;
        this.ballBurning = false;
        this.pendingScorer = 0;
        this.pendingGoals = 0;
        this.pointElapsed = 0f;
        this.scoreApplied = true;
        context.hud().clearAnnouncement();
        context.hud().endAward();

        resetServe(levelConfig.floatParam("serveDelay", SERVE_DELAY));
        updateHud();
    }

    private void resetServe(float delay) {
        phase = Phase.SERVE;
        serveDuration = Math.max(0.05f, delay);
        phaseTimer = serveDuration;
        serveCastStarted = false;
        serveElapsed = 0f;
        ballVisible = false;
        ballX = 0f;
        ballY = 0f;
        previousBallX = 0f;
        previousBallY = 0f;
        velocityX = 0f;
        velocityY = 0f;
        ballHeight = PongArena.BALL_CENTER_Y;
        previousBallHeight = ballHeight;
        velocityHeight = 0f;
        gravity = 0f;
        ballTouchedByPlayer = false;
        superArmed = false;
        superShot = false;
        ballLeaving = false;
        pendingScorer = 0;
        pendingGoals = 0;
        pointElapsed = 0f;
        scoreApplied = true;
        context.hud().endAward();
        scene.onSuperCancelled();
    }

    @Override
    public void update(double fixedDt, InputState input) {
        if (context == null || phase == Phase.DONE) {
            return;
        }
        previousBallX = ballX;
        previousBallY = ballY;
        previousBallHeight = ballHeight;
        previousPlayerY = playerY;
        previousAiY = aiY;

        advanceAnnouncement((float) fixedDt);
        movePlayer(fixedDt, input);
        moveAi(fixedDt);

        switch (phase) {
            case SERVE -> {
                if (!serveCastStarted) {
                    beginServeCast();
                }
                serveElapsed += (float) fixedDt;
                phaseTimer -= (float) fixedDt;
                advanceServeFlight();
                if (phaseTimer <= 0f) {
                    launchServe();
                }
            }
            case POINT -> {
                pointElapsed += (float) fixedDt;
                if (ballLeaving) {
                    flyOutBall((float) fixedDt);
                }
                context.hud().setAwardAge(pointElapsed);
                if (!scoreApplied && pointElapsed >= HudModel.AWARD_ARRIVAL_SECONDS) {
                    applyPendingScore();
                }
                phaseTimer -= (float) fixedDt;
                if (phaseTimer <= 0f) {
                    if (matchFinished()) {
                        finishMatch();
                    } else {
                        resetServe(config.floatParam("serveDelay", SERVE_DELAY));
                    }
                }
            }
            case RALLY -> {
                chargeSuperStrike(input);
                integrateBall(fixedDt);
            }
            case DONE -> {
                // Достижимо только через внешнее завершение; обработки нет.
            }
        }
    }

    private void movePlayer(double dt, InputState input) {
        float limit = PongArena.HALF_WIDTH - paddleHalfHeight;
        boolean pointerMoved = Math.abs(input.pointerY() - lastPointerY) > 0.001f;
        lastPointerY = input.pointerY();
        // Камера стоит со стороны +Z, поэтому courtY растёт вниз по экрану, а pointerY
        // отсчитывается сверху окна: верх экрана — это отрицательный courtY.
        if (pointerMoved) {
            playerY = clamp((input.pointerY() - 0.5f) * 2f * PongArena.HALF_WIDTH, -limit, limit);
        }
        float axis = input.moveY();
        if (axis != 0f) {
            // moveY: +1 — вверх по экрану, значит courtY должен уменьшаться.
            playerY = clamp(playerY - axis * playerSpeed * (float) dt, -limit, limit);
        }
    }

    private void moveAi(double dt) {
        float limit = PongArena.HALF_WIDTH - paddleHalfHeight;
        if (velocityX > 0f) {
            if (aiLastDirection <= 0) {
                aiMistakeActive = ballTouchedByPlayer
                        && context.random().nextFloat() < aiMistakeChance;
                aiMistakeTarget = (context.random().nextBoolean() ? 1f : -1f) * limit;
                aiTargetTimer = 0f;
                aiLastDirection = 1;
            }
            aiTargetTimer -= (float) dt;
            if (aiMistakeActive) {
                aiTarget = aiMistakeTarget;
            } else if (Float.isNaN(aiTarget) || aiTargetTimer <= 0f) {
                float timeToPaddle = (PongArena.PADDLE_X - ballX) / Math.max(0.01f, velocityX);
                float predicted = ballY + velocityY * timeToPaddle;
                float noise = (context.random().nextFloat() * 2f - 1f) * aiError;
                aiTarget = clamp(mirror(predicted, PongArena.HALF_WIDTH) + noise, -limit, limit);
                aiTargetTimer = aiReaction;
            }
        } else {
            aiMistakeActive = false;
            aiTarget = 0f;
            aiLastDirection = -1;
        }
        float delta = aiTarget - aiY;
        float maxStep = aiSpeed * (float) dt;
        if (Math.abs(delta) <= maxStep) {
            aiY = aiTarget;
        } else {
            aiY += Math.signum(delta) * maxStep;
        }
        aiY = clamp(aiY, -limit, limit);
    }

    private void advanceAnnouncement(float dt) {
        float age = context.hud().announcementAge();
        if (age < 0f) {
            return;
        }
        age += dt;
        if (age >= HudModel.ANNOUNCEMENT_SECONDS) {
            context.hud().clearAnnouncement();
        } else {
            context.hud().setAnnouncementAge(age);
        }
    }

    /**
     * Начало розыгрыша: маг вскидывает руку, произносит «Сражайтесь!» и
     * создаёт новый мяч в ладони. Сам мяч появится на ладони через
     * {@link #CONJURE_CAST_SECONDS} и влетит в центр арены.
     */
    private void beginServeCast() {
        serveCastStarted = true;
        serveElapsed = 0f;
        ballVisible = false;
        ballX = PongArena.CONJURE_X;
        ballY = PongArena.CONJURE_Z;
        ballHeight = PongArena.CONJURE_Y;
        previousBallX = ballX;
        previousBallY = ballY;
        previousBallHeight = ballHeight;
        velocityX = 0f;
        velocityY = 0f;
        velocityHeight = 0f;
        gravity = 0f;
        context.hud().announce();
        scene.onRoundStart(context.elapsedSeconds());
        boolean english = LANGUAGE_EN.equalsIgnoreCase(context.language());
        context.audio().play(english ? Audio.Cue.FIGHT_EN : Audio.Cue.FIGHT_RU);
    }

    /** Новый мяч вспыхивает в ладони мага и летит в центр арены по дуге. */
    private void advanceServeFlight() {
        float castDelay = Math.min(CONJURE_CAST_SECONDS, serveDuration * 0.4f);
        if (serveElapsed < castDelay) {
            ballVisible = false;
            ballX = PongArena.CONJURE_X;
            ballY = PongArena.CONJURE_Z;
            ballHeight = PongArena.CONJURE_Y;
            return;
        }
        ballVisible = true;
        float span = Math.max(0.05f, serveDuration - castDelay);
        float progress = clamp((serveElapsed - castDelay) / span, 0f, 1f);
        float eased = progress * progress * (3f - 2f * progress);
        ballX = lerp(PongArena.CONJURE_X, 0f, eased);
        ballY = lerp(PongArena.CONJURE_Z, 0f, eased);
        float arc = CONJURE_ARC_LIFT * (float) Math.sin(Math.PI * progress);
        ballHeight = lerp(PongArena.CONJURE_Y, PongArena.BALL_CENTER_Y, eased) + arc;
    }

    private void launchServe() {
        phase = Phase.RALLY;
        ballVisible = true;
        ballX = 0f;
        ballY = 0f;
        ballHeight = PongArena.BALL_CENTER_Y;
        float direction;
        if (lastScorer > 0) {
            // Игрок забил (противник пропустил) — следующий мяч летит игроку.
            direction = -1f;
        } else if (lastScorer < 0) {
            // Игрок пропустил — следующий мяч летит противнику.
            direction = 1f;
        } else {
            // Первый розыгрыш матча — случайное направление, как и раньше.
            direction = context.random().nextBoolean() ? 1f : -1f;
        }
        float angle = (context.random().nextFloat() * 2f - 1f) * (float) Math.toRadians(28);
        velocityX = direction * speed * (float) Math.cos(angle);
        velocityY = speed * (float) Math.sin(angle);
        resetArc();
    }

    /**
     * Пробел в поле удара готовит супер-удар. Пока мяч летит к щиту — это
     * «замах», который срабатывает на контакте; если мяч только что отскочил и
     * ещё в поле удара, супер-удар выполняется сразу (игрок «догоняет» момент).
     */
    private void chargeSuperStrike(InputState input) {
        if (!input.isPressed(Action.FIRE)) {
            return;
        }
        float playerFace = -PongArena.PADDLE_X
                + PongArena.PADDLE_HALF_THICKNESS + PongArena.BALL_RADIUS;
        if (Math.abs(ballX - playerFace) > STRIKE_ZONE) {
            return;
        }
        if (velocityX < 0f) {
            if (superArmed) {
                return;
            }
            superArmed = true;
            scene.onSuperArmed();
        } else if (!superShot && ballTouchedByPlayer) {
            launchSuperStrike(1f, ballY);
        }
    }

    /** Супер-удар: строго прямой полёт без дуги по высоте, со скоростью выше обычной. */
    private void launchSuperStrike(float direction, float hitY) {
        float bouncedSpeed = Math.min(maxSpeed, speed + BALL_SPEEDUP_PER_HIT);
        speed = Math.min(maxSpeed * SUPER_STRIKE_SPEED_FACTOR,
                bouncedSpeed * SUPER_STRIKE_SPEED_FACTOR);
        velocityX = direction * speed;
        velocityY = 0f;
        // Супер-мяч — прямой выстрел на высоте щита: ни вертикальной дуги, ни
        // отскока от стола. Так он читается как «пробивной» удар, а не как
        // обычный навес; шлейф у него плотнее и живёт дольше.
        ballHeight = PongArena.BALL_CENTER_Y;
        previousBallHeight = ballHeight;
        velocityHeight = 0f;
        gravity = 0f;
        superArmed = false;
        superShot = true;
        ballBurning = true;
        if (direction > 0f) {
            ballTouchedByPlayer = true;
        }
        scene.onSuperStrike(hitY);
        context.audio().play(Audio.Cue.PADDLE_HIT);
    }

    private void integrateBall(double fixedDt) {
        double remaining = fixedDt;
        while (remaining > 1e-9 && phase == Phase.RALLY) {
            float stepDistance = (float) Math.sqrt(velocityX * velocityX + velocityY * velocityY) * (float) remaining;
            float stepTime = (float) remaining;
            if (stepDistance > MAX_STEP_DISTANCE) {
                stepTime = MAX_STEP_DISTANCE / Math.max(0.001f,
                        (float) Math.sqrt(velocityX * velocityX + velocityY * velocityY));
            }
            advanceBall(stepTime);
            remaining -= stepTime;
        }
    }

    private void advanceBall(float dt) {
        float oldX = ballX;
        float oldY = ballY;
        float newX = ballX + velocityX * dt;
        float newY = ballY + velocityY * dt;
        advanceBallHeight(dt);

        float wall = PongArena.HALF_WIDTH - PongArena.BALL_RADIUS;
        if (newY > wall) {
            newY = 2f * wall - newY;
            velocityY = -Math.abs(velocityY);
            scene.onWallHit(newX, ballHeight, wall);
            context.audio().play(Audio.Cue.WALL_HIT);
        } else if (newY < -wall) {
            newY = -2f * wall - newY;
            velocityY = Math.abs(velocityY);
            scene.onWallHit(newX, ballHeight, -wall);
            context.audio().play(Audio.Cue.WALL_HIT);
        }

        if (velocityX > 0f) {
            float face = PongArena.PADDLE_X - PongArena.PADDLE_HALF_THICKNESS - PongArena.BALL_RADIUS;
            if (oldX <= face && newX >= face) {
                float t = (face - oldX) / (newX - oldX);
                float hitY = oldY + (newY - oldY) * t;
                if (Math.abs(hitY - aiY) <= paddleHalfHeight + PongArena.BALL_RADIUS) {
                    ballX = face;
                    ballY = hitY;
                    bounceOffPaddle(-1f, hitY, aiY);
                    return;
                }
            }
            if (newX > PongArena.HALF_LENGTH) {
                scoreGoal(true);
                return;
            }
        } else if (velocityX < 0f) {
            float face = -PongArena.PADDLE_X + PongArena.PADDLE_HALF_THICKNESS + PongArena.BALL_RADIUS;
            if (oldX >= face && newX <= face) {
                float t = (face - oldX) / (newX - oldX);
                float hitY = oldY + (newY - oldY) * t;
                if (Math.abs(hitY - playerY) <= paddleHalfHeight + PongArena.BALL_RADIUS) {
                    ballX = face;
                    ballY = hitY;
                    bounceOffPaddle(1f, hitY, playerY);
                    return;
                }
            }
            if (newX < -PongArena.HALF_LENGTH) {
                scoreGoal(false);
                return;
            }
        }

        ballX = newX;
        ballY = newY;
    }

    /**
     * Вертикальная часть полёта: дуга с упругим отскоком от стола. Скорость
     * отскока сохраняется, поэтому мяч возвращается на ту же высоту, с
     * которой начал падать.
     */
    private void advanceBallHeight(float dt) {
        float next = ballHeight + velocityHeight * dt - 0.5f * gravity * dt * dt;
        velocityHeight -= gravity * dt;
        if (next <= PongArena.BALL_GROUND_Y) {
            float impact = -velocityHeight;
            next = 2f * PongArena.BALL_GROUND_Y - next;
            velocityHeight = Math.abs(velocityHeight);
            if (impact > 0.2f) {
                // Отскок от столешницы: доска легко качается в секторе мяча.
                // Сила удара — по вертикальной скорости, без влияния на физику.
                scene.onTableHit(ballX, ballY,
                        Math.min(1.5f, 0.35f + impact * 0.12f));
            }
        }
        ballHeight = next;
    }

    /**
     * Дуга после удара или подачи. Время до плоскости следующего щита задаёт
     * замедление так, чтобы мяч успел подняться на {@link #ARC_LIFT}, упасть
     * на стол, отскочить и вернуться на высоту щита ровно к контакту со
     * следующим щитом.
     */
    private void resetArc() {
        float nextFace = velocityX >= 0f
                ? PongArena.PADDLE_X - PongArena.PADDLE_HALF_THICKNESS - PongArena.BALL_RADIUS
                : -PongArena.PADDLE_X + PongArena.PADDLE_HALF_THICKNESS + PongArena.BALL_RADIUS;
        float crossing = Math.abs(nextFace - ballX) / Math.max(0.1f, Math.abs(velocityX));
        crossing = Math.max(0.25f, crossing);
        float apex = ballHeight + ARC_LIFT;
        gravity = 8f * (apex - PongArena.BALL_GROUND_Y) / (crossing * crossing);
        velocityHeight = (float) Math.sqrt(2f * gravity * (apex - ballHeight));
    }

    private void bounceOffPaddle(float direction, float hitY, float paddleY) {
        registerShieldHit();
        if (direction > 0f && superArmed) {
            launchSuperStrike(direction, hitY);
            return;
        }
        float offset = clamp((hitY - paddleY) / paddleHalfHeight, -1f, 1f);
        if (Math.abs(offset) < MIN_BOUNCE_OFFSET) {
            offset = offset >= 0f ? MIN_BOUNCE_OFFSET : -MIN_BOUNCE_OFFSET;
        }
        float angle = offset * MAX_BOUNCE_ANGLE;
        speed = Math.min(maxSpeed, speed + BALL_SPEEDUP_PER_HIT);
        velocityX = direction * speed * (float) Math.cos(angle);
        velocityY = speed * (float) Math.sin(angle);
        resetArc();
        if (direction > 0f) {
            ballTouchedByPlayer = true;
        } else {
            // Соперник вернул супер-мяч: двойного гола за него уже не будет.
            superShot = false;
        }
        scene.onPaddleHit(direction, hitY);
        context.audio().play(Audio.Cue.PADDLE_HIT);
    }

    /**
     * Удар мяча о щит: после третьего удара в матче мяч разгорается и остаётся
     * горящим до конца матча. Первый супер-удар зажигает его сразу.
     */
    private void registerShieldHit() {
        ballHits++;
        if (ballHits >= BALL_IGNITION_HITS) {
            ballBurning = true;
        }
    }

    private void scoreGoal(boolean playerScored) {
        // Гол засчитывается не в момент касания линии, а когда огненное очко
        // долетает до HUD: до этого счёт и HUD показывают прежние значения.
        int goals = playerScored ? (superShot ? SUPER_GOAL_GOALS : 1) : 1;
        lastScorer = playerScored ? 1 : -1;
        pendingScorer = lastScorer;
        pendingGoals = goals;
        pointElapsed = 0f;
        scoreApplied = false;
        superArmed = false;
        superShot = false;
        // Пропущенный мяч уходит за экран, а не замирает на линии гола.
        ballLeaving = true;
        scene.onSuperCancelled();
        scene.onGoal(lastScorer, context.elapsedSeconds());
        context.hud().beginAward(lastScorer, goals);
        context.hud().setAwardAge(0f);
        context.audio().play(Audio.Cue.GOAL);
        phase = Phase.POINT;
        phaseTimer = config.floatParam("pointDelay", POINT_DELAY);
    }

    /** Очко долетело до HUD: прибавляем голы (один или два за супер-удар). */
    private void applyPendingScore() {
        if (pendingScorer > 0) {
            // Пропущенный соперником супер-мяч приносит удвоенные очки; счёт
            // матча не выходит за победные десять.
            playerGoals = Math.min(MATCH_GOALS, playerGoals + pendingGoals);
        } else if (pendingScorer < 0) {
            aiGoals += pendingGoals;
        }
        scoreApplied = true;
        updateHud();
    }

    private boolean matchFinished() {
        return playerGoals >= MATCH_GOALS || aiGoals >= MATCH_GOALS;
    }

    /**
     * Мяч улетает за экран после гола: без столкновений и розыгрыша, только
     * движение по инерции, пока идёт пауза перед новым раундом.
     */
    private void flyOutBall(float dt) {
        ballX += velocityX * dt;
        ballY += velocityY * dt;
        advanceBallHeight(dt);
    }

    /**
     * Сводит победу в очки из трёх факторов — победа, перевес, время
     * (docs/games/PONG.md). До этого момента счёт уровня равен нулю: очков
     * за голы в матче нет.
     */
    private void finishMatch() {
        if (phase == Phase.DONE) {
            return;
        }
        long elapsedMs = Math.round(context.elapsedSeconds() * 1000d);
        if (playerGoals > aiGoals) {
            long baseTarget = config.scoreTarget() / config.scoreMultiplier();
            int margin = playerGoals - aiGoals;
            long victoryPoints = victoryBase(baseTarget);
            long marginPoints = marginBase(baseTarget, margin);
            long timePoints = timeBase(baseTarget, elapsedMs);
            if (victoryPoints > 0L) {
                context.addScore(victoryPoints);
            }
            if (marginPoints > 0L) {
                context.addScore(marginPoints);
            }
            if (timePoints > 0L) {
                context.addScore(timePoints);
            }
            int multiplier = context.multiplier();
            List<ScorePart> parts = List.of(
                    part("game.PONG.score.victory", playerGoals + ":" + aiGoals,
                            victoryPoints, multiplier),
                    part("game.PONG.score.margin", Integer.toString(margin),
                            marginPoints, multiplier),
                    part("game.PONG.score.time", Format.time(elapsedMs),
                            timePoints, multiplier));
            outcome = LevelOutcome.completed(context.score(), elapsedMs, 0L, parts);
            context.audio().play(Audio.Cue.WIN);
        } else {
            outcome = LevelOutcome.failed(context.score(), elapsedMs);
            context.audio().play(Audio.Cue.LOSE);
        }
        phase = Phase.DONE;
        context.hud().clearAnnouncement();
        context.hud().endAward();
        updateHud();
    }

    private static ScorePart part(String key, String value, long basePoints, int multiplier) {
        return new ScorePart(key, value, Math.multiplyExact(basePoints, (long) multiplier));
    }

    private void updateHud() {
        if (context == null) {
            return;
        }
        // Очки начисляются только в конце матча, поэтому HUD показывает голы:
        // мои слева, соперника справа.
        context.hud().set(Integer.toString(playerGoals), "", Integer.toString(aiGoals));
    }

    @Override
    public void render(Renderer renderer, double alpha) {
        float interpolatedBallX = lerp(previousBallX, ballX, alpha);
        float interpolatedBallY = lerp(previousBallY, ballY, alpha);
        float interpolatedBallHeight = lerp(previousBallHeight, ballHeight, alpha);
        float interpolatedPlayerY = lerp(previousPlayerY, playerY, alpha);
        float interpolatedAiY = lerp(previousAiY, aiY, alpha);
        scene.render(renderer, interpolatedBallX, interpolatedBallHeight,
                interpolatedBallY, interpolatedPlayerY, interpolatedAiY,
                paddleHalfHeight,
                context == null ? 0d : context.elapsedSeconds(), superShot,
                ballBurning, ballVisible);
        if (context != null && context.hud().awardActive()) {
            context.hud().setAwardAnchor(scene.awardAnchorX(), scene.awardAnchorY());
        }
    }

    @Override
    public LevelOutcome outcome() {
        return outcome;
    }

    @Override
    public float ballCourtY() {
        return ballY;
    }

    @Override
    public void dispose() {
        // Ресурсов, принадлежащих игре, нет: меши создаёт платформенный рендерер.
    }

    // --- Тестовые хуки (пакетный доступ) ---

    void debugBeginRally(float x, float y, float vx, float vy) {
        phase = Phase.RALLY;
        serveCastStarted = false;
        ballVisible = true;
        pendingScorer = 0;
        pendingGoals = 0;
        pointElapsed = 0f;
        scoreApplied = true;
        if (context != null) {
            context.hud().endAward();
        }
        ballX = x;
        ballY = y;
        previousBallX = x;
        previousBallY = y;
        ballHeight = PongArena.BALL_CENTER_Y;
        previousBallHeight = ballHeight;
        velocityX = vx;
        velocityY = vy;
        velocityHeight = 0f;
        gravity = 0f;
        speed = (float) Math.sqrt(vx * vx + vy * vy);
        resetArc();
        superArmed = false;
        superShot = false;
    }

    void debugPlaceAi(float y) {
        aiY = y;
    }

    void debugPlacePlayer(float y) {
        playerY = y;
    }

    void debugSetOutcome(LevelOutcome levelOutcome) {
        outcome = levelOutcome;
    }

    float debugBallX() {
        return ballX;
    }

    float debugBallY() {
        return ballY;
    }

    float debugBallHeight() {
        return ballHeight;
    }

    float debugVelocityX() {
        return velocityX;
    }

    float debugVelocityY() {
        return velocityY;
    }

    float debugPlayerY() {
        return playerY;
    }

    float debugAiY() {
        return aiY;
    }

    float debugPaddleHalfHeight() {
        return paddleHalfHeight;
    }

    boolean debugSuperArmed() {
        return superArmed;
    }

    boolean debugSuperShot() {
        return superShot;
    }

    boolean debugBallBurning() {
        return ballBurning;
    }

    boolean debugBallVisible() {
        return ballVisible;
    }

    float debugTableTiltRoll() {
        return scene.tableTiltRoll();
    }

    float debugTableTiltPitch() {
        return scene.tableTiltPitch();
    }

    int debugBallHits() {
        return ballHits;
    }

    int debugPlayerGoals() {
        return playerGoals;
    }

    int debugAiGoals() {
        return aiGoals;
    }

    private static float lerp(float from, float to, double alpha) {
        return from + (to - from) * (float) alpha;
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    /** Отражает координату в коридор [-half, half] как отскок от стен. */
    static float mirror(float value, float half) {
        float period = 4f * half;
        float phase = ((value + half) % period + period) % period;
        return phase < 2f * half ? phase - half : 3f * half - phase;
    }
}
