package ru.morgan.oldgames.core.i18n;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

/**
 * Строки интерфейса из ресурсов ({@code ru}/{@code en}), без текста в коде экранов.
 */
public final class Strings {

    public static final String RU = "ru";
    public static final String EN = "en";

    private final Map<String, Map<String, String>> bundles = new HashMap<>();
    private String language;

    public Strings(String language) {
        bundles.put(RU, load(RU));
        bundles.put(EN, load(EN));
        setLanguage(language);
    }

    private static Map<String, String> load(String language) {
        String resource = "/i18n/strings_" + language + ".properties";
        Properties properties = new Properties();
        try (InputStream stream = Strings.class.getResourceAsStream(resource)) {
            if (stream == null) {
                throw new IllegalStateException("Не найден ресурс строк: " + resource);
            }
            properties.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
        } catch (IOException ex) {
            throw new IllegalStateException("Не удалось прочитать строки: " + resource, ex);
        }
        Map<String, String> result = new HashMap<>();
        for (String name : properties.stringPropertyNames()) {
            result.put(name, properties.getProperty(name));
        }
        return result;
    }

    public String language() {
        return language;
    }

    public void setLanguage(String language) {
        this.language = EN.equalsIgnoreCase(language) ? EN : RU;
    }

    public String get(String key) {
        String value = bundles.get(language).get(key);
        if (value == null) {
            value = bundles.get(RU).get(key);
        }
        return value == null ? key : value;
    }

    public String format(String key, Object... args) {
        return String.format(Locale.ROOT, get(key), args);
    }
}
