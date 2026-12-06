package ru.morgan.oldgames.desktop.gl;

import java.awt.image.BufferedImage;
import java.lang.reflect.Method;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Эмблема на знамени рисуется программно: тест ловит регрессию, когда путь
 * заливки серпа складывается сам с собой и на полотнище остаётся только молот.
 */
class EmblemTextureTest {

    @Test
    void emblemHasSickleBladeHandleAndHammer() throws Exception {
        BufferedImage image = emblem();

        assertTrue(opaque(image, 0, 0, 128, 128) > 500,
                "верхняя-левая четверть должна содержать дугу серпа");
        assertTrue(opaque(image, 128, 0, 256, 128) > 200,
                "верхняя-правая четверть должна содержать острие и молот");
        assertTrue(opaque(image, 0, 128, 128, 256) > 100,
                "нижняя-левая четверть должна содержать рукоять серпа");
        assertEquals(0, opaque(image, 0, 0, 24, 24),
                "угол текстуры должен оставаться прозрачным");
    }

    private static BufferedImage emblem() throws Exception {
        Method method = Textures.class.getDeclaredMethod("emblemImage");
        method.setAccessible(true);
        return (BufferedImage) method.invoke(null);
    }

    private static int opaque(BufferedImage image, int fromX, int fromY,
                              int toX, int toY) {
        int count = 0;
        for (int y = fromY; y < toY; y++) {
            for (int x = fromX; x < toX; x++) {
                if ((image.getRGB(x, y) >>> 24) > 128) {
                    count++;
                }
            }
        }
        return count;
    }
}
