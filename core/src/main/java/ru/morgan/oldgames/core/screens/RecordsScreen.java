package ru.morgan.oldgames.core.screens;

import java.util.concurrent.CompletableFuture;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import ru.morgan.oldgames.core.App;
import ru.morgan.oldgames.core.progress.LevelRules;
import ru.morgan.oldgames.core.progress.RunSummary;
import ru.morgan.oldgames.core.render.FontFace;
import ru.morgan.oldgames.core.render.TextAlign;
import ru.morgan.oldgames.core.render.UiArt;
import ru.morgan.oldgames.core.save.GameInfo;
import ru.morgan.oldgames.core.save.GameRun;
import ru.morgan.oldgames.core.save.HighScore;
import ru.morgan.oldgames.core.save.LevelResult;
import ru.morgan.oldgames.core.save.SaveFailures;
import ru.morgan.oldgames.core.screen.UiScreen;
import ru.morgan.oldgames.core.ui.Rect;
import ru.morgan.oldgames.core.ui.UiButton;
import ru.morgan.oldgames.core.util.Format;

/** Рекорды: лучший результат по игре, таблица уровней и все завершённые прохождения. */
public final class RecordsScreen extends UiScreen {

    private List<GameInfo> games = List.of();
    private Map<String, HighScore> scores = Map.of();
    private String selectedCode;
    private boolean allMode;
    private RunSummary shownSummary;
    private List<GameRun> completedRuns = List.of();
    private boolean loading = true;
    private String error = "";

    public RecordsScreen(App app) {
        super(app);
    }

    @Override
    public void onShow() {
        loadList();
    }

    @Override
    protected boolean handleBack() {
        if (selectedCode != null) {
            selectedCode = null;
            shownSummary = null;
            allMode = false;
            invalidate();
            return true;
        }
        return super.handleBack();
    }

    private void loadList() {
        loading = true;
        error = "";
        invalidate();
        CompletableFuture<List<GameInfo>> gamesFuture = app.saves().games();
        CompletableFuture<List<HighScore>> scoresFuture = app.saves().highScores(app.profileId());
        CompletableFuture.allOf(gamesFuture, scoresFuture).whenComplete((ignored, failure) -> app.post(() -> {
            loading = false;
            if (failure != null) {
                error = SaveFailures.message(failure);
                invalidate();
                return;
            }
            games = gamesFuture.join();
            Map<String, HighScore> loaded = new HashMap<>();
            for (HighScore score : scoresFuture.join()) {
                loaded.put(score.gameCode(), score);
            }
            scores = loaded;
            invalidate();
        }));
    }

    private void openGame(String code) {
        selectedCode = code;
        allMode = false;
        shownSummary = null;
        completedRuns = List.of();
        loading = true;
        error = "";
        invalidate();

        HighScore best = scores.get(code);
        CompletableFuture<RunSummary> summaryFuture =
                best != null && best.bestRunId() != null
                        ? loadSummary(best.bestRunId())
                        : CompletableFuture.completedFuture(null);
        CompletableFuture<List<GameRun>> runsFuture = app.saves().completedRuns(app.profileId(), code);
        CompletableFuture.allOf(summaryFuture, runsFuture).whenComplete((ignored, failure) -> app.post(() -> {
            loading = false;
            if (failure != null) {
                error = SaveFailures.message(failure);
                invalidate();
                return;
            }
            shownSummary = summaryFuture.join();
            completedRuns = runsFuture.join();
            invalidate();
        }));
    }

    private CompletableFuture<RunSummary> loadSummary(long runId) {
        return app.saves().findRun(runId).thenCombine(app.saves().results(runId),
                (run, results) -> run.map(value -> new RunSummary(value, results)).orElse(null));
    }

    @Override
    protected void layout(float width, float height) {
        if (selectedCode == null) {
            layoutList(width, height);
        } else {
            layoutDetail(width, height);
        }
    }

