package ru.morgan.oldgames.core.render;

import org.joml.Vector3f;

/**
 * Освещение сцены: «солнце» (общий заполняющий свет), до шестнадцати точечных
 * источников (три свечи на каждом из четырёх канделябров, огненный мяч и запас),
 * отражения окружения и туман. Тени от «солнца» строит платформа: ядро задаёт
 * только направление и палитру.
 *
 * <p>Зал отключает «солнце» и окружение, чтобы свет давали только свечи и
 * огненный мяч. Свечи лишь чуть горят и карт теней не строят; в игре тени
 * отбрасывает один огненный мяч — группа его карты задаётся сценой. Флаги
 * включены по умолчанию, поэтому отключение — осознанный выбор конкретной
 * сцены.</p>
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
    private boolean sunEnabled = true;
    private boolean environmentEnabled = true;
    private final PointLight[] points = new PointLight[MAX_POINT_LIGHTS];
    /**
     * Группа карты теней: источники одной группы делят одну карту. Свечи
     * одного канделябра стоят рядом (в пределах 0,4 мировой единицы), поэтому
     * их тени считает одна карта с общей точкой обзора. {@code -1} — источник
     * точечную карту не строит.
     */
    private final int[] shadowGroups = new int[MAX_POINT_LIGHTS];

    /** Точечный источник: позиция, цвет и радиус затухания. */
    public record PointLight(Vector3f position, Vector3f color, float radius) {
    }

    public Lighting() {
        java.util.Arrays.fill(shadowGroups, -1);
    }

    /** Группа точечной карты теней: {@code -1} — источник не отбрасывает теней. */
    public int pointShadowGroup(int index) {
        checkIndex(index);
        return shadowGroups[index];
    }

    public Lighting setPointShadowGroup(int index, int group) {
        checkIndex(index);
        shadowGroups[index] = group;
        return this;
    }

    private static void checkIndex(int index) {
        if (index < 0 || index >= MAX_POINT_LIGHTS) {
            throw new IllegalArgumentException("index должен быть в диапазоне 0.."
                    + (MAX_POINT_LIGHTS - 1));
        }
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

    /** Включён ли направленный заполняющий свет. */
    public boolean sunEnabled() {
        return sunEnabled;
    }

    public Lighting sunEnabled(boolean enabled) {
        this.sunEnabled = enabled;
        return this;
    }

    /** Включены ли диффузный свет и отражения из карты окружения. */
    public boolean environmentEnabled() {
        return environmentEnabled;
    }

    public Lighting environmentEnabled(boolean enabled) {
        this.environmentEnabled = enabled;
        return this;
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
            shadowGroups[i] = -1;
        }
    }
}
