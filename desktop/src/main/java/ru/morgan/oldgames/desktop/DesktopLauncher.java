package ru.morgan.oldgames.desktop;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.ObjDoubleConsumer;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.Set;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.stb.STBImageWrite;
import org.lwjgl.system.MemoryStack;

import ru.morgan.oldgames.core.App;
import ru.morgan.oldgames.core.concurrent.Threads;
import ru.morgan.oldgames.core.game.pong.PongArena;
import ru.morgan.oldgames.core.input.Action;
import ru.morgan.oldgames.core.input.InputState;
import ru.morgan.oldgames.core.loop.FixedStep;
import ru.morgan.oldgames.core.progress.LevelRules;
import ru.morgan.oldgames.core.render.UiRenderer;
import ru.morgan.oldgames.core.save.GameInfo;
import ru.morgan.oldgames.core.save.GameRun;
import ru.morgan.oldgames.core.save.Profile;
import ru.morgan.oldgames.core.save.SaveService;
import ru.morgan.oldgames.core.screens.ContinueScreen;
import ru.morgan.oldgames.core.screens.GameIntroScreen;
import ru.morgan.oldgames.core.screens.GameSelectScreen;
import ru.morgan.oldgames.core.screens.LicensesScreen;
import ru.morgan.oldgames.core.screens.MainMenuScreen;
import ru.morgan.oldgames.core.screens.PlayScreen;
import ru.morgan.oldgames.core.screens.RecordsScreen;
import ru.morgan.oldgames.core.screens.SettingsScreen;
import ru.morgan.oldgames.core.screens.SummaryScreen;
import ru.morgan.oldgames.desktop.data.H2SaveRepository;
import ru.morgan.oldgames.desktop.gl.GlRenderer;

/** Точка входа десктопной сборки. */
public final class DesktopLauncher {

    private static final Logger LOG = Logger.getLogger(DesktopLauncher.class.getName());
    private static final int WINDOW_WIDTH = 1600;
    private static final int WINDOW_HEIGHT = 900;

    private DesktopLauncher() {
    }

    public static void main(String[] args) {
        Path dataDir = DesktopPlatform.defaultDataDir();
        Path screenshotDir = null;
        for (int i = 0; i < args.length; i++) {
            if ("--data".equals(args[i]) && i + 1 < args.length) {
                dataDir = Path.of(args[++i]);
            } else if ("--screenshot".equals(args[i]) && i + 1 < args.length) {
                screenshotDir = Path.of(args[++i]);
            }
        }
        if (screenshotDir != null) {
            runScreenshots(screenshotDir);
        } else {
            runGame(dataDir);
        }
    }

    private static void runGame(Path dataDir) {
        DesktopPlatform platform = new DesktopPlatform(dataDir);
        DesktopWindow window = null;
        GlRenderer renderer = null;
        H2SaveRepository repository = null;
        SaveService saves = null;
        App app = null;
        try {
            window = new DesktopWindow(WINDOW_WIDTH, WINDOW_HEIGHT, "Old Games", true);
            platform.attach(window);
            renderer = new GlRenderer(window);
            repository = H2SaveRepository.openFile(dataDir);
            saves = new SaveService(repository, Threads.singleThread("oldgames-save"));
            app = new App(platform, saves);
            app.screens().push(new ru.morgan.oldgames.core.screens.BootScreen(app));
            runLoop(app, window, renderer);
        } catch (RuntimeException ex) {
            LOG.log(Level.SEVERE, "Не удалось запустить игру", ex);
        } finally {
            if (app != null) {
                app.close();
            } else if (saves != null) {
                saves.close();
            } else if (repository != null) {
                repository.close();
            }
            if (renderer != null) {
                renderer.dispose();
            }
            if (window != null) {
                window.close();
            }
        }
    }