    private void layoutList(float width, float height) {
        titleWithIcon(str("records.title"), 26f, 36f, UiArt.TROPHY, width);
        button(new Rect(24f, 28f, iconButtonWidth(str("common.back"), 170f), 44f),
                str("common.back"), UiButton.Style.QUIET, () -> app.screens().pop())
                .setIcon(UiArt.BACK);

        if (loading) {
            label(new Rect(0f, height / 2f, width, 40f), str("common.loading"), 24f,
                    app.theme().textSecondary(), TextAlign.CENTER);
            return;
        }
        if (!error.isEmpty()) {
            label(new Rect(0f, height / 2f, width, 40f), error, 22f,
                    app.theme().danger(), TextAlign.CENTER);
            return;
        }

        float margin = 80f;
        float rowHeight = 64f;
        float gap = 8f;
        float y = 120f;
        boolean any = false;
        for (GameInfo info : games) {
            HighScore score = scores.get(info.code());
            if (score == null) {
                continue;
            }
            any = true;
            addRecordRow(info, score, margin, y, width - margin * 2f, rowHeight);
            y += rowHeight + gap;
        }
        if (!any) {
            label(new Rect(0f, height / 2f, width, 40f), str("records.empty"), 24f,
                    app.theme().textSecondary(), TextAlign.CENTER);
        }
    }

    private void addRecordRow(GameInfo info, HighScore score, float x, float y,
                              float width, float height) {
        panel(new Rect(x, y, width, height), app.theme().panelFill(),
                app.theme().panelBorder(), 1.5f);
        label(new Rect(x + 16f, y + 8f, width * 0.30f, 30f),
                info.title(app.strings().language()), 22f, app.theme().gold(),
                TextAlign.LEFT).setFace(FontFace.DISPLAY);
        label(new Rect(x + 16f, y + height - 28f, width * 0.30f, 22f),
                Format.dateTime(score.achievedAt()), 15f, app.theme().textSecondary(),
                TextAlign.LEFT);
        label(new Rect(x + width * 0.34f, y + 8f, width * 0.20f, 24f),
                Format.score(score.bestScore()), 20f, app.theme().gold(), TextAlign.LEFT);
        label(new Rect(x + width * 0.54f, y + 8f, width * 0.18f, 24f),
                Format.time(score.bestTimeMs()), 20f, app.theme().textSecondary(),
                TextAlign.LEFT);
        String playLabel = str("common.play");
        float playWidth = iconButtonWidth(playLabel, 144f);
        button(new Rect(x + width - playWidth - 16f, y + (height - 42f) / 2f, playWidth, 42f),
                playLabel, UiButton.Style.QUIET,
                () -> openGame(info.code())).setIcon(UiArt.PLAY);
    }

    private void layoutDetail(float width, float height) {
        GameInfo info = null;
        for (GameInfo candidate : games) {
            if (candidate.code().equals(selectedCode)) {
                info = candidate;
            }
        }
        String title = info == null ? selectedCode : info.title(app.strings().language());
        label(new Rect(0f, 30f, width, 52f), title, 36f, app.theme().gold(),
                TextAlign.CENTER).setFace(FontFace.DISPLAY);
        button(new Rect(24f, 30f, iconButtonWidth(str("common.back"), 170f), 44f),
                str("common.back"), UiButton.Style.QUIET, () -> {
                    selectedCode = null;
                    shownSummary = null;
                    allMode = false;
                    invalidate();
                }).setIcon(UiArt.BACK);
        String bestTab = str("records.bestTab");
        String allTab = str("records.allTab");
        float tabWidth = uniformButtonWidth(256f, bestTab, allTab);
        button(new Rect(width - 24f - tabWidth, 30f, tabWidth, 44f),
                allMode ? bestTab : allTab,
                UiButton.Style.SECONDARY,
                () -> {
                    allMode = !allMode;
                    invalidate();
                });

        if (loading) {
            label(new Rect(0f, height / 2f, width, 40f), str("common.loading"), 24f,
                    app.theme().textSecondary(), TextAlign.CENTER);
            return;
        }
        if (!error.isEmpty()) {
            label(new Rect(0f, height / 2f, width, 40f), error, 22f,
                    app.theme().danger(), TextAlign.CENTER);
            return;
        }

        if (allMode) {
            layoutRuns(width, height);
        } else {
            layoutSummary(width, height);
        }
    }

