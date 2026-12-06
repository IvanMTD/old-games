package ru.morgan.oldgames.desktop.gl;

import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Logger;

/**
 * Каталог {@code assets} не зависит от рабочего каталога запуска: ищем его
 * вверх от текущего каталога и от каталога классов/jar. Без этого игра,
 * запущенная из IDE или установленного дистрибутива не из корня репозитория,
 * молча рисовала процедурные заглушки — «без текстур и анимации».
 *
 * <p>Путь можно переопределить системным свойством
 * {@code -Doldgames.assets=<каталог assets>}.</p>
 */
final class Assets {

    private static final Logger LOG = Logger.getLogger(Assets.class.getName());
    private static final String PROPERTY = "oldgames.assets";

    private static Path root;

    private Assets() {
    }

    /** Путь внутри каталога assets: {@code resolve("models", "gnome_guard.glb")}. */
    static Path resolve(String... parts) {
        Path result = root();
        for (String part : parts) {
            result = result.resolve(part);
        }
        return result;
    }

    /** Каталог assets; при первом обращении ищется от текущего каталога и классов. */
    static synchronized Path root() {
        if (root == null) {
            Path found = findAssets(Path.of("").toAbsolutePath(), codeLocation());
            if (found == null) {
                LOG.warning("Каталог assets не найден: текстуры и модели рендерера "
                        + "заменяются процедурными заглушками");
                root = Path.of("assets").toAbsolutePath();
            } else {
                root = found;
            }
        }
        return root;
    }

    /**
     * Ищет каталог с {@code manifest.json} и {@code models} сверху вниз от
     * рабочего каталога, затем от кода. Возвращает {@code null}, если ассетов
     * нет (или они неполные). Вынесено в пакетный метод для теста.
     */
    static Path findAssets(Path workingDir, Path codeLocation) {
        Path override = systemOverride();
        if (override != null) {
            return override;
        }
        for (Path start : new Path[] {workingDir, codeLocation}) {
            Path found = searchUp(start);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static Path systemOverride() {
        String value = System.getProperty(PROPERTY);
        if (value == null || value.isBlank()) {
            return null;
        }
        Path path = Path.of(value).toAbsolutePath().normalize();
        return isAssets(path) ? path : null;
    }

    private static Path searchUp(Path start) {
        Path dir = normalizeDir(start);
        while (dir != null) {
            if (isAssets(dir)) {
                return dir;
            }
            Path nested = dir.resolve("assets");
            if (isAssets(nested)) {
                return nested;
            }
            dir = dir.getParent();
        }
        return null;
    }

    private static Path normalizeDir(Path start) {
        if (start == null) {
            return null;
        }
        return Files.isRegularFile(start) ? start.getParent() : start;
    }

    private static boolean isAssets(Path dir) {
        return dir != null
                && Files.isRegularFile(dir.resolve("manifest.json"))
                && Files.isDirectory(dir.resolve("models"));
    }

    private static Path codeLocation() {
        try {
            URL location = Assets.class.getProtectionDomain().getCodeSource().getLocation();
            return location == null ? null : Path.of(location.toURI());
        } catch (URISyntaxException | RuntimeException ex) {
            return null;
        }
    }
}
