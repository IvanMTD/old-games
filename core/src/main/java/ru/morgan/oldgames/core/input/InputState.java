package ru.morgan.oldgames.core.input;

import java.util.Set;

/**
 * Снимок ввода на шаг симуляции. Контракт зафиксирован в docs/01-architecture.md §7.
 *
 * <p>{@code pointerX}/{@code pointerY} — позиция указателя в нормализованных
 * координатах окна [0..1], начало — левый верхний угол. Перевод в dp делает UI-слой.
 * Ось {@code moveY} направлена вверх (положительное значение — вверх/вперёд).</p>
 *
 * <p>{@code pressed} — нажатия, накопившиеся с прошлого опроса; десктопный цикл
 * опрашивает ввод на шаге, поэтому нажатие не теряется в кадре без шага.</p>
 */
public record InputState(float moveX, float moveY, float pointerX, float pointerY,
                         boolean confirm, boolean cancel, boolean pause,
                         Set<Action> pressed, Set<Action> held) {

    /** Нейтральный ввод: клавиши не нажаты, указатель в центре. */
    public static final InputState IDLE =
            new InputState(0f, 0f, 0.5f, 0.5f, false, false, false, Set.of(), Set.of());

    public InputState {
        pressed = Set.copyOf(pressed);
        held = Set.copyOf(held);
    }

    public boolean isPressed(Action action) {
        return pressed.contains(action);
    }

    public boolean isHeld(Action action) {
        return held.contains(action);
    }
}
