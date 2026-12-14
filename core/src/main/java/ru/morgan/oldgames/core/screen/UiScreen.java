package ru.morgan.oldgames.core.screen;

import ru.morgan.oldgames.core.App;
import ru.morgan.oldgames.core.input.InputState;
import ru.morgan.oldgames.core.render.FontFace;
import ru.morgan.oldgames.core.render.Hall;
import ru.morgan.oldgames.core.render.Renderer;
import ru.morgan.oldgames.core.render.TextAlign;
import ru.morgan.oldgames.core.render.UiArt;
import ru.morgan.oldgames.core.render.UiRenderer;
import ru.morgan.oldgames.core.ui.Rect;
import ru.morgan.oldgames.core.ui.UiArtNode;
import ru.morgan.oldgames.core.ui.UiButton;
import ru.morgan.oldgames.core.ui.UiLabel;
import ru.morgan.oldgames.core.ui.UiLayer;
import ru.morgan.oldgames.core.ui.UiPanel;
import ru.morgan.oldgames.core.ui.UiProgressBar;

/**
 * Базовый экран с retained-деревом UI, фоном средневекового зала и раскладкой в dp.
 * При изменении размера окна раскладка пересобирается.
 */
public abstract class UiScreen implements Screen {

    protected final App app;
    protected final UiLayer ui = new UiLayer();

    private float lastWidth = -1f;
    private float lastHeight = -1f;
    protected UiRenderer layoutRenderer;

    protected UiScreen(App app) {
        this.app = app;
    }

    @Override
    public final void update(double dt, InputState input, UiRenderer uiRenderer) {
        ensureLayout(uiRenderer);
        if (input.cancel() && handleBack()) {
            return;
        }
        ui.update(input, uiRenderer);
        tick(dt);
    }

    /** Esc/back: по умолчанию — на шаг назад по стеку, если есть куда возвращаться. */
    protected boolean handleBack() {
        if (app.screens().top() == this && app.screens().size() > 1) {
            app.screens().pop();
            return true;
        }
        return false;
    }

    @Override
    public final void render(Renderer renderer, double alpha) {
        ensureLayout(renderer.ui());
        renderer.beginFrame();
        drawBackdrop(renderer, alpha);
        ui.render(renderer.ui(), app.theme());
        renderer.endFrame();
    }

    /** Фон по умолчанию: зал с медленной камерой и лёгкое затемнение. */
    protected void drawBackdrop(Renderer renderer, double alpha) {
        double time = app.timeSeconds();
        Hall hall = app.hall();
        hall.setupMenuCamera(time);
        hall.draw(renderer, time);
        renderer.ui().rect(0f, 0f, renderer.ui().width(), renderer.ui().height(), 0x55120E0C);
    }

    /** Раскладка в dp; вызывается при первом кадре и смене размера. */
    protected abstract void layout(float width, float height);

    /** Покадровое обновление, не связанное с UI. */
    protected void tick(double dt) {
        // По умолчанию экрану нечего обновлять.
    }

    protected final void invalidate() {
        lastWidth = -1f;
        lastHeight = -1f;
    }

    protected final void ensureLayout(UiRenderer renderer) {
        float width = renderer.width();
        float height = renderer.height();
        if (width != lastWidth || height != lastHeight) {
            lastWidth = width;
            lastHeight = height;
            layoutRenderer = renderer;
            ui.clear();
            layout(width, height);
        }
    }

    /** Ширина кнопки, при которой подпись помещается без уменьшения кегля. */
    protected final float buttonWidth(String label, float minWidth) {
        return Math.max(minWidth, UiButton.preferredWidth(layoutRenderer, label,
                UiButton.DEFAULT_TEXT_SIZE));
    }

