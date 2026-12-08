package ru.morgan.oldgames.core.settings;

import java.util.HashMap;
import java.util.Locale;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.Map;

import ru.morgan.oldgames.core.i18n.Strings;
import ru.morgan.oldgames.core.platform.DisplaySettings;
import ru.morgan.oldgames.core.platform.Platform;
import ru.morgan.oldgames.core.save.SaveFailures;
import ru.morgan.oldgames.core.save.SaveService;

/**
 * Настройки в виде ключ/значение с валидацией и отложенной записью 500 мс
 * (docs/04-save-load.md §6). Значения по умолчанию заданы в коде.
 */
public final class Settings {

    public static final String AUDIO_MASTER = "audio.master";
    public static final String AUDIO_MUSIC = "audio.music";
    public static final String AUDIO_SFX = "audio.sfx";
    public static final String VIDEO_FULLSCREEN = "video.fullscreen";
    public static final String VIDEO_VSYNC = "video.vsync";
    public static final String VIDEO_QUALITY = "video.quality";
    public static final String VIDEO_PARALLAX = "video.parallax";
    public static final String VIDEO_FPS_LIMIT = "video.fpsLimit";
    public static final String INPUT_SCALE = "input.scale";
    public static final String UI_LANGUAGE = "ui.language";
    public static final String UI_SCALE = "ui.scale";
    public static final String GAME_EFFECTS = "game.effects";

    public static final int[] FPS_LIMITS = {0, 30, 60, 120, 144};
    public static final String[] QUALITIES = {"low", "medium", "high"};

    private static final long SAVE_DEBOUNCE_NANOS = 500_000_000L;
    private static final Logger LOG = Logger.getLogger(Settings.class.getName());

    private final SaveService saves;
    private final Platform platform;
    private final Strings strings;
    private final long debounceNanos;
    private final Map<String, String> values = new HashMap<>();

    private long profileId = -1L;
    private boolean dirty;
    private long dirtyAtNanos;

    public Settings(SaveService saves, Platform platform, Strings strings) {
        this.saves = saves;
        this.platform = platform;
        this.strings = strings;
        this.debounceNanos = SAVE_DEBOUNCE_NANOS;
        applyDefaults();
    }

    private void applyDefaults() {
        values.put(AUDIO_MASTER, "0.80");
        values.put(AUDIO_MUSIC, "0.60");
        values.put(AUDIO_SFX, "0.80");
        values.put(VIDEO_FULLSCREEN, "false");
        values.put(VIDEO_VSYNC, "true");
        values.put(VIDEO_QUALITY, "high");
        values.put(VIDEO_PARALLAX, "true");
        values.put(VIDEO_FPS_LIMIT, "0");
        values.put(INPUT_SCALE, "1.00");
        values.put(UI_LANGUAGE, Strings.RU);
        values.put(UI_SCALE, "1.00");
        values.put(GAME_EFFECTS, "true");
    }

    public void bind(long profileId) {
        this.profileId = profileId;
    }

    /** Применяет сохранённые значения и сразу приводит платформу в соответствие. */
    public void applyFrom(Map<String, String> stored) {
        for (String key : values.keySet()) {
            String value = stored.get(key);
            if (value != null && !value.isBlank()) {
                values.put(key, value.trim());
            }
        }
        strings.setLanguage(language());
        platform.applyDisplay(displaySettings());
        platform.audio().setVolumes(masterVolume(), musicVolume(), sfxVolume());
    }

    public float masterVolume() {
        return floatValue(AUDIO_MASTER, 0.8f);
    }

    public void setMasterVolume(float value) {
        store(AUDIO_MASTER, format(clamp(value, 0f, 1f)));
    }

    public float musicVolume() {
        return floatValue(AUDIO_MUSIC, 0.6f);
    }

    public void setMusicVolume(float value) {
        store(AUDIO_MUSIC, format(clamp(value, 0f, 1f)));
    }

    public float sfxVolume() {
        return floatValue(AUDIO_SFX, 0.8f);
    }

    public void setSfxVolume(float value) {
        store(AUDIO_SFX, format(clamp(value, 0f, 1f)));
    }

    public boolean fullscreen() {
        return boolValue(VIDEO_FULLSCREEN, false);
    }

    public void setFullscreen(boolean value) {
        store(VIDEO_FULLSCREEN, Boolean.toString(value));
        platform.applyDisplay(displaySettings());
    }

    public boolean vsync() {
        return boolValue(VIDEO_VSYNC, true);
    }

