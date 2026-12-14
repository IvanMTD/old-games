package ru.morgan.oldgames.core.screens;

import ru.morgan.oldgames.core.App;
import ru.morgan.oldgames.core.game.HudModel;
import ru.morgan.oldgames.core.game.LevelConfig;
import ru.morgan.oldgames.core.game.LevelOutcome;
import ru.morgan.oldgames.core.input.InputState;
import ru.morgan.oldgames.core.platform.Audio;
import ru.morgan.oldgames.core.progress.GameSession;
import ru.morgan.oldgames.core.progress.LevelReport;
import ru.morgan.oldgames.core.progress.ScorePart;
import ru.morgan.oldgames.core.progress.Verdict;
import ru.morgan.oldgames.core.render.FontFace;
import ru.morgan.oldgames.core.render.Renderer;
import ru.morgan.oldgames.core.render.TextAlign;
import ru.morgan.oldgames.core.render.UiArt;
import ru.morgan.oldgames.core.render.UiRenderer;
import ru.morgan.oldgames.core.render.UiSurface;
import ru.morgan.oldgames.core.save.GameRun;
import ru.morgan.oldgames.core.save.SaveFailures;
import ru.morgan.oldgames.core.screen.Screen;
import ru.morgan.oldgames.core.ui.Rect;
import ru.morgan.oldgames.core.ui.Theme;
import ru.morgan.oldgames.core.ui.UiButton;
import ru.morgan.oldgames.core.ui.UiLabel;
import ru.morgan.oldgames.core.ui.UiLayer;
import ru.morgan.oldgames.core.ui.UiPanel;
import ru.morgan.oldgames.core.util.Format;

/**
 * Игровой экран: отсчёт, HUD, пауза, сохранение чекпойнта и результат уровня.
 * Игра рисует только сцену; HUD, проверка порога и запись — у ядра.
 */
public final class PlayScreen implements Screen {

    private enum State {
        COUNTDOWN,
        PLAYING,
        PAUSED,
        SAVING,
        RESULT,
        SAVE_ERROR
    }

    private static final float COUNTDOWN_SECONDS = 3.0f;

    private final App app;
    private final UiLayer overlay = new UiLayer();

    private GameSession session;
    private State state = State.COUNTDOWN;
    private float countdown = COUNTDOWN_SECONDS;
    private LevelReport report;
    private long submittedTimeMs;
    private String saveError = "";
    private String actionError = "";
    private boolean startingAgain;

    private boolean overlayDirty = true;
    private float overlayWidth = -1f;
    private float overlayHeight = -1f;

    public PlayScreen(App app) {
        this.app = app;
    }

    @Override
    public void onShow() {
        app.platform().audio().setMusic(Audio.MusicTrack.BATTLE);
        if (session == null) {
            startLevel();
        }
    }

    private void startLevel() {
        session = app.runs().beginLevel();
        session.start();
        state = State.COUNTDOWN;
        countdown = COUNTDOWN_SECONDS;
        report = null;
        saveError = "";
        actionError = "";
        startingAgain = false;
        overlayDirty = true;
    }

    private void restartLevel() {
        if (session.training()) {
            session = app.runs().beginTraining(session.config().levelNo());
        } else {
            session = app.runs().restartLevel();
        }
        session.start();
        state = State.COUNTDOWN;
        countdown = COUNTDOWN_SECONDS;
        report = null;
        saveError = "";
        actionError = "";
        startingAgain = false;
        overlayDirty = true;
    }

