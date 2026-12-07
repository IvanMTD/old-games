package ru.morgan.oldgames.core.i18n;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StringsTest {

    @Test
    void russianBundleLoadsCyrillicAsUtf8() {
        Strings strings = new Strings(Strings.RU);
        assertEquals("Новая игра", strings.get("menu.newGame"));
        assertEquals("Настройки", strings.get("settings.title"));
        assertEquals("Уровень %d пройден", strings.get("play.result.passed"));
        String subtitle = strings.get("app.subtitle");
        assertTrue(subtitle.codePoints().anyMatch(
                codePoint -> codePoint >= 0x0400 && codePoint <= 0x04FF));
    }

    @Test
    void englishBundleAndLanguageSwitch() {
        Strings strings = new Strings(Strings.RU);
        strings.setLanguage(Strings.EN);
        assertEquals("New game", strings.get("menu.newGame"));
        assertEquals("Settings", strings.get("settings.title"));
        strings.setLanguage("fr");
        assertEquals(Strings.RU, strings.language());
    }

    @Test
    void missingKeyReturnsKeyInsteadOfNull() {
        Strings strings = new Strings(Strings.RU);
        assertEquals("no.such.key", strings.get("no.such.key"));
    }

    @Test
    void formatsArguments() {
        Strings strings = new Strings(Strings.RU);
        assertEquals("Уровень 3 пройден", strings.format("play.result.passed", 3));
    }

    @Test
    void playHudExplainsLevelAndMultiplierWithoutRawKey() {
        Strings strings = new Strings(Strings.RU);
        assertEquals("Уровень 3 из 10", strings.format("play.level", 3));
        assertEquals("Множитель уровня: ×4", strings.format("play.feature", 4));
        strings.setLanguage(Strings.EN);
        assertEquals("Level 3 of 10", strings.format("play.level", 3));
    }
}
