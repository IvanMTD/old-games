package ru.morgan.oldgames.core.game.pong;

import java.util.HashMap;
import java.util.Map;

import ru.morgan.oldgames.core.game.Difficulty;
import ru.morgan.oldgames.core.game.Game;
import ru.morgan.oldgames.core.game.GameContext;
import ru.morgan.oldgames.core.game.LevelConfig;
import ru.morgan.oldgames.core.game.LevelOutcome;
import ru.morgan.oldgames.core.input.InputState;
import ru.morgan.oldgames.core.platform.Audio;
import ru.morgan.oldgames.core.progress.LevelRules;
import ru.morgan.oldgames.core.progress.SeedMixer;
import ru.morgan.oldgames.core.render.Renderer;

/**
 * Понг — вертикальный срез базы: фикс-шаг, ввод, AABB/CCD-коллизии, HUD, проверка
 * порога, чекпойнт и продолжение. Механика плоская, сцена — 2.5D.
 */
public final class PongGame implements Game {

    public static final String CODE = "PONG";
    public static final int LEVEL_COUNT = 10;

    private static final float MAX_BALL_SPEED_FACTOR = 1.6f;
    private static final float BALL_SPEEDUP_PER_HIT = 0.45f;
    private static final float MAX_BOUNCE_ANGLE = (float) Math.toRadians(60);
    private static final float MIN_BOUNCE_OFFSET = 0.09f;
    private static final float MAX_STEP_DISTANCE = PongArena.BALL_RADIUS * 0.5f;
    private static final float POINT_DELAY = 0.9f;
    private static final float SERVE_DELAY = 0.9f;
    /**
     * Матч идёт до десяти голов: игрок видит привычный счёт 0/10 … 10/10,
     * и на десятом голе уровень заканчивается сразу.
     */
    private static final int MATCH_GOALS = 10;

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
    private long goalBase;

    private int playerGoals;
    private int aiGoals;
    private int lastScorer;
    private float phaseTimer;

    private float aiTarget = Float.NaN;
    private float aiTargetTimer;
    private int aiLastDirection;
    private boolean ballTouchedByPlayer;
    private boolean aiMistakeActive;
    private float aiMistakeTarget;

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
        params.put("goalBase", Long.toString(goalBase(levelNo)));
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

    /**
     * Базовая цена гола. Подобрана так, чтобы «сухая» победа 10:0 давала 1,2× базового
     * порога, а победа с перевесом меньше 5 голов — не добирала порог (docs/games/PONG.md).
     */
    public static long goalBase(int levelNo) {
        long baseTarget = LevelRules.baseTarget(levelNo);
        return (long) Math.ceil(baseTarget * 1.2d / 15d);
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
        this.goalBase = levelConfig.longParam("goalBase", 10L);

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

        resetServe(levelConfig.floatParam("serveDelay", SERVE_DELAY));
        updateHud();
    }

    private void resetServe(float delay) {
        phase = Phase.SERVE;
        phaseTimer = delay;
        ballX = 0f;
        ballY = 0f;
        previousBallX = 0f;
        previousBallY = 0f;
        velocityX = 0f;
        velocityY = 0f;
        ballTouchedByPlayer = false;
    }

