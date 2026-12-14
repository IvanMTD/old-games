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
    /**
     * Высота полёта мяча. Мяч летит на уровне щита: гном стоит на верху
     * ковра у стола ({@code Hall.CARPET_TOP_Y} = −1,653), его кисть со щитом —
     * на 0,96 м выше ног, то есть 1,53 над столешницей. Раньше боец висел на
     * высоте стола, и мяч приходилось держать на 3,2; теперь мяч и вся дуга
     * опущены ровно на ту же величину (на 1,67), поэтому контакт со щитом не
     * изменился.
     */
    public static final float BALL_CENTER_Y = 1.53f;

    /** Слой, на котором лежит поверхность стола. */
    public static final float TABLE_TOP_Y = 0.02f;

    /**
     * Высота центра мяча в нижней точке дуги: мяч касается стола нижней
     * точкой сферы и упруго отскакивает.
     */
    public static final float BALL_GROUND_Y = TABLE_TOP_Y + BALL_RADIUS;

    /**
     * Точка, из которой маг создаёт новый мяч в начале розыгрыша: поднятая
     * левая рука в клипе {@code fight} на 0,25 с, чуть впереди ладони к камере
     * (мировые координаты, Y — высота, Z — глубина сцены). Мяч летит из неё
     * в центр арены и только потом разыгрывается.
     */
    public static final float CONJURE_X = 1.16f;
    public static final float CONJURE_Y = 1.16f;
    public static final float CONJURE_Z = -8.25f;

    private PongArena() {
    }

    /** Переводит игровую координату Y в мировую координату Z. */
    public static float worldZ(float courtY) {
        return courtY;
    }
}