    private static void runLoop(App app, DesktopWindow window, GlRenderer renderer) {
        FixedStep fixedStep = new FixedStep();
        long previousNanos = System.nanoTime();
        while (app.running() && !window.shouldClose()) {
            long frameStart = System.nanoTime();
            window.pollEvents();
            double frameTime = (frameStart - previousNanos) / 1_000_000_000d;
            previousNanos = frameStart;
            app.tick();
            renderer.refreshViewport();
            UiRenderer ui = renderer.ui();
            double alpha = advanceSteps(fixedStep, frameTime, window::pollInput,
                    (input, step) -> app.screens().update(step, input, ui));
            app.screens().render(renderer, alpha);
            app.runPosted();
            window.swapBuffers();
            limitFps(app.settings().fpsLimit(), frameStart);
        }
    }

    /**
     * Выполняет шаги фиксированного кадра, опрашивая ввод на каждом шаге.
     * На дисплеях 120–165 Гц часть кадров не содержит шага симуляции; опрос
     * раз в кадр терял бы в них одноразовое нажатие, а опрос на шаге доставляет
     * его ровно один раз.
     */
    static double advanceSteps(FixedStep fixedStep, double frameTime,
                               Supplier<InputState> pollInput,
                               ObjDoubleConsumer<InputState> step) {
        return fixedStep.advance(frameTime, dt -> step.accept(pollInput.get(), dt));
    }