    private void layoutSummary(float width, float height) {
        if (shownSummary == null) {
            label(new Rect(0f, height / 2f, width, 40f), str("records.empty"), 24f,
                    app.theme().textSecondary(), TextAlign.CENTER);
            return;
        }
        float margin = 80f;
        float panelWidth = width - margin * 2f;
        float y = 110f;
        panel(new Rect(margin, y, panelWidth, 44f), app.theme().panelFill(),
                app.theme().gold(), 1.5f);
        label(new Rect(margin + 16f, y + 10f, panelWidth * 0.2f, 26f),
                str("records.level"), 18f, app.theme().gold(), TextAlign.LEFT);
        label(new Rect(margin + panelWidth * 0.22f, y + 10f, panelWidth * 0.25f, 26f),
                str("records.score"), 18f, app.theme().gold(), TextAlign.LEFT);
        label(new Rect(margin + panelWidth * 0.52f, y + 10f, panelWidth * 0.2f, 26f),
                str("records.time"), 18f, app.theme().gold(), TextAlign.LEFT);
        label(new Rect(margin + panelWidth * 0.74f, y + 10f, panelWidth * 0.2f, 26f),
                str("records.attempts"), 18f, app.theme().gold(), TextAlign.LEFT);
        y += 50f;

        for (LevelResult result : shownSummary.results()) {
            panel(new Rect(margin, y, panelWidth, 36f), app.theme().panelFill(),
                    app.theme().panelBorder(), 1f);
            label(new Rect(margin + 16f, y + 7f, panelWidth * 0.2f, 24f),
                    format("summary.levelLine", result.levelNo()), 17f,
                    app.theme().textPrimary(), TextAlign.LEFT);
            long target = LevelRules.target(result.levelNo());
            label(new Rect(margin + panelWidth * 0.22f, y + 7f, panelWidth * 0.28f, 24f),
                    format("summary.scoreLine", Format.score(result.score()),
                            Format.score(target)), 17f, app.theme().textSecondary(),
                    TextAlign.LEFT);
            label(new Rect(margin + panelWidth * 0.52f, y + 7f, panelWidth * 0.2f, 24f),
                    Format.time(result.timeMs()), 17f, app.theme().textSecondary(),
                    TextAlign.LEFT);
            label(new Rect(margin + panelWidth * 0.74f, y + 7f, panelWidth * 0.2f, 24f),
                    format("summary.attempts", result.attempts()), 17f,
                    app.theme().textSecondary(), TextAlign.LEFT);
            y += 38f;
        }

        label(new Rect(margin, y + 10f, panelWidth, 32f),
                format("summary.total", Format.score(shownSummary.run().totalScore())), 22f,
                app.theme().gold(), TextAlign.LEFT);
        label(new Rect(margin, y + 44f, panelWidth, 28f),
                format("summary.time", Format.time(shownSummary.run().totalTimeMs())), 19f,
                app.theme().textSecondary(), TextAlign.LEFT);
        if (shownSummary.run().finishedAt() != null) {
            label(new Rect(margin, y + 72f, panelWidth, 26f),
                    Format.dateTime(shownSummary.run().finishedAt()), 16f,
                    app.theme().textSecondary(), TextAlign.LEFT);
        }
    }

    private void layoutRuns(float width, float height) {
        if (completedRuns.isEmpty()) {
            label(new Rect(0f, height / 2f, width, 40f), str("records.noRuns"), 24f,
                    app.theme().textSecondary(), TextAlign.CENTER);
            return;
        }
        float margin = 80f;
        float rowHeight = 52f;
        float gap = 6f;
        float y = 110f;
        List<GameRun> runs = completedRuns;
        for (GameRun run : runs) {
            panel(new Rect(margin, y, width - margin * 2f, rowHeight), app.theme().panelFill(),
                    app.theme().panelBorder(), 1f);
            label(new Rect(margin + 16f, y + 12f, width * 0.2f, 26f),
                    Format.score(run.totalScore()), 19f, app.theme().gold(), TextAlign.LEFT);
            label(new Rect(margin + width * 0.24f, y + 12f, width * 0.16f, 26f),
                    Format.time(run.totalTimeMs()), 19f, app.theme().textSecondary(),
                    TextAlign.LEFT);
            label(new Rect(margin + width * 0.42f, y + 12f, width * 0.28f, 26f),
                    Format.dateTime(run.finishedAt()), 16f, app.theme().textSecondary(),
                    TextAlign.LEFT);
            String playLabel = str("common.play");
            float playWidth = iconButtonWidth(playLabel, 144f);
            button(new Rect(margin + (width - margin * 2f) - playWidth - 16f, y + 7f,
                    playWidth, 38f), playLabel, UiButton.Style.QUIET,
                    () -> openRun(run.id())).setIcon(UiArt.PLAY);
            y += rowHeight + gap;
        }
    }

    private void openRun(long runId) {
        loading = true;
        invalidate();
        loadSummary(runId).whenComplete((summary, failure) -> app.post(() -> {
            loading = false;
            if (failure != null) {
                error = SaveFailures.message(failure);
            } else {
                shownSummary = summary;
                allMode = false;
            }
            invalidate();
        }));
    }
}
