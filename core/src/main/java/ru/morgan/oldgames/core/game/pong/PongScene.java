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
 * 2.5D-подача Понга: зал, ракетки-дощечки и огненный мяч. Мяч — раскалённое ядро
 * с аддитивным пламенем, ореолом и собственным точечным светом; за ним тянется
 * шлейф из затухающих искр.
 */
final class PongScene {

    private static final int BALL_LIGHT = 4;
    private static final float TRAIL_LIFE = 0.46f;
    private static final float TRAIL_STEP = 0.10f;
    private static final int MAX_TRAIL = 72;
    private static final Vector3f BALL_COLOR = new Vector3f(1.0f, 0.55f, 0.16f);

    private record TrailPoint(float x, float y, float z, double born) {
    }

    private final Hall hall = new Hall();
    private final List<TrailPoint> trail = new ArrayList<>();
    private final Lighting.PointLight ballLight = new Lighting.PointLight(
            new Vector3f(), new Vector3f(BALL_COLOR), 7f);
    private boolean hasLast;
    private float lastX;
    private float lastY;

    void render(Renderer renderer, float ballX, float ballY,
                float playerY, float aiY, float paddleHalfHeight, double timeSeconds) {
        hall.setupPongCamera();
        updateBallLight(ballX, ballY, timeSeconds);
        updateTrail(ballX, ballY, timeSeconds);
        hall.draw(renderer, timeSeconds);

        float halfHeight = Math.max(0.4f, paddleHalfHeight);
        renderer.drawBox(-PongArena.PADDLE_X, PongArena.PADDLE_CENTER_Y, playerY,
                PongArena.PADDLE_HALF_THICKNESS, 0.7f, halfHeight,
                0.56f, 0.34f, 0.16f, 0.03f, Material.WOOD, true);
        renderer.drawBox(PongArena.PADDLE_X, PongArena.PADDLE_CENTER_Y, aiY,
                PongArena.PADDLE_HALF_THICKNESS, 0.7f, halfHeight,
                0.46f, 0.16f, 0.13f, 0.03f, Material.WOOD_DARK, true);

        // Гномы с фонарями стоят на столе за ракетками и смотрят в поле.
        float gnomeHeight = Math.max(2.6f, paddleHalfHeight * 1.4f);
        float bob = 0.05f * (float) Math.sin(timeSeconds * 7.0d);
        renderer.drawModel("garden_gnome", -PongArena.PADDLE_X - 1.30f,
                0.02f + bob, playerY, (float) Math.toRadians(90d), gnomeHeight);
        renderer.drawModel("garden_gnome", PongArena.PADDLE_X + 1.30f,
                0.02f - bob, aiY, (float) Math.toRadians(-90d), gnomeHeight);

        drawTrail(renderer, timeSeconds);
        drawFireball(renderer, ballX, ballY, timeSeconds);
    }

    private void updateBallLight(float ballX, float ballY, double timeSeconds) {
        ballLight.position().set(ballX, PongArena.BALL_CENTER_Y, ballY);
        float flicker = 0.86f + 0.10f * (float) Math.sin(timeSeconds * 13.7d)
                + 0.06f * (float) Math.sin(timeSeconds * 23.1d + 0.9d);
        ballLight.color().set(BALL_COLOR).mul(flicker);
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
                PongArena.BALL_RADIUS, 1.0f, 0.42f, 0.08f, 4.2f, Material.NONE);

        // Пламя вокруг ядра — чуть выше и шире самого мяча.
        float width = 1.25f * flicker;
        float height = 1.65f * flicker;
        renderer.drawSprite(ballX, PongArena.BALL_CENTER_Y + 0.18f, ballY,
                width, height, Sprite.FLAME, 1.0f, 0.50f, 0.13f, 0.92f);
        renderer.drawSprite(ballX, PongArena.BALL_CENTER_Y + 0.10f, ballY,
                width * 0.55f, height * 0.8f, Sprite.FLAME,
                1.0f, 0.86f, 0.42f, 0.80f);

        // Ореол и пара искр, вылетающих по ходу движения.
        renderer.drawSprite(ballX, PongArena.BALL_CENTER_Y, ballY,
                3.3f, 3.3f, Sprite.GLOW, 1.0f, 0.42f, 0.12f, 0.38f * flicker);
        for (int i = 0; i < 4; i++) {
            float phase = (float) ((timeSeconds * 2.3d + i * 0.25d) % 1d);
            float angle = i * 1.7f + (float) timeSeconds * 4f;
            renderer.drawSprite(
                    ballX + (float) Math.cos(angle) * (0.25f + phase * 0.7f),
                    PongArena.BALL_CENTER_Y + 0.15f + phase * 0.9f,
                    ballY + (float) Math.sin(angle) * (0.25f + phase * 0.7f),
                    0.10f, 0.10f, Sprite.GLOW,
                    1.0f, 0.60f, 0.18f, 0.7f * (1f - phase));
        }
    }
}
