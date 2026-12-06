package ru.morgan.oldgames.core.game;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Конфигурация уровня. Детерминирована от {@code (runSeed, levelNo)}; параметры
 * игры — строковые значения, чтобы контракт не менялся при добавлении игр.
 */
public record LevelConfig(int levelNo, long seed, Difficulty difficulty,
                          long scoreTarget, int scoreMultiplier,
                          Map<String, String> params) {

    public LevelConfig {
        if (levelNo < 1) {
            throw new IllegalArgumentException("levelNo должен быть >= 1");
        }
        if (scoreTarget < 0) {
            throw new IllegalArgumentException("scoreTarget не может быть отрицательным");
        }
        if (scoreMultiplier < 1) {
            throw new IllegalArgumentException("scoreMultiplier должен быть >= 1");
        }
        params = Collections.unmodifiableMap(new HashMap<>(params));
    }

    public int intParam(String key, int fallback) {
        String value = params.get(key);
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    public long longParam(String key, long fallback) {
        String value = params.get(key);
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    public float floatParam(String key, float fallback) {
        String value = params.get(key);
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return Float.parseFloat(value.trim());
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    public boolean boolParam(String key, boolean fallback) {
        String value = params.get(key);
        if (value == null || value.isBlank()) {
            return fallback;
        }
        return Boolean.parseBoolean(value.trim());
    }
}