    /** Ширина кнопки со значком: подпись и медальон не должны наезжать друг на друга. */
    protected final float iconButtonWidth(String label, float minWidth) {
        return Math.max(minWidth, UiButton.preferredWidth(layoutRenderer, label,
                UiButton.DEFAULT_TEXT_SIZE) + UiButton.ICON_SPACE);
    }

    /** Общая ширина группы кнопок — по самой длинной подписи. */
    protected final float uniformButtonWidth(float minWidth, String... labels) {
        float width = minWidth;
        for (String label : labels) {
            width = Math.max(width, buttonWidth(label, 0f));
        }
        return width;
    }

    protected final String str(String key) {
        return app.strings().get(key);
    }

    protected final String format(String key, Object... args) {
        return app.strings().format(key, args);
    }

    protected final UiLabel label(Rect bounds, String text, float size, int color,
                                  TextAlign align) {
        UiLabel node = new UiLabel(bounds, text, size, color, align);
        ui.add(node);
        return node;
    }

    /**
     * Высота панели подтверждения: не меньше минимальной, но вмещает всё
     * сообщение после переноса по словам, чтобы текст не вылезал за панель и
     * не наезжал на кнопки.
     */
    protected final float confirmDialogHeight(String message, float messageSize,
                                              float dialogWidth, float minHeight) {
        float messageWidth = dialogWidth - 48f;
        UiLabel probe = new UiLabel(new Rect(0f, 0f, messageWidth, 0f), message, messageSize,
                app.theme().textPrimary(), TextAlign.CENTER);
        probe.setMaxWidth(messageWidth);
        float messageHeight = probe.measuredHeight(layoutRenderer);
        return Math.max(minHeight, 30f + messageHeight + 24f + 52f + 24f);
    }

    /** Сообщение диалога подтверждения с переносом по ширине панели. */
    protected final UiLabel dialogMessage(float x, float y, float width, String message,
                                          float size) {
        UiLabel node = label(new Rect(x, y, width, 60f), message, size,
                app.theme().textPrimary(), TextAlign.CENTER);
        node.setMaxWidth(width);
        return node;
    }

    /**
     * Заголовок экрана «летописным» шрифтом с тиснением. Единый стиль для всех
     * экранов вместо разнокалиберных подписей.
     */
    protected final UiLabel title(Rect bounds, String text, float size) {
        UiLabel node = label(bounds, text, size, app.theme().gold(), TextAlign.CENTER);
        node.setFace(FontFace.DISPLAY);
        node.setEmboss(0xB0140A04, 2.5f);
        return node;
    }

    /** Заголовок с медальоном-значком слева; вся группа центрируется по экрану. */
    protected final void titleWithIcon(String text, float y, float size, UiArt icon,
                                       float width) {
        float textWidth = layoutRenderer.textWidth(text, size, FontFace.DISPLAY);
        float iconSize = size * 1.02f;
        float gap = 14f;
        float x = (width - iconSize - gap - textWidth) / 2f;
        art(new Rect(x, y + (size - iconSize) / 2f, iconSize, iconSize), icon, 0xFFFFFFFF);
        title(new Rect(x + iconSize + gap, y, textWidth + 8f, size + 10f), text, size);
    }

    /** Логотип или значок в раскладке экрана. */
    protected final UiArtNode art(Rect bounds, UiArt art, int tint) {
        UiArtNode node = new UiArtNode(bounds, art, tint);
        ui.add(node);
        return node;
    }

    protected final UiButton button(Rect bounds, String text, UiButton.Style style, Runnable action) {
        UiButton node = new UiButton(bounds, text, style, action);
        ui.add(node);
        return node;
    }

    protected final UiPanel panel(Rect bounds, int fill, int border, float borderWidth) {
        UiPanel node = new UiPanel(bounds, fill, border, borderWidth);
        ui.add(node);
        return node;
    }

    protected final UiProgressBar progress(Rect bounds, long value, long target) {
        UiProgressBar node = new UiProgressBar(bounds, value, target);
        ui.add(node);
        return node;
    }
}
