package ru.morgan.oldgames.core.platform;

/** Параметры отображения, которые применяет платформенный бэкенд. */
public record DisplaySettings(boolean fullscreen, boolean vsync, int fpsLimit) {

    public static final DisplaySettings DEFAULT = new DisplaySettings(false, true, 0);

    public DisplaySettings {
        if (fpsLimit < 0) {
            throw new IllegalArgumentException("fpsLimit не может быть отрицательным");
        }
    }
}
