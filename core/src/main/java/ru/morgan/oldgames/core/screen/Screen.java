package ru.morgan.oldgames.core.screen;

import ru.morgan.oldgames.core.input.InputState;
import ru.morgan.oldgames.core.render.Renderer;
import ru.morgan.oldgames.core.render.UiRenderer;

/** Экран приложения: обновление, отрисовка и жизненный цикл. */
public interface Screen {

    void update(double dt, InputState input, UiRenderer ui);

    void render(Renderer renderer, double alpha);

    /** Вызывается при появлении экрана на вершине стека. */
    default void onShow() {
    }

    /** Вызывается при снятии экрана со стека. */
    default void onExit() {
    }
}