    public void setVsync(boolean value) {
        store(VIDEO_VSYNC, Boolean.toString(value));
        platform.applyDisplay(displaySettings());
    }

    public int fpsLimit() {
        return intValue(VIDEO_FPS_LIMIT, 0);
    }

    public void setFpsLimit(int value) {
        int allowed = FPS_LIMITS[0];
        for (int limit : FPS_LIMITS) {
            if (limit == value) {
                allowed = limit;
            }
        }
        store(VIDEO_FPS_LIMIT, Integer.toString(allowed));
        platform.applyDisplay(displaySettings());
    }

    public void cycleFpsLimit() {
        int[] limits = FPS_LIMITS;
        int current = fpsLimit();
        int index = 0;
        for (int i = 0; i < limits.length; i++) {
            if (limits[i] == current) {
                index = i;
            }
        }
        setFpsLimit(limits[(index + 1) % limits.length]);
    }

    public String quality() {
        String value = values.get(VIDEO_QUALITY);
        for (String quality : QUALITIES) {
            if (quality.equals(value)) {
                return quality;
            }
        }
        return "high";
    }

    public void setQuality(String quality) {
        for (String allowed : QUALITIES) {
            if (allowed.equals(quality)) {
                store(VIDEO_QUALITY, allowed);
                return;
            }
        }
    }

    public boolean parallax() {
        return boolValue(VIDEO_PARALLAX, true);
    }

    public void setParallax(boolean value) {
        store(VIDEO_PARALLAX, Boolean.toString(value));
    }

    public float inputScale() {
        return floatValue(INPUT_SCALE, 1f);
    }

    public float uiScale() {
        return clamp(floatValue(UI_SCALE, 1f), 0.8f, 1.4f);
    }

    public void setUiScale(float value) {
        store(UI_SCALE, format(clamp(value, 0.8f, 1.4f)));
    }

    public String language() {
        return Strings.EN.equalsIgnoreCase(values.get(UI_LANGUAGE)) ? Strings.EN : Strings.RU;
    }

    public void setLanguage(String language) {
        store(UI_LANGUAGE, Strings.EN.equalsIgnoreCase(language) ? Strings.EN : Strings.RU);
        strings.setLanguage(language());
    }

    public void toggleLanguage() {
        setLanguage(Strings.RU.equals(language()) ? Strings.EN : Strings.RU);
    }

    public boolean effects() {
        return boolValue(GAME_EFFECTS, true);
    }

    public void setEffects(boolean value) {
        store(GAME_EFFECTS, Boolean.toString(value));
    }

    public DisplaySettings displaySettings() {
        return new DisplaySettings(fullscreen(), vsync(), fpsLimit());
    }

    public Map<String, String> snapshot() {
        return Map.copyOf(values);
    }

    /** Отложенная запись настроек; вызывается каждый кадр. */
    public void flushIfDue(long nowNanos) {
        if (!dirty || profileId <= 0L) {
            return;
        }
        if (nowNanos - dirtyAtNanos >= debounceNanos) {
            saveNow();
        }
    }

    /** Принудительная запись (выход из настроек, пауза, закрытие приложения). */
    public void saveNow() {
        if (profileId <= 0L) {
            return;
        }
        dirty = false;
        saves.saveSettings(profileId, snapshot()).whenComplete((ignored, error) -> {
            if (error != null) {
                dirty = true;
                dirtyAtNanos = System.nanoTime();
                LOG.log(Level.WARNING, "Не удалось сохранить настройки: "
                        + SaveFailures.message(error));
            }
        });
    }

    private void store(String key, String value) {
        String previous = values.put(key, value);
        if (value.equals(previous)) {
            return;
        }
        if (!dirty) {
            dirty = true;
            dirtyAtNanos = System.nanoTime();
        }
        if (AUDIO_MASTER.equals(key) || AUDIO_MUSIC.equals(key) || AUDIO_SFX.equals(key)) {
            platform.audio().setVolumes(masterVolume(), musicVolume(), sfxVolume());
        }
    }

    private float floatValue(String key, float fallback) {
        String raw = values.get(key);
        if (raw == null) {
            return fallback;
        }
        try {
            return Float.parseFloat(raw);
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private int intValue(String key, int fallback) {
        String raw = values.get(key);
        if (raw == null) {
            return fallback;
        }
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private boolean boolValue(String key, boolean fallback) {
        String raw = values.get(key);
        return raw == null ? fallback : Boolean.parseBoolean(raw);
    }

    private static String format(float value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
