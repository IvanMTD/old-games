package ru.morgan.oldgames.core.ui;

import ru.morgan.oldgames.core.render.TextAlign;
import ru.morgan.oldgames.core.render.UiRenderer;

/**
 * Кнопка-«табличка»: normal / hover / pressed / disabled, фокус с клавиатуры.
 * Подпись всегда рисуется одним кеглем: если она не помещается, раскладка
 * расширяет кнопку, а не уменьшает текст.
 */
public final class UiButton extends UiNode {

    /** Стандартный кегль подписи; одинаков для русского и английского. */
    public static final float DEFAULT_TEXT_SIZE = 26f;
    /** Боковой отступ подписи от краёв кнопки. */
    public static final float SIDE_PADDING = 14f;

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
    private float textSize = DEFAULT_TEXT_SIZE;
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

    /** Минимальная ширина, при которой подпись помещается без уменьшения кегля. */
    public float preferredWidth(UiRenderer ui) {
        return preferredWidth(ui, label, textSize);
    }

    /** Ширина подписи с боковыми полями — общая мера для группы кнопок. */
    public static float preferredWidth(UiRenderer ui, String label, float textSize) {
        return ui.textWidth(label, textSize) + SIDE_PADDING * 2f;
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
        float textY = rect.y() + (rect.height() - ui.lineHeight(textSize)) / 2f;
        ui.text(label, rect.centerX(), textY, textSize, textColor, TextAlign.CENTER);
    }
}
