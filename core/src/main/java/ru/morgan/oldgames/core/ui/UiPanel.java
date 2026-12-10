package ru.morgan.oldgames.core.ui;

import ru.morgan.oldgames.core.render.UiRenderer;
import ru.morgan.oldgames.core.render.UiSurface;

/**
 * Панель с художественной поверхностью; база для карточек и модальных окон.
 * Панели без рамки (затемнение, тонкие разделители) остаются плоской заливкой.
 */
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
        if (borderWidth > 0f && border != 0) {
            // Высокие карточки и диалоги — художественная кожаная панель; узкие
            // строки таблиц остаются плоскими, иначе угловые накладки 9-slice
            // наезжают друг на друга и мешают читать цифры.
            if (rect.height() >= 56f && rect.width() >= 140f) {
                ui.surface(UiSurface.PANEL, rect.x(), rect.y(), rect.width(), rect.height());
            } else {
                ui.rect(rect.x(), rect.y(), rect.width(), rect.height(), fill);
                ui.rectOutline(rect.x(), rect.y(), rect.width(), rect.height(),
                        borderWidth, border);
            }
            return;
        }
        ui.rect(rect.x(), rect.y(), rect.width(), rect.height(), fill);
    }
}
