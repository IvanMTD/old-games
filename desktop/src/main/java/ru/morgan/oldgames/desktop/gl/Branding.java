package ru.morgan.oldgames.desktop.gl;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.MultipleGradientPaint;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Point2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;
import java.util.logging.Logger;

import javax.imageio.ImageIO;

import org.lwjgl.opengl.GL11;

import ru.morgan.oldgames.core.render.UiArt;

/**
 * Брендинг интерфейса: логотип игры и значки из набора оператора.
 *
 * <p>Исходники лежат в {@code assets/branding}: полотно значков 10×11 и логотип
 * 485×487. Значки вырезаются из полотна и запекаются в медальоны (бронзовое
 * кольцо, тёмная эмаль, золотой кант) одним атласом при старте — так они
 * выглядят частью интерфейса, а не наклейками с чёрным фоном. Логотип получает
 * мягкую тень и скруглённые углы и рисуется как готовый знак.</p>
 */
final class Branding implements AutoCloseable {

    private static final Logger LOG = Logger.getLogger(Branding.class.getName());
    private static final int ICON_CELL = 128;
    private static final int ICON_COLUMNS = 6;
    private static final int LOGO_SIZE = 512;
    private static final int LOGO_PADDING = 28;
    private static final int ICON_GRID_COLUMNS = 10;
    private static final int ICON_GRID_ROWS = 11;

    record Region(float u0, float v0, float u1, float v1) {
    }

    private final int iconTexture;
    private final int logoTexture;
    private final Map<UiArt, Region> icons = new EnumMap<>(UiArt.class);

    Branding() {
        BufferedImage sheet = load(Assets.resolve("branding", "icons.png"));
        BufferedImage logo = load(Assets.resolve("branding", "logo.png"));
        iconTexture = sheet == null ? 0 : bakeIcons(sheet);
        logoTexture = logo == null ? 0 : bakeLogo(logo);
    }

    private static BufferedImage load(Path path) {
        if (!Files.isRegularFile(path)) {
            LOG.warning("Нет файла брендинга: " + path);
            return null;
        }
        try {
            return ImageIO.read(path.toFile());
        } catch (IOException ex) {
            LOG.warning("Не удалось прочитать " + path + ": " + ex.getMessage());
            return null;
        }
    }

    private int bakeIcons(BufferedImage sheet) {
        UiArt[] arts = UiArt.values();
        int rows = (arts.length + ICON_COLUMNS - 1) / ICON_COLUMNS;
        int width = ICON_COLUMNS * ICON_CELL;
        int height = rows * ICON_CELL;
        BufferedImage atlas = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = atlas.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        int slot = 0;
        for (UiArt art : arts) {
            if (art == UiArt.LOGO) {
                continue;
            }
            int column = slot % ICON_COLUMNS;
            int row = slot / ICON_COLUMNS;
            int cellX = column * ICON_CELL;
            int cellY = row * ICON_CELL;
            drawMedallion(graphics, sheet, art, cellX, cellY);
            float u0 = cellX / (float) width;
            float v0 = cellY / (float) height;
            float u1 = (cellX + ICON_CELL) / (float) width;
            float v1 = (cellY + ICON_CELL) / (float) height;
            icons.put(art, new Region(u0, v0, u1, v1));
            slot++;
        }
        graphics.dispose();
        return GlImages.upload(atlas);
    }

