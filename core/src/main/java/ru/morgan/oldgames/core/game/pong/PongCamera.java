package ru.morgan.oldgames.core.game.pong;

/**
 * Камера Понга: мягко поворачивается по дуге в сторону, противоположную мячу.
 * Если ехать вслед за мячом, гном на его стороне уходит к краю кадра и читается
 * хуже; обратное вращение оставляет гнома, к которому летит мяч, в кадре.
 * Угол ведёт критически задемпфированная пружина: камера немного отстаёт от
 * мяча, как оператор, а не приклеена к нему. В крайних точках дуги камера чуть
 * поднимается — движение идёт по параболе, а не по прямой.
 */
final class PongCamera {

    /** Максимальный поворот к ракетке: на краю поля, дальше — не нужно. */
    static final float MAX_YAW = (float) Math.toRadians(7.0);
    private static final float STIFFNESS = 36f;
    private static final float DAMPING = 2f * (float) Math.sqrt(STIFFNESS);
    private static final float ARC_LIFT = 0.35f;

    private float yaw;
    private float velocity;

    void update(float ballX, float dt) {
        float target = -MAX_YAW * clamp(ballX / PongArena.HALF_LENGTH, -1f, 1f);
        float acceleration = (target - yaw) * STIFFNESS - velocity * DAMPING;
        velocity += acceleration * dt;
        yaw += velocity * dt;
    }

    float yaw() {
        return yaw;
    }

    /** Подъём камеры по дуге: парабола от текущего поворота. */
    float lift() {
        float normalized = yaw / MAX_YAW;
        return ARC_LIFT * normalized * normalized;
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
