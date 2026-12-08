package ru.morgan.oldgames.core.screens;

import java.util.Locale;

import ru.morgan.oldgames.core.App;
import ru.morgan.oldgames.core.render.TextAlign;
import ru.morgan.oldgames.core.screen.UiScreen;
import ru.morgan.oldgames.core.ui.Rect;
import ru.morgan.oldgames.core.ui.UiButton;
import ru.morgan.oldgames.core.ui.UiLabel;

/** Настройки: звук, графика, интерфейс, данные. Применяются сразу, пишутся с задержкой. */
public final class SettingsScreen extends UiScreen {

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
        label(new Rect(0f, 30f, width, 52f), str("settings.title"), 38f,
                app.theme().textPrimary(), TextAlign.CENTER);
        button(new Rect(24f, 30f, 140f, 44f), str("common.back"),
                UiButton.Style.QUIET, () -> app.screens().pop());

        boolean twoColumns = width >= 1100f;
        float columnWidth = twoColumns ? (width - 160f) / 2f : width - 120f;
        float leftX = 60f;
        float rightX = twoColumns ? width / 2f + 20f : 60f;
        float leftY = 104f;
        float rightY = 104f;
        float rowHeight = 44f;

        leftY = group(leftX, leftY, columnWidth, "settings.audio");
        leftY = volumeRow(leftX, leftY, columnWidth, rowHeight, "settings.master",
                app.settings().masterVolume(), value -> app.settings().setMasterVolume(value));
        leftY = volumeRow(leftX, leftY, columnWidth, rowHeight, "settings.music",
                app.settings().musicVolume(), value -> app.settings().setMusicVolume(value));
        leftY = volumeRow(leftX, leftY, columnWidth, rowHeight, "settings.sfx",
                app.settings().sfxVolume(), value -> app.settings().setSfxVolume(value));

        leftY += 8f;
        leftY = group(leftX, leftY, columnWidth, "settings.video");
        leftY = toggleRow(leftX, leftY, columnWidth, rowHeight, "settings.fullscreen",
                app.settings().fullscreen(), app.settings()::setFullscreen);
        leftY = toggleRow(leftX, leftY, columnWidth, rowHeight, "settings.vsync",
                app.settings().vsync(), app.settings()::setVsync);
        leftY = valueRow(leftX, leftY, columnWidth, rowHeight, "settings.fps",
                app.settings().fpsLimit() == 0
                        ? str("settings.unlimited")
                        : Integer.toString(app.settings().fpsLimit()),
                () -> {
                    app.settings().cycleFpsLimit();
                    invalidate();
                });
        leftY = valueRow(leftX, leftY, columnWidth, rowHeight, "settings.quality",
                str("settings.quality." + app.settings().quality()),
                () -> {
                    String quality = app.settings().quality();
                    String next = "low".equals(quality) ? "medium"
                            : "medium".equals(quality) ? "high" : "low";
                    app.settings().setQuality(next);
                    invalidate();
                });
        leftY = toggleRow(leftX, leftY, columnWidth, rowHeight, "settings.parallax",
                app.settings().parallax(), app.settings()::setParallax);

        if (twoColumns) {
            rightY = group(rightX, rightY, columnWidth, "settings.interface");
            rightY = valueRow(rightX, rightY, columnWidth, rowHeight, "settings.language",
                    str(app.strings().language().equals("en") ? "lang.en" : "lang.ru"),
                    () -> {
                        app.settings().toggleLanguage();
                        invalidate();
                    });
            rightY = scaleRow(rightX, rightY, columnWidth, rowHeight);
            rightY = toggleRow(rightX, rightY, columnWidth, rowHeight, "settings.effects",
                    app.settings().effects(), app.settings()::setEffects);
            rightY += 8f;
            rightY = group(rightX, rightY, columnWidth, "settings.data");
            addResetButton(rightX, rightY, columnWidth);
            rightY += 60f;
            addAbout(rightX, rightY, columnWidth);
        } else {
            leftY += 8f;
            leftY = group(leftX, leftY, columnWidth, "settings.interface");
            leftY = valueRow(leftX, leftY, columnWidth, rowHeight, "settings.language",
                    str(app.strings().language().equals("en") ? "lang.en" : "lang.ru"),
                    () -> {
                        app.settings().toggleLanguage();
                        invalidate();
                    });
            leftY += 8f;
            leftY = group(leftX, leftY, columnWidth, "settings.data");
            addResetButton(leftX, leftY, columnWidth);
            leftY += 60f;
            addAbout(leftX, leftY, columnWidth);
        }

