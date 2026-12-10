package ru.morgan.oldgames.core.screens;

import java.util.Locale;

import ru.morgan.oldgames.core.App;
import ru.morgan.oldgames.core.render.TextAlign;
import ru.morgan.oldgames.core.render.UiArt;
import ru.morgan.oldgames.core.screen.UiScreen;
import ru.morgan.oldgames.core.ui.Rect;
import ru.morgan.oldgames.core.ui.UiButton;
import ru.morgan.oldgames.core.ui.UiLabel;

/**
 * Настройки: звук, графика, интерфейс, данные. Применяются сразу, пишутся с задержкой.
 * Управляющие кнопки всех строк имеют общую ширину и рисуются одним кеглем:
 * длинная подпись расширяет кнопку, а не ужимает текст.
 */
public final class SettingsScreen extends UiScreen {

    private static final float ROW_LABEL_SIZE = 19f;
    private static final float STEP_VALUE_WIDTH = 64f;
    private static final float STEP_GAP = 4f;

    private boolean resetConfirm;

    public SettingsScreen(App app) {
        super(app);
    }

    @Override
    public void onExit() {
        app.settings().saveNow();
    }

    @Override
    protected void layout(float width, float height) {
        titleWithIcon(str("settings.title"), 26f, 36f, UiArt.GEAR, width);
        button(new Rect(24f, 28f, iconButtonWidth(str("common.back"), 170f), 44f),
                str("common.back"), UiButton.Style.QUIET, () -> app.screens().pop())
                .setIcon(UiArt.BACK);
        boolean twoColumns = width >= 1100f;
        // Панель охватывает только настоящие строки настроек, а не пустой низ экрана.
        float panelHeight = twoColumns ? 500f : height - 140f;
        panel(new Rect(40f, 92f, width - 80f, panelHeight),
                app.theme().panelFill(), app.theme().gold(), 1.5f);

        float columnWidth = twoColumns ? (width - 160f) / 2f : width - 120f;
        float leftX = 60f;
        float rightX = twoColumns ? width / 2f + 20f : 60f;
        float leftY = 104f;
        float rightY = 104f;
        float rowHeight = 44f;
        float controlWidth = controlWidth();

        leftY = group(leftX, leftY, columnWidth, "settings.audio");
        leftY = volumeRow(leftX, leftY, columnWidth, rowHeight, controlWidth, "settings.master",
                app.settings().masterVolume(), value -> app.settings().setMasterVolume(value));
        leftY = volumeRow(leftX, leftY, columnWidth, rowHeight, controlWidth, "settings.music",
                app.settings().musicVolume(), value -> app.settings().setMusicVolume(value));
        leftY = volumeRow(leftX, leftY, columnWidth, rowHeight, controlWidth, "settings.sfx",
                app.settings().sfxVolume(), value -> app.settings().setSfxVolume(value));

        leftY += 8f;
        leftY = group(leftX, leftY, columnWidth, "settings.video");
        leftY = toggleRow(leftX, leftY, columnWidth, rowHeight, controlWidth, "settings.fullscreen",
                app.settings().fullscreen(), app.settings()::setFullscreen);
        leftY = toggleRow(leftX, leftY, columnWidth, rowHeight, controlWidth, "settings.vsync",
                app.settings().vsync(), app.settings()::setVsync);
        leftY = valueRow(leftX, leftY, columnWidth, rowHeight, controlWidth, "settings.fps",
                app.settings().fpsLimit() == 0
                        ? str("settings.unlimited")
                        : Integer.toString(app.settings().fpsLimit()),
                () -> {
                    app.settings().cycleFpsLimit();
                    invalidate();
                });
        leftY = valueRow(leftX, leftY, columnWidth, rowHeight, controlWidth, "settings.quality",
                str("settings.quality." + app.settings().quality()),
                () -> {
                    String quality = app.settings().quality();
                    String next = "low".equals(quality) ? "medium"
                            : "medium".equals(quality) ? "high" : "low";
                    app.settings().setQuality(next);
                    invalidate();
                });
        leftY = toggleRow(leftX, leftY, columnWidth, rowHeight, controlWidth, "settings.parallax",
                app.settings().parallax(), app.settings()::setParallax);

        if (twoColumns) {
            rightY = group(rightX, rightY, columnWidth, "settings.interface");
            rightY = valueRow(rightX, rightY, columnWidth, rowHeight, controlWidth,
                    "settings.language",
                    str(app.strings().language().equals("en") ? "lang.en" : "lang.ru"),
                    () -> {
                        app.settings().toggleLanguage();
                        invalidate();
                    });
            rightY = scaleRow(rightX, rightY, columnWidth, rowHeight, controlWidth);
            rightY = toggleRow(rightX, rightY, columnWidth, rowHeight, controlWidth,
                    "settings.effects", app.settings().effects(), app.settings()::setEffects);
            rightY += 8f;
            rightY = group(rightX, rightY, columnWidth, "settings.data");
            addResetButton(rightX, rightY, controlWidth);
            rightY += 60f;
            addAbout(rightX, rightY, columnWidth);
        } else {
            leftY += 8f;
            leftY = group(leftX, leftY, columnWidth, "settings.interface");
            leftY = valueRow(leftX, leftY, columnWidth, rowHeight, controlWidth,
                    "settings.language",
                    str(app.strings().language().equals("en") ? "lang.en" : "lang.ru"),
                    () -> {
                        app.settings().toggleLanguage();
                        invalidate();
                    });
            leftY += 8f;
            leftY = group(leftX, leftY, columnWidth, "settings.data");
            addResetButton(leftX, leftY, controlWidth);
            leftY += 60f;
            addAbout(leftX, leftY, columnWidth);
        }

        if (resetConfirm) {
            addResetDialog(width, height);
        }
    }

