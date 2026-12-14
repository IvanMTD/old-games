package ru.morgan.oldgames.core.ui;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import ru.morgan.oldgames.core.render.TextAlign;
import ru.morgan.oldgames.core.render.UiRenderer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UiLabelTest {

    @Test
    void wrapsByWordsWithinMaxWidth() {
        RecordingUiRenderer renderer = new RecordingUiRenderer();
        String text = "У игры есть незаконченное прохождение. Начать заново?";
        UiLabel label = new UiLabel(new Rect(0f, 0f, 120f, 100f), text, 24f,
                0xFFFFFFFF, TextAlign.CENTER);
        label.setMaxWidth(120f);

        label.render(renderer, Theme.DEFAULT);

        assertTrue(renderer.lines.size() > 1, "Длинная фраза должна переноситься");
        for (String line : renderer.lines) {
            assertTrue(renderer.textWidth(line, 24f) <= 120f,
                    "Строка вылезает за максимальную ширину: " + line);
        }
        assertEquals(text.replace(" ", ""), String.join("", renderer.lines).replace(" ", ""));
    }

    @Test
    void breaksWordLongerThanMaxWidth() {
        RecordingUiRenderer renderer = new RecordingUiRenderer();
        String word = "супердлинноесловобезпробелов";
        UiLabel label = new UiLabel(new Rect(0f, 0f, 100f, 100f), word, 20f,
                0xFFFFFFFF, TextAlign.LEFT);
        label.setMaxWidth(100f);

        label.render(renderer, Theme.DEFAULT);

        assertTrue(renderer.lines.size() > 1, "Слишком длинное слово должно резаться");
        for (String line : renderer.lines) {
            assertTrue(renderer.textWidth(line, 20f) <= 100f,
                    "Кусок слова вылезает за максимальную ширину: " + line);
        }
        assertEquals(word, String.join("", renderer.lines));
    }

    /** Ширина символа 0.5 кегля: удобно считать границы переноса вручную. */
    private static final class RecordingUiRenderer implements UiRenderer {

        private final List<String> lines = new ArrayList<>();

        @Override
        public void text(String text, float x, float y, float sizeDp, int argb,
                         TextAlign align) {
            lines.add(text);
        }

        @Override
        public void rect(float x, float y, float width, float height, int argb) {
        }

        @Override
        public void rectOutline(float x, float y, float width, float height,
                                float thickness, int argb) {
        }

        @Override
        public float textWidth(String text, float sizeDp) {
            return text.length() * sizeDp * 0.5f;
        }

        @Override
        public float lineHeight(float sizeDp) {
            return sizeDp * 1.3f;
        }

        @Override
        public float width() {
            return 1600f;
        }

        @Override
        public float height() {
            return 900f;
        }

        @Override
        public void pushClip(float x, float y, float width, float height) {
        }

        @Override
        public void popClip() {
        }
    }
}
