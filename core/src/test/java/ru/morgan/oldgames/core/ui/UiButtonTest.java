package ru.morgan.oldgames.core.ui;

import java.util.Set;

import org.junit.jupiter.api.Test;

import ru.morgan.oldgames.core.input.Action;
import ru.morgan.oldgames.core.input.InputState;
import ru.morgan.oldgames.core.render.FontFace;
import ru.morgan.oldgames.core.render.TextAlign;
import ru.morgan.oldgames.core.render.UiArt;
import ru.morgan.oldgames.core.render.UiRenderer;
import ru.morgan.oldgames.core.render.UiSurface;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

    @Test
    void buttonStretchesToLabelWithoutShrinkingText() {
        MeasuringUiRenderer renderer = new MeasuringUiRenderer();
        String label = "Без ограничения";
        UiButton button = new UiButton(new Rect(100f, 100f, 120f, 44f), label,
                UiButton.Style.QUIET, () -> {
                });

        float preferred = button.preferredWidth(renderer);
        assertTrue(preferred >= renderer.textWidth(label, UiButton.DEFAULT_TEXT_SIZE)
                        + UiButton.SIDE_PADDING * 2f - 0.01f,
                "Ширина кнопки не учитывает подпись с полями: " + preferred);
        button.setBounds(new Rect(100f, 100f, preferred, 44f));

        button.render(renderer, Theme.DEFAULT);

        assertEquals(label, renderer.lastText);
        assertEquals(UiButton.DEFAULT_TEXT_SIZE, renderer.lastSize, 0.001f);
        float measured = renderer.textWidth(renderer.lastText, renderer.lastSize);
        assertTrue(measured <= preferred - UiButton.SIDE_PADDING * 2f + 0.01f,
                "Подпись шириной " + measured + " вылезает из кнопки");
    }

    @Test
    void iconAddsMedallionSpaceAndKeepsDisplayFace() {
        RecordingUiRenderer renderer = new RecordingUiRenderer();
        UiButton button = new UiButton(new Rect(0f, 0f, 260f, 52f), "Играть",
                UiButton.Style.PRIMARY, () -> {
                });
        float withoutIcon = button.preferredWidth(renderer);
        button.setIcon(UiArt.PLAY);
        float withIcon = button.preferredWidth(renderer);

        assertTrue(withIcon >= withoutIcon + UiButton.ICON_SPACE - 0.01f,
                "Значок не учтён в ширине кнопки: " + withIcon);
        button.setBounds(new Rect(0f, 0f, withIcon, 52f));
        button.render(renderer, Theme.DEFAULT);

        assertEquals(UiButton.DEFAULT_TEXT_SIZE, renderer.lastSize, 0.001f,
                "Кегль подписи не должен зависеть от значка");
        assertEquals(FontFace.DISPLAY, renderer.lastFace);
        assertEquals(UiArt.PLAY, renderer.lastArt);
        assertEquals(UiSurface.BUTTON, renderer.lastSurface);
    }

    @Test
    void framedPanelUsesArtisticSurface() {
        RecordingUiRenderer renderer = new RecordingUiRenderer();
        UiPanel panel = new UiPanel(BOUNDS, Theme.DEFAULT.panelFill(),
                Theme.DEFAULT.gold(), 2f);

        panel.render(renderer, Theme.DEFAULT);

        assertEquals(UiSurface.PANEL, renderer.lastSurface);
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

    /** Приблизительно измеряет текст, чтобы проверить подгонку подписи. */
    private static final class MeasuringUiRenderer implements UiRenderer {

        private String lastText;
        private float lastSize;

        @Override
        public void rect(float x, float y, float width, float height, int argb) {
        }

        @Override
        public void rectOutline(float x, float y, float width, float height,
                                float thickness, int argb) {
        }

        @Override
        public void text(String text, float x, float y, float sizeDp, int argb, TextAlign align) {
            lastText = text;
            lastSize = sizeDp;
        }

        @Override
        public float textWidth(String text, float sizeDp) {
            return text.length() * sizeDp * 0.6f;
        }

        @Override
        public float lineHeight(float sizeDp) {
            return sizeDp * 1.2f;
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

    /** Запоминает, какие поверхность, значок и шрифт просит виджет. */
    private static final class RecordingUiRenderer implements UiRenderer {

        private String lastText;
        private float lastSize;
        private FontFace lastFace;
        private UiArt lastArt;
        private UiSurface lastSurface;

        @Override
        public void rect(float x, float y, float width, float height, int argb) {
        }

        @Override
        public void rectOutline(float x, float y, float width, float height,
                                float thickness, int argb) {
        }

        @Override
        public void text(String text, float x, float y, float sizeDp, int argb, TextAlign align) {
            lastText = text;
            lastSize = sizeDp;
        }

        @Override
        public void text(String text, float x, float y, float sizeDp, int argb, TextAlign align,
                         FontFace face) {
            lastText = text;
            lastSize = sizeDp;
            lastFace = face;
        }

        @Override
        public float textWidth(String text, float sizeDp) {
            return text.length() * sizeDp * 0.6f;
        }

        @Override
        public float textWidth(String text, float sizeDp, FontFace face) {
            return textWidth(text, sizeDp);
        }

        @Override
        public float lineHeight(float sizeDp) {
            return sizeDp * 1.2f;
        }

        @Override
        public float lineHeight(float sizeDp, FontFace face) {
            return lineHeight(sizeDp);
        }

        @Override
        public void surface(UiSurface surface, float x, float y, float width, float height) {
            lastSurface = surface;
        }

        @Override
        public void art(UiArt art, float x, float y, float width, float height, int argb) {
            lastArt = art;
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
