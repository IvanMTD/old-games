package ru.morgan.oldgames.desktop.gl;

import org.junit.jupiter.api.Test;

import ru.morgan.oldgames.core.render.Material;
import ru.morgan.oldgames.core.render.WorldScale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Рендерер обязан брать период текстуры из конвенции мира, а не из прежних
 * вкусовых чисел: иначе кирпич на стене снова станет крошкой и гном будет
 * выглядеть великаном.
 */
class TextureScaleTest {

    @Test
    void stoneTilesToTheAgreedBrick() {
        float scale = GlRenderer.textureScale(Material.STONE);
        assertTrue(scale > 0f, "у камня должен быть ненулевой шаг UV");
        assertEquals(WorldScale.BRICK_LENGTH_METERS,
                featureMeters(scale, WorldScale.STONE_BRICKS_PER_TILE), 0.005f);
        assertEquals(WorldScale.BRICK_HEIGHT_METERS,
                featureMeters(scale, WorldScale.STONE_COURSES_PER_TILE), 0.01f);
        assertEquals(scale, GlRenderer.textureScale(Material.STONE_DARK), 1e-6f,
                "тёмный камень — та же кладка, только темнее");
    }

    @Test
    void floorTilesToTheAgreedStone() {
        float scale = GlRenderer.textureScale(Material.FLOOR);
        assertEquals(WorldScale.FLOOR_STONE_METERS,
                featureMeters(scale, WorldScale.FLOOR_STONES_PER_TILE), 0.005f);
    }

    @Test
    void woodTilesToTheAgreedPlank() {
        float scale = GlRenderer.textureScale(Material.WOOD);
        assertEquals(WorldScale.PLANK_WIDTH_METERS,
                featureMeters(scale, WorldScale.WOOD_PLANKS_PER_TILE), 0.005f);
        assertEquals(scale, GlRenderer.textureScale(Material.WOOD_DARK), 1e-6f,
                "тёмное дерево — те же доски, только темнее");
    }

    @Test
    void plasterExposesTheSameBrickAsStone() {
        // Обнажившийся под штукатуркой кирпич обязан совпадать с кладкой стен.
        assertEquals(GlRenderer.textureScale(Material.STONE),
                GlRenderer.textureScale(Material.PLASTER), 1e-6f);
    }

    @Test
    void smoothMaterialHasNoTexturePeriod() {
        assertEquals(0f, GlRenderer.textureScale(Material.NONE), 1e-6f);
    }

    private static float featureMeters(float uvPerUnit, float featuresPerTile) {
        return WorldScale.meters(1f / (uvPerUnit * featuresPerTile));
    }
}
