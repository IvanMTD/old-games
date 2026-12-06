package ru.morgan.oldgames.core.game.pong;

import java.util.ArrayList;
import java.util.List;

import org.joml.Vector3f;

import ru.morgan.oldgames.core.render.Hall;
import ru.morgan.oldgames.core.render.Lighting;
import ru.morgan.oldgames.core.render.Material;
import ru.morgan.oldgames.core.render.Renderer;
import ru.morgan.oldgames.core.render.Sprite;

/**
 * 2.5D-подача Понга: зал, гномы-щитоносцы вместо ракеток и огненный мяч. Щиты
 * стоят на линии удара, покачиваются и делают короткий выпад, когда мяч
 * отскакивает от гнома. Мяч — раскалённое ядро с пламенем и собственным светом;
 * за ним тянется шлейф из затухающих искр.
 */
final class PongScene {

    private static final int BALL_LIGHT = Hall.POINT_LIGHT_COUNT;
    private static final float TRAIL_LIFE = 0.46f;
    private static final float TRAIL_STEP = 0.10f;
    private static final int MAX_TRAIL = 72;
    private static final Vector3f BALL_COLOR = new Vector3f(1.0f, 0.55f, 0.16f);
    /**
     * Свет огненного мяча ярче свечи и достаёт до краёв стола: на тёмном зале
     * видно, как пятно света летит вместе с мячом. Затухание квадратичное, так
     * что радиус задаёт границу, а не яркость у самого мяча.
     */
    private static final float BALL_LIGHT_RADIUS = 16f;
    private static final float BALL_LIGHT_GAIN = 2.0f;
    /** Линия, на которой мяч касается ракетки: здесь же стоит плоскость щита. */
    private static final float CONTACT_X = PongArena.PADDLE_X
            - PongArena.PADDLE_HALF_THICKNESS - PongArena.BALL_RADIUS;
    private static final float BASH_DECAY = 3.4f;

    private record TrailPoint(float x, float y, float z, double born) {
    }

    private final Hall hall = new Hall();
    private final List<TrailPoint> trail = new ArrayList<>();
    private final Lighting.PointLight ballLight = new Lighting.PointLight(
            new Vector3f(), new Vector3f(BALL_COLOR), BALL_LIGHT_RADIUS);
    private boolean hasLast;
    private float lastX;
    private float lastY;
    private boolean hasPreviousFrame;
    private float previousBallX;
    private double previousTime;
    private float leftBash;
    private float rightBash;
    private float leftBashZ;
    private float rightBashZ;

    void render(Renderer renderer, float ballX, float ballY,
                float playerY, float aiY, float paddleHalfHeight, double timeSeconds) {
        hall.setupPongCamera();
        updateBallLight(ballX, ballY, timeSeconds);
        updateTrail(ballX, ballY, timeSeconds);
        updateBash(ballX, ballY, timeSeconds);
        hall.draw(renderer, timeSeconds);

        // Вместо деревянных ракеток — гномы со щитами. Радиус щита повторяет
        // высоту ракетки уровня, чтобы мяч визуально попадал в щит.
        float shieldRadius = paddleHalfHeight + 0.15f;
        boolean animated = renderer.hasAnimatedModel(PongGnome.MODEL_ID);
        PongGnome.draw(renderer, -1f, playerY, shieldRadius, leftBash, timeSeconds,
                animated);
        PongGnome.draw(renderer, 1f, aiY, shieldRadius, rightBash, timeSeconds,
                animated);
        drawBashSparks(renderer);

        drawTrail(renderer, timeSeconds);
        drawFireball(renderer, ballX, ballY, timeSeconds);
    }

    /** Короткая вспышка искр на кромке щита в момент отбивания. */
    private void drawBashSparks(Renderer renderer) {
        drawBashSpark(renderer, -1f, leftBash, leftBashZ);
        drawBashSpark(renderer, 1f, rightBash, rightBashZ);
    }

    private void drawBashSpark(Renderer renderer, float side, float bash, float z) {
        if (bash <= 0f) {
            return;
        }
        float life = 1f - bash;
        float x = side * (CONTACT_X + 0.20f);
        for (int spark = 0; spark < 7; spark++) {
            float angle = spark * 0.93f + 0.4f;
            float spread = 0.36f + life * 0.80f;
            renderer.drawSprite(
                    x + side * spread * 0.15f,
                    PongArena.BALL_CENTER_Y + (float) Math.sin(angle) * spread,
                    z + (float) Math.cos(angle) * spread,
                    0.10f, 0.10f, Sprite.GLOW,
                    1.0f, 0.90f, 0.60f, 0.75f * bash);
        }
    }

