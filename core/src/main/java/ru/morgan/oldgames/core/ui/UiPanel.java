package ru.morgan.oldgames.core.ui;

import ru.morgan.oldgames.core.render.UiRenderer;

/** Панель с заливкой и рамкой; база для карточек и модальных окон. */
public final class UiPanel extends UiNode {

    private final int fill;
    private final int border;
    private final float borderWidth;

    public UiPanel(Rect bounds, int fill, int border, float borderWidth) {
        super(bounds);
        this.fill = fill;
        this.border = border;
        this.borderWidth = borderWidth;
    }

    @Override
    public void render(UiRenderer ui, Theme theme) {
        if (!visible()) {
            return;
        }
        Rect rect = bounds();
        ui.rect(rect.x(), rect.y(), rect.width(), rect.height(), fill);
        if (borderWidth > 0f) {
            ui.rectOutline(rect.x(), rect.y(), rect.width(), rect.height(), borderWidth, border);
        }
    }
}
