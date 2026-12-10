package ru.morgan.oldgames.desktop.gl;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.FontMetrics;
import java.awt.geom.Path2D;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.awt.RenderingHints;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.logging.Logger;
import java.util.Map;

import ru.morgan.oldgames.core.render.FontFace;

/**
 * Растровый атлас двух шрифтов интерфейса: «летописного» Ruslan Display для
 * заголовков и подписей кнопок и книжного PT Serif для описаний. Оба шрифта —
 * OFL с кириллицей и лежат в {@code assets/fonts}; если файла нет, берётся
 * системный шрифт, чтобы игра всё равно запускалась.
 *
 * <p>Атлас один на оба шрифта (2048²), поэтому переключения текстуры при смене
 * шрифта нет. Недостающий в одном шрифте символ берётся из второго — так «+»
 * и «−» не превращаются в «?». Стрелок ←↑→↓ нет ни в одном из шрифтов, поэтому
 * атлас дорисовывает их сам.</p>
 */
public final class FontAtlas {

    public static final int FONT_SIZE = 48;

    private static final Logger LOG = Logger.getLogger(FontAtlas.class.getName());
    private static final int ATLAS_SIZE = 2048;
    private static final int PADDING = 2;
    private static final int START_X = 8;
    private static final String DISPLAY_FILE = "RuslanDisplay-Regular.ttf";
    private static final String BODY_FILE = "PTSerif-Regular.ttf";
    /** Стрелки, которых нет ни в одном шрифте: рисуем их в атласе сами. */
    private static final int[] ARROWS = {0x2190, 0x2191, 0x2192, 0x2193};
    private static final int ARROW_ADVANCE = 30;
    private static final float ARROW_STROKE = 4.5f;

    private final Built built;
    private final int textureId;

    /** Ячейка глифа в атласе (пиксели 48-кегля) и ширина продвижения. */
    public record Glyph(int x, int y, int width, int height, int advance) {
    }

    /** Набор глифов одного шрифта и его метрики в пикселях атласа. */
    private static final class Face {
        private final Map<Character, Glyph> glyphs = new HashMap<>();
        private final int ascent;
        private final int descent;
        private final int lineHeight;

        private Face(int ascent, int descent, int lineHeight) {
            this.ascent = ascent;
            this.descent = descent;
            this.lineHeight = lineHeight;
        }
    }

    /**
     * Собранный атлас без OpenGL: картинка и глифы. Вынесен отдельно, чтобы
     * раскладку — включая синтезированные стрелки — можно было проверить
     * тестом без графического контекста.
     */
    static final class Built {
        private final BufferedImage image;
        private final Map<FontFace, Face> faces;
        private final float whiteU;
        private final float whiteV;

        private Built(BufferedImage image, Map<FontFace, Face> faces,
                      float whiteU, float whiteV) {
            this.image = image;
            this.faces = faces;
            this.whiteU = whiteU;
            this.whiteV = whiteV;
        }

        BufferedImage image() {
            return image;
        }

        Glyph glyph(char character, FontFace face) {
            return lookup(faces, character, face);
        }
    }

    public FontAtlas() {
        this.built = build();
        this.textureId = GlImages.upload(built.image());
    }

