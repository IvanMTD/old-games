package ru.morgan.oldgames.desktop.gl;

import java.awt.image.BufferedImage;
import java.lang.reflect.Method;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Эмблема на знамени рисуется программно и должна повторять классический
 * советский знак: остриё серпа над центром, боёк молота вверху слева,
 * перекрещённые рукояти внизу. Тест ловит регрессию к прежней фигуре
 * «буква C с карандашом».
 */
class EmblemTextureTest {

    @Test
    void emblemHasClassicSickleAndHammerLayout() throws Exception {
        BufferedImage image = emblem();

        // Остриё серпа поднято над центром полотнища.
        assertTrue(opaque(image, 110, 0, 145, 20) > 20,
                "над центром должно быть остриё серпа");
        // Боёк молота — плотный блок в верхней левой четверти.
        assertTrue(opaque(image, 30, 48, 130, 128) > 4000,
                "в верхней левой четверти должен быть боёк молота");
        // Дуга серпа проходит по правому краю.
        assertTrue(opaque(image, 190, 60, 245, 160) > 2000,
                "правая кромка — дуга серпа");
        // Рукоять молота уходит вправо-вниз.
        assertTrue(opaque(image, 150, 170, 230, 240) > 2000,
                "рукоять молота должна идти вправо-вниз");
        // Рукоять серпа с утолщением — внизу слева.
        assertTrue(opaque(image, 0, 200, 70, 250) > 1200,
                "внизу слева должна быть рукоять серпа");
        // Перекрещённые рукояти доходят до низа текстуры.
        assertTrue(opaque(image, 0, 240, 256, 256) > 100,
                "перекрещённые рукояти должны доходить до низа");
        // Угол остаётся прозрачным: фон знамени не закрашивается.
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
