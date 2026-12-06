package ru.morgan.oldgames.core.game.pong;

import ru.morgan.oldgames.core.render.Hall;
import ru.morgan.oldgames.core.render.Material;
import ru.morgan.oldgames.core.render.Renderer;

/** 2.5D-подача Понга: зал, ракетки-дощечки, светящийся мяч. */
final class PongScene {

    private final Hall hall = new Hall();

    void render(Renderer renderer, float ballX, float ballY,
                float playerY, float aiY, float paddleHalfHeight, double timeSeconds) {
        hall.setupPongCamera();
        hall.draw(renderer, timeSeconds);

        float halfHeight = Math.max(0.4f, paddleHalfHeight);
        renderer.drawBox(-PongArena.PADDLE_X, PongArena.PADDLE_CENTER_Y, playerY,
                PongArena.PADDLE_HALF_THICKNESS, 0.7f, halfHeight,
                0.56f, 0.34f, 0.16f, 0.03f, Material.WOOD, true);
        renderer.drawBox(PongArena.PADDLE_X, PongArena.PADDLE_CENTER_Y, aiY,
                PongArena.PADDLE_HALF_THICKNESS, 0.7f, halfHeight,
                0.46f, 0.16f, 0.13f, 0.03f, Material.WOOD_DARK, true);

        renderer.drawSphere(ballX, PongArena.BALL_CENTER_Y, ballY,
                PongArena.BALL_RADIUS, 1.0f, 0.80f, 0.32f, 1.5f, Material.GOLD);
    }
}