    /** Выпад щитом после отскока от соответствующего гнома. */
    private void updateBash(float ballX, float ballY, double timeSeconds) {
        float dt = hasPreviousFrame
                ? (float) (timeSeconds - previousTime) : 0f;
        dt = Math.max(0f, Math.min(0.1f, dt));
        if (hasPreviousFrame) {
            // Окно шире шага мяча за кадр (до ~0.38): после отскока мяч уже
            // успевает отойти от плоскости щита, и узкое окно пропускало удар.
            if (Math.abs(ballX - CONTACT_X) < 0.55f && ballX < previousBallX) {
                rightBash = 1f;
                rightBashZ = ballY;
            }
            if (Math.abs(ballX + CONTACT_X) < 0.55f && ballX > previousBallX) {
                leftBash = 1f;
                leftBashZ = ballY;
            }
        }
        leftBash = Math.max(0f, leftBash - dt * BASH_DECAY);
        rightBash = Math.max(0f, rightBash - dt * BASH_DECAY);
        previousBallX = ballX;
        previousTime = timeSeconds;
        hasPreviousFrame = true;
    }

    private void updateBallLight(float ballX, float ballY, double timeSeconds) {
        ballLight.position().set(ballX, PongArena.BALL_CENTER_Y, ballY);
        float flicker = 0.86f + 0.10f * (float) Math.sin(timeSeconds * 13.7d)
                + 0.06f * (float) Math.sin(timeSeconds * 23.1d + 0.9d);
        ballLight.color().set(BALL_COLOR).mul(flicker * BALL_LIGHT_GAIN);
        hall.lighting().setPointLight(BALL_LIGHT, ballLight);
    }

    private void updateTrail(float ballX, float ballY, double timeSeconds) {
        if (!hasLast) {
            hasLast = true;
            lastX = ballX;
            lastY = ballY;
            return;
        }
        float dx = ballX - lastX;
        float dy = ballY - lastY;
        float distance = (float) Math.sqrt(dx * dx + dy * dy);
        if (distance > 2.0f) {
            // Подача или новый раунд: старый шлейф не должен тянуться через стол.
            trail.clear();
        } else if (distance >= TRAIL_STEP) {
            // Y — высота над столом, Z — игровая координата мяча: если положить
            // их наоборот, шлейф улетает от мяча в сторону.
            trail.add(new TrailPoint(ballX, PongArena.BALL_CENTER_Y, ballY, timeSeconds));
            lastX = ballX;
            lastY = ballY;
        }
        while (!trail.isEmpty() && timeSeconds - trail.get(0).born() > TRAIL_LIFE) {
            trail.remove(0);
        }
        while (trail.size() > MAX_TRAIL) {
            trail.remove(0);
        }
    }

    private void drawTrail(Renderer renderer, double timeSeconds) {
        for (int i = 0; i < trail.size(); i++) {
            TrailPoint point = trail.get(i);
            float age = (float) (timeSeconds - point.born());
            float life = Math.max(0f, 1f - age / TRAIL_LIFE);
            float flicker = 0.85f + 0.15f * (float) Math.sin(timeSeconds * 19d + i * 1.7d);
            float size = 0.20f + 0.38f * life;
            renderer.drawSprite(point.x(), point.y() + 0.04f, point.z(),
                    size * 2.8f, size * 2.8f, Sprite.GLOW,
                    1.0f, 0.45f, 0.12f, 0.55f * life * flicker);
            renderer.drawSprite(point.x(), point.y(), point.z(),
                    size, size * 1.7f, Sprite.GLOW,
                    1.0f, 0.78f, 0.32f, 0.70f * life * flicker);
        }
    }

    private void drawFireball(Renderer renderer, float ballX, float ballY,
                              double timeSeconds) {
        float flicker = 0.88f + 0.12f * (float) Math.sin(timeSeconds * 17.3d);

        // Ядро: тёмно-оранжевая сфера с сильной эмиссией.
        renderer.drawSphere(ballX, PongArena.BALL_CENTER_Y, ballY,
                PongArena.BALL_RADIUS, 1.0f, 0.45f, 0.10f, 2.8f, Material.NONE);

        // Пламя вокруг ядра — коротким огненным венчиком, без длинного языка
        // над мячом: он читался как отдельное свечение.
        float width = 0.85f * flicker;
        float height = 0.80f * flicker;
        renderer.drawSprite(ballX, PongArena.BALL_CENTER_Y, ballY,
                width, height, Sprite.FLAME, 1.0f, 0.50f, 0.13f, 0.92f);
        renderer.drawSprite(ballX, PongArena.BALL_CENTER_Y - 0.02f, ballY,
                width * 0.55f, height * 0.8f, Sprite.FLAME,
                1.0f, 0.86f, 0.42f, 0.80f);

        // Пара искр, вылетающих по ходу движения. Отдельного ореола вокруг мяча
        // нет: он давал лишнее свечение поверх пламени.
        for (int i = 0; i < 4; i++) {
            float phase = (float) ((timeSeconds * 2.3d + i * 0.25d) % 1d);
            float angle = i * 1.7f + (float) timeSeconds * 4f;
            renderer.drawSprite(
                    ballX + (float) Math.cos(angle) * (0.25f + phase * 0.7f),
                    PongArena.BALL_CENTER_Y + 0.15f + phase * 0.55f,
                    ballY + (float) Math.sin(angle) * (0.25f + phase * 0.7f),
                    0.10f, 0.10f, Sprite.GLOW,
                    1.0f, 0.60f, 0.18f, 0.7f * (1f - phase));
        }
    }
}