    @Override
    public void update(double fixedDt, InputState input) {
        if (context == null || phase == Phase.DONE) {
            return;
        }
        previousBallX = ballX;
        previousBallY = ballY;
        previousPlayerY = playerY;
        previousAiY = aiY;

        movePlayer(fixedDt, input);
        moveAi(fixedDt);

        switch (phase) {
            case SERVE -> {
                phaseTimer -= (float) fixedDt;
                if (phaseTimer <= 0f) {
                    launchServe();
                }
            }
            case POINT -> {
                phaseTimer -= (float) fixedDt;
                if (phaseTimer <= 0f) {
                    if (matchFinished()) {
                        finishMatch();
                    } else {
                        resetServe(config.floatParam("serveDelay", SERVE_DELAY));
                    }
                }
            }
            case RALLY -> integrateBall(fixedDt);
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

    private void launchServe() {
        phase = Phase.RALLY;
        float direction;
        if (lastScorer > 0) {
            direction = 1f;
        } else if (lastScorer < 0) {
            direction = -1f;
        } else {
            direction = context.random().nextBoolean() ? 1f : -1f;
        }
        float angle = (context.random().nextFloat() * 2f - 1f) * (float) Math.toRadians(28);
        velocityX = direction * speed * (float) Math.cos(angle);
        velocityY = speed * (float) Math.sin(angle);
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

        float wall = PongArena.HALF_WIDTH - PongArena.BALL_RADIUS;
        if (newY > wall) {
            newY = 2f * wall - newY;
            velocityY = -Math.abs(velocityY);
            context.audio().play(Audio.Cue.WALL_HIT);
        } else if (newY < -wall) {
            newY = -2f * wall - newY;
            velocityY = Math.abs(velocityY);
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

    private void bounceOffPaddle(float direction, float hitY, float paddleY) {
        float offset = clamp((hitY - paddleY) / paddleHalfHeight, -1f, 1f);
        if (Math.abs(offset) < MIN_BOUNCE_OFFSET) {
            offset = offset >= 0f ? MIN_BOUNCE_OFFSET : -MIN_BOUNCE_OFFSET;
        }
        float angle = offset * MAX_BOUNCE_ANGLE;
        speed = Math.min(maxSpeed, speed + BALL_SPEEDUP_PER_HIT);
        velocityX = direction * speed * (float) Math.cos(angle);
        velocityY = speed * (float) Math.sin(angle);
        if (direction > 0f) {
            ballTouchedByPlayer = true;
        }
        scene.onPaddleHit(direction, hitY);
        context.audio().play(Audio.Cue.PADDLE_HIT);
    }

    private void scoreGoal(boolean playerScored) {
        if (playerScored) {
            playerGoals++;
            lastScorer = 1;
            context.addScore(goalBase);
            context.audio().play(Audio.Cue.GOAL);
        } else {
            aiGoals++;
            lastScorer = -1;
            context.audio().play(Audio.Cue.GOAL);
        }
        phase = Phase.POINT;
        phaseTimer = config.floatParam("pointDelay", POINT_DELAY);
        updateHud();
        if (matchFinished()) {
            finishMatch();
        }
    }

    private boolean matchFinished() {
        return playerGoals >= MATCH_GOALS || aiGoals >= MATCH_GOALS;
    }

    private void finishMatch() {
        if (phase == Phase.DONE) {
            return;
        }
        if (playerGoals > aiGoals) {
            long margin = playerGoals - aiGoals;
            long bonusBase = margin * goalBase / 2L;
            long bonus = 0L;
            if (bonusBase > 0L) {
                context.addScore(bonusBase);
                bonus = Math.multiplyExact(bonusBase, context.multiplier());
            }
            outcome = LevelOutcome.completed(context.score(),
                    Math.round(context.elapsedSeconds() * 1000d), bonus);
            context.audio().play(Audio.Cue.WIN);
        } else {
            outcome = LevelOutcome.failed(context.score(),
                    Math.round(context.elapsedSeconds() * 1000d));
            context.audio().play(Audio.Cue.LOSE);
        }
        phase = Phase.DONE;
        updateHud();
    }

    private void updateHud() {
        if (context == null) {
            return;
        }
        // Счёт игрока — как прогресс 0/10 … 10/10: на десяти голах матч
        // заканчивается сразу, а голы соперника видны отдельной строкой.
        context.hud().set(playerGoals + " / " + MATCH_GOALS,
                "Соперник: " + aiGoals,
                "");
    }

    @Override
    public void render(Renderer renderer, double alpha) {
        float interpolatedBallX = lerp(previousBallX, ballX, alpha);
        float interpolatedBallY = lerp(previousBallY, ballY, alpha);
        float interpolatedPlayerY = lerp(previousPlayerY, playerY, alpha);
        float interpolatedAiY = lerp(previousAiY, aiY, alpha);
        scene.render(renderer, interpolatedBallX, interpolatedBallY,
                interpolatedPlayerY, interpolatedAiY, paddleHalfHeight,
                context == null ? 0d : context.elapsedSeconds());
    }

    @Override
    public LevelOutcome outcome() {
        return outcome;
    }

    @Override
    public void dispose() {
        // Ресурсов, принадлежащих игре, нет: меши создаёт платформенный рендерер.
    }

    // --- Тестовые хуки (пакетный доступ) ---

    void debugBeginRally(float x, float y, float vx, float vy) {
        phase = Phase.RALLY;
        ballX = x;
        ballY = y;
        previousBallX = x;
        previousBallY = y;
        velocityX = vx;
        velocityY = vy;
        speed = (float) Math.sqrt(vx * vx + vy * vy);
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
