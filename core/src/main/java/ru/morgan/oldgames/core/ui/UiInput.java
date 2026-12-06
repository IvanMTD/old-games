package ru.morgan.oldgames.core.ui;

import ru.morgan.oldgames.core.input.Action;
import ru.morgan.oldgames.core.input.InputState;
import ru.morgan.oldgames.core.render.UiRenderer;

/** Ввод UI в dp-координатах, собранный из {@link InputState}. */
public record UiInput(float pointerX, float pointerY, boolean click, boolean confirm,
                      boolean cancel, boolean up, boolean down, boolean left, boolean right) {

    public static UiInput from(InputState input, UiRenderer ui) {
        return new UiInput(
                input.pointerX() * ui.width(),
                input.pointerY() * ui.height(),
                input.isPressed(Action.CLICK),
                input.confirm() || input.isPressed(Action.CONFIRM),
                input.cancel() || input.isPressed(Action.CANCEL),
                input.isPressed(Action.MOVE_UP),
                input.isPressed(Action.MOVE_DOWN),
                input.isPressed(Action.MOVE_LEFT),
                input.isPressed(Action.MOVE_RIGHT));
    }
}