        if (resetConfirm) {
            addResetDialog(width, height);
        }
    }

    private float group(float x, float y, float width, String key) {
        label(new Rect(x, y, width, 30f), str(key), 22f, app.theme().gold(), TextAlign.LEFT);
        panel(new Rect(x, y + 34f, width, 2f), app.theme().panelBorder(), 0, 0f);
        return y + 44f;
    }

    private float volumeRow(float x, float y, float width, float rowHeight, String key,
                            float value, FloatConsumer setter) {
        label(new Rect(x, y + 8f, width * 0.62f, 28f), str(key), 19f,
                app.theme().textPrimary(), TextAlign.LEFT);
        UiLabel percent = label(new Rect(x + width - 200f, y + 8f, 64f, 28f),
                String.format(Locale.ROOT, "%d%%", Math.round(value * 100f)), 18f,
                app.theme().textSecondary(), TextAlign.RIGHT);
        percent.setMaxWidth(64f);
        button(new Rect(x + width - 124f, y + 4f, 36f, 36f), "−", UiButton.Style.QUIET, () -> {
            setter.accept(Math.max(0f, value - 0.1f));
            invalidate();
        });
        button(new Rect(x + width - 76f, y + 4f, 36f, 36f), "+", UiButton.Style.QUIET, () -> {
            setter.accept(Math.min(1f, value + 0.1f));
            invalidate();
        });
        return y + rowHeight;
    }

    private float toggleRow(float x, float y, float width, float rowHeight, String key,
                            boolean value, BooleanConsumer setter) {
        label(new Rect(x, y + 8f, width * 0.66f, 28f), str(key), 19f,
                app.theme().textPrimary(), TextAlign.LEFT);
        button(new Rect(x + width - 150f, y + 4f, 140f, 36f),
                str(value ? "common.on" : "common.off"), UiButton.Style.QUIET, () -> {
                    setter.accept(!value);
                    invalidate();
                });
        return y + rowHeight;
    }

    private float valueRow(float x, float y, float width, float rowHeight, String key,
                           String value, Runnable action) {
        label(new Rect(x, y + 8f, width * 0.58f, 28f), str(key), 19f,
                app.theme().textPrimary(), TextAlign.LEFT);
        button(new Rect(x + width - 190f, y + 4f, 180f, 36f), value,
                UiButton.Style.QUIET, action);
        return y + rowHeight;
    }

    private float scaleRow(float x, float y, float width, float rowHeight) {
        label(new Rect(x, y + 8f, width * 0.58f, 28f), str("settings.uiScale"), 19f,
                app.theme().textPrimary(), TextAlign.LEFT);
        label(new Rect(x + width - 210f, y + 8f, 74f, 28f),
                String.format(Locale.ROOT, "%.1f", app.settings().uiScale()), 18f,
                app.theme().textSecondary(), TextAlign.RIGHT);
        button(new Rect(x + width - 128f, y + 4f, 36f, 36f), "−", UiButton.Style.QUIET, () -> {
            app.settings().setUiScale(app.settings().uiScale() - 0.1f);
            invalidate();
        });
        button(new Rect(x + width - 80f, y + 4f, 36f, 36f), "+", UiButton.Style.QUIET, () -> {
            app.settings().setUiScale(app.settings().uiScale() + 0.1f);
            invalidate();
        });
        return y + rowHeight;
    }

    private void addResetButton(float x, float y, float width) {
        button(new Rect(x, y, Math.min(320f, width), 42f), str("settings.reset"),
                UiButton.Style.DANGER, () -> {
                    resetConfirm = true;
                    invalidate();
                });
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
        float buttonWidth = (dialogWidth - 72f) / 2f;
        button(new Rect(x + 24f, y + dialogHeight - 80f, buttonWidth, 50f),
                str("common.yes"), UiButton.Style.DANGER, () -> {
                    resetConfirm = false;
                    invalidate();
                    app.runs().clearActive();
                    app.saves().resetProgress(app.profileId());
                });
        button(new Rect(x + 48f + buttonWidth, y + dialogHeight - 80f, buttonWidth, 50f),
                str("common.cancel"), UiButton.Style.SECONDARY, () -> {
                    resetConfirm = false;
                    invalidate();
                });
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
