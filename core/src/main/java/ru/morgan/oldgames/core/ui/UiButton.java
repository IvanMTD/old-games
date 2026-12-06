package ru.morgan.oldgames.core.ui;

import ru.morgan.oldgames.core.render.TextAlign;
import ru.morgan.oldgames.core.render.UiRenderer;

/** Кнопка-«табличка»: normal / hover / pressed / disabled, фокус с клавиатуры. */
public final class UiButton extends UiNode {

    private static final float MIN_TEXT_SIZE = 14f;
    private static final float SIDE_PADDING = 14f;

    public enum Style {
        PRIMARY,
        SECONDARY,
        DANGER,
        QUIET
    }

    private final String label;
    private final Runnable action;
    private final Style style;
    private boolean enabled = true;
    private float textSize = 26f;
    private boolean hover;

    public UiButton(Rect bounds, String label, Style style, Runnable action) {
        super(bounds);
        this.label = label;
        this.style = style;
        this.action = action;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean enabled() {
        return enabled;
    }

    public void setTextSize(float textSize) {
        this.textSize = textSize;
    }

    @Override
    public boolean focusable() {
        return enabled && visible();
    }

    @Override
    public void update(UiInput input) {
        if (!visible() || !enabled) {
            hover = false;
            return;
        }
        hover = bounds().contains(input.pointerX(), input.pointerY());
        boolean mouseActivation = hover && input.click();
        boolean keyboardActivation = focused() && input.confirm();
        if (mouseActivation || keyboardActivation) {
            action.run();
        }
    }

    @Override
    public void render(UiRenderer ui, Theme theme) {
        if (!visible()) {
            return;
        }
        int fill;
        int border;
        int textColor;
        if (!enabled) {
            fill = theme.buttonDisabled();
            border = theme.stone();
            textColor = theme.textSecondary();
        } else if (style == Style.PRIMARY) {
            fill = hover ? theme.buttonHover() : theme.buttonFill();
            border = theme.gold();
            textColor = theme.textPrimary();
        } else if (style == Style.DANGER) {
            fill = hover ? theme.red() : theme.woodDark();
            border = hover ? theme.torch() : theme.red();
            textColor = theme.textPrimary();
        } else if (style == Style.QUIET) {
            fill = hover ? theme.buttonHover() : theme.panelFill();
            border = hover ? theme.gold() : theme.stone();
            textColor = theme.textSecondary();
        } else {
            fill = hover ? theme.buttonHover() : theme.buttonFill();
            border = hover ? theme.gold() : theme.panelBorder();
            textColor = theme.textPrimary();
        }

        Rect rect = bounds();
        ui.rect(rect.x(), rect.y(), rect.width(), rect.height(), fill);
        ui.rectOutline(rect.x(), rect.y(), rect.width(), rect.height(), 2f, border);
        if (focused()) {
            ui.rectOutline(rect.x() - 3f, rect.y() - 3f, rect.width() + 6f, rect.height() + 6f,
                    2f, theme.focusRing());
        }
        float textSize = fitSize(ui, label, this.textSize, rect.width());
        String text = fitLabel(ui, label, textSize, rect.width() - SIDE_PADDING * 2f);
        float textY = rect.y() + (rect.height() - ui.lineHeight(textSize)) / 2f;
        ui.text(text, rect.centerX(), textY, textSize, textColor, TextAlign.CENTER);
    }

    /** Уменьшает кегль, пока подпись не помещается в кнопку с боковыми полями. */
    private static float fitSize(UiRenderer ui, String text, float requested, float width) {
        if (text == null || text.isEmpty()) {
            return requested;
        }
        float available = Math.max(1f, width - SIDE_PADDING * 2f);
        float measured = ui.textWidth(text, requested);
        if (measured <= available || measured <= 0f) {
            return requested;
        }
        float scaled = requested * available / measured * 0.98f;
        return Math.max(Math.min(MIN_TEXT_SIZE, requested), Math.min(requested, scaled));
    }

    /** Если даже минимальный кегль не влез, обрезает подпись многоточием. */
    private static String fitLabel(UiRenderer ui, String text, float size, float available) {
        if (text == null || text.isEmpty() || ui.textWidth(text, size) <= available) {
            return text;
        }
        String ellipsis = "…";
        float ellipsisWidth = ui.textWidth(ellipsis, size);
        int end = text.length();
        while (end > 0 && ui.textWidth(text.substring(0, end), size)
                > available - ellipsisWidth) {
            end--;
        }
        if (end <= 0) {
            return ellipsis;
        }
        return text.substring(0, end).stripTrailing() + ellipsis;
    }
}
