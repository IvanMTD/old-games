package ru.morgan.oldgames.desktop.gl;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.awt.RenderingHints;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;

import org.lwjgl.system.MemoryUtil;

import static org.lwjgl.opengl.GL11.GL_LINEAR;
import static org.lwjgl.opengl.GL11.GL_RGBA;
import static org.lwjgl.opengl.GL11.GL_RGBA8;
import static org.lwjgl.opengl.GL11.GL_TEXTURE_2D;
import static org.lwjgl.opengl.GL11.GL_TEXTURE_MAG_FILTER;
import static org.lwjgl.opengl.GL11.GL_TEXTURE_MIN_FILTER;
import static org.lwjgl.opengl.GL11.GL_TEXTURE_WRAP_S;
import static org.lwjgl.opengl.GL11.GL_TEXTURE_WRAP_T;
import static org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE;
import static org.lwjgl.opengl.GL11.glBindTexture;
import static org.lwjgl.opengl.GL11.glGenTextures;
import static org.lwjgl.opengl.GL11.glTexImage2D;
import static org.lwjgl.opengl.GL11.glTexParameteri;
import static org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE;

/**
 * Растровый атлас шрифта (48 px, кириллица + латиница + типографика) строится
 * системным шрифтом через Java2D при старте. SDF-атлас — следующий шаг вместе с
 * паками ассетов; для M1 растр дешевле и не требует внешних файлов.
 */
public final class FontAtlas {

    public static final int FONT_SIZE = 48;

    private static final int ATLAS_WIDTH = 1024;
    private static final int ATLAS_HEIGHT = 1024;
    private static final int PADDING = 2;
    private static final int START_X = 8;

    private final Map<Integer, Glyph> glyphs = new HashMap<>();
    private final int textureId;
    private final int ascent;
    private final int descent;
    private final float whiteU;
    private final float whiteV;

    /** Ячейка глифа в атласе (пиксели 48-кегля) и ширина продвижения. */
    public record Glyph(int x, int y, int width, int height, int advance) {
    }

    public FontAtlas() {
        Font font = new Font(Font.SANS_SERIF, Font.PLAIN, FONT_SIZE);
        BufferedImage image = new BufferedImage(ATLAS_WIDTH, ATLAS_HEIGHT,
                BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        graphics.setFont(font);
        graphics.setColor(Color.WHITE);
        FontMetrics metrics = graphics.getFontMetrics();
        this.ascent = metrics.getAscent();
        this.descent = metrics.getDescent();
        int lineHeight = ascent + descent + PADDING * 2;

        // Белый блок 4×4 в углу — им рисуются прямоугольники UI.
        graphics.fillRect(0, 0, 4, 4);
        this.whiteU = 2f / ATLAS_WIDTH;
        this.whiteV = 2f / ATLAS_HEIGHT;

        int shelfX = START_X;
        int shelfY = 0;
        int rowHeight = 0;
        for (int code : characterSet()) {
            if (!font.canDisplay(code)) {
                continue;
            }
            char character = (char) code;
            int advance = metrics.charWidth(character);
            int width = advance + PADDING * 2;
            if (width > ATLAS_WIDTH - START_X) {
                continue;
            }
            if (shelfX + width > ATLAS_WIDTH) {
                shelfX = START_X;
                shelfY += rowHeight + PADDING;
                rowHeight = 0;
            }
            if (shelfY + lineHeight > ATLAS_HEIGHT) {
                throw new IllegalStateException("Атлас шрифта переполнен");
            }
            graphics.drawString(String.valueOf(character), shelfX + PADDING, shelfY + ascent);
            glyphs.put(code, new Glyph(shelfX, shelfY, width, lineHeight, advance));
            shelfX += width + PADDING;
            rowHeight = Math.max(rowHeight, lineHeight);
        }
        graphics.dispose();

        this.textureId = upload(image);
    }

    private static int[] characterSet() {
        int[] extra = {
                0x00AB, 0x00BB, 0x2014, 0x2026, 0x2116, 0x00D7, 0x00B7, 0x2212,
                0x2191, 0x2193, 0x2190, 0x2192, 0x2022
        };
        int[] codes = new int[(126 - 32 + 1) + (0x0500 - 0x0400) + extra.length];
        int index = 0;
        for (int code = 32; code <= 126; code++) {
            codes[index++] = code;
        }
        for (int code = 0x0400; code < 0x0500; code++) {
            codes[index++] = code;
        }
        for (int code : extra) {
            codes[index++] = code;
        }
        return codes;
    }

    private static int upload(BufferedImage image) {
        int[] pixels = new int[ATLAS_WIDTH * ATLAS_HEIGHT];
        image.getRGB(0, 0, ATLAS_WIDTH, ATLAS_HEIGHT, pixels, 0, ATLAS_WIDTH);
        ByteBuffer buffer = MemoryUtil.memAlloc(ATLAS_WIDTH * ATLAS_HEIGHT * 4);
        try {
            for (int pixel : pixels) {
                buffer.put((byte) 0xFF);
                buffer.put((byte) 0xFF);
                buffer.put((byte) 0xFF);
                buffer.put((byte) ((pixel >>> 24) & 0xFF));
            }
            buffer.flip();
            int texture = glGenTextures();
            glBindTexture(GL_TEXTURE_2D, texture);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, ATLAS_WIDTH, ATLAS_HEIGHT, 0,
                    GL_RGBA, GL_UNSIGNED_BYTE, buffer);
            glBindTexture(GL_TEXTURE_2D, 0);
            return texture;
        } finally {
            MemoryUtil.memFree(buffer);
        }
    }

    public Glyph glyph(char character) {
        Glyph glyph = glyphs.get((int) character);
        if (glyph == null) {
            glyph = glyphs.get((int) '?');
        }
        return glyph;
    }

    public float textWidth(String text, float sizeDp) {
        if (text == null || text.isEmpty()) {
            return 0f;
        }
        float scale = sizeDp / FONT_SIZE;
        float width = 0f;
        for (int i = 0; i < text.length(); i++) {
            Glyph glyph = glyph(text.charAt(i));
            if (glyph != null) {
                width += glyph.advance() * scale;
            }
        }
        return width;
    }

    public float lineHeight(float sizeDp) {
        return (ascent + descent + PADDING * 2) * sizeDp / FONT_SIZE;
    }

    public float ascent(float sizeDp) {
        return ascent * sizeDp / FONT_SIZE;
    }

    public int textureId() {
        return textureId;
    }

    public float whiteU() {
        return whiteU;
    }

    public float whiteV() {
        return whiteV;
    }

    public int atlasWidth() {
        return ATLAS_WIDTH;
    }

    public int atlasHeight() {
        return ATLAS_HEIGHT;
    }

    public void dispose() {
        org.lwjgl.opengl.GL11.glDeleteTextures(textureId);
    }
}
