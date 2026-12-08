package ru.morgan.oldgames.desktop.gl;

import java.awt.image.BufferedImage;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Маска облупившейся штукатурки — процедурная и бесшовная: от неё зависит,
 * сколько кирпича видно на стене и не появляется ли шов на стыке тайла.
 */
class PlasterDamageTest {

    @Test
    void maskTilesWithoutSeam() {
        BufferedImage mask = Textures.damageMask();
        assertEquals(512, mask.getWidth());
        assertEquals(512, mask.getHeight());

        int size = mask.getWidth();
        double seam = 0d;
        double interior = 0d;
        for (int y = 0; y < size; y++) {
            seam += Math.abs(level(mask, 0, y) - level(mask, size - 1, y));
            interior += Math.abs(level(mask, 1, y) - level(mask, 0, y));
        }
        for (int x = 0; x < size; x++) {
            seam += Math.abs(level(mask, x, 0) - level(mask, x, size - 1));
            interior += Math.abs(level(mask, x, 1) - level(mask, x, 0));
        }
        seam /= 2d * size;
        interior /= 2d * size;
        assertTrue(seam < 0.01d,
                "шов тайла заметен: " + seam + " (внутри поля " + interior + ")");
    }

    @Test
    void damageCoversAFewTensOfPercent() {
        BufferedImage mask = Textures.damageMask();
        int size = mask.getWidth();
        int damaged = 0;
        float min = 1f;
        float max = 0f;
        int bevelMin = 255;
        int bevelMax = 0;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                float level = level(mask, x, y);
                min = Math.min(min, level);
                max = Math.max(max, level);
                int argb = mask.getRGB(x, y);
                int bevel = (argb >> 8) & 0xFF;
                bevelMin = Math.min(bevelMin, bevel);
                bevelMax = Math.max(bevelMax, bevel);
                if (level < GlRenderer.DAMAGE_THRESHOLD) {
                    damaged++;
                }
            }
        }
        float share = damaged / (float) (size * size);
        assertTrue(share > 0.15f && share < 0.40f,
                "доля открытого кирпича вне разумного диапазона: " + share);
        assertTrue(max - min > 0.4f,
                "маска почти однородная: " + (max - min));
        assertTrue(bevelMax - bevelMin > 20,
                "фаска кромки не записана в G-канал: " + bevelMin + "…" + bevelMax);
    }

    private static float level(BufferedImage mask, int x, int y) {
        return ((mask.getRGB(x, y) >> 16) & 0xFF) / 255f;
    }
}