    private static void drawMedallion(Graphics2D graphics, BufferedImage sheet, UiArt art,
                                      int cellX, int cellY) {
        int[] cell = iconCell(art);
        float centerWidth = sheet.getWidth() / (float) ICON_GRID_COLUMNS;
        float centerHeight = sheet.getHeight() / (float) ICON_GRID_ROWS;
        int side = (int) Math.min(centerWidth, centerHeight);
        int sx = (int) (cell[0] * centerWidth + (centerWidth - side) / 2f);
        int sy = (int) (cell[1] * centerHeight + (centerHeight - side) / 2f);

        float cx = cellX + ICON_CELL / 2f;
        float cy = cellY + ICON_CELL / 2f;
        float outer = ICON_CELL * 0.47f;
        float inner = ICON_CELL * 0.40f;

        Graphics2D g = graphics;
        g.setColor(new Color(0, 0, 0, 110));
        g.fill(new Ellipse2D.Float(cx - outer, cy - outer + 3f, outer * 2, outer * 2));
        RadialGradientPaint bronze = new RadialGradientPaint(
                new Point2D.Float(cx, cy - outer * 0.4f), outer,
                new float[] {0f, 1f},
                new Color[] {new Color(0x9A7440), new Color(0x2E1E0F)},
                MultipleGradientPaint.CycleMethod.NO_CYCLE);
        g.setPaint(bronze);
        g.fill(new Ellipse2D.Float(cx - outer, cy - outer, outer * 2, outer * 2));
        g.setPaint(null);
        g.setColor(new Color(0x120B05));
        g.setStroke(new BasicStroke(3f));
        g.draw(new Ellipse2D.Float(cx - outer + 1, cy - outer + 1, outer * 2 - 2, outer * 2 - 2));
        g.setColor(new Color(0x0A0704));
        g.fill(new Ellipse2D.Float(cx - inner, cy - inner, inner * 2, inner * 2));

        Shape clip = new Ellipse2D.Float(cx - inner, cy - inner, inner * 2, inner * 2);
        Shape oldClip = g.getClip();
        g.clip(clip);
        int iconSize = (int) (ICON_CELL * 0.84f);
        int iconX = (int) (cx - iconSize / 2f);
        int iconY = (int) (cy - iconSize / 2f);
        g.drawImage(sheet, iconX, iconY, iconX + iconSize, iconY + iconSize,
                sx, sy, sx + side, sy + side, null);
        g.setClip(oldClip);
        g.setColor(new Color(0xC9A227));
        g.setStroke(new BasicStroke(2f));
        g.draw(new Ellipse2D.Float(cx - inner, cy - inner, inner * 2, inner * 2));
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.25f));
        g.setColor(Color.WHITE);
        g.setStroke(new BasicStroke(ICON_CELL * 0.05f));
        g.draw(new Ellipse2D.Float(cx - inner + 4, cy - inner + 4, inner * 2 - 8, inner * 2 - 8));
        g.setComposite(AlphaComposite.SrcOver);
    }

    /** Ячейка значка в полотне 10×11: {столбец, строка}. */
    private static int[] iconCell(UiArt art) {
        return switch (art) {
            case HOME -> new int[] {0, 0};
            case GEAR -> new int[] {1, 0};
            case BOOK -> new int[] {7, 0};
            case QUILL -> new int[] {8, 0};
            case SCROLL -> new int[] {6, 0};
            case CROWN -> new int[] {2, 1};
            case TROPHY -> new int[] {3, 1};
            case SHIELD -> new int[] {8, 1};
            case SWORDS -> new int[] {9, 1};
            case BACK -> new int[] {0, 10};
            case PLAY -> new int[] {5, 9};
            case PAUSE -> new int[] {6, 9};
            case REFRESH -> new int[] {4, 9};
            case SKULL -> new int[] {8, 8};
            case CHECK -> new int[] {3, 9};
            case CROSS -> new int[] {2, 9};
            case EXIT -> new int[] {9, 9};
            case LOGO -> new int[] {0, 0};
        };
    }

    private static int bakeLogo(BufferedImage logo) {
        int size = LOGO_SIZE;
        int total = size + LOGO_PADDING * 2;
        BufferedImage image = new BufferedImage(total, total, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        float radius = 34f;
        for (int i = 8; i >= 1; i--) {
            g.setColor(new Color(0, 0, 0, 10));
            g.fill(new RoundRectangle2D.Float(LOGO_PADDING - i, LOGO_PADDING - i + 5f,
                    size + i * 2, size + i * 2, radius + i * 2, radius + i * 2));
        }
        Shape card = new RoundRectangle2D.Float(LOGO_PADDING, LOGO_PADDING, size, size,
                radius, radius);
        Shape oldClip = g.getClip();
        g.clip(card);
        g.drawImage(logo, LOGO_PADDING, LOGO_PADDING, size, size, null);
        g.setClip(oldClip);
        g.setColor(new Color(0x1A1008));
        g.setStroke(new BasicStroke(3f));
        g.draw(card);
        g.setColor(new Color(0xC9A227));
        g.setStroke(new BasicStroke(1.5f));
        g.draw(new RoundRectangle2D.Float(LOGO_PADDING + 3, LOGO_PADDING + 3,
                size - 6, size - 6, radius - 4, radius - 4));
        g.dispose();
        return GlImages.upload(image);
    }

    int iconTextureId() {
        return iconTexture;
    }

    int logoTextureId() {
        return logoTexture;
    }

    Region region(UiArt art) {
        return icons.get(art);
    }

    @Override
    public void close() {
        if (iconTexture != 0) {
            GL11.glDeleteTextures(iconTexture);
        }
        if (logoTexture != 0) {
            GL11.glDeleteTextures(logoTexture);
        }
    }
}
