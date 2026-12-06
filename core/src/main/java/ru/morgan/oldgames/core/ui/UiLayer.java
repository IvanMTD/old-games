package ru.morgan.oldgames.core.ui;

import java.util.ArrayList;
import java.util.List;

import ru.morgan.oldgames.core.input.InputState;
import ru.morgan.oldgames.core.render.UiRenderer;

/** Слой UI: retained-дерево, фокус с клавиатуры и отрисовка. */
public final class UiLayer {

    private final List<UiNode> nodes = new ArrayList<>();
    private final List<UiButton> buttons = new ArrayList<>();
    private int focusIndex = -1;

    public <T extends UiNode> T add(T node) {
        nodes.add(node);
        if (node instanceof UiButton button) {
            buttons.add(button);
        }
        return node;
    }

    public void clear() {
        nodes.clear();
        buttons.clear();
        focusIndex = -1;
    }

    public void update(InputState input, UiRenderer ui) {
        UiInput uiInput = UiInput.from(input, ui);
        if (uiInput.down()) {
            moveFocus(1);
        } else if (uiInput.up()) {
            moveFocus(-1);
        }
        for (int i = 0; i < buttons.size(); i++) {
            buttons.get(i).setFocused(i == focusIndex && buttons.get(i).focusable());
        }
        for (UiNode node : nodes) {
            node.update(uiInput);
        }
    }

    public void render(UiRenderer ui, Theme theme) {
        for (UiNode node : nodes) {
            node.render(ui, theme);
        }
    }

    private void moveFocus(int direction) {
        if (buttons.isEmpty()) {
            return;
        }
        int index = focusIndex;
        if (index < 0) {
            index = direction > 0 ? -1 : 0;
        }
        for (int attempt = 0; attempt < buttons.size(); attempt++) {
            index = Math.floorMod(index + direction, buttons.size());
            if (buttons.get(index).focusable()) {
                focusIndex = index;
                return;
            }
        }
    }
}
