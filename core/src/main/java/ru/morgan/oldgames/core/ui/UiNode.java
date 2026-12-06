package ru.morgan.oldgames.core.ui;

import ru.morgan.oldgames.core.render.UiRenderer;

/** Узел retained-дерева интерфейса. */
public abstract class UiNode {

    private Rect bounds;
    private boolean visible = true;
    private boolean focused;

    protected UiNode(Rect bounds) {
        this.bounds = bounds;
    }

    public Rect bounds() {
        return bounds;
    }

    public void setBounds(Rect bounds) {
        this.bounds = bounds;
    }

    public boolean visible() {
        return visible;
    }

    public void setVisible(boolean visible) {
        this.visible = visible;
    }

    public boolean focused() {
        return focused;
    }

    public void setFocused(boolean focused) {
        this.focused = focused;
    }

    /** Может ли узел получать фокус с клавиатуры. */
    public boolean focusable() {
        return false;
    }

    public void update(UiInput input) {
        // По умолчанию узлу ввод не нужен.
    }

    public abstract void render(UiRenderer ui, Theme theme);
}
