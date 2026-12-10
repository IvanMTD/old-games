package ru.morgan.oldgames.desktop.gl;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.EnumMap;
import java.util.Map;

import org.lwjgl.opengl.GL11;

import ru.morgan.oldgames.core.render.UiSurface;

/**
 * Художественные 9-slice-поверхности интерфейса: тёмное дерево, бронзовая
 * окантовка, клёпки по углам, пергаментные панели. Рисуются один раз при старте
 * Java2D в атлас 3×3 и дальше растягиваются как 9-slice без внешних картинок,
 * поэтому стиль не зависит от наличия файлов и одинаков на всех экранах.
 */
final class UiStyle implements AutoCloseable {

    /** Размер ячейки атласа: запас для сглаженных углов и клёпок. */
    private static final int CELL = 192;
    /** Угол 9-slice в пикселях ячейки. */
    private static final int CORNER = 48;
    /** Доля ячейки, приходящаяся на угол 9-slice. */
    static final float CORNER_FRACTION = CORNER / (float) CELL;
    /** В атласе ровно 3×3 ячейки — по числу поверхностей. */
    private static final int COLUMNS = 3;

    /** Область поверхности в атласе (UV в долях текстуры). */
    record Region(float u0, float v0, float u1, float v1) {
    }

    /** Поверхность, её область и размер угла в dp при отрисовке. */
    private record Slice(Region region, float cornerDp) {
    }

    private final int textureId;
    private final int atlasWidth;
    private final int atlasHeight;
    private final Map<UiSurface, Slice> slices = new EnumMap<>(UiSurface.class);

    UiStyle() {
        UiSurface[] surfaces = UiSurface.values();
        int rows = (surfaces.length + COLUMNS - 1) / COLUMNS;
        atlasWidth = COLUMNS * CELL;
        atlasHeight = rows * CELL;
        BufferedImage image = new BufferedImage(atlasWidth, atlasHeight,
                BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL,
                RenderingHints.VALUE_STROKE_PURE);
        for (int index = 0; index < surfaces.length; index++) {
            UiSurface surface = surfaces[index];
            int column = index % COLUMNS;
            int row = index / COLUMNS;
            int x = column * CELL;
            int y = row * CELL;
            draw(graphics, surface, x, y);
            float u0 = x / (float) atlasWidth;
            float v0 = y / (float) atlasHeight;
            float u1 = (x + CELL) / (float) atlasWidth;
            float v1 = (y + CELL) / (float) atlasHeight;
            slices.put(surface, new Slice(new Region(u0, v0, u1, v1), cornerDp(surface)));
        }
        graphics.dispose();
        textureId = GlImages.upload(image);
    }

    int textureId() {
        return textureId;
    }

    Region region(UiSurface surface) {
        Slice slice = slices.get(surface);
        return slice == null ? null : slice.region();
    }

    /** Угол 9-slice в dp: у мелких кнопок он меньше, иначе края наезжают друг на друга. */
    float cornerDp(UiSurface surface) {
        return switch (surface) {
            case PANEL -> 20f;
            case QUIET, QUIET_HOVER -> 12f;
            case FOCUS -> 20f;
            default -> 18f;
        };
    }

    private static void draw(Graphics2D graphics, UiSurface surface, int x, int y) {
        switch (surface) {
            case PANEL -> panel(graphics, x, y);
            case BUTTON -> button(graphics, x, y, new Color(0x3E2A17), new Color(0x1B1108),
                    new Color(0x8A6A2F), true, true);
            case BUTTON_HOVER -> button(graphics, x, y, new Color(0x51391F),
                    new Color(0x25170B), new Color(0xE0C35A), true, true);
            case QUIET -> button(graphics, x, y, new Color(0x2A1C10), new Color(0x150E08),
                    new Color(0x6E5530), false, false);
            case QUIET_HOVER -> button(graphics, x, y, new Color(0x3B2816),
                    new Color(0x20140A), new Color(0xB08A3C), false, true);
            case DANGER -> button(graphics, x, y, new Color(0x4A1B14), new Color(0x250C08),
                    new Color(0x9E4434), true, true);
            case DANGER_HOVER -> button(graphics, x, y, new Color(0x68261A),
                    new Color(0x340F09), new Color(0xE7614C), true, true);
            case DISABLED -> button(graphics, x, y, new Color(0x2B2723), new Color(0x1A1714),
                    new Color(0x5B554D), false, false);
            case FOCUS -> focus(graphics, x, y);
        }
    }

