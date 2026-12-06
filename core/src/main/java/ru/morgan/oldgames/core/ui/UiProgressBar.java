package ru.morgan.oldgames.core.ui;

import ru.morgan.oldgames.core.render.UiRenderer;

/** Полоса прогресса «набрано / порог». */
public final class UiProgressBar extends UiNode {

    private long value;
    private long target;

    public UiProgressBar(Rect bounds, long value, long target) {
        super(bounds);
        this.value = value;
        this.target = target;
    }

    public void set(long value, long target) {
        this.value = value;
        this.target = target;
    }

    @Override
    public void render(UiRenderer ui, Theme theme) {
        if (!visible()) {
            return;
        }
        Rect rect = bounds();
        ui.rect(rect.x(), rect.y(), rect.width(), rect.height(), theme.woodDark());
        float ratio = target <= 0L ? 0f : Math.min(1f, (float) value / (float) target);
        ui.rect(rect.x(), rect.y(), rect.width() * ratio, rect.height(), theme.gold());
        ui.rectOutline(rect.x(), rect.y(), rect.width(), rect.height(), 1.5f, theme.panelBorder());
    }
}