    @Override
    public void update(double dt, InputState input, UiRenderer ui) {
        ensureOverlay(ui);
        switch (state) {
            case COUNTDOWN -> {
                countdown -= (float) dt;
                if (countdown <= 0f) {
                    state = State.PLAYING;
                    session.markTimerStarted();
                }
            }
            case PLAYING -> {
                if (pausePressed(input)) {
                    state = State.PAUSED;
                    session.pauseTimer();
                    overlayDirty = true;
                    return;
                }
                session.update(dt, input);
                LevelOutcome outcome = session.outcome();
                if (outcome.finished()) {
                    submit(outcome);
                }
            }
            case PAUSED -> {
                if (pausePressed(input)) {
                    state = State.PLAYING;
                    session.resumeTimer();
                    overlayDirty = true;
                } else {
                    overlay.update(input, ui);
                }
            }
            case RESULT -> {
                overlay.update(input, ui);
                if (input.cancel() || input.isPressed(ru.morgan.oldgames.core.input.Action.CANCEL)) {
                    goToMenu();
                }
            }
            case SAVE_ERROR -> overlay.update(input, ui);
            case SAVING -> {
                // Ждём чекпойнт; ввод не обрабатываем.
            }
        }
    }

    private boolean pausePressed(InputState input) {
        return input.pause()
                || input.isPressed(ru.morgan.oldgames.core.input.Action.PAUSE);
    }

    private void submit(LevelOutcome outcome) {
        if (state == State.SAVING || state == State.RESULT) {
            return;
        }
        submittedTimeMs = session.elapsedMillis();
        state = State.SAVING;
        overlayDirty = true;
        app.runs().submit(session, submittedTimeMs).whenComplete((result, failure) ->
                app.post(() -> {
                    if (failure != null) {
                        saveError = SaveFailures.message(failure);
                        state = State.SAVE_ERROR;
                    } else {
                        report = result;
                        state = State.RESULT;
                    }
                    overlayDirty = true;
                }));
    }

    private void retrySave() {
        if (state != State.SAVE_ERROR) {
            return;
        }
        state = State.SAVING;
        overlayDirty = true;
        app.runs().submit(session, submittedTimeMs).whenComplete((result, failure) ->
                app.post(() -> {
                    if (failure != null) {
                        saveError = SaveFailures.message(failure);
                        state = State.SAVE_ERROR;
                    } else {
                        report = result;
                        state = State.RESULT;
                    }
                    overlayDirty = true;
                }));
    }

    private void nextLevel() {
        if (report == null) {
            return;
        }
        if (report.runCompleted()) {
            LevelReport finished = report;
            app.runs().summary().whenComplete((summary, failure) -> app.post(() -> {
                if (failure != null) {
                    goToMenu();
                    return;
                }
                app.screens().replace(new SummaryScreen(app, finished.newRecord()));
            }));
            return;
        }
        startLevel();
    }

    private void repeatLevel() {
        if (report == null) {
            return;
        }
        session = app.runs().beginTraining(report.levelNo());
        session.start();
        state = State.COUNTDOWN;
        countdown = COUNTDOWN_SECONDS;
        report = null;
        saveError = "";
        actionError = "";
        overlayDirty = true;
    }

    private void retryAttempt() {
        if (report == null || report.gameOver()) {
            return;
        }
        session = app.runs().beginLevel();
        session.start();
        state = State.COUNTDOWN;
        countdown = COUNTDOWN_SECONDS;
        report = null;
        saveError = "";
        actionError = "";
        overlayDirty = true;
    }

    /**
     * Жизни закончились: новое прохождение той же игры с 1-го уровня.
     * Старое уже помечено LOST в хранилище своим submit.
     */
    private void startNewRun() {
        if (report == null || !report.gameOver() || startingAgain) {
            return;
        }
        String gameCode = session.game().code();
        startingAgain = true;
        actionError = "";
        overlayDirty = true;
        app.runs().start(gameCode).whenComplete((run, failure) -> app.post(() -> {
            if (failure != null) {
                startingAgain = false;
                actionError = SaveFailures.message(failure);
                overlayDirty = true;
                return;
            }
            startLevel();
        }));
    }

    private void goToMenu() {
        if (startingAgain) {
            return;
        }
        app.runs().leaveSession();
        app.screens().reset(new MainMenuScreen(app));
    }

