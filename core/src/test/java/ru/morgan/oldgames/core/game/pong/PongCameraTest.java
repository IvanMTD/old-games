package ru.morgan.oldgames.core.game.pong;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Камера Понга: мягко догоняет мяч по дуге, а не приклеена к нему. */
class PongCameraTest {

    private static final float STEP = 1f / 60f;

    @Test
    void cameraTurnsAwayFromTheBallSide() {
        PongCamera camera = new PongCamera();
        for (int frame = 0; frame < 120; frame++) {
            camera.update(PongArena.HALF_LENGTH, STEP);
        }
        assertTrue(camera.yaw() < -PongCamera.MAX_YAW * 0.9f,
                "камера должна уйти в противоположную от мяча сторону");
        assertTrue(camera.yaw() >= -PongCamera.MAX_YAW - 0.001f,
                "поворот не должен превышать максимум");
        assertTrue(camera.lift() > 0f, "на краю дуги камера чуть поднимается");
    }

    @Test
    void cameraLagsBehindTheBall() {
        PongCamera camera = new PongCamera();
        camera.update(PongArena.HALF_LENGTH, STEP);
        assertTrue(camera.yaw() < 0f, "камера уже начала поворот");
        assertTrue(camera.yaw() > -PongCamera.MAX_YAW * 0.2f,
                "за один кадр камера не прыгает в край — она догоняет");
    }

    @Test
    void cameraCrossesToTheOppositeSide() {
        PongCamera camera = new PongCamera();
        for (int frame = 0; frame < 120; frame++) {
            camera.update(PongArena.HALF_LENGTH, STEP);
        }
        for (int frame = 0; frame < 240; frame++) {
            camera.update(-PongArena.HALF_LENGTH, STEP);
        }
        assertTrue(camera.yaw() > PongCamera.MAX_YAW * 0.9f,
                "когда мяч у игрока, камера уходит на сторону соперника");
    }

    @Test
    void cameraStartsCentredAndStaysStillWithoutMovement() {
        PongCamera camera = new PongCamera();
        assertEquals(0f, camera.yaw(), 1e-6f);
        for (int frame = 0; frame < 120; frame++) {
            camera.update(0f, STEP);
        }
        assertEquals(0f, camera.yaw(), 1e-6f, "в центре поля камера смотрит прямо");
        assertEquals(0f, camera.lift(), 1e-6f);
    }
}