    /** Общая ширина управляющих кнопок: по самой длинной подписи среди всех строк. */
    private float controlWidth() {
        return uniformButtonWidth(180f,
                str("common.on"),
                str("common.off"),
                str("settings.unlimited"),
                str("settings.quality.low"),
                str("settings.quality.medium"),
                str("settings.quality.high"),
                str("lang.ru"),
                str("lang.en"),
                str("settings.reset"));
    }

    private float group(float x, float y, float width, String key) {
        label(new Rect(x, y, width, 30f), str(key), 22f, app.theme().gold(), TextAlign.LEFT);
        panel(new Rect(x, y + 34f, width, 2f), app.theme().panelBorder(), 0, 0f);
        return y + 44f;
    }

    private float volumeRow(float x, float y, float width, float rowHeight, float controlWidth,
                            String key, float value, FloatConsumer setter) {
        return stepperRow(x, y, width, rowHeight, controlWidth, key,
                String.format(Locale.ROOT, "%d%%", Math.round(value * 100f)),
                () -> {
                    setter.accept(Math.max(0f, value - 0.1f));
                    invalidate();
                },
                () -> {
                    setter.accept(Math.min(1f, value + 0.1f));
                    invalidate();
                });
    }

    private float toggleRow(float x, float y, float width, float rowHeight, float controlWidth,
                            String key, boolean value, BooleanConsumer setter) {
        rowLabel(x, y, width, controlWidth, key);
        button(new Rect(x + width - controlWidth, y + 4f, controlWidth, 36f),
                str(value ? "common.on" : "common.off"), UiButton.Style.QUIET, () -> {
                    setter.accept(!value);
                    invalidate();
                });
        return y + rowHeight;
    }

    private float valueRow(float x, float y, float width, float rowHeight, float controlWidth,
                           String key, String value, Runnable action) {
        rowLabel(x, y, width, controlWidth, key);
        button(new Rect(x + width - controlWidth, y + 4f, controlWidth, 36f), value,
                UiButton.Style.QUIET, action);
        return y + rowHeight;
    }

