package ru.morgan.oldgames.core.game.pong;

/** Геометрия арены Понга. Игровая логика — в плоскости XZ, Y — высота сцены. */
public final class PongArena {

    /** Половина длины стола по X (от центра до линии гола). */
    public static final float HALF_LENGTH = 10f;

    /** Половина ширины стола по Z. */
    public static final float HALF_WIDTH = 6f;

    /** Положение центра ракетки по X (модуль). */
    public static final float PADDLE_X = 9.25f;

    public static final float PADDLE_HALF_THICKNESS = 0.28f;
    public static final float PADDLE_HALF_DEPTH = 0.55f;
    public static final float PADDLE_CENTER_Y = 0.75f;

    public static final float BALL_RADIUS = 0.32f;
    public static final float BALL_CENTER_Y = 0.95f;

    /** Слой, на котором лежит поверхность стола. */
    public static final float TABLE_TOP_Y = 0.02f;

    private PongArena() {
    }

    /** Переводит игровую координату Y в мировую координату Z. */
    public static float worldZ(float courtY) {
        return courtY;
    }
}
