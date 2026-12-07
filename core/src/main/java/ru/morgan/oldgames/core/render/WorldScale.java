package ru.morgan.oldgames.core.render;

/**
 * Единая шкала мира: размеры сцены заданы в «мировых единицах», где
 * {@link #METERS_PER_UNIT} единиц = один метр. Вся геометрия зала, гномы,
 * свечи и разметка текстур считаются от этой таблицы, чтобы кирпич, доска и
 * персонаж сопоставлялись, а не жили каждый в своём масштабе.
 *
 * <p>Стиль остаётся мультяшным (большая голова гнома, огромный стол-арена,
 * крупные детали), но физика мира реалистична: кирпич — около половины головы
 * гнома, свеча — треть его предплечья, знамя — в рост человека. Правило
 * проверяется тестом {@code WorldScaleTest}; менять числа можно только вместе
 * с ним и с таблицей в {@code docs/09-world-scale.md}.</p>
 */
public final class WorldScale {

    /** Сколько метров в одной мировой единице. */
    public static final float METERS_PER_UNIT = 0.30f;

    /** Рост гнома-щитоносца в метрах: 1,50 м, как принято в конвенции. */
    public static final float GNOME_HEIGHT_METERS = 1.50f;

    /**
     * Кирпич крупной мультяшной кладки: высота ≈ половина головы гнома,
     * длина ≈ голова. Это осознанно крупнее настоящего кирпича (0,25×0,065 м),
     * иначе на дальней стене кладка рассыпается в «крошку» и гном рядом с ней
     * кажется великаном. Аспект 2:1 сохранён по самой текстуре castle_brick.
     */
    public static final float BRICK_LENGTH_METERS = 0.30f;
    public static final float BRICK_HEIGHT_METERS = 0.15f;

    /** Камень пола: крупная кобблевая плита, читаемая рядом с гномом. */
    public static final float FLOOR_STONE_METERS = 0.26f;

    /** Ширина доски стола и балок: настоящая тесовая доска, а не щепа. */
    public static final float PLANK_WIDTH_METERS = 0.23f;

    /** Свеча канделябра и её пламя. */
    public static final float CANDLE_HEIGHT_METERS = 0.33f;
    public static final float CANDLE_DIAMETER_METERS = 0.035f;
    public static final float FLAME_HEIGHT_METERS = 0.10f;
    public static final float FLAME_WIDTH_METERS = 0.05f;

    /** Настенное знамя: в рост гнома, а не маленькая картина. */
    public static final float BANNER_WIDTH_METERS = 1.20f;
    public static final float BANNER_HEIGHT_METERS = 2.40f;

    /**
     * Сколько кирпичей текстуры {@code assets/textures/stone/albedo.jpg}
     * укладывается в один её период по горизонтали и по вертикали. Замерено по
     * картинке 512²: ~8,5 кирпича в ряд и ~17 рядов. По этим числам
     * {@link #textureUvPerUnit} подбирает шаг UV, чтобы кирпич имел
     * {@link #BRICK_LENGTH_METERS} в мире.
     */
    public static final float STONE_BRICKS_PER_TILE = 8.5f;
    public static final float STONE_COURSES_PER_TILE = 17f;

    /** Сколько камней текстуры {@code floor/albedo.jpg} в одном периоде: 9×9. */
    public static final float FLOOR_STONES_PER_TILE = 9f;

    /** Сколько досок текстуры {@code wood/albedo.jpg} в одном периоде: 8. */
    public static final float WOOD_PLANKS_PER_TILE = 8f;

    private WorldScale() {
    }

    /** Мировые единицы из метров. */
    public static float units(float meters) {
        return meters / METERS_PER_UNIT;
    }

    /** Метры из мировых единиц. */
    public static float meters(float units) {
        return units * METERS_PER_UNIT;
    }

    /**
     * Шаг UV для трипланарной проекции: {@code uv = world * scale}. Один период
     * текстуры занимает {@code featureMeters * featuresPerTile} метров, значит
     * {@code scale = 1 / (единиц на период)}.
     */
    public static float textureUvPerUnit(float featureMeters, float featuresPerTile) {
        if (featureMeters <= 0f || featuresPerTile <= 0f) {
            throw new IllegalArgumentException("размер детали и число в периоде должны быть > 0");
        }
        return 1f / (units(featureMeters) * featuresPerTile);
    }
}