    private float scaleRow(float x, float y, float width, float rowHeight, float controlWidth) {
        return stepperRow(x, y, width, rowHeight, controlWidth, "settings.uiScale",
                String.format(Locale.ROOT, "%.1f", app.settings().uiScale()),
                () -> {
                    app.settings().setUiScale(app.settings().uiScale() - 0.1f);
                    invalidate();
                },
                () -> {
                    app.settings().setUiScale(app.settings().uiScale() + 0.1f);
                    invalidate();
                });
    }

    /** Строка со значением между «−» и «+»: весь блок занимает общую ширину кнопок. */
    private float stepperRow(float x, float y, float width, float rowHeight, float controlWidth,
                             String key, String value, Runnable decrease, Runnable increase) {
        rowLabel(x, y, width, controlWidth, key);
        float stepWidth = (controlWidth - STEP_VALUE_WIDTH - STEP_GAP * 2f) / 2f;
        float controlX = x + width - controlWidth;
        button(new Rect(controlX, y + 4f, stepWidth, 36f), "−", UiButton.Style.QUIET, decrease);
        label(new Rect(controlX + stepWidth + STEP_GAP, y + 8f, STEP_VALUE_WIDTH, 28f), value,
                18f, app.theme().textSecondary(), TextAlign.CENTER);
        button(new Rect(controlX + stepWidth + STEP_GAP + STEP_VALUE_WIDTH + STEP_GAP, y + 4f,
                stepWidth, 36f), "+", UiButton.Style.QUIET, increase);
        return y + rowHeight;
    }

    private void rowLabel(float x, float y, float width, float controlWidth, String key) {
        float labelWidth = width - controlWidth - 12f;
        UiLabel label = label(new Rect(x, y + 8f, labelWidth, 28f), str(key), ROW_LABEL_SIZE,
                app.theme().textPrimary(), TextAlign.LEFT);
        label.setMaxWidth(labelWidth);
    }

    private void addResetButton(float x, float y, float width) {
        float resetWidth = Math.max(width, iconButtonWidth(str("settings.reset"), width));
        button(new Rect(x, y, resetWidth, 42f), str("settings.reset"),
                UiButton.Style.DANGER, () -> {
                    resetConfirm = true;
                    invalidate();
                }).setIcon(UiArt.SKULL);
    }

    private void addAbout(float x, float y, float width) {
        UiLabel about = label(new Rect(x, y, width, 80f),
                format("settings.aboutText", App.VERSION), 15f,
                app.theme().textSecondary(), TextAlign.LEFT);
        about.setMaxWidth(width);
    }

    private void addResetDialog(float width, float height) {
        panel(new Rect(0f, 0f, width, height), 0xAA0C0906, 0, 0f);
        float dialogWidth = Math.min(560f, width * 0.72f);
        float dialogHeight = 240f;
        float x = (width - dialogWidth) / 2f;
        float y = (height - dialogHeight) / 2f;
        panel(new Rect(x, y, dialogWidth, dialogHeight), app.theme().panelFill(),
                app.theme().gold(), 2f);
        UiLabel message = label(new Rect(x + 24f, y + 26f, dialogWidth - 48f, 70f),
                str("settings.resetConfirm"), 21f, app.theme().textPrimary(),
                TextAlign.CENTER);
        message.setMaxWidth(dialogWidth - 48f);
        float buttonWidth = uniformButtonWidth((dialogWidth - 72f) / 2f,
                str("common.yes"), str("common.cancel"));
        button(new Rect(x + 24f, y + dialogHeight - 80f, buttonWidth, 50f),
                str("common.yes"), UiButton.Style.DANGER, () -> {
                    resetConfirm = false;
                    invalidate();
                    app.runs().clearActive();
                    app.saves().resetProgress(app.profileId());
                }).setIcon(UiArt.CHECK);
        button(new Rect(x + 48f + buttonWidth, y + dialogHeight - 80f, buttonWidth, 50f),
                str("common.cancel"), UiButton.Style.SECONDARY, () -> {
                    resetConfirm = false;
                    invalidate();
                }).setIcon(UiArt.CROSS);
    }

    @FunctionalInterface
    private interface FloatConsumer {
        void accept(float value);
    }

    @FunctionalInterface
    private interface BooleanConsumer {
        void accept(boolean value);
    }
}
