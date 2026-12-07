package ru.morgan.oldgames.core.screens;

import ru.morgan.oldgames.core.App;
import ru.morgan.oldgames.core.platform.Audio;
import ru.morgan.oldgames.core.render.TextAlign;
import ru.morgan.oldgames.core.save.SaveFailures;
import ru.morgan.oldgames.core.screen.UiScreen;
import ru.morgan.oldgames.core.ui.Rect;
import ru.morgan.oldgames.core.ui.UiButton;

/** Главное меню: новая игра, продолжение, рекорды, настройки, выход. */
public final class MainMenuScreen extends UiScreen {

    private int inProgressCount;
    private boolean exitConfirm;
    private String loadError = "";

    public MainMenuScreen(App app) {
        super(app);
    }

    @Override
    public void onShow() {
        app.platform().audio().setMusic(Audio.MusicTrack.MENU);
        refresh();
    }

    @Override
    protected boolean handleBack() {
        if (exitConfirm) {
            exitConfirm = false;
            invalidate();
        } else if (!app.platform().touch()) {
            exitConfirm = true;
            invalidate();
        }
        return true;
    }

    private void refresh() {
        app.saves().inProgressRuns(app.profileId())
                .whenComplete((runs, error) -> app.post(() -> {
                    if (error != null) {
                        loadError = SaveFailures.message(error);
                        inProgressCount = 0;
                    } else {
                        loadError = "";
                        inProgressCount = runs.size();
                    }
                    invalidate();
                }));
    }

    @Override
    protected void layout(float width, float height) {
        float titleSize = Math.min(84f, width / 12f);
        label(new Rect(0f, height * 0.10f, width, titleSize + 14f),
                str("app.title"), titleSize, app.theme().textPrimary(), TextAlign.CENTER);
        label(new Rect(0f, height * 0.10f + titleSize + 16f, width, 34f),
                str("app.subtitle"), 21f, app.theme().textSecondary(), TextAlign.CENTER);

        String continueLabel = inProgressCount > 0
                ? format("menu.continueCount", inProgressCount)
                : str("menu.continue");
        float menuWidth = uniformButtonWidth(Math.min(430f, width * 0.48f),
                str("menu.newGame"), continueLabel, str("menu.records"),
                str("menu.settings"), str("menu.exit"));
        float x = (width - menuWidth) / 2f;
        float y = height * 0.38f;
        float buttonHeight = 56f;
        float gap = 14f;

        button(new Rect(x, y, menuWidth, buttonHeight), str("menu.newGame"),
                UiButton.Style.PRIMARY,
                () -> app.screens().push(new GameSelectScreen(app)));
        y += buttonHeight + gap;

        UiButton continueButton = button(new Rect(x, y, menuWidth, buttonHeight), continueLabel,
                UiButton.Style.SECONDARY,
                () -> app.screens().push(new ContinueScreen(app)));
        continueButton.setEnabled(inProgressCount > 0);
        y += buttonHeight + gap;

        button(new Rect(x, y, menuWidth, buttonHeight), str("menu.records"),
                UiButton.Style.SECONDARY,
                () -> app.screens().push(new RecordsScreen(app)));
        y += buttonHeight + gap;

        button(new Rect(x, y, menuWidth, buttonHeight), str("menu.settings"),
                UiButton.Style.SECONDARY,
                () -> app.screens().push(new SettingsScreen(app)));
        y += buttonHeight + gap;

        if (!app.platform().touch()) {
            button(new Rect(x, y, menuWidth, buttonHeight), str("menu.exit"),
                    UiButton.Style.QUIET, () -> {
                        exitConfirm = true;
                        invalidate();
                    });
        }

        if (!loadError.isEmpty()) {
            label(new Rect(0f, height - 132f, width, 26f), loadError, 18f,
                    app.theme().danger(), TextAlign.CENTER);
        }

        String languageLabel = str(app.strings().language().equals("en") ? "lang.en" : "lang.ru");
        float utilityWidth = uniformButtonWidth(180f, languageLabel, str("app.licenses"));
        button(new Rect(24f, height - 64f, utilityWidth, 40f), languageLabel,
                UiButton.Style.QUIET, () -> {
                    app.settings().toggleLanguage();
                    invalidate();
                });
        button(new Rect(width - 24f - utilityWidth, height - 64f, utilityWidth, 40f),
                str("app.licenses"), UiButton.Style.QUIET,
                () -> app.screens().push(new LicensesScreen(app)));
        label(new Rect(0f, height - 40f, width, 24f),
                format("app.version", App.VERSION), 16f, app.theme().textSecondary(),
                TextAlign.CENTER);

        if (exitConfirm) {
            addConfirmDialog(width, height, str("menu.exitConfirm"),
                    str("common.yes"), () -> {
                        app.settings().saveNow();
                        app.exit();
                    });
        }
    }

    private void addConfirmDialog(float width, float height, String message,
                                  String yesLabel, Runnable onYes) {
        panel(new Rect(0f, 0f, width, height), 0xAA0C0906, 0, 0f);
        float dialogWidth = Math.min(560f, width * 0.7f);
        float dialogHeight = 240f;
        float x = (width - dialogWidth) / 2f;
        float y = (height - dialogHeight) / 2f;
        panel(new Rect(x, y, dialogWidth, dialogHeight),
                app.theme().panelFill(), app.theme().gold(), 2f);
        label(new Rect(x + 24f, y + 32f, dialogWidth - 48f, 52f), message, 26f,
                app.theme().textPrimary(), TextAlign.CENTER);
        float buttonWidth = uniformButtonWidth((dialogWidth - 72f) / 2f,
                yesLabel, str("common.cancel"));
        button(new Rect(x + 24f, y + dialogHeight - 84f, buttonWidth, 52f),
                yesLabel, UiButton.Style.DANGER, onYes);
        button(new Rect(x + 48f + buttonWidth, y + dialogHeight - 84f, buttonWidth, 52f),
                str("common.cancel"), UiButton.Style.SECONDARY, () -> {
                    exitConfirm = false;
                    invalidate();
                });
    }
}