    @Override
    public void render(Renderer renderer, double alpha) {
        renderer.beginFrame();
        session.render(renderer, alpha);
        drawHud(renderer.ui());
        drawAnnouncement(renderer.ui());
        drawAward(renderer.ui());
        if (state == State.COUNTDOWN) {
            drawCountdown(renderer.ui());
        }
        if (state == State.PAUSED || state == State.RESULT
                || state == State.SAVE_ERROR || state == State.SAVING) {
            ensureOverlay(renderer.ui());
            overlay.render(renderer.ui(), app.theme());
        }
        renderer.endFrame();
    }

    @Override
    public void onExit() {
        app.platform().audio().setMusic(Audio.MusicTrack.NONE);
        app.runs().leaveSession();
    }

    /**
     * Положение мяча по вертикали поля: встроенный режим скриншотов ведёт
     * ракетку за мячом, чтобы снять супер-удар. На игру подсказка не влияет.
     */
    public float ballCourtY() {
        return session == null ? Float.NaN : session.game().ballCourtY();
    }

    /** Возраст идущей сцены вручения очка; -1, если она не идёт (скриншоты). */
    public float awardAge() {
        if (session == null) {
            return -1f;
        }
        HudModel hud = session.context().hud();
        return hud.awardActive() ? hud.awardAge() : -1f;
    }

    /** Возраст огненного анонса розыгрыша; -1, если его нет (скриншоты). */
    public float announcementAge() {
        return session == null ? -1f : session.context().hud().announcementAge();
    }

    private void ensureOverlay(UiRenderer ui) {
        float width = ui.width();
        float height = ui.height();
        if (!overlayDirty && width == overlayWidth && height == overlayHeight) {
            return;
        }
        overlayWidth = width;
        overlayHeight = height;
        overlayDirty = false;
        overlay.clear();
        switch (state) {
            case PAUSED -> buildPause(ui);
            case RESULT -> buildResult(ui);
            case SAVE_ERROR -> buildSaveError(ui);
            case SAVING -> buildSaving(ui);
            default -> {
                // Для игровых состояний оверлея нет.
            }
        }
    }

    private void buildPause(UiRenderer ui) {
        float width = ui.width();
        float height = ui.height();
        overlay.add(new UiPanel(new Rect(0f, 0f, width, height), 0x99080504, 0, 0f));
        float panelWidth = Math.min(460f, width * 0.6f);
        float panelHeight = 400f;
        float x = (width - panelWidth) / 2f;
        float y = (height - panelHeight) / 2f;
        overlay.add(new UiPanel(new Rect(x, y, panelWidth, panelHeight),
                app.theme().panelFill(), app.theme().gold(), 2f));
        overlay.add(overlayTitle(new UiLabel(new Rect(x, y + 28f, panelWidth, 44f),
                str("play.pause"), 32f, app.theme().gold(), TextAlign.CENTER)));
        float buttonWidth = panelWidth - 80f;
        float buttonX = x + 40f;
        float buttonY = y + 96f;
        overlay.add(overlayButton(new UiButton(new Rect(buttonX, buttonY, buttonWidth, 48f),
                str("play.resume"), UiButton.Style.PRIMARY, () -> {
                    state = State.PLAYING;
                    session.resumeTimer();
                    overlayDirty = true;
                }), UiArt.PLAY));
        buttonY += 58f;
        overlay.add(overlayButton(new UiButton(new Rect(buttonX, buttonY, buttonWidth, 48f),
                str("play.restart"), UiButton.Style.SECONDARY, this::restartLevel), UiArt.REFRESH));
        buttonY += 58f;
        overlay.add(overlayButton(new UiButton(new Rect(buttonX, buttonY, buttonWidth, 48f),
                str("play.pauseSettings"), UiButton.Style.SECONDARY,
                () -> app.screens().push(new SettingsScreen(app))), UiArt.GEAR));
        buttonY += 58f;
        overlay.add(overlayButton(new UiButton(new Rect(buttonX, buttonY, buttonWidth, 48f),
                str("play.pauseMenu"), UiButton.Style.QUIET, this::goToMenu), UiArt.HOME));
    }

