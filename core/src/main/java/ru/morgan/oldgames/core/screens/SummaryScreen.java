package ru.morgan.oldgames.core.screens;

import java.util.List;

import ru.morgan.oldgames.core.App;
import ru.morgan.oldgames.core.progress.LevelRules;
import ru.morgan.oldgames.core.progress.RunSummary;
import ru.morgan.oldgames.core.render.FontFace;
import ru.morgan.oldgames.core.render.TextAlign;
import ru.morgan.oldgames.core.render.UiArt;
import ru.morgan.oldgames.core.save.LevelResult;
import ru.morgan.oldgames.core.save.SaveFailures;
import ru.morgan.oldgames.core.screen.UiScreen;
import ru.morgan.oldgames.core.ui.Rect;
import ru.morgan.oldgames.core.ui.UiButton;
import ru.morgan.oldgames.core.util.Format;

/** Итоги прохождения: таблица уровней, сумма очков, время и новый рекорд. */
public final class SummaryScreen extends UiScreen {

    private final boolean newRecord;
    private RunSummary summary;
    private boolean loading = true;
    private String error = "";
    private boolean startingAgain;

    public SummaryScreen(App app, boolean newRecord) {
        super(app);
        this.newRecord = newRecord;
    }

    @Override
    public void onShow() {
        load();
    }

    @Override
    protected boolean handleBack() {
        goToMenu();
        return true;
    }

    private void load() {
        loading = true;
        error = "";
        invalidate();
        app.runs().summary().whenComplete((result, failure) -> app.post(() -> {
            loading = false;
            if (failure != null) {
                error = SaveFailures.message(failure);
            } else {
                summary = result;
            }
            invalidate();
        }));
    }