    private static void limitFps(int limit, long frameStartNanos) {
        if (limit <= 0) {
            return;
        }
        long targetNanos = 1_000_000_000L / limit;
        long elapsed = System.nanoTime() - frameStartNanos;
        long remaining = targetNanos - elapsed;
        if (remaining <= 0L) {
            return;
        }
        try {
            Thread.sleep(remaining / 1_000_000L, (int) (remaining % 1_000_000L));
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Снимает экраны в PNG без игрока: окно скрыто, БД in-memory. Режим служит и
     * дымовым тестом рендера (шейдеры, атлас шрифта, сцена).
     */
    private static void runScreenshots(Path outputDir) {
        ManualClock manualClock = new ManualClock();
        DesktopPlatform platform = new DesktopPlatform(outputDir, manualClock);
        try {
            Files.createDirectories(outputDir);
        } catch (IOException ex) {
            throw new IllegalStateException("Не удалось создать каталог скриншотов", ex);
        }
        DesktopWindow window = null;
        GlRenderer renderer = null;
        H2SaveRepository repository = null;
        SaveService saves = null;
        App app = null;
        try {
            window = new DesktopWindow(WINDOW_WIDTH, WINDOW_HEIGHT, "Old Games", false);
            platform.attach(window);
            renderer = new GlRenderer(window);
            repository = H2SaveRepository.openMemory("screenshots");
            saves = new SaveService(repository, Runnable::run);
            app = new App(platform, saves);

            Profile profile = repository.loadOrCreateProfile();
            seedData(repository, profile.id());
            app.setProfile(profile);

            app.screens().push(new MainMenuScreen(app));
            pump(app, renderer, manualClock, 8);
            capture(window, outputDir.resolve("01-main-menu.png"));
            pressCancel(app, renderer, manualClock);
            pump(app, renderer, manualClock, 2);
            capture(window, outputDir.resolve("01b-confirm-exit.png"));
            pressCancel(app, renderer, manualClock);
            pump(app, renderer, manualClock, 2);

            app.screens().push(new GameSelectScreen(app));
            pump(app, renderer, manualClock, 8);
            capture(window, outputDir.resolve("02-game-select.png"));

            GameInfo pong = repository.findGames().stream()
                    .filter(info -> "PONG".equals(info.code()))
                    .findFirst()
                    .orElseThrow();
            app.screens().push(new GameIntroScreen(app, pong));
            pump(app, renderer, manualClock, 8);
            capture(window, outputDir.resolve("02b-pong-intro.png"));
            app.screens().pop();

            app.screens().push(new RecordsScreen(app));
            pump(app, renderer, manualClock, 8);
            capture(window, outputDir.resolve("03-records.png"));

            app.screens().push(new SettingsScreen(app));
            pump(app, renderer, manualClock, 4);
            capture(window, outputDir.resolve("04-settings.png"));
            // Кнопка сброса в правой колонке: её левый верхний угол при 1600×900
            // всегда в (820, 332), ширина не меньше 180 dp.
            clickAt(app, renderer, manualClock, 910f, 353f);
            pump(app, renderer, manualClock, 2);
            capture(window, outputDir.resolve("04a-confirm-reset.png"));
            app.screens().pop();

            app.screens().push(new ContinueScreen(app));
            pump(app, renderer, manualClock, 8);
            capture(window, outputDir.resolve("04b-continue.png"));
            pressKey(app, renderer, manualClock, Action.MOVE_DOWN);
            pressKey(app, renderer, manualClock, Action.MOVE_DOWN);
            pressKey(app, renderer, manualClock, Action.MOVE_DOWN);
            pressConfirm(app, renderer, manualClock);
            pump(app, renderer, manualClock, 2);
            capture(window, outputDir.resolve("04b2-confirm-delete.png"));
            app.screens().pop();

            app.screens().push(new GameIntroScreen(app, pong));
            pump(app, renderer, manualClock, 8);
            capture(window, outputDir.resolve("04c-game-intro.png"));
            pressKey(app, renderer, manualClock, Action.MOVE_DOWN);
            pressKey(app, renderer, manualClock, Action.MOVE_DOWN);
            pressConfirm(app, renderer, manualClock);
            pump(app, renderer, manualClock, 2);
            capture(window, outputDir.resolve("04c2-confirm-restart.png"));
            pressCancel(app, renderer, manualClock);
            pump(app, renderer, manualClock, 2);
            app.screens().pop();

            app.screens().push(new LicensesScreen(app));
            pump(app, renderer, manualClock, 3);
            capture(window, outputDir.resolve("04d-licenses.png"));
            app.screens().pop();

            GameRun active = repository.findInProgressRuns(profile.id()).get(0);
            app.runs().resume(active.id()).join();
            app.screens().push(new PlayScreen(app));
            // Отсчёт старта: здесь видно название фичи уровня и множитель.
            pumpPlay(app, renderer, manualClock, 30, false);
            capture(window, outputDir.resolve("05a-countdown.png"));
            // Начало первого розыгрыша: маг вскидывает руку, из ладони
            // вырывается пламя, а новый мяч ещё не оторвался от руки.
            pumpPlay(app, renderer, manualClock, 155, false);
            capture(window, outputDir.resolve("05-pong.png"));
            // Голос «Сражайтесь!» и огненная надпись в начале розыгрыша —
            // через 0,15 с после начала подготовки мяча.
            pumpPlayUntilAnnouncement(app, renderer, manualClock, 0.15f);
            capture(window, outputDir.resolve("05fight.png"));
            // Новый мяч вспыхивает в ладони и летит из руки мага в центр.
            pumpPlay(app, renderer, manualClock, 8, false);
            capture(window, outputDir.resolve("05f0-conjure-hand.png"));
            pumpPlay(app, renderer, manualClock, 16, false);
            capture(window, outputDir.resolve("05f1-conjure-flight.png"));
            pumpPlay(app, renderer, manualClock, 16, false);
            capture(window, outputDir.resolve("05f2-conjure-arrive.png"));
            // Мяч после отскока от стола: на столе виден V-образный след, а
            // тень сжалась под мячом.
            pumpPlay(app, renderer, manualClock, 44, false);
            capture(window, outputDir.resolve("05l-floor-bounce.png"));
            // Гол (0:1): мяч улетает, а маг поднимает руку со стороны того,
            // кому присуждено очко; очко летит в HUD.
            pumpPlayUntilAward(app, renderer, manualClock, 0f);
            capture(window, outputDir.resolve("05j-goal.png"));
            pumpPlayUntilAward(app, renderer, manualClock, 0.18f);
            capture(window, outputDir.resolve("05j2-goal-exit.png"));
            pumpPlayUntilAward(app, renderer, manualClock, 0.34f);
            capture(window, outputDir.resolve("05j3-goal-offscreen.png"));
            pumpPlayUntilAward(app, renderer, manualClock, 0.62f);
            capture(window, outputDir.resolve("05m-award-palm.png"));
            pumpPlayUntilAward(app, renderer, manualClock, 0.92f);
            capture(window, outputDir.resolve("05n-award-flight.png"));
            pumpPlayUntilAward(app, renderer, manualClock, 1.30f);
            capture(window, outputDir.resolve("05o-award-hud.png"));
            pumpPlayUntilAward(app, renderer, manualClock, 1.60f);
            capture(window, outputDir.resolve("05p-award-hold.png"));
            // Следующий розыгрыш: снова голос и огненная надпись.
            pumpPlayUntilAnnouncement(app, renderer, manualClock, 0.15f);
            capture(window, outputDir.resolve("05fight2.png"));
            // Тот же кадр без параллакса: видно вклад height-карт, а не normal map.
            app.settings().setParallax(false);
            app.screens().render(renderer, 0.5d);
            capture(window, outputDir.resolve("05e-parallax-off.png"));
            app.settings().setParallax(true);
            // Крупный план каменного пола у канделябра: на косом ракурсе видно,
            // даёт ли height-карта рельеф или только сдвигает рисунок. Кадры
            // «с параллаксом» и «без» сняты одной и той же камерой.
            renderer.setParallaxEnabled(true);
            captureFloorDetail(app, renderer, window, outputDir,
                    "05f-floor-detail.png");
            renderer.setParallaxEnabled(false);
            captureFloorDetail(app, renderer, window, outputDir,
                    "05f-floor-detail-off.png");
            renderer.setParallaxEnabled(true);
            // Кадр через 0,38 с после подачи: мяч отскакивает от правого щита,
            // видны выпад щитом и искры на кромке.
            pumpPlay(app, renderer, manualClock, 23, false);
            capture(window, outputDir.resolve("05b-pong-bash.png"));
            // Камера вслед за мячом: тот же розыгрыш, мяч у игрока и у ИИ.
            // Пять и девятнадцать шагов по десять кадров — кадры, на которых
            // мяч ближе всего к левому и правому щиту.
            for (int step = 1; step <= 5; step++) {
                pumpPlay(app, renderer, manualClock, 10, false);
            }
            capture(window, outputDir.resolve("05c-camera-player.png"));
            for (int step = 6; step <= 19; step++) {
                pumpPlay(app, renderer, manualClock, 10, false);
                if (step == 8) {
                    // Мяч ударился о «магическую» стенку: голубая волна.
                    capture(window, outputDir.resolve("05k-wall-wave.png"));
                } else if (step == 9) {
                    capture(window, outputDir.resolve("05k2-wall-wave.png"));
                }
            }
            capture(window, outputDir.resolve("05d-camera-ai.png"));

            pumpPlay(app, renderer, manualClock, 1, true);
            pump(app, renderer, manualClock, 3);
            capture(window, outputDir.resolve("06-pause.png"));

            // Супер-удар: свежий уровень, пробел в поле удара. Тайминг
            // детерминирован (seed 777, уровень 4), поэтому кадры фиксированы.
            app.screens().replace(new PlayScreen(app));
            pump(app, renderer, manualClock, 181);
            pumpPlaySuper(app, renderer, manualClock, 300, window, outputDir);

            app.screens().replace(new PlayScreen(app));
            pump(app, renderer, manualClock, 4800);
            capture(window, outputDir.resolve("07-result.png"));

            // Жизни: пассивный игрок проигрывает матч, «Повторить» тратит
            // следующую жизнь. Первый результат уже снят выше (жизней 2),
            // после двух повторов остаток 0 — экран «Жизни закончились».
            confirmFirstOverlayButton(app, renderer, manualClock);
            pump(app, renderer, manualClock, 5000);
            confirmFirstOverlayButton(app, renderer, manualClock);
            pump(app, renderer, manualClock, 5000);
            capture(window, outputDir.resolve("07b-game-over.png"));

            // «Начать с 1 уровня»: новое прохождение, полный запас жизней.
            confirmFirstOverlayButton(app, renderer, manualClock);
            pump(app, renderer, manualClock, 20);
            capture(window, outputDir.resolve("07c-new-run.png"));

            captureSummary(app, renderer, manualClock, window, repository, profile, outputDir);
            captureResetCounter(app, renderer, window, manualClock, repository, profile, outputDir);
            captureEnglishFight(app, renderer, manualClock, window, repository, profile, outputDir);
            captureMageLookFrames(app, renderer, manualClock, window, repository, profile, outputDir);
        } catch (RuntimeException ex) {
            LOG.log(Level.SEVERE, "Не удалось снять скриншоты", ex);
            throw ex;
        } finally {
            if (app != null) {
                app.close();
            } else if (saves != null) {
                saves.close();
            } else if (repository != null) {
                repository.close();
            }
            if (renderer != null) {
                renderer.dispose();
            }
            if (window != null) {
                window.close();
            }
        }
    }

    /**
     * Ставит фокус на первую кнопку оверлея и нажимает её: так сценарий
     * проходит по кнопкам результата без мыши.
     */
    private static void confirmFirstOverlayButton(App app, GlRenderer renderer,
                                                  ManualClock clock) {
        press(app, renderer, clock, new InputState(0f, 0f, 0.5f, 0.5f,
                false, false, false, Set.of(Action.MOVE_DOWN), Set.of()));
        press(app, renderer, clock, new InputState(0f, 0f, 0.5f, 0.5f,
                true, false, false, Set.of(), Set.of()));
    }

    private static void press(App app, GlRenderer renderer, ManualClock clock,
                              InputState input) {
        FixedStep fixedStep = new FixedStep();
        UiRenderer ui = renderer.ui();
        renderer.refreshViewport();
        clock.advance(1d / 60d);
        app.tick();
        fixedStep.advance(1d / 60d, step -> app.screens().update(step, input, ui));
        app.screens().render(renderer, 0.5d);
        app.runPosted();
    }

    private static void pressKey(App app, GlRenderer renderer, ManualClock clock,
                                 Action action) {
        press(app, renderer, clock, new InputState(0f, 0f, 0.5f, 0.5f,
                false, false, false, Set.of(action), Set.of()));
    }

    private static void pressConfirm(App app, GlRenderer renderer, ManualClock clock) {
        press(app, renderer, clock, new InputState(0f, 0f, 0.5f, 0.5f,
                true, false, false, Set.of(), Set.of()));
    }

    private static void pressCancel(App app, GlRenderer renderer, ManualClock clock) {
        press(app, renderer, clock, new InputState(0f, 0f, 0.5f, 0.5f,
                false, true, false, Set.of(), Set.of()));
    }

    private static void clickAt(App app, GlRenderer renderer, ManualClock clock,
                                float dpX, float dpY) {
        renderer.refreshViewport();
        UiRenderer ui = renderer.ui();
        press(app, renderer, clock, new InputState(0f, 0f,
                dpX / ui.width(), dpY / ui.height(),
                false, false, false, Set.of(Action.CLICK), Set.of()));
    }

    /**
     * Итоги после 10-го уровня: прохождение дозаполняется в хранилище, чтобы
     * таблица уровней и новый рекорд были настоящими, а не нарисованными.
     */
    private static void captureSummary(App app, GlRenderer renderer, ManualClock clock,
                                       DesktopWindow window, H2SaveRepository repository,
                                       Profile profile, Path outputDir) {
        app.runs().clearActive();
        GameRun run = repository.startRun(profile.id(), "PONG", 2024L);
        app.runs().resume(run.id()).join();
        for (int level = 1; level <= LevelRules.LEVEL_COUNT; level++) {
            repository.completeLevel(run.id(), level,
                    LevelRules.target(level) + 1_000L, 42_000L, 1);
        }
        app.screens().reset(new SummaryScreen(app, true));
        pump(app, renderer, clock, 8);
        capture(window, outputDir.resolve("08-summary.png"));
    }

    /**
     * Сброс прогресса и счётчик «Продолжить (N)». Сценарий повторяет путь
     * игрока: меню с одним незаконченным прохождением → настройки → сброс →
     * назад в меню. Сброс идёт через те же сервисы, что и кнопка «Сбросить».
     */
    private static void captureResetCounter(App app, GlRenderer renderer, DesktopWindow window,
                                            ManualClock clock, H2SaveRepository repository,
                                            Profile profile, Path outputDir) {
        repository.resetProgress(profile.id());
        repository.startRun(profile.id(), "PONG", 777L);
        app.runs().clearActive();
        app.screens().reset(new MainMenuScreen(app));
        pump(app, renderer, clock, 8);
        capture(window, outputDir.resolve("09a-menu-with-progress.png"));

        app.screens().push(new SettingsScreen(app));
        pump(app, renderer, clock, 4);
        app.runs().clearActive();
        app.saves().resetProgress(profile.id()).join();
        capture(window, outputDir.resolve("09b-settings-reset-done.png"));
        app.screens().pop();
        pump(app, renderer, clock, 8);
        capture(window, outputDir.resolve("09c-menu-after-reset.png"));

        app.screens().push(new ContinueScreen(app));
        pump(app, renderer, clock, 8);
        capture(window, outputDir.resolve("09d-continue-after-reset.png"));
    }

    /**
     * Английская версия: на старте розыгрыша на экране «Fight!» (вместо
     * «Сражайтесь!») и играет английский голосовой эффект. Кадр снят с тем же
     * окном, темой и сценой, что и русский анонс.
     */
    private static void captureEnglishFight(App app, GlRenderer renderer, ManualClock clock,
                                            DesktopWindow window, H2SaveRepository repository,
                                            Profile profile, Path outputDir) {
        app.strings().setLanguage("en");
        app.runs().clearActive();
        GameRun run = repository.startRun(profile.id(), "PONG", 777L);
        app.runs().resume(run.id()).join();
        app.screens().reset(new PlayScreen(app));
        pumpPlay(app, renderer, clock, 30, false);
        pumpPlayUntilAnnouncement(app, renderer, clock, 0.15f);
        capture(window, outputDir.resolve("05fight-en.png"));
        app.strings().setLanguage("ru");
        app.runs().leaveSession();
    }

    /**
     * Крупный план каменного пола: проверка рельефа height-карты, а не только
     * сдвига рисунка. Камера стоит у напольного канделябра — там пол освещён.
     */
    /**
     * Кадры одного розыгрыша для сравнения слежения мага за мячом: игрок ведёт
     * ракетку за мячом, кадры снимаются каждые 12 кадров после подачи, чтобы
     * поймать мяч у левого и правого краёв арены при одинаковом сценарии.
     */
    private static void captureMageLookFrames(App app, GlRenderer renderer,
                                              ManualClock clock, DesktopWindow window,
                                              H2SaveRepository repository, Profile profile,
                                              Path outputDir) {
        app.strings().setLanguage("ru");
        app.runs().clearActive();
        GameRun run = repository.startRun(profile.id(), "PONG", 777L);
        app.runs().resume(run.id()).join();
        app.screens().reset(new PlayScreen(app));
        FixedStep fixedStep = new FixedStep();
        UiRenderer ui = renderer.ui();
        int saved = 0;
        for (int frame = 0; frame < 520; frame++) {
            renderer.refreshViewport();
            clock.advance(1d / 60d);
            app.tick();
            float ballY = app.screens().top() instanceof PlayScreen play
                    ? play.ballCourtY() : Float.NaN;
            // До старта розыгрыша (отсчёт и подготовка подачи) держим ракетку
            // по центру, чтобы оба прогона сравнения стартовали одинаково.
            float pointerY = frame < 240 || Float.isNaN(ballY) ? 0.5f
                    : 0.5f + ballY / (2f * PongArena.HALF_WIDTH);
            InputState input = new InputState(0f, 0f, 0.5f, pointerY,
                    false, false, false, Set.of(), Set.of());
            fixedStep.advance(1d / 60d,
                    step -> app.screens().update(step, input, ui));
            app.screens().render(renderer, 0.5d);
            app.runPosted();
            // Кадры после того, как клип fight доигран в обоих билдах, но
            // мяч ещё в розыгрыше: так сравниваются только повороты головы.
            if (frame >= 354 && frame < 474 && (frame - 354) % 6 == 0) {
                capture(window, outputDir.resolve(
                        String.format("look-%02d.png", saved++)));
            }
        }
        app.runs().leaveSession();
    }

    private static void captureFloorDetail(App app, GlRenderer renderer,
                                           DesktopWindow window, Path outputDir,
                                           String name) {
        app.hall().camera().set(-10.5f, 0.55f, 14.5f,
                -11.5f, -1.5f, 9.0f).fov(52f).clip(0.1f, 120f);
        renderer.beginFrame();
        app.hall().draw(renderer, app.timeSeconds());
        renderer.endFrame();
        capture(window, outputDir.resolve(name));
    }

    private static void seedData(H2SaveRepository repository, long profileId) {
        GameRun completed = repository.startRun(profileId, "PONG", 42L);
        for (int level = 1; level <= LevelRules.LEVEL_COUNT; level++) {
            repository.completeLevel(completed.id(), level,
                    LevelRules.target(level) + 75L, 48_000L, 1);
        }
        GameRun active = repository.startRun(profileId, "PONG", 777L);
        for (int level = 1; level <= 3; level++) {
            repository.completeLevel(active.id(), level,
                    LevelRules.target(level) + 120L, 41_000L, 1);
        }
    }

    private static void pump(App app, GlRenderer renderer, ManualClock clock, int frames) {
        FixedStep fixedStep = new FixedStep();
        UiRenderer ui = renderer.ui();
        for (int frame = 0; frame < frames; frame++) {
            renderer.refreshViewport();
            clock.advance(1d / 60d);
            app.tick();
            fixedStep.advance(1d / 60d,
                    step -> app.screens().update(step, InputState.IDLE, ui));
            app.screens().render(renderer, 0.5d);
            app.runPosted();
        }
    }

    /** Крутит игру, пока не наступит нужный возраст сцены вручения очка. */
    private static void pumpPlayUntilAward(App app, GlRenderer renderer, ManualClock clock,
                                           float targetAge) {
        FixedStep fixedStep = new FixedStep();
        UiRenderer ui = renderer.ui();
        for (int frame = 0; frame < 900; frame++) {
            float age = app.screens().top() instanceof PlayScreen play
                    ? play.awardAge() : -1f;
            if (age >= targetAge) {
                return;
            }
            pumpPlayFrame(app, renderer, clock, fixedStep, ui, frame, false);
        }
        throw new IllegalStateException("Сцена вручения очка не началась");
    }

    /** Крутит игру, пока не наступит нужный возраст огненного анонса розыгрыша. */
    private static void pumpPlayUntilAnnouncement(App app, GlRenderer renderer,
                                                  ManualClock clock, float targetAge) {
        FixedStep fixedStep = new FixedStep();
        UiRenderer ui = renderer.ui();
        for (int frame = 0; frame < 1200; frame++) {
            float age = app.screens().top() instanceof PlayScreen play
                    ? play.announcementAge() : -1f;
            if (age >= targetAge) {
                return;
            }
            pumpPlayFrame(app, renderer, clock, fixedStep, ui, frame, false);
        }
        throw new IllegalStateException("Огненный анонс розыгрыша не начался");
    }

    private static void pumpPlayFrame(App app, GlRenderer renderer, ManualClock clock,
                                      FixedStep fixedStep, UiRenderer ui, int frame,
                                      boolean pause) {
        renderer.refreshViewport();
        clock.advance(1d / 60d);
        app.tick();
        float pointerY = 0.5f + 0.35f * (float) Math.sin(frame / 22d);
        InputState input = new InputState(0f, 0f, 0.5f, pointerY,
                false, false, pause, Set.of(), Set.of());
        fixedStep.advance(1d / 60d, step -> app.screens().update(step, input, ui));
        app.screens().render(renderer, 0.5d);
        app.runPosted();
    }

    private static void pumpPlay(App app, GlRenderer renderer, ManualClock clock, int frames, boolean pause) {
        FixedStep fixedStep = new FixedStep();
        UiRenderer ui = renderer.ui();
        for (int frame = 0; frame < frames; frame++) {
            renderer.refreshViewport();
            clock.advance(1d / 60d);
            app.tick();
            float pointerY = 0.5f + 0.35f * (float) Math.sin(frame / 22d);
            InputState input = new InputState(0f, 0f, 0.5f, pointerY,
                    false, false, pause, Set.of(), Set.of());
            fixedStep.advance(1d / 60d, step -> app.screens().update(step, input, ui));
            app.screens().render(renderer, 0.5d);
            app.runPosted();
        }
    }

    /**
     * Розыгрыш с зажатым пробелом: ракетка ведётся за мячом, поэтому первый же
     * принятый мяч становится прямым супер-ударом. Кадры замаха, удара и
     * прямого шлейфа сняты на детерминированном сценарии (seed 777, уровень 4).
     */
    private static void pumpPlaySuper(App app, GlRenderer renderer, ManualClock clock,
                                      int frames, DesktopWindow window, Path outputDir) {
        FixedStep fixedStep = new FixedStep();
        UiRenderer ui = renderer.ui();
        for (int frame = 0; frame < frames; frame++) {
            renderer.refreshViewport();
            clock.advance(1d / 60d);
            app.tick();
            // Игрок ведёт ракетку за мячом и держит пробел: любой принятый
            // мяч сразу становится прямым супер-ударом.
            float ballY = app.screens().top() instanceof PlayScreen play
                    ? play.ballCourtY() : Float.NaN;
            float pointerY = Float.isNaN(ballY) ? 0.5f
                    : 0.5f + ballY / (2f * PongArena.HALF_WIDTH);
            InputState input = new InputState(0f, 0f, 0.5f, pointerY,
                    false, false, false, Set.of(Action.FIRE), Set.of());
            fixedStep.advance(1d / 60d, step -> app.screens().update(step, input, ui));
            app.screens().render(renderer, 0.5d);
            app.runPosted();
            if (frame == 220) {
                capture(window, outputDir.resolve("05s-super-charge.png"));
            } else if (frame == 240) {
                capture(window, outputDir.resolve("05t-super-strike.png"));
            } else if (frame == 258) {
                // 0,3 с после контакта на 240-м: третий ключ (выпад) теперь
                // на 10-м кадре клипа, поэтому тут уже выпад, а не замах.
                capture(window, outputDir.resolve("05h3-super-strike-fast.png"));
            } else if (frame == 260) {
                capture(window, outputDir.resolve("05u-super-trail.png"));
            }
        }
    }

    private static void capture(DesktopWindow window, Path path) {
        int width = window.framebufferWidth();
        int height = window.framebufferHeight();
        ByteBuffer buffer = BufferUtils.createByteBuffer(width * height * 4);
        GL11.glReadBuffer(GL11.GL_BACK);
        GL11.glReadPixels(0, 0, width, height, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buffer);
        ByteBuffer flipped = BufferUtils.createByteBuffer(width * height * 4);
        byte[] row = new byte[width * 4];
        for (int y = 0; y < height; y++) {
            buffer.position((height - 1 - y) * width * 4);
            buffer.get(row);
            flipped.put(row);
        }
        flipped.flip();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer name = stack.UTF8(path.toString());
            boolean written = STBImageWrite.stbi_write_png(name, width, height, 4, flipped,
                    width * 4);
            if (!written) {
                throw new IllegalStateException("Не удалось записать PNG: " + path);
            }
        }
        LOG.info(() -> "Скриншот: " + path);
    }
}
