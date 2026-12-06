package ru.morgan.oldgames.core.render;

import org.joml.Vector3f;

/**
 * Освещение сцены: одно «солнце» (общий заполняющий свет), до четырёх точечных
 * источников (факелы) и туман. Без IBL и теней — бюджет M1.
 */
public final class Lighting {

    public static final int MAX_POINT_LIGHTS = 4;

    private final Vector3f sunDirection = new Vector3f(-0.35f, -0.85f, -0.4f).normalize();
    private final Vector3f sunColor = new Vector3f(0.58f, 0.52f, 0.44f);
    private final Vector3f ambient = new Vector3f(0.28f, 0.25f, 0.27f);
    private final Vector3f fogColor = new Vector3f(0.055f, 0.045f, 0.05f);
    private float fogDensity = 0.008f;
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