    /**
     * Плитка кнопки. Рамка двойная: тёмный внешний кант и бронзовый/золотой
     * внутренний, сверху — блик, снизу — фаска. Клёпки только у крупных кнопок.
     */
    private static void button(Graphics2D graphics, int x, int y, Color top, Color bottom,
                               Color trim, boolean rivets, boolean hovered) {
        float radius = 30f;
        Shape plate = new RoundRectangle2D.Float(x + 4, y + 4, CELL - 8, CELL - 8, radius, radius);
        graphics.setPaint(new GradientPaint(x, y, top, x, y + CELL, bottom));
        graphics.fill(plate);
        graphics.setPaint(null);
        graphics.setColor(new Color(0x120B05));
        graphics.setStroke(new BasicStroke(7f));
        graphics.draw(new RoundRectangle2D.Float(x + 6, y + 6, CELL - 12, CELL - 12,
                radius - 2, radius - 2));
        graphics.setColor(trim);
        graphics.setStroke(new BasicStroke(hovered ? 4f : 3f));
        graphics.draw(new RoundRectangle2D.Float(x + 12, y + 12, CELL - 24, CELL - 24,
                radius - 8, radius - 8));
        graphics.setColor(hovered ? new Color(0xFFF2C4) : new Color(0xE5C46B));
        graphics.setStroke(new BasicStroke(2f));
        graphics.drawLine(x + 30, y + 14, x + CELL - 30, y + 14);
        graphics.setColor(new Color(0x070402));
        graphics.setStroke(new BasicStroke(2f));
        graphics.drawLine(x + 30, y + CELL - 15, x + CELL - 30, y + CELL - 15);
        if (rivets) {
            for (int rx : new int[] {x + 24, x + CELL - 24}) {
                for (int ry : new int[] {y + 24, y + CELL - 24}) {
                    graphics.setColor(new Color(0x120B05));
                    graphics.fill(new Ellipse2D.Float(rx - 7f, ry - 6f, 14f, 14f));
                    graphics.setColor(trim);
                    graphics.fill(new Ellipse2D.Float(rx - 5.5f, ry - 5.5f, 11f, 11f));
                    graphics.setColor(new Color(0xF7E7A8));
                    graphics.fill(new Ellipse2D.Float(rx - 2.5f, ry - 3.5f, 4.5f, 4.5f));
                }
            }
        }
    }

    /** Панель: тёмная кожа с бронзовой окантовкой и металлическими уголками. */
    private static void panel(Graphics2D graphics, int x, int y) {
        Shape rect = new RoundRectangle2D.Float(x + 4, y + 4, CELL - 8, CELL - 8, 24f, 24f);
        // Полупрозрачная кожа: зал угадывается, но текст и таблицы не спорят с фоном.
        graphics.setPaint(new GradientPaint(x, y, new Color(0xF22A2118, true),
                x, y + CELL, new Color(0xE8161009, true)));
        graphics.fill(rect);
        graphics.setPaint(null);
        graphics.setColor(new Color(0x0D0805));
        graphics.setStroke(new BasicStroke(6f));
        graphics.draw(new RoundRectangle2D.Float(x + 6, y + 6, CELL - 12, CELL - 12, 22f, 22f));
        graphics.setColor(new Color(0x8A6A2F));
        graphics.setStroke(new BasicStroke(3f));
        graphics.draw(new RoundRectangle2D.Float(x + 12, y + 12, CELL - 24, CELL - 24, 18f, 18f));
        graphics.setColor(new Color(0x3A2414));
        graphics.setStroke(new BasicStroke(2f));
        graphics.draw(new RoundRectangle2D.Float(x + 20, y + 20, CELL - 40, CELL - 40, 14f, 14f));
        // Металлические уголки: L-образные накладки.
        int arm = 40;
        int inset = 16;
        graphics.setColor(new Color(0xC9A227));
        graphics.setStroke(new BasicStroke(4f));
        for (int sx : new int[] {x + inset, x + CELL - inset}) {
            for (int sy : new int[] {y + inset, y + CELL - inset}) {
                int dx = sx < x + CELL / 2 ? 1 : -1;
                int dy = sy < y + CELL / 2 ? 1 : -1;
                graphics.drawLine(sx, sy, sx + dx * arm, sy);
                graphics.drawLine(sx, sy, sx, sy + dy * arm);
            }
        }
    }

    /** Рамка фокуса: мягкое золотое свечение по краю, центр прозрачный. */
    private static void focus(Graphics2D graphics, int x, int y) {
        graphics.setColor(new Color(0xE0C35A));
        graphics.setStroke(new BasicStroke(2f));
        graphics.draw(new RoundRectangle2D.Float(x + 14, y + 14, CELL - 28, CELL - 28,
                26f, 26f));
        for (int i = 0; i < 4; i++) {
            graphics.setColor(new Color(224, 195, 90, 40 - i * 9));
            graphics.setStroke(new BasicStroke(3f + i * 3f));
            graphics.draw(new RoundRectangle2D.Float(x + 14, y + 14, CELL - 28, CELL - 28,
                    26f, 26f));
        }
    }

    @Override
    public void close() {
        GL11.glDeleteTextures(textureId);
    }
}