    /** Заголовок оверлея «летописным» шрифтом с тиснением. */
    private static UiLabel overlayTitle(UiLabel label) {
        label.setFace(FontFace.DISPLAY);
        label.setEmboss(0xB0140A04, 2f);
        return label;
    }

    /** Кнопка оверлея со значком в медальоне. */
    private static UiButton overlayButton(UiButton button, UiArt icon) {
        button.setIcon(icon);
        return button;
    }

    private void buildSaving(UiRenderer ui) {
        float width = ui.width();
        float height = ui.height();
        overlay.add(new UiPanel(new Rect(0f, 0f, width, height), 0x99080504, 0, 0f));
        overlay.add(new UiLabel(new Rect(0f, height / 2f - 24f, width, 40f),
                str("play.loading"), 26f, app.theme().textPrimary(), TextAlign.CENTER));
    }

    private void buildSaveError(UiRenderer ui) {
        float width = ui.width();
        float height = ui.height();
        overlay.add(new UiPanel(new Rect(0f, 0f, width, height), 0xAA080504, 0, 0f));
        float panelWidth = Math.min(680f, width * 0.72f);
        float panelHeight = 280f;
        float x = (width - panelWidth) / 2f;
        float y = (height - panelHeight) / 2f;
        overlay.add(new UiPanel(new Rect(x, y, panelWidth, panelHeight),
                app.theme().panelFill(), app.theme().danger(), 2f));
        overlay.add(overlayTitle(new UiLabel(new Rect(x + 24f, y + 28f, panelWidth - 48f, 40f),
                str("play.saveError"), 26f, app.theme().danger(), TextAlign.CENTER)));
        UiLabel message = new UiLabel(new Rect(x + 24f, y + 76f, panelWidth - 48f, 60f),
                saveError, 18f, app.theme().textSecondary(), TextAlign.CENTER);
        message.setMaxWidth(panelWidth - 48f);
        overlay.add(message);
        String retryLabel = str("play.saveRetry");
        String toMenuLabel = str("common.toMenu");
        float buttonWidth = Math.max((panelWidth - 72f) / 2f,
                Math.max(UiButton.preferredWidth(ui, retryLabel, UiButton.DEFAULT_TEXT_SIZE),
                        UiButton.preferredWidth(ui, toMenuLabel, UiButton.DEFAULT_TEXT_SIZE)));
        overlay.add(overlayButton(new UiButton(new Rect(x + 24f, y + panelHeight - 80f,
                buttonWidth, 50f), retryLabel, UiButton.Style.PRIMARY, this::retrySave),
                UiArt.REFRESH));
        overlay.add(overlayButton(new UiButton(new Rect(x + 48f + buttonWidth,
                y + panelHeight - 80f, buttonWidth, 50f), toMenuLabel,
                UiButton.Style.SECONDARY, this::goToMenu), UiArt.HOME));
    }

