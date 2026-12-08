package ru.morgan.oldgames.core.screen;

import java.util.ArrayDeque;
import java.util.Deque;

import ru.morgan.oldgames.core.App;
import ru.morgan.oldgames.core.input.InputState;
import ru.morgan.oldgames.core.render.Renderer;
import ru.morgan.oldgames.core.render.UiRenderer;

/**
 * Стек экранов: {@code push}/{@code pop}/{@code replace}. Активен и рисуется
 * только верхний экран; модальные окна — состояние внутри экрана.
 */
public final class ScreenManager {

    private final App app;
    private final Deque<Screen> stack = new ArrayDeque<>();

    public ScreenManager(App app) {
        this.app = app;
    }

    public void push(Screen screen) {
        stack.push(screen);
        screen.onShow();
    }

    public void pop() {
        if (stack.isEmpty()) {
            return;
        }
        stack.pop().onExit();
        Screen revealed = stack.peek();
        if (revealed != null) {
            // Возвращённый экран снова оказался на вершине: данные могли
            // измениться, пока он был закрыт (например, сброс прогресса).
            revealed.onShow();
        }
    }

    public void replace(Screen screen) {
        if (!stack.isEmpty()) {
            stack.pop().onExit();
        }
        push(screen);
    }

    public void reset(Screen screen) {
        while (!stack.isEmpty()) {
            stack.pop().onExit();
        }
        push(screen);
    }

    public Screen top() {
        return stack.peek();
    }

    public boolean isEmpty() {
        return stack.isEmpty();
    }

    public int size() {
        return stack.size();
    }

    public void update(double dt, InputState input, UiRenderer ui) {
        Screen top = stack.peek();
        if (top != null) {
            top.update(dt, input, ui);
        }
    }

    public void render(Renderer renderer, double alpha) {
        renderer.setUiScale(app.settings().uiScale());
        renderer.setParallaxEnabled(app.settings().parallax());
        Screen top = stack.peek();
        if (top != null) {
            top.render(renderer, alpha);
        }
    }
}
