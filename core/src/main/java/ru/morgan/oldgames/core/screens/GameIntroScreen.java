package ru.morgan.oldgames.core.screens;

import java.util.Optional;

import ru.morgan.oldgames.core.App;
import ru.morgan.oldgames.core.render.FontFace;
import ru.morgan.oldgames.core.render.TextAlign;
import ru.morgan.oldgames.core.render.UiArt;
import ru.morgan.oldgames.core.save.GameInfo;
import ru.morgan.oldgames.core.save.GameRun;
import ru.morgan.oldgames.core.save.HighScore;
import ru.morgan.oldgames.core.save.SaveFailures;
import ru.morgan.oldgames.core.screen.UiScreen;
import ru.morgan.oldgames.core.ui.Rect;
import ru.morgan.oldgames.core.ui.UiButton;
import ru.morgan.oldgames.core.ui.UiLabel;
import ru.morgan.oldgames.core.util.Format;

/** Карточка игры: описание, управление, начать/продолжить. */
public final class GameIntroScreen extends UiScreen {

    private final GameInfo info;
    private HighScore best;
    private GameRun active;
    private boolean confirmRestart;
    private boolean actionPending;
    private String error = "";
    private boolean loaded;

    public GameIntroScreen(App app, GameInfo info) {
        super(app);
        this.info = info;
    }

    @Override
    public void onShow() {
        if (!loaded) {
            loaded = true;
            load();
        }
    }

    @Override
    protected boolean handleBack() {
        if (confirmRestart) {
            confirmRestart = false;
            invalidate();
            return true;
        }
        return super.handleBack();
    }

    private void load() {
        app.saves().highScore(app.profileId(), info.code())
                .thenCombine(app.saves().inProgressRuns(app.profileId()), (score, runs) -> {
                    Optional<GameRun> matching = runs.stream()
                            .filter(run -> run.gameCode().equals(info.code()))
                            .findFirst();
                    return new IntroData(score.orElse(null), matching.orElse(null));
                })
                .whenComplete((data, failure) -> app.post(() -> {
                    if (failure != null) {
                        error = SaveFailures.message(failure);
                    } else {
                        best = data.best();
                        active = data.active();
                    }
                    invalidate();
                }));
    }

