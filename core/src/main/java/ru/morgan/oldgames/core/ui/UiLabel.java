package ru.morgan.oldgames.core.ui;

import java.util.ArrayList;
import java.util.List;

import ru.morgan.oldgames.core.render.FontFace;
import ru.morgan.oldgames.core.render.TextAlign;
import ru.morgan.oldgames.core.render.UiRenderer;

/** Текстовая метка с необязательным переносом по словам. */
public final class UiLabel extends UiNode {

    private String text;
    private float size;
    private int color;
    private TextAlign align;
    private float maxWidth;
    private FontFace face = FontFace.BODY;
    private int shadowColor;
    private float shadowShift = 2f;

    public UiLabel(Rect bounds, String text, float size, int color, TextAlign align) {
        super(bounds);
        this.text = text;
        this.size = size;
        this.color = color;
        this.align = align;
    }

    public void setText(String text) {
        this.text = text;
    }

    public void setColor(int color) {
        this.color = color;
    }

    public void setMaxWidth(float maxWidth) {
        this.maxWidth = maxWidth;
    }

    public void setFace(FontFace face) {
        this.face = face;
    }

    /** Тиснение: тёмная копия текста со сдвигом под основной надписью. */
    public void setEmboss(int shadowColor, float shadowShift) {
        this.shadowColor = shadowColor;
        this.shadowShift = shadowShift;
    }

    @Override
    public void render(UiRenderer ui, Theme theme) {
        if (!visible()) {
            return;
        }
        List<String> lines = wrap(ui, text, size, maxWidth, face);
        float lineHeight = ui.lineHeight(size, face);
        float y = bounds().y();
        for (String line : lines) {
            float x = switch (align) {
                case LEFT -> bounds().x();
                case CENTER -> bounds().centerX();
                case RIGHT -> bounds().x() + bounds().width();
            };
            if (shadowColor != 0) {
                ui.text(line, x + shadowShift, y + shadowShift, size, shadowColor, align, face);
            }
            ui.text(line, x, y, size, color, align, face);
            y += lineHeight;
        }
    }

    /** Высота текста с учётом переносов — для ручной раскладки. */
    public float measuredHeight(UiRenderer ui) {
        return wrap(ui, text, size, maxWidth, face).size() * ui.lineHeight(size, face);
    }

    /** Ширина самой длинной строки после переноса. */
    public float measuredWidth(UiRenderer ui) {
        float width = 0f;
        for (String line : wrap(ui, text, size, maxWidth, face)) {
            width = Math.max(width, ui.textWidth(line, size, face));
        }
        return width;
    }

    private static List<String> wrap(UiRenderer ui, String source, float size, float maxWidth,
                                     FontFace face) {
        List<String> lines = new ArrayList<>();
        String safe = source == null ? "" : source;
        if (maxWidth <= 0f) {
            for (String paragraph : safe.split("\n", -1)) {
                lines.add(paragraph);
            }
            return lines;
        }
        for (String paragraph : safe.split("\n", -1)) {
            if (paragraph.isEmpty()) {
                lines.add("");
                continue;
            }
            String[] words = paragraph.split(" ");
            StringBuilder line = new StringBuilder();
            for (String word : words) {
                String candidate = line.isEmpty() ? word : line + " " + word;
                if (!line.isEmpty() && ui.textWidth(candidate, size, face) > maxWidth) {
                    lines.add(line.toString());
                    line = new StringBuilder(word);
                } else {
                    line = new StringBuilder(candidate);
                }
            }
            lines.add(line.toString());
        }
        return lines;
    }
}
