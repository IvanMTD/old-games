package ru.morgan.oldgames.desktop.gl;

import java.awt.image.BufferedImage;

import org.junit.jupiter.api.Test;

import ru.morgan.oldgames.core.render.FontFace;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Стрелки в подсказке управления: ни Ruslan Display, ни PT Serif не содержат
 * ←↑→↓, поэтому Java2D заменял их на «?». Атлас дорисовывает стрелки сам —
 * тест проверяет, что глиф есть и в его ячейке действительно есть штрих.
 */
class FontAtlasGlyphTest {

    @Test
    void arrowsAreDrawnIntoTheAtlas() {
        FontAtlas.Built built = FontAtlas.build();

        for (char arrow : new char[] {'\u2190', '\u2191', '\u2192', '\u2193'}) {
            FontAtlas.Glyph glyph = built.glyph(arrow, FontFace.BODY);
            assertNotNull(glyph, "в атласе нет стрелки " + arrow);
            assertTrue(ink(built.image(), glyph) > 50,
                    "ячейка стрелки " + arrow + " пустая");
        }
    }

    @Test
    void arrowsResolveForBothFaces() {
        FontAtlas.Built built = FontAtlas.build();

        for (FontFace face : FontFace.values()) {
            assertNotNull(built.glyph('\u2191', face),
                    "стрелка вверх должна находиться и в " + face);
        }
    }

    private static int ink(BufferedImage image, FontAtlas.Glyph glyph) {
        int count = 0;
        for (int y = glyph.y(); y < glyph.y() + glyph.height(); y++) {
            for (int x = glyph.x(); x < glyph.x() + glyph.width(); x++) {
                if ((image.getRGB(x, y) >>> 24) > 16) {
                    count++;
                }
            }
        }
        return count;
    }
}
