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
                if (line.isEmpty()) {
                    appendWord(lines, line, word, ui, size, maxWidth, face);
                    continue;
                }
                String candidate = line + " " + word;
                if (ui.textWidth(candidate, size, face) <= maxWidth) {
                    line.setLength(0);
                    line.append(candidate);
                } else {
                    lines.add(line.toString());
                    line.setLength(0);
                    appendWord(lines, line, word, ui, size, maxWidth, face);
                }
            }
            lines.add(line.toString());
        }
        return lines;
    }

    /**
     * Кладёт слово в текущую строку; если оно не помещается целиком, начинает
     * новую строку, а слишком длинное слово режет по символам, чтобы ни одна
     * строка не вышла за {@code maxWidth}.
     */
    private static void appendWord(List<String> lines, StringBuilder line, String word,
                                   UiRenderer ui, float size, float maxWidth, FontFace face) {
        String remaining = word;
        while (!remaining.isEmpty()) {
            if (line.isEmpty()) {
                if (ui.textWidth(remaining, size, face) <= maxWidth) {
                    line.append(remaining);
                    return;
                }
                int fit = 1;
                while (fit < remaining.length()
                        && ui.textWidth(remaining.substring(0, fit + 1), size, face) <= maxWidth) {
                    fit++;
                }
                lines.add(remaining.substring(0, fit));
                remaining = remaining.substring(fit);
            } else {
                String candidate = line + " " + remaining;
                if (ui.textWidth(candidate, size, face) <= maxWidth) {
                    line.setLength(0);
                    line.append(candidate);
                    return;
                }
                lines.add(line.toString());
                line.setLength(0);
            }
        }
    }
}