    private void buildResult(UiRenderer ui) {
        float width = ui.width();
        float height = ui.height();
        overlay.add(new UiPanel(new Rect(0f, 0f, width, height), 0xAA080504, 0, 0f));
        float panelWidth = Math.min(900f, width * 0.80f);
        float panelHeight = 520f;
        float x = (width - panelWidth) / 2f;
        float y = (height - panelHeight) / 2f;
        int border = report.passed() ? app.theme().gold() : app.theme().danger();
        overlay.add(new UiPanel(new Rect(x, y, panelWidth, panelHeight),
                app.theme().panelFill(), border, 2f));

        String title;
        if (report.gameOver()) {
            title = str("play.result.gameOver");
        } else if (report.verdict() == Verdict.PASSED) {
            title = format("play.result.passed", report.levelNo());
        } else if (report.verdict() == Verdict.MISSED_TARGET) {
            title = str("play.result.missed");
        } else {
            title = str("play.result.failed");
        }
        overlay.add(overlayTitle(new UiLabel(new Rect(x + 24f, y + 24f, panelWidth - 48f, 44f),
                title, 30f, report.passed() ? app.theme().gold() : app.theme().danger(),
                TextAlign.CENTER)));

        float lineY = y + 84f;
        float padding = 40f;
        addResultLine(x + padding, lineY, panelWidth - padding * 2f,
                format("play.result.score", Format.score(report.score()),
                        Format.score(report.target())), 20f);
        lineY += 32f;
        if (!report.scoreParts().isEmpty()) {
            // Игра сама раскладывает счёт по факторам (в Понге — победа,
            // перевес и время); очки уже с множителем и в сумме дают score.
            for (ScorePart part : report.scoreParts()) {
                addResultLine(x + padding, lineY, panelWidth - padding * 2f,
                        format(part.labelKey(), part.value()) + ": +"
                                + Format.score(part.points()), 18f);
                lineY += 26f;
            }
        } else if (report.bonus() > 0L) {
            addResultLine(x + padding, lineY, panelWidth - padding * 2f,
                    format("play.result.bonus", Format.score(report.bonus())), 18f);
            lineY += 28f;
        }
        if (report.verdict() == Verdict.MISSED_TARGET) {
            addResultLine(x + padding, lineY, panelWidth - padding * 2f,
                    format("play.result.missing", Format.score(report.missing())), 19f);
            lineY += 30f;
        }
        // На ×1 «базовые очки» совпадают со счётом и выглядят как двойной счёт.
        if (report.multiplier() > 1) {
            addResultLine(x + padding, lineY, panelWidth - padding * 2f,
                    format("play.result.base", Format.score(report.baseScore())), 18f);
            lineY += 28f;
        }
        addResultLine(x + padding, lineY, panelWidth - padding * 2f,
                format("play.result.threshold", Format.score(report.target())
                        + " · ×" + report.multiplier()), 18f);
        lineY += 28f;
        if (report.scoreParts().isEmpty()) {
            addResultLine(x + padding, lineY, panelWidth - padding * 2f,
                    format("play.result.time", Format.time(report.timeMs())), 18f);
            lineY += 28f;
        }
        addResultLine(x + padding, lineY, panelWidth - padding * 2f,
                format("play.result.attempts", report.attempts()), 18f);
        lineY += 28f;
        if (!report.training()) {
            addResultLine(x + padding, lineY, panelWidth - padding * 2f,
                    format("play.result.livesLeft", report.livesLeft(),
                            GameRun.LIVES_PER_RUN), 18f,
                    report.livesLeft() <= 1 ? app.theme().danger()
                            : app.theme().textSecondary());
            lineY += 28f;
        }
        if (report.gameOver()) {
            addResultLine(x + padding, lineY, panelWidth - padding * 2f,
                    str("play.result.gameOverHint"), 18f);
            lineY += 28f;
        }
        if (report.training()) {
            addResultLine(x + padding, lineY, panelWidth - padding * 2f,
                    str("play.result.training"), 16f);
            lineY += 26f;
        }
        if (report.newRecord()) {
            addResultLine(x + padding, lineY, panelWidth - padding * 2f,
                    str("play.result.newRecord"), 20f);
            lineY += 26f;
        }
        if (!actionError.isEmpty()) {
            addResultLine(x + padding, lineY, panelWidth - padding * 2f, actionError, 16f,
                    app.theme().danger());
        }

        String nextLabel = str("common.next");
        String repeatLabel = str("common.repeat");
        String toMenuLabel = str("common.toMenu");
        if (report.gameOver()) {
            String startOverLabel = str("play.startOver");
            float buttonWidth = Math.max((panelWidth - 112f) / 2f,
                    Math.max(UiButton.preferredWidth(ui, startOverLabel,
                                    UiButton.DEFAULT_TEXT_SIZE),
                            UiButton.preferredWidth(ui, toMenuLabel,
                                    UiButton.DEFAULT_TEXT_SIZE)));
            float buttonY = y + panelHeight - 78f;
            float startX = x + (panelWidth - buttonWidth * 2f - 16f) / 2f;
            UiButton startOver = new UiButton(new Rect(startX, buttonY, buttonWidth, 50f),
                    startOverLabel, UiButton.Style.PRIMARY, this::startNewRun);
            startOver.setEnabled(!startingAgain);
            startOver.setIcon(UiArt.PLAY);
            overlay.add(startOver);
            UiButton toMenu = new UiButton(new Rect(startX + buttonWidth + 16f, buttonY,
                    buttonWidth, 50f), toMenuLabel, UiButton.Style.QUIET, this::goToMenu);
            toMenu.setEnabled(!startingAgain);
            toMenu.setIcon(UiArt.HOME);
            overlay.add(toMenu);
            return;
        }
        float buttonWidth = Math.max((panelWidth - 96f) / 3f,
                Math.max(UiButton.preferredWidth(ui, nextLabel, UiButton.DEFAULT_TEXT_SIZE),
                        Math.max(UiButton.preferredWidth(ui, repeatLabel,
                                        UiButton.DEFAULT_TEXT_SIZE),
                                UiButton.preferredWidth(ui, toMenuLabel,
                                        UiButton.DEFAULT_TEXT_SIZE)) + UiButton.ICON_SPACE));
        float buttonY = y + panelHeight - 78f;
        float buttonX = x + 32f;
        if (report.passed()) {
            overlay.add(overlayButton(new UiButton(new Rect(buttonX, buttonY, buttonWidth, 50f),
                    nextLabel, UiButton.Style.PRIMARY, this::nextLevel), UiArt.PLAY));
            buttonX += buttonWidth + 16f;
            if (!report.training()) {
                overlay.add(overlayButton(new UiButton(new Rect(buttonX, buttonY,
                        buttonWidth, 50f), repeatLabel, UiButton.Style.SECONDARY,
                        this::repeatLevel), UiArt.REFRESH));
                buttonX += buttonWidth + 16f;
            }
        } else {
            overlay.add(overlayButton(new UiButton(new Rect(buttonX, buttonY, buttonWidth, 50f),
                    repeatLabel, UiButton.Style.PRIMARY, this::retryAttempt), UiArt.REFRESH));
            buttonX += buttonWidth + 16f;
        }
        overlay.add(overlayButton(new UiButton(new Rect(buttonX, buttonY, buttonWidth, 50f),
                toMenuLabel, UiButton.Style.QUIET, this::goToMenu), UiArt.HOME));
    }

