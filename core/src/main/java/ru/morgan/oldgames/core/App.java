package ru.morgan.oldgames.core;

import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.logging.Level;
import java.util.logging.Logger;

import ru.morgan.oldgames.core.game.GameRegistry;
import ru.morgan.oldgames.core.i18n.Strings;
import ru.morgan.oldgames.core.platform.Platform;
import ru.morgan.oldgames.core.progress.RunService;
import ru.morgan.oldgames.core.render.Hall;
import ru.morgan.oldgames.core.save.Profile;
import ru.morgan.oldgames.core.save.SaveService;
import ru.morgan.oldgames.core.screen.ScreenManager;
import ru.morgan.oldgames.core.settings.Settings;
import ru.morgan.oldgames.core.ui.Theme;

/**
 * Точка сборки ядра: сервисы, стек экранов, настройки и очередь действий,
 * которые нужно выполнить после кадра (навигация из UI).
 */
public final class App implements AutoCloseable {

    public static final String VERSION = "0.1.0";

    private static final Logger LOG = Logger.getLogger(App.class.getName());

    private final Platform platform;
    private final SaveService saves;
    private final GameRegistry games;
    private final RunService runs;
    private final Strings strings;
    private final Settings settings;
    private final ScreenManager screens;
    private final Hall hall = new Hall();
    private final Theme theme = Theme.DEFAULT;
    private final ConcurrentLinkedQueue<Runnable> posted = new ConcurrentLinkedQueue<>();

    private volatile boolean running = true;
    private volatile long profileId = -1L;

    public App(Platform platform, SaveService saves) {
        this.platform = platform;
        this.saves = saves;
        this.strings = new Strings(Strings.RU);
        this.settings = new Settings(saves, platform, strings);
        this.games = GameRegistry.standard();
        this.runs = new RunService(saves, games, platform.clock(), platform.audio(),
                strings::language);
        this.screens = new ScreenManager(this);
    }

    public Platform platform() {
        return platform;
    }

    public SaveService saves() {
        return saves;
    }

    public GameRegistry games() {
        return games;
    }

    public RunService runs() {
        return runs;
    }

    public Strings strings() {
        return strings;
    }

    public Settings settings() {
        return settings;
    }

    public ScreenManager screens() {
        return screens;
    }

    public Hall hall() {
        return hall;
    }

    public Theme theme() {
        return theme;
    }

    public void setProfile(Profile profile) {
        this.profileId = profile.id();
    }

    /** Идентификатор локального профиля (загружается на экране Boot). */
    public long profileId() {
        long id = profileId;
        if (id <= 0L) {
            throw new IllegalStateException("Профиль ещё не загружен");
        }
        return id;
    }

    public double timeSeconds() {
        return platform.clock().nowSeconds();
    }

    /** Выполняет действие после кадра, из любого потока. */
    public void post(Runnable action) {
        posted.add(action);
    }

    /** Вызывается циклом после отрисовки кадра. */
    public void runPosted() {
        Runnable action;
        while ((action = posted.poll()) != null) {
            try {
                action.run();
            } catch (RuntimeException ex) {
                LOG.log(Level.SEVERE, "Ошибка отложенного действия", ex);
            }
        }
    }

    /** Вызывается циклом перед обновлением экранов. */
    public void tick() {
        settings.flushIfDue(System.nanoTime());
    }

    public boolean running() {
        return running;
    }

    public void exit() {
        running = false;
        platform.requestQuit();
    }

    @Override
    public void close() {
        settings.saveNow();
        runs.leaveSession();
        saves.close();
        platform.audio().close();
    }
}
