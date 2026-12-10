package ru.morgan.oldgames.core.ui;

import ru.morgan.oldgames.core.render.UiArt;
import ru.morgan.oldgames.core.render.UiRenderer;

/**
 * Изображение интерфейса в раскладке: логотип или отдельный значок.
 * Рисуется платформой; если атласа нет, узел просто пропускается.
 */
public final class UiArtNode extends UiNode {

    private final UiArt art;
    private final int tint;

    public UiArtNode(Rect bounds, UiArt art, int tint) {
        super(bounds);
        this.art = art;
        this.tint = tint;
    }

    @Override
    public void render(UiRenderer ui, Theme theme) {
        if (!visible()) {
            return;
        }
        Rect rect = bounds();
        ui.art(art, rect.x(), rect.y(), rect.width(), rect.height(), tint);
    }
}