    private void addResultLine(float x, float y, float width, String text, float size) {
        addResultLine(x, y, width, text, size, app.theme().textSecondary());
    }

    private void addResultLine(float x, float y, float width, String text, float size,
                               int color) {
        overlay.add(new UiLabel(new Rect(x, y, width, size + 8f), text, size,
                color, TextAlign.CENTER));
    }

    private void drawHud(UiRenderer ui) {
        Theme theme = app.theme();
        LevelConfig config = session.config();
        int multiplier = config.scoreMultiplier();
        float width = ui.width();

        // Компактная плашка по центру: кожаная панель нового UI, а не полоса
        // во всю ширину экрана. В ней всё важное — голы, уровень, множитель,
        // время и остаток жизней.
        float plateWidth = Math.max(460f, Math.min(660f, width * 0.44f));
        if (plateWidth > width - 32f) {
            plateWidth = width - 32f;
        }
        float plateHeight = 78f;
        float plateX = (width - plateWidth) / 2f;
        float plateY = 14f;
        ui.surface(UiSurface.PANEL, plateX, plateY, plateWidth, plateHeight);

        // Счёт уровня в Понге считается только в конце матча, поэтому по
        // центру — голы: мои слева, соперника справа.
        String goals = session.context().hud().left() + " : "
                + session.context().hud().right();
        ui.text(goals, width / 2f, plateY + 6f, 34f, theme.gold(), TextAlign.CENTER);

        ui.text(format("play.level", config.levelNo()), plateX + 22f, plateY + 20f,
                18f, theme.textPrimary(), TextAlign.LEFT);

        int lives = app.runs().activeRun()
                .map(run -> run.livesRemaining())
                .orElse(GameRun.LIVES_PER_RUN);
        ui.text(format("play.lives", lives), plateX + plateWidth - 22f,
                plateY + 21f, 16f,
                lives <= 1 ? theme.danger() : theme.gold(), TextAlign.RIGHT);

        boolean accent = multiplier >= 100;
        float badgeWidth = 70f;
        float badgeHeight = 22f;
        float badgeX = width / 2f - 86f;
        float badgeY = plateY + 52f;
        ui.rect(badgeX, badgeY, badgeWidth, badgeHeight,
                accent ? theme.red() : theme.woodDark());
        ui.rectOutline(badgeX, badgeY, badgeWidth, badgeHeight, 1.5f,
                accent ? theme.torch() : theme.gold());
        ui.text(format("play.multiplier", multiplier), badgeX + badgeWidth / 2f,
                badgeY + 2f, 16f,
                accent ? theme.textPrimary() : theme.gold(), TextAlign.CENTER);
        ui.text(Format.time(session.elapsedMillis()), width / 2f + 2f, badgeY + 3f,
                16f, theme.textSecondary(), TextAlign.LEFT);

        if (!app.platform().touch()) {
            ui.text(str("play.pauseHint"), width - 38f, ui.height() - 34f, 16f,
                    theme.textSecondary(), TextAlign.RIGHT);
        }
    }

