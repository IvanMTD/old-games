package ru.morgan.oldgames.core.screens;

import ru.morgan.oldgames.core.App;
import ru.morgan.oldgames.core.platform.Audio;
import ru.morgan.oldgames.core.render.TextAlign;
import ru.morgan.oldgames.core.render.UiArt;
import ru.morgan.oldgames.core.save.SaveFailures;
import ru.morgan.oldgames.core.screen.UiScreen;
import ru.morgan.oldgames.core.ui.Rect;
import ru.morgan.oldgames.core.ui.UiButton;

/**
 * Главное меню: логотип игры, новая игра, продолжение, рекорды, настройки,
 * выход. Все пункты меню одной ширины и высоты, подписи — одним кеглем
 * «летописного» шрифта со значком в медальоне.
 */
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
        float logoSize = Math.min(300f, Math.min(height * 0.33f, width * 0.32f));
        float logoX = (width - logoSize) / 2f;
        float logoY = Math.max(16f, height * 0.035f);
        float titleBottom;
        if (layoutRenderer.hasArt(UiArt.LOGO)) {
            art(new Rect(logoX, logoY, logoSize, logoSize), UiArt.LOGO, 0xFFFFFFFF);
            label(new Rect(0f, logoY + logoSize - 6f, width, 28f),
                    str("app.subtitle"), 20f, app.theme().textSecondary(), TextAlign.CENTER);
            titleBottom = logoY + logoSize + 22f;
        } else {
            // Без файла логотипа остаётся прежний текстовый заголовок.
            float titleSize = Math.min(84f, width / 12f);
            title(new Rect(0f, logoY + 30f, width, titleSize + 10f), str("app.title"),
                    titleSize);
            label(new Rect(0f, logoY + 46f + titleSize, width, 28f),
                    str("app.subtitle"), 20f, app.theme().textSecondary(), TextAlign.CENTER);
            titleBottom = logoY + 74f + titleSize + 22f;
        }

        String continueLabel = inProgressCount > 0
                ? format("menu.continueCount", inProgressCount)
                : str("menu.continue");
        float menuWidth = Math.max(Math.min(500f, width * 0.34f),
                uniformButtonWidth(0f, str("menu.newGame"), continueLabel,
                        str("menu.records"), str("menu.settings"), str("menu.exit")));
        float buttonHeight = Math.max(50f, Math.min(62f, height * 0.068f));
        float gap = Math.max(8f, Math.min(12f, height * 0.013f));
        float x = (width - menuWidth) / 2f;
        float menuHeight = buttonHeight * 5f + gap * 4f;
        float y = Math.max(height * 0.38f, titleBottom);
        if (y + menuHeight > height - 84f) {
            y = height - 84f - menuHeight;
        }

        button(new Rect(x, y, menuWidth, buttonHeight), str("menu.newGame"),
                UiButton.Style.PRIMARY,
                () -> app.screens().push(new GameSelectScreen(app)))
                .setIcon(UiArt.CROWN);
        y += buttonHeight + gap;

        UiButton continueButton = button(new Rect(x, y, menuWidth, buttonHeight),
                continueLabel, UiButton.Style.SECONDARY,
                () -> app.screens().push(new ContinueScreen(app)));
        continueButton.setIcon(UiArt.SCROLL);
        continueButton.setEnabled(inProgressCount > 0);
        y += buttonHeight + gap;

        button(new Rect(x, y, menuWidth, buttonHeight), str("menu.records"),
                UiButton.Style.SECONDARY,
                () -> app.screens().push(new RecordsScreen(app)))
                .setIcon(UiArt.TROPHY);
        y += buttonHeight + gap;

        button(new Rect(x, y, menuWidth, buttonHeight), str("menu.settings"),
                UiButton.Style.SECONDARY,
                () -> app.screens().push(new SettingsScreen(app)))
                .setIcon(UiArt.GEAR);
        y += buttonHeight + gap;

        if (!app.platform().touch()) {
            button(new Rect(x, y, menuWidth, buttonHeight), str("menu.exit"),
                    UiButton.Style.QUIET, () -> {
                        exitConfirm = true;
                        invalidate();
                    }).setIcon(UiArt.EXIT);
        }

        if (!loadError.isEmpty()) {
            label(new Rect(0f, height - 128f, width, 26f), loadError, 18f,
                    app.theme().danger(), TextAlign.CENTER);
        }

        String languageLabel = str(app.strings().language().equals("en") ? "lang.en" : "lang.ru");
        float utilityWidth = utilityWidth(languageLabel, str("app.licenses"));
        float utilityHeight = buttonHeight;
        float utilityY = height - utilityHeight - 40f;
        button(new Rect(24f, utilityY, utilityWidth, utilityHeight), languageLabel,
                UiButton.Style.QUIET, () -> {
                    app.settings().toggleLanguage();
                    invalidate();
                }).setIcon(UiArt.QUILL);
        button(new Rect(width - 24f - utilityWidth, utilityY, utilityWidth, utilityHeight),
                str("app.licenses"), UiButton.Style.QUIET,
                () -> app.screens().push(new LicensesScreen(app)))
                .setIcon(UiArt.BOOK);
        label(new Rect(0f, height - 24f, width, 22f),
                format("app.version", App.VERSION), 15f, app.theme().textSecondary(),
                TextAlign.CENTER);

        if (exitConfirm) {
            addConfirmDialog(width, height, str("menu.exitConfirm"),
                    str("common.yes"), () -> {
                        app.settings().saveNow();
                        app.exit();
                    });
        }
    }

    /** Ширина утилитарных «табличек» внизу: общая для языка и лицензий. */
    private float utilityWidth(String language, String licenses) {
        float needed = Math.max(
                UiButton.preferredWidth(layoutRenderer, language, UiButton.DEFAULT_TEXT_SIZE),
                UiButton.preferredWidth(layoutRenderer, licenses, UiButton.DEFAULT_TEXT_SIZE));
        return Math.max(238f, needed + UiButton.ICON_SPACE);
    }

    private void addConfirmDialog(float width, float height, String message,
                                  String yesLabel, Runnable onYes) {
        panel(new Rect(0f, 0f, width, height), 0xAA0C0906, 0, 0f);
        float dialogWidth = Math.min(600f, width * 0.7f);
        float dialogHeight = 260f;
        float x = (width - dialogWidth) / 2f;
        float y = (height - dialogHeight) / 2f;
        panel(new Rect(x, y, dialogWidth, dialogHeight), app.theme().panelFill(),
                app.theme().gold(), 2f);
        label(new Rect(x + 24f, y + 30f, dialogWidth - 48f, 60f), message, 26f,
                app.theme().textPrimary(), TextAlign.CENTER);
        float buttonWidth = uniformButtonWidth((dialogWidth - 72f) / 2f,
                yesLabel, str("common.cancel"));
        button(new Rect(x + 24f, y + dialogHeight - 84f, buttonWidth, 52f),
                yesLabel, UiButton.Style.DANGER, onYes).setIcon(UiArt.CHECK);
        button(new Rect(x + 48f + buttonWidth, y + dialogHeight - 84f, buttonWidth, 52f),
                str("common.cancel"), UiButton.Style.SECONDARY, () -> {
                    exitConfirm = false;
                    invalidate();
                }).setIcon(UiArt.CROSS);
    }
}
