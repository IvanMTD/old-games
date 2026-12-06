package ru.morgan.oldgames.core.render;

import org.joml.Vector3f;

/**
 * Освещение сцены: одно «солнце» (общий заполняющий свет), до шестнадцати
 * точечных источников (три свечи на каждом из четырёх канделябров, огненный мяч
 * и запас) и туман. Тени от «солнца» строит платформа: ядро задаёт только
 * направление и палитру.
 */
public final class Lighting {

    /**
     * Двенадцать свечей зала, огненный мяч и запас на будущие источники.
     * Размер совпадает с массивами {@code uPointPos/uPointColor/uPointRadius}
     * во фрагментном шейдере {@code GlRenderer}.
     */
    public static final int MAX_POINT_LIGHTS = 16;

    private final Vector3f sunDirection = new Vector3f(-0.42f, -0.62f, -0.66f).normalize();
    private final Vector3f sunColor = new Vector3f(0.40f, 0.34f, 0.26f);
    private final Vector3f ambient = new Vector3f(0.13f, 0.125f, 0.16f);
    private final Vector3f fogColor = new Vector3f(0.025f, 0.020f, 0.028f);
    private float fogDensity = 0.007f;
    private final PointLight[] points = new PointLight[MAX_POINT_LIGHTS];

    /** Точечный источник: позиция, цвет и радиус затухания. */
    public record PointLight(Vector3f position, Vector3f color, float radius) {
    }

    public Vector3f sunDirection() {
        return sunDirection;
    }

    public Vector3f sunColor() {
        return sunColor;
    }

    public Vector3f ambient() {
        return ambient;
    }

    public Vector3f fogColor() {
        return fogColor;
    }

    public float fogDensity() {
        return fogDensity;
    }

    public Lighting fogDensity(float density) {
        this.fogDensity = density;
        return this;
    }

    public Lighting setPointLight(int index, PointLight light) {
        if (index < 0 || index >= MAX_POINT_LIGHTS) {
            throw new IllegalArgumentException("index должен быть в диапазоне 0.." + (MAX_POINT_LIGHTS - 1));
        }
        points[index] = light;
        return this;
    }

    public PointLight pointLight(int index) {
        return points[index];
    }

    public void clearPointLights() {
        for (int i = 0; i < points.length; i++) {
            points[i] = null;
        }
    }
}