    /**
     * Огненная надпись в начале каждого розыгрыша: «Сражайтесь!» в русской
     * версии или «Fight!» в английской. Текст живёт в ресурсах i18n, огонь
     * рисует бэкенд.
     */
    private void drawAnnouncement(UiRenderer ui) {
        HudModel hud = session.context().hud();
        float age = hud.announcementAge();
        if (age < 0f || age >= HudModel.ANNOUNCEMENT_SECONDS) {
            return;
        }
        String text = str("play.fight");
        float size = Math.min(ui.width() * 0.072f, ui.height() * 0.095f);
        float textWidth = ui.textWidth(text, size, FontFace.DISPLAY);
        float maxWidth = ui.width() * 0.86f;
        if (textWidth > maxWidth && textWidth > 0f) {
            size *= maxWidth / textWidth;
        }
        // Надпись меньше и ниже трона — над столом, чтобы не закрывать мага.
        float y = ui.height() * 0.44f;
        ui.fireText(text, ui.width() / 2f, y, size,
                age / HudModel.ANNOUNCEMENT_SECONDS, session.context().elapsedSeconds());
    }

    /**
     * Очко на ладони мага: огонь разгорается на поднятой руке, шар с «+1» или
     * «+2» летит прямо в HUD к счёту того, кому присуждено очко, и там
     * вспыхивает. Сам счёт прибавляется игрой ровно в момент долёта.
     */
    private void drawAward(UiRenderer ui) {
        HudModel hud = session.context().hud();
        if (!hud.awardActive()) {
            return;
        }
        float age = hud.awardAge();
        if (age < 0f || age > HudModel.AWARD_TOTAL_SECONDS) {
            return;
        }
        float width = ui.width();
        float height = ui.height();
        float startX = hud.awardAnchorX() * width;
        float startY = hud.awardAnchorY() * height;

        float plateWidth = Math.max(460f, Math.min(660f, width * 0.44f));
        if (plateWidth > width - 32f) {
            plateWidth = width - 32f;
        }
        float plateY = 14f;
        String left = hud.left();
        String right = hud.right();
        String score = left + " : " + right;
        float scoreSize = 34f;
        float totalWidth = ui.textWidth(score, scoreSize);
        float leftWidth = ui.textWidth(left, scoreSize);
        float rightWidth = ui.textWidth(right, scoreSize);
        float leftCenter = width / 2f - totalWidth / 2f + leftWidth * 0.5f;
        float rightCenter = width / 2f + totalWidth / 2f - rightWidth * 0.5f;
        float targetX = hud.awardSide() > 0 ? leftCenter : rightCenter;
        float targetY = plateY + 6f + ui.lineHeight(scoreSize) * 0.5f;
        double seconds = session.context().elapsedSeconds();
        String label = "+" + hud.awardPoints();
        float baseRadius = Math.max(16f, Math.min(width, height) * 0.032f);

        if (age < HudModel.AWARD_SPAWN_SECONDS) {
            float p = age / HudModel.AWARD_SPAWN_SECONDS;
            float radius = baseRadius * (0.30f + 0.70f * p);
            ui.fireOrb(startX, startY, radius * 0.65f, "", 0.60f * p, seconds);
            ui.fireOrb(startX, startY, radius * 0.35f, "", 0.90f * p, seconds + 0.2d);
            return;
        }
        if (age < HudModel.AWARD_ARRIVAL_SECONDS) {
            float p = (age - HudModel.AWARD_SPAWN_SECONDS)
                    / (HudModel.AWARD_ARRIVAL_SECONDS - HudModel.AWARD_SPAWN_SECONDS);
            float e = p * p * (3f - 2f * p);
            float x = startX + (targetX - startX) * e;
            float y = startY + (targetY - startY) * e;
            for (int i = 6; i >= 1; i--) {
                float trailP = Math.max(0f, p - i * 0.048f);
                float et = trailP * trailP * (3f - 2f * trailP);
                float tx = startX + (targetX - startX) * et;
                float ty = startY + (targetY - startY) * et;
                float tr = baseRadius * (0.92f - i * 0.095f);
                ui.fireOrb(tx, ty, tr, "", 0.62f * (1f - i / 7f), seconds - i * 0.02d);
            }
            ui.fireOrb(x, y, baseRadius * (1.05f - 0.15f * e), label, 1f, seconds);
            return;
        }
        float burst = (age - HudModel.AWARD_ARRIVAL_SECONDS)
                / (HudModel.AWARD_TOTAL_SECONDS - HudModel.AWARD_ARRIVAL_SECONDS);
        if (burst <= 0.45f) {
            ui.fireBurst(targetX, targetY, baseRadius, burst / 0.45f, seconds);
        }
    }

    private void drawCountdown(UiRenderer ui) {
        Theme theme = app.theme();
        int digit = Math.max(1, (int) Math.ceil(countdown));
        float centerY = ui.height() * 0.38f;
        ui.rect(0f, 0f, ui.width(), ui.height(), 0x33000000);
        ui.text(Integer.toString(digit), ui.width() / 2f, centerY, 110f,
                theme.gold(), TextAlign.CENTER);
        ui.text(str("play.countdown"), ui.width() / 2f, centerY + 130f, 24f,
                theme.textPrimary(), TextAlign.CENTER);
        String controls = str("game." + session.game().code() + ".controls");
        ui.text(controls, ui.width() / 2f, centerY + 168f, 18f,
                theme.textSecondary(), TextAlign.CENTER);
        ui.text(format("play.feature", session.config().scoreMultiplier()),
                ui.width() / 2f, centerY + 200f, 20f, theme.gold(), TextAlign.CENTER);
    }

    private String str(String key) {
        return app.strings().get(key);
    }

    private String format(String key, Object... args) {
        return app.strings().format(key, args);
    }
}
