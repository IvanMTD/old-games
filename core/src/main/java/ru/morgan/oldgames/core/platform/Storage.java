package ru.morgan.oldgames.core.platform;

import java.nio.file.Path;

/** Каталог данных приложения (БД, настройки, скриншоты разработчика). */
public interface Storage {

    Path dataDir();
}
