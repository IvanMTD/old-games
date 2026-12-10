package ru.morgan.oldgames.core.ui;

import ru.morgan.oldgames.core.render.FontFace;
import ru.morgan.oldgames.core.render.TextAlign;
import ru.morgan.oldgames.core.render.UiArt;
import ru.morgan.oldgames.core.render.UiRenderer;
import ru.morgan.oldgames.core.render.UiSurface;

/**
 * Кнопка-«табличка»: normal / hover / disabled, фокус с клавиатуры, значок
 * в медальоне слева. Подпись всегда рисуется одним кеглем ({@link #DEFAULT_TEXT_SIZE}):
 * если она не помещается, раскладка расширяет кнопку, а не уменьшает текст.
 */
public final class UiButton extends UiNode {

    /** Стандартный кегль подписи; одинаков для всех кнопок интерфейса. */
    public static final float DEFAULT_TEXT_SIZE = 27f;
    /** Боковой отступ подписи от краёв кнопки. */
    public static final float SIDE_PADDING = 18f;
    /** Размер медальона со значком в кнопке. */
    public static final float ICON_SIZE = 40f;
    /** Место, которое значок занимает по ширине вместе с отступами. */
    public static final float ICON_SPACE = ICON_SIZE + 14f;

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
    private UiArt icon;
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

    /** Значок в медальоне слева от подписи; {@code null} — кнопка без значка. */
    public void setIcon(UiArt icon) {
        this.icon = icon;
    }

    /** Минимальная ширина, при которой подпись и значок помещаются без уменьшения кегля. */
    public float preferredWidth(UiRenderer ui) {
        return preferredWidth(ui, label, textSize, icon != null);
    }

    /** Ширина подписи с боковыми полями — общая мера для группы кнопок. */
    public static float preferredWidth(UiRenderer ui, String label, float textSize) {
        return preferredWidth(ui, label, textSize, false);
    }

    private static float preferredWidth(UiRenderer ui, String label, float textSize, boolean icon) {
        float width = ui.textWidth(label, textSize, FontFace.DISPLAY) + SIDE_PADDING * 2f;
        return icon ? width + ICON_SPACE : width;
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
        Rect rect = bounds();
        ui.surface(surface(), rect.x(), rect.y(), rect.width(), rect.height());
        if (focused()) {
            ui.surface(UiSurface.FOCUS, rect.x() - 5f, rect.y() - 5f,
                    rect.width() + 10f, rect.height() + 10f);
        }
        int textColor;
        if (!enabled) {
            textColor = theme.textSecondary();
        } else if (style == Style.DANGER) {
            textColor = hover ? 0xFFFFE3D6 : theme.textPrimary();
        } else {
            textColor = theme.textPrimary();
        }
        float iconSize = Math.max(22f, Math.min(ICON_SIZE, rect.height() - 16f));
        if (icon != null) {
            ui.art(icon, rect.x() + 9f, rect.y() + (rect.height() - iconSize) / 2f,
                    iconSize, iconSize, enabled ? 0xFFFFFFFF : 0x80FFFFFF);
        }
        float textY = rect.y() + (rect.height() - ui.lineHeight(textSize, FontFace.DISPLAY)) / 2f;
        float textCenterX = rect.centerX();
        if (icon != null) {
            float iconRight = rect.x() + 9f + iconSize + 6f;
            float labelWidth = ui.textWidth(label, textSize, FontFace.DISPLAY);
            if (textCenterX - labelWidth / 2f < iconRight) {
                textCenterX = iconRight + (rect.x() + rect.width() - iconRight) / 2f;
            }
        }
        ui.text(label, textCenterX, textY, textSize, textColor, TextAlign.CENTER,
                FontFace.DISPLAY);
    }

    private UiSurface surface() {
        if (!enabled) {
            return UiSurface.DISABLED;
        }
        if (style == Style.DANGER) {
            return hover ? UiSurface.DANGER_HOVER : UiSurface.DANGER;
        }
        if (style == Style.QUIET) {
            return hover ? UiSurface.QUIET_HOVER : UiSurface.QUIET;
        }
        return hover ? UiSurface.BUTTON_HOVER : UiSurface.BUTTON;
    }
}
