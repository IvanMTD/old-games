package ru.morgan.oldgames.desktop;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;

import ru.morgan.oldgames.core.platform.Audio;
import ru.morgan.oldgames.core.platform.Clock;
import ru.morgan.oldgames.core.platform.DisplaySettings;
import ru.morgan.oldgames.core.platform.Platform;
import ru.morgan.oldgames.core.platform.SilentAudio;
import ru.morgan.oldgames.core.platform.Storage;
import ru.morgan.oldgames.core.platform.SystemClock;

/** Десктопная платформа: каталог данных, монотонные часы, окно и звук-заглушка. */
public final class DesktopPlatform implements Platform {

    private final Path dataDir;
    private final Clock clock;
    private final Audio audio = new SilentAudio();
    private final Storage storage;

    private DesktopWindow window;

    public DesktopPlatform(Path dataDir) {
        this(dataDir, new SystemClock());
    }

    /** Часы можно подменить в режиме скриншотов, чтобы таймер уровня шёл по симуляции. */
    public DesktopPlatform(Path dataDir, Clock clock) {
        this.dataDir = dataDir;
        this.clock = clock;
        this.storage = () -> dataDir;
    }

    public void attach(DesktopWindow desktopWindow) {
        this.window = desktopWindow;
    }

    @Override
    public String name() {
        return "desktop";
    }

    @Override
    public boolean touch() {
        return false;
    }

    @Override
    public Storage storage() {
        return storage;
    }

    @Override
    public Clock clock() {
        return clock;
    }

    @Override
    public Audio audio() {
        return audio;
    }

    @Override
    public void applyDisplay(DisplaySettings settings) {
        if (window != null) {
            window.applyDisplay(settings);
        }
    }

    @Override
    public void requestQuit() {
        if (window != null) {
            window.requestClose();
        }
    }

    /** Путь данных по правилам docs/02-database.md §4.1. */
    public static Path defaultDataDir() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (os.contains("win")) {
            String appData = System.getenv("APPDATA");
            Path base = appData == null || appData.isBlank()
                    ? Paths.get(System.getProperty("user.home"), "AppData", "Roaming")
                    : Paths.get(appData);
            return base.resolve("OldGames").resolve("data");
        }
        if (os.contains("mac")) {
            return Paths.get(System.getProperty("user.home"), "Library",
                    "Application Support", "OldGames", "data");
        }
        String xdg = System.getenv("XDG_DATA_HOME");
        Path base = xdg == null || xdg.isBlank()
                ? Paths.get(System.getProperty("user.home"), ".local", "share")
                : Paths.get(xdg);
        return base.resolve("OldGames").resolve("data");
    }
}