    @Override
    protected void layout(float width, float height) {
        boolean implemented = app.games().isRegistered(info.code());
        button(new Rect(24f, 28f, iconButtonWidth(str("common.back"), 170f), 44f),
                str("common.back"), UiButton.Style.QUIET, () -> app.screens().pop())
                .setIcon(UiArt.BACK);
        float panelWidth = Math.min(1000f, width * 0.78f);
        float panelHeight = Math.min(540f, height * 0.80f);
        float x = (width - panelWidth) / 2f;
        float y = (height - panelHeight) / 2f;
        panel(new Rect(x, y, panelWidth, panelHeight), app.theme().panelFill(),
                app.theme().gold(), 2f);

        float padding = 28f;
        label(new Rect(x + padding, y + padding, panelWidth - padding * 2f, 46f),
                info.title(app.strings().language()), 34f, app.theme().gold(),
                TextAlign.LEFT).setFace(FontFace.DISPLAY);

        String description = str("game." + info.code() + ".description");
        if (description.equals("game." + info.code() + ".description")) {
            description = str("select.soonHint");
        }
        UiLabel descriptionLabel = label(
                new Rect(x + padding, y + padding + 56f, panelWidth - padding * 2f, 120f),
                description, 21f, app.theme().textSecondary(), TextAlign.LEFT);
        descriptionLabel.setMaxWidth(panelWidth - padding * 2f);

        String controls = str("game." + info.code() + ".controls");
        float controlsY = y + padding + 190f;
        label(new Rect(x + padding, controlsY, panelWidth - padding * 2f, 26f),
                str("intro.controls"), 18f, app.theme().gold(), TextAlign.LEFT);
        label(new Rect(x + padding, controlsY + 28f, panelWidth - padding * 2f, 26f),
                controls, 19f, app.theme().textSecondary(), TextAlign.LEFT);

        float statusY = y + padding + 268f;
        String bestText = best == null
                ? str("select.noBest")
                : format("select.best", Format.score(best.bestScore()) + " · "
                        + Format.time(best.bestTimeMs()));
        label(new Rect(x + padding, statusY, panelWidth - padding * 2f, 26f), bestText, 19f,
                app.theme().textSecondary(), TextAlign.LEFT);
        if (active != null) {
            label(new Rect(x + padding, statusY + 28f, panelWidth - padding * 2f, 26f),
                    format("select.active", active.currentLevel()), 19f,
                    app.theme().gold(), TextAlign.LEFT);
        }
        if (!error.isEmpty()) {
            label(new Rect(x + padding, statusY + 60f, panelWidth - padding * 2f, 26f),
                    error, 18f, app.theme().danger(), TextAlign.LEFT);
        }

        String startLabel = active == null ? str("common.start") : str("intro.startNew");
        String resumeLabel = str("common.resume");
        float buttonWidth = uniformButtonWidth(240f, startLabel, resumeLabel)
                + UiButton.ICON_SPACE;
        float buttonY = y + panelHeight - 84f;
        float buttonX = x + padding;
        if (implemented) {
            UiButton start = button(new Rect(buttonX, buttonY, buttonWidth, 52f),
                    startLabel,
                    UiButton.Style.PRIMARY, () -> {
                        if (active != null) {
                            confirmRestart = true;
                            invalidate();
                        } else {
                            startRun();
                        }
                    });
            start.setEnabled(!actionPending);
            start.setIcon(active == null ? UiArt.PLAY : UiArt.REFRESH);
            buttonX += buttonWidth + 14f;
            if (active != null) {
                UiButton resume = button(new Rect(buttonX, buttonY, buttonWidth, 52f),
                        resumeLabel, UiButton.Style.SECONDARY, this::resumeRun);
                resume.setEnabled(!actionPending);
                resume.setIcon(UiArt.PLAY);
                buttonX += buttonWidth + 14f;
            }
        } else {
            label(new Rect(buttonX, buttonY + 12f, 280f, 30f), str("select.soon"), 22f,
                    app.theme().textSecondary(), TextAlign.LEFT);
        }

        if (confirmRestart) {
            addConfirmDialog(width, height, str("intro.startConfirm"), () -> {
                confirmRestart = false;
                startRun();
            });
        }
    }

    private void startRun() {
        actionPending = true;
        error = "";
        invalidate();
        app.runs().start(info.code()).whenComplete((run, failure) -> app.post(() -> {
            actionPending = false;
            if (failure != null) {
                error = SaveFailures.message(failure);
                invalidate();
                return;
            }
            app.screens().replace(new PlayScreen(app));
        }));
    }

    private void resumeRun() {
        if (active == null) {
            return;
        }
        actionPending = true;
        error = "";
        invalidate();
        app.runs().resume(active.id()).whenComplete((run, failure) -> app.post(() -> {
            actionPending = false;
            if (failure != null) {
                error = SaveFailures.message(failure);
                active = null;
                invalidate();
                return;
            }
            app.screens().replace(new PlayScreen(app));
        }));
    }

    private void addConfirmDialog(float width, float height, String message, Runnable onYes) {
        panel(new Rect(0f, 0f, width, height), 0xAA0C0906, 0, 0f);
        float dialogWidth = Math.min(560f, width * 0.7f);
        float dialogHeight = 230f;
        float x = (width - dialogWidth) / 2f;
        float y = (height - dialogHeight) / 2f;
        panel(new Rect(x, y, dialogWidth, dialogHeight), app.theme().panelFill(),
                app.theme().gold(), 2f);
        label(new Rect(x + 24f, y + 30f, dialogWidth - 48f, 60f), message, 24f,
                app.theme().textPrimary(), TextAlign.CENTER);
        float buttonWidth = uniformButtonWidth((dialogWidth - 72f) / 2f,
                str("common.yes"), str("common.cancel"));
        button(new Rect(x + 24f, y + dialogHeight - 80f, buttonWidth, 50f),
                str("common.yes"), UiButton.Style.DANGER, onYes).setIcon(UiArt.CHECK);
        button(new Rect(x + 48f + buttonWidth, y + dialogHeight - 80f, buttonWidth, 50f),
                str("common.cancel"), UiButton.Style.SECONDARY, () -> {
                    confirmRestart = false;
                    invalidate();
                }).setIcon(UiArt.CROSS);
    }

    private record IntroData(HighScore best, GameRun active) {
    }
}
