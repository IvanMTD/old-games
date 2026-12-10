package ru.morgan.oldgames.core.screens;

import java.util.concurrent.CompletableFuture;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import ru.morgan.oldgames.core.App;
import ru.morgan.oldgames.core.render.FontFace;
import ru.morgan.oldgames.core.render.TextAlign;
import ru.morgan.oldgames.core.render.UiArt;
import ru.morgan.oldgames.core.save.GameInfo;
import ru.morgan.oldgames.core.save.GameRun;
import ru.morgan.oldgames.core.save.SaveFailures;
import ru.morgan.oldgames.core.screen.UiScreen;
import ru.morgan.oldgames.core.ui.Rect;
import ru.morgan.oldgames.core.ui.UiButton;
import ru.morgan.oldgames.core.util.Format;

/** Незаконченные прохождения: продолжить или удалить. */
public final class ContinueScreen extends UiScreen {

    private List<GameRun> runs = List.of();
    private Map<String, GameInfo> games = Map.of();
    private boolean loading = true;
    private String error = "";
    private Long confirmDeleteId;
    private boolean actionPending;

    public ContinueScreen(App app) {
        super(app);
    }

    @Override
    public void onShow() {
        load();
    }

    private void load() {
        loading = true;
        error = "";
        invalidate();
        CompletableFuture<List<GameRun>> runsFuture = app.saves().inProgressRuns(app.profileId());
        CompletableFuture<List<GameInfo>> gamesFuture = app.saves().games();
        CompletableFuture.allOf(runsFuture, gamesFuture).whenComplete((ignored, failure) -> app.post(() -> {
            loading = false;
            if (failure != null) {
                error = SaveFailures.message(failure);
                invalidate();
                return;
            }
            runs = runsFuture.join();
            Map<String, GameInfo> loaded = new HashMap<>();
            for (GameInfo info : gamesFuture.join()) {
                loaded.put(info.code(), info);
            }
            games = loaded;
            invalidate();
        }));
    }

    @Override
    protected void layout(float width, float height) {
        titleWithIcon(str("continue.title"), 28f, 36f, UiArt.SCROLL, width);
        button(new Rect(24f, 30f, iconButtonWidth(str("common.back"), 170f), 44f),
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
        if (runs.isEmpty()) {
            label(new Rect(0f, height * 0.42f, width, 40f), str("continue.empty"), 26f,
                    app.theme().textSecondary(), TextAlign.CENTER);
            String newGameLabel = str("menu.newGame");
            float newGameWidth = iconButtonWidth(newGameLabel, 300f);
            button(new Rect((width - newGameWidth) / 2f, height * 0.52f, newGameWidth, 52f),
                    newGameLabel, UiButton.Style.PRIMARY,
                    () -> app.screens().push(new GameSelectScreen(app)))
                    .setIcon(UiArt.CROWN);
            return;
        }

        int count = runs.size();
        float margin = 60f;
        float gap = 10f;
        float rowHeight = Math.min(104f, (height - 200f - gap * (count - 1)) / count);
        rowHeight = Math.max(72f, rowHeight);
        float y = 120f;
        for (GameRun run : runs) {
            addRow(run, margin, y, width - margin * 2f, rowHeight);
            y += rowHeight + gap;
        }

        if (confirmDeleteId != null) {
            addDeleteDialog(width, height);
        }
    }

    private void addRow(GameRun run, float x, float y, float width, float height) {
        GameInfo info = games.get(run.gameCode());
        String title = info == null ? run.gameCode() : info.title(app.strings().language());
        panel(new Rect(x, y, width, height), app.theme().panelFill(),
                app.theme().panelBorder(), 2f);
        label(new Rect(x + 18f, y + 12f, width * 0.34f, 32f), title, 24f,
                app.theme().gold(), TextAlign.LEFT).setFace(FontFace.DISPLAY);
        label(new Rect(x + 18f, y + height - 36f, width * 0.34f, 24f),
                format("continue.level", run.currentLevel()), 18f,
                app.theme().textSecondary(), TextAlign.LEFT);

        float infoX = x + width * 0.36f;
        label(new Rect(infoX, y + 12f, width * 0.26f, 24f),
                format("continue.score", Format.score(run.totalScore())), 18f,
                app.theme().textSecondary(), TextAlign.LEFT);
        label(new Rect(infoX, y + height - 36f, width * 0.26f, 24f),
                format("continue.time", Format.time(run.totalTimeMs())), 18f,
                app.theme().textSecondary(), TextAlign.LEFT);
        label(new Rect(x + width * 0.63f, y + 12f, width * 0.18f, 24f),
                format("continue.date", Format.dateTime(run.updatedAt())), 16f,
                app.theme().textSecondary(), TextAlign.LEFT);

        float buttonHeight = Math.min(44f, height - 20f);
        float buttonY = y + (height - buttonHeight) / 2f;
        float buttonWidth = uniformButtonWidth(120f,
                str("common.resume"), str("common.delete")) + UiButton.ICON_SPACE;
        float deleteX = x + width - buttonWidth - 16f;
        float resumeX = deleteX - 14f - buttonWidth;
        UiButton resume = button(new Rect(resumeX, buttonY, buttonWidth, buttonHeight),
                str("common.resume"), UiButton.Style.PRIMARY,
                () -> resume(run));
        resume.setEnabled(!actionPending);
        resume.setIcon(UiArt.PLAY);
        button(new Rect(deleteX, buttonY, buttonWidth, buttonHeight),
                str("common.delete"), UiButton.Style.DANGER, () -> {
                    confirmDeleteId = run.id();
                    invalidate();
                }).setIcon(UiArt.CROSS);
    }

    private void resume(GameRun run) {
        if (actionPending) {
            return;
        }
        actionPending = true;
        error = "";
        invalidate();
        app.runs().resume(run.id()).whenComplete((active, failure) -> app.post(() -> {
            actionPending = false;
            if (failure != null) {
                error = SaveFailures.message(failure);
                invalidate();
                return;
            }
            app.screens().replace(new PlayScreen(app));
        }));
    }

    private void addDeleteDialog(float width, float height) {
        panel(new Rect(0f, 0f, width, height), 0xAA0C0906, 0, 0f);
        float dialogWidth = Math.min(540f, width * 0.7f);
        float dialogHeight = 220f;
        float x = (width - dialogWidth) / 2f;
        float y = (height - dialogHeight) / 2f;
        panel(new Rect(x, y, dialogWidth, dialogHeight), app.theme().panelFill(),
                app.theme().gold(), 2f);
        label(new Rect(x + 24f, y + 34f, dialogWidth - 48f, 60f),
                str("continue.deleteConfirm"), 24f, app.theme().textPrimary(),
                TextAlign.CENTER);
        float buttonWidth = uniformButtonWidth((dialogWidth - 72f) / 2f,
                str("common.delete"), str("common.cancel"));
        button(new Rect(x + 24f, y + dialogHeight - 80f, buttonWidth, 50f),
                str("common.delete"), UiButton.Style.DANGER, () -> {
                    long runId = confirmDeleteId;
                    confirmDeleteId = null;
                    invalidate();
                    app.saves().deleteRun(runId).whenComplete((ignored, failure) ->
                            app.post(this::load));
                }).setIcon(UiArt.CROSS);
        button(new Rect(x + 48f + buttonWidth, y + dialogHeight - 80f, buttonWidth, 50f),
                str("common.cancel"), UiButton.Style.SECONDARY, () -> {
                    confirmDeleteId = null;
                    invalidate();
                }).setIcon(UiArt.BACK);
    }
}
