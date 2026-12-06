package ru.morgan.oldgames.core.platform;

/** Платформенный бэкенд: окно, время, хранилище, звук, системные действия. */
public interface Platform {

    /** Имя платформы для логов и экрана «О программе»: {@code desktop}, {@code android}, {@code ios}. */
    String name();

    boolean touch();

    Storage storage();

    Clock clock();

    Audio audio();

    void applyDisplay(DisplaySettings settings);

    void requestQuit();
}
