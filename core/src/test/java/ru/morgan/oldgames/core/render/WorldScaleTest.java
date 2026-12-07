package ru.morgan.oldgames.core.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Конвенция масштаба мира: гном, кладка, пол, доска, свеча, знамя и зал должны
 * сходиться между собой. Тест ловит ситуацию, когда кто-то «улучшил» один
 * размер и снова сделал гнома великаном на фоне крошки-кирпича.
 */
class WorldScaleTest {

    @Test
    void gnomeIsOneAndAHalfMeters() {
        assertEquals(1.50f, WorldScale.GNOME_HEIGHT_METERS, 0.01f,
                "гном в конвенции — 1,50 м");
        assertEquals(5.0f, WorldScale.units(WorldScale.GNOME_HEIGHT_METERS), 1e-4f,
                "1,50 м при шаге 0,30 м — это пять мировых единиц");
        assertEquals(WorldScale.GNOME_HEIGHT_METERS,
                WorldScale.meters(WorldScale.units(WorldScale.GNOME_HEIGHT_METERS)), 1e-4f);
    }

    @Test
    void brickIsChunkyButComparableWithAGnomeHead() {
        assertTrue(WorldScale.BRICK_LENGTH_METERS >= 0.25f
                        && WorldScale.BRICK_LENGTH_METERS <= 0.35f,
                "кирпич должен читаться с дистанции зала: "
                        + WorldScale.BRICK_LENGTH_METERS + " м");
        assertTrue(WorldScale.BRICK_HEIGHT_METERS >= 0.12f
                        && WorldScale.BRICK_HEIGHT_METERS <= 0.18f,
                "высота кирпича — около половины головы гнома: "
                        + WorldScale.BRICK_HEIGHT_METERS + " м");
        float brickToGnome = WorldScale.BRICK_LENGTH_METERS / WorldScale.GNOME_HEIGHT_METERS;
        assertTrue(brickToGnome > 0.15f && brickToGnome < 0.25f,
                "кирпич — не крошка и не блок в рост гнома: " + brickToGnome);
    }

    @Test
    void stoneTextureTilesToTheAgreedBrick() {
        float uv = WorldScale.textureUvPerUnit(
                WorldScale.BRICK_LENGTH_METERS, WorldScale.STONE_BRICKS_PER_TILE);

        assertEquals(WorldScale.BRICK_LENGTH_METERS,
                featureMeters(uv, WorldScale.STONE_BRICKS_PER_TILE), 0.005f,
                "период текстуры stone должен давать кирпич нужной длины");
        assertEquals(WorldScale.BRICK_HEIGHT_METERS,
                featureMeters(uv, WorldScale.STONE_COURSES_PER_TILE), 0.01f,
                "число рядов в текстуре должно совпадать с высотой кирпича");
    }

    @Test
    void floorAndWoodTexturesTileToTheAgreedFeatureSizes() {
        float floorUv = WorldScale.textureUvPerUnit(
                WorldScale.FLOOR_STONE_METERS, WorldScale.FLOOR_STONES_PER_TILE);
        assertEquals(WorldScale.FLOOR_STONE_METERS,
                featureMeters(floorUv, WorldScale.FLOOR_STONES_PER_TILE), 0.005f,
                "камень пола должен быть крупным, а не галькой");

        float woodUv = WorldScale.textureUvPerUnit(
                WorldScale.PLANK_WIDTH_METERS, WorldScale.WOOD_PLANKS_PER_TILE);
        assertEquals(WorldScale.PLANK_WIDTH_METERS,
                featureMeters(woodUv, WorldScale.WOOD_PLANKS_PER_TILE), 0.005f,
                "доска стола должна быть тесовой, а не щепой");
    }

    @Test
    void lightAndFurnitureAreSizedRelativeToTheGnome() {
        assertTrue(WorldScale.CANDLE_HEIGHT_METERS > 0.20f
                        && WorldScale.CANDLE_HEIGHT_METERS < 0.45f,
                "свеча не может быть короче ладони или выше пояса гнома");
        assertTrue(WorldScale.FLAME_HEIGHT_METERS > 0.05f
                        && WorldScale.FLAME_HEIGHT_METERS < 0.16f,
                "пламя свечи — не факел: " + WorldScale.FLAME_HEIGHT_METERS + " м");
        assertTrue(WorldScale.CANDLE_DIAMETER_METERS > 0.015f
                        && WorldScale.CANDLE_DIAMETER_METERS < 0.06f,
                "толщина свечи подходит для канделябра");
        assertTrue(WorldScale.BANNER_HEIGHT_METERS
                        > WorldScale.GNOME_HEIGHT_METERS * 1.2f
                        && WorldScale.BANNER_HEIGHT_METERS
                        < WorldScale.GNOME_HEIGHT_METERS * 1.8f,
                "знамя — в рост гнома, а не маленькая картина");
        assertTrue(WorldScale.BANNER_WIDTH_METERS / WorldScale.BANNER_HEIGHT_METERS
                > 0.4f && WorldScale.BANNER_WIDTH_METERS / WorldScale.BANNER_HEIGHT_METERS
                < 0.6f, "пропорции полотнища 1:2");
    }

    @Test
    void textureScaleRejectsImpossibleSizes() {
        assertThrows(IllegalArgumentException.class,
                () -> WorldScale.textureUvPerUnit(0f, 8.5f));
        assertThrows(IllegalArgumentException.class,
                () -> WorldScale.textureUvPerUnit(0.3f, 0f));
    }

    /** Сколько метров занимает одна деталь при таком шаге UV. */
    private static float featureMeters(float uvPerUnit, float featuresPerTile) {
        return WorldScale.meters(1f / (uvPerUnit * featuresPerTile));
    }
}