    /** Раскладывает оба шрифта и синтезированные символы в общий атлас. */
    static Built build() {
        BufferedImage image = new BufferedImage(ATLAS_SIZE, ATLAS_SIZE,
                BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        graphics.setColor(Color.WHITE);

        // Белый блок 4×4 в углу — им рисуются прямоугольники UI.
        graphics.fillRect(0, 0, 4, 4);
        float whiteU = 2f / ATLAS_SIZE;
        float whiteV = 2f / ATLAS_SIZE;

        Shelf shelf = new Shelf();
        Map<FontFace, Face> faces = new EnumMap<>(FontFace.class);
        layoutFace(graphics, shelf, faces, FontFace.DISPLAY,
                loadFont(DISPLAY_FILE, Font.BOLD, Font.SERIF));
        layoutFace(graphics, shelf, faces, FontFace.BODY,
                loadFont(BODY_FILE, Font.PLAIN, Font.SERIF));
        layoutArrows(graphics, shelf, faces);
        graphics.dispose();
        return new Built(image, faces, whiteU, whiteV);
    }

    /**
     * Раскладывает глифы шрифта в общий атлас «полками» и запоминает метрики
     * именно этого шрифта: высота строки у уставного и книжного разная.
     */
    private static void layoutFace(Graphics2D graphics, Shelf shelf,
                                   Map<FontFace, Face> faces,
                                   FontFace face, Font font) {
        graphics.setFont(font);
        FontMetrics metrics = graphics.getFontMetrics();
        int ascent = metrics.getAscent();
        int descent = metrics.getDescent();
        int lineHeight = ascent + descent + PADDING * 2;
        Face data = new Face(ascent, descent, lineHeight);

        for (int code : characterSet()) {
            if (!font.canDisplay(code)) {
                continue;
            }
            char character = (char) code;
            int advance = metrics.charWidth(character);
            int width = advance + PADDING * 2;
            if (width > ATLAS_SIZE - START_X) {
                continue;
            }
            if (shelf.x + width > ATLAS_SIZE) {
                shelf.x = START_X;
                shelf.y += shelf.rowHeight + PADDING;
                shelf.rowHeight = 0;
            }
            if (shelf.y + lineHeight > ATLAS_SIZE) {
                throw new IllegalStateException("Атлас шрифта переполнен");
            }
            graphics.drawString(String.valueOf(character), shelf.x + PADDING, shelf.y + ascent);
            data.glyphs.put(character, new Glyph(shelf.x, shelf.y, width, lineHeight, advance));
            shelf.x += width + PADDING;
            shelf.rowHeight = Math.max(shelf.rowHeight, lineHeight);
        }
        faces.put(face, data);
    }

    /**
     * Стрелки ←↑→↓: ни один из двух шрифтов их не содержит, поэтому Java2D
     * рисовал «?». Синтезируем их вектором в книжном кегле и кладём в BODY —
     * недостающая в DISPLAY стрелка найдётся там же фолбэком.
     */
    private static void layoutArrows(Graphics2D graphics, Shelf shelf,
                                     Map<FontFace, Face> faces) {
        Face body = faces.get(FontFace.BODY);
        if (body == null) {
            return;
        }
        for (int code : ARROWS) {
            char arrow = (char) code;
            if (covered(faces, arrow)) {
                continue;
            }
            int width = ARROW_ADVANCE + PADDING * 2;
            int lineHeight = body.lineHeight;
            if (shelf.x + width > ATLAS_SIZE) {
                shelf.x = START_X;
                shelf.y += shelf.rowHeight + PADDING;
                shelf.rowHeight = 0;
            }
            if (shelf.y + lineHeight > ATLAS_SIZE) {
                throw new IllegalStateException("Атлас шрифта переполнен");
            }
            drawArrow(graphics, arrow, shelf.x + width / 2f,
                    shelf.y + body.ascent);
            body.glyphs.put(arrow,
                    new Glyph(shelf.x, shelf.y, width, lineHeight, ARROW_ADVANCE));
            shelf.x += width + PADDING;
            shelf.rowHeight = Math.max(shelf.rowHeight, lineHeight);
        }
    }

    private static boolean covered(Map<FontFace, Face> faces, char character) {
        for (Face face : faces.values()) {
            if (face.glyphs.containsKey(character)) {
                return true;
            }
        }
        return false;
    }

    /** Векторная стрелка в клетке атласа: центр {@code cx}, базовая линия {@code baseline}. */
    private static void drawArrow(Graphics2D graphics, char arrow,
                                  float cx, float baseline) {
        float half = 12f;
        float head = 8f;
        float cy = baseline - 18f;
        Path2D.Float path = new Path2D.Float();
        switch (arrow) {
            case '\u2191' -> {
                path.moveTo(cx, cy + half);
                path.lineTo(cx, cy - half);
                path.moveTo(cx - head, cy - half + head);
                path.lineTo(cx, cy - half);
                path.lineTo(cx + head, cy - half + head);
            }
            case '\u2193' -> {
                path.moveTo(cx, cy - half);
                path.lineTo(cx, cy + half);
                path.moveTo(cx - head, cy + half - head);
                path.lineTo(cx, cy + half);
                path.lineTo(cx + head, cy + half - head);
            }
            case '\u2190' -> {
                path.moveTo(cx + half, cy);
                path.lineTo(cx - half, cy);
                path.moveTo(cx - half + head, cy - head);
                path.lineTo(cx - half, cy);
                path.lineTo(cx - half + head, cy + head);
            }
            case '\u2192' -> {
                path.moveTo(cx - half, cy);
                path.lineTo(cx + half, cy);
                path.moveTo(cx + half - head, cy - head);
                path.lineTo(cx + half, cy);
                path.lineTo(cx + half - head, cy + head);
            }
            default -> {
                return;
            }
        }
        graphics.setColor(Color.WHITE);
        graphics.setStroke(new BasicStroke(ARROW_STROKE, BasicStroke.CAP_ROUND,
                BasicStroke.JOIN_ROUND));
        graphics.draw(path);
    }

    /** Полка упаковки глифов: текущая позиция и высота ряда. */
    private static final class Shelf {
        private int x = START_X;
        private int y;
        private int rowHeight;
    }

    private static Font loadFont(String file, int style, String fallbackFamily) {
        Path path = Assets.resolve("fonts", file);
        if (Files.isRegularFile(path)) {
            try {
                Font font = Font.createFont(Font.TRUETYPE_FONT, path.toFile());
                return font.deriveFont(Font.PLAIN, FONT_SIZE);
            } catch (FontFormatException | IOException ex) {
                LOG.warning("Не удалось загрузить шрифт " + path + ": " + ex.getMessage());
            }
        } else {
            LOG.warning("Нет файла шрифта: " + path);
        }
        LOG.warning("Шрифт " + file + " заменён системным " + fallbackFamily);
        return new Font(fallbackFamily, style, FONT_SIZE);
    }

    private static int[] characterSet() {
        int[] extra = {
                0x00AB, 0x00BB, 0x2014, 0x2013, 0x2026, 0x2116, 0x00D7, 0x00B7, 0x2212,
                0x2191, 0x2193, 0x2190, 0x2192, 0x2022, 0x00B0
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

    /**
     * Глиф выбранного шрифта. Если символа в нём нет, берём его из второго
     * шрифта, иначе — «?».
     */
    static Glyph lookup(Map<FontFace, Face> faces, char character, FontFace face) {
        Face preferred = faces.get(face);
        Glyph glyph = preferred == null ? null : preferred.glyphs.get(character);
        if (glyph != null) {
            return glyph;
        }
        for (FontFace other : FontFace.values()) {
            if (other == face) {
                continue;
            }
            Face fallback = faces.get(other);
            glyph = fallback == null ? null : fallback.glyphs.get(character);
            if (glyph != null) {
                return glyph;
            }
        }
        for (FontFace any : FontFace.values()) {
            Face data = faces.get(any);
            if (data != null) {
                Glyph question = data.glyphs.get('?');
                if (question != null) {
                    return question;
                }
            }
        }
        return null;
    }

    public Glyph glyph(char character, FontFace face) {
        return built.glyph(character, face);
    }

    public float textWidth(String text, float sizeDp, FontFace face) {
        if (text == null || text.isEmpty()) {
            return 0f;
        }
        float scale = sizeDp / FONT_SIZE;
        float width = 0f;
        for (int i = 0; i < text.length(); i++) {
            Glyph glyph = built.glyph(text.charAt(i), face);
            if (glyph != null) {
                width += glyph.advance() * scale;
            }
        }
        return width;
    }

    public float lineHeight(float sizeDp, FontFace face) {
        Face data = built.faces.get(face);
        int height = data == null ? FONT_SIZE : data.lineHeight;
        return height * sizeDp / FONT_SIZE;
    }

    public float ascent(float sizeDp, FontFace face) {
        Face data = built.faces.get(face);
        int ascent = data == null ? FONT_SIZE : data.ascent;
        return ascent * sizeDp / FONT_SIZE;
    }

    public int textureId() {
        return textureId;
    }

    public float whiteU() {
        return built.whiteU;
    }

    public float whiteV() {
        return built.whiteV;
    }

    public int atlasWidth() {
        return ATLAS_SIZE;
    }

    public int atlasHeight() {
        return ATLAS_SIZE;
    }

    public void dispose() {
        org.lwjgl.opengl.GL11.glDeleteTextures(textureId);
    }
}
