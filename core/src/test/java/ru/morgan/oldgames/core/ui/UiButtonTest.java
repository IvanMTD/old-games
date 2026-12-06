package ru.morgan.oldgames.core.ui;

import java.util.Set;

import org.junit.jupiter.api.Test;

import ru.morgan.oldgames.core.input.Action;
import ru.morgan.oldgames.core.input.InputState;
import ru.morgan.oldgames.core.render.TextAlign;
import ru.morgan.oldgames.core.render.UiRenderer;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UiButtonTest {

    private static final float WIDTH = 1600f;
    private static final float HEIGHT = 900f;
    private static final Rect BOUNDS = new Rect(585f, 342f, 430f, 56f);

    @Test
    void clickOnLabelTextActivatesButton() {
        boolean[] clicked = {false};
        UiLayer layer = layerWithButton(clicked);

        layer.update(click(BOUNDS.centerX(), BOUNDS.centerY()), new FakeUiRenderer());

        assertTrue(clicked[0]);
    }

    @Test
    void clickNearBorderActivatesButton() {
        boolean[] clicked = {false};
        UiLayer layer = layerWithButton(clicked);

        layer.update(click(BOUNDS.x() + 2f, BOUNDS.y() + 2f), new FakeUiRenderer());

        assertTrue(clicked[0]);
    }

    @Test
    void clickOutsideBoundsDoesNotActivateButton() {
        boolean[] clicked = {false};
        UiLayer layer = layerWithButton(clicked);

        layer.update(click(BOUNDS.x() + BOUNDS.width() + 5f, BOUNDS.centerY()),
                new FakeUiRenderer());

        assertFalse(clicked[0]);
    }

    private static UiLayer layerWithButton(boolean[] clicked) {
        UiLayer layer = new UiLayer();
        layer.add(new UiButton(BOUNDS, "Новая игра", UiButton.Style.PRIMARY,
                () -> clicked[0] = true));
        return layer;
    }

    private static InputState click(float dpX, float dpY) {
        return new InputState(0f, 0f, dpX / WIDTH, dpY / HEIGHT, false, false, false,
                Set.of(Action.CLICK), Set.of());
    }

    /** Для проверки попадания нужны только размеры кадра в dp. */
    private static final class FakeUiRenderer implements UiRenderer {

        @Override
        public void rect(float x, float y, float width, float height, int argb) {
        }

        @Override
        public void rectOutline(float x, float y, float width, float height,
                                float thickness, int argb) {
        }

        @Override
        public void text(String text, float x, float y, float sizeDp, int argb, TextAlign align) {
        }

        @Override
        public float textWidth(String text, float sizeDp) {
            return 0f;
        }

        @Override
        public float lineHeight(float sizeDp) {
            return sizeDp;
        }

        @Override
        public float width() {
            return WIDTH;
        }

        @Override
        public float height() {
            return HEIGHT;
        }

        @Override
        public void pushClip(float x, float y, float width, float height) {
        }

        @Override
        public void popClip() {
        }
    }
}