    @Override
    protected void layout(float width, float height) {
        titleWithIcon(str("summary.title"), 22f, 36f, UiArt.TROPHY, width);

        if (loading) {
            label(new Rect(0f, height / 2f, width, 40f), str("common.loading"), 24f,
                    app.theme().textSecondary(), TextAlign.CENTER);
            return;
        }
        if (!error.isEmpty() || summary == null) {
            label(new Rect(0f, height / 2f, width, 40f),
                    error.isEmpty() ? str("error.load") : error, 22f,
                    app.theme().danger(), TextAlign.CENTER);
            String toMenuLabel = str("common.toMenu");
            float toMenuWidth = iconButtonWidth(toMenuLabel, 240f);
            button(new Rect((width - toMenuWidth) / 2f, height / 2f + 60f, toMenuWidth, 48f),
                    toMenuLabel, UiButton.Style.PRIMARY, this::goToMenu)
                    .setIcon(UiArt.HOME);
            return;
        }

        String gameTitle = str("game." + summary.run().gameCode() + ".title");
        label(new Rect(0f, 76f, width, 32f), gameTitle, 24f,
                app.theme().gold(), TextAlign.CENTER).setFace(FontFace.DISPLAY);
        label(new Rect(0f, 110f, width, 28f), str("summary.completed"), 20f,
                app.theme().success(), TextAlign.CENTER);
        if (newRecord) {
            label(new Rect(0f, 138f, width, 28f), str("summary.newRecord"), 20f,
                    app.theme().success(), TextAlign.CENTER);
        }

        float panelWidth = Math.min(820f, width * 0.82f);
        float margin = (width - panelWidth) / 2f;
        float y = 170f;
        panel(new Rect(margin, y, panelWidth, 40f), app.theme().panelFill(),
                app.theme().gold(), 1.5f);
        label(new Rect(margin + 16f, y + 8f, panelWidth * 0.16f, 24f),
                str("records.level"), 17f, app.theme().gold(), TextAlign.LEFT);
        label(new Rect(margin + panelWidth * 0.20f, y + 8f, panelWidth * 0.28f, 24f),
                str("records.score"), 17f, app.theme().gold(), TextAlign.LEFT);
        label(new Rect(margin + panelWidth * 0.52f, y + 8f, panelWidth * 0.18f, 24f),
                str("records.time"), 17f, app.theme().gold(), TextAlign.LEFT);
        label(new Rect(margin + panelWidth * 0.74f, y + 8f, panelWidth * 0.18f, 24f),
                str("records.attempts"), 17f, app.theme().gold(), TextAlign.LEFT);
        y += 44f;

        List<LevelResult> results = summary.results();
        for (LevelResult result : results) {
            panel(new Rect(margin, y, panelWidth, 32f), app.theme().panelFill(),
                    app.theme().panelBorder(), 1f);
            label(new Rect(margin + 16f, y + 5f, panelWidth * 0.16f, 22f),
                    format("summary.levelLine", result.levelNo()), 16f,
                    app.theme().textPrimary(), TextAlign.LEFT);
            label(new Rect(margin + panelWidth * 0.20f, y + 5f, panelWidth * 0.30f, 22f),
                    format("summary.scoreLine", Format.score(result.score()),
                            Format.score(LevelRules.target(result.levelNo()))), 16f,
                    app.theme().textSecondary(), TextAlign.LEFT);
            label(new Rect(margin + panelWidth * 0.52f, y + 5f, panelWidth * 0.18f, 22f),
                    Format.time(result.timeMs()), 16f, app.theme().textSecondary(),
                    TextAlign.LEFT);
            label(new Rect(margin + panelWidth * 0.74f, y + 5f, panelWidth * 0.18f, 22f),
                    Integer.toString(result.attempts()), 16f, app.theme().textSecondary(),
                    TextAlign.LEFT);
            y += 34f;
        }

        y += 12f;
        label(new Rect(margin, y, panelWidth * 0.6f, 32f),
                format("summary.total", Format.score(summary.run().totalScore())), 24f,
                app.theme().gold(), TextAlign.LEFT);
        label(new Rect(margin + panelWidth * 0.6f, y, panelWidth * 0.4f, 30f),
                format("summary.time", Format.time(summary.run().totalTimeMs())), 20f,
                app.theme().textSecondary(), TextAlign.RIGHT);

        String againLabel = str("summary.again");
        String otherLabel = str("summary.otherGame");
        String toMenuLabel = str("common.toMenu");
        float buttonWidth = uniformButtonWidth(190f, againLabel, otherLabel, toMenuLabel)
                + UiButton.ICON_SPACE;
        float buttonY = height - 76f;
        float startX = width / 2f - buttonWidth * 1.5f - 10f;
        UiButton again = button(new Rect(startX, buttonY, buttonWidth, 52f),
                againLabel, UiButton.Style.PRIMARY, this::startAgain);
        again.setEnabled(!startingAgain);
        again.setIcon(UiArt.PLAY);
        UiButton other = button(new Rect(startX + buttonWidth + 10f, buttonY,
                buttonWidth, 52f), otherLabel, UiButton.Style.SECONDARY, this::chooseGame);
        other.setEnabled(!startingAgain);
        other.setIcon(UiArt.SWORDS);
        UiButton toMenu = button(new Rect(startX + buttonWidth * 2f + 20f, buttonY,
                buttonWidth, 52f), toMenuLabel, UiButton.Style.QUIET, this::goToMenu);
        toMenu.setEnabled(!startingAgain);
        toMenu.setIcon(UiArt.HOME);
    }

    private void startAgain() {
        if (startingAgain || summary == null) {
            return;
        }
        startingAgain = true;
        invalidate();
        app.runs().start(summary.run().gameCode()).whenComplete((run, failure) -> app.post(() -> {
            startingAgain = false;
            if (failure != null) {
                error = SaveFailures.message(failure);
                invalidate();
                return;
            }
            app.screens().replace(new PlayScreen(app));
        }));
    }

    /** Выбор следующей игры: прохождение закрыто, стек — меню → выбор игры. */
    private void chooseGame() {
        if (startingAgain) {
            return;
        }
        app.runs().clearActive();
        app.screens().reset(new MainMenuScreen(app));
        app.screens().push(new GameSelectScreen(app));
    }

    private void goToMenu() {
        if (startingAgain) {
            return;
        }
        app.runs().clearActive();
        app.screens().reset(new MainMenuScreen(app));
    }
}
