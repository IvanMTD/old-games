package ru.morgan.oldgames.core.screens;

import java.util.Map;

import ru.morgan.oldgames.core.App;
import ru.morgan.oldgames.core.render.TextAlign;
import ru.morgan.oldgames.core.render.UiArt;
import ru.morgan.oldgames.core.save.Profile;
import ru.morgan.oldgames.core.save.SaveFailures;
import ru.morgan.oldgames.core.screen.UiScreen;
import ru.morgan.oldgames.core.ui.Rect;
import ru.morgan.oldgames.core.ui.UiButton;
import ru.morgan.oldgames.core.ui.UiLabel;

/**
 * Boot: открыть профиль, применить настройки, показать ошибку с повтором.
 * Настройки читаются до главного меню — от них зависят язык и масштаб UI.
 */
public final class BootScreen extends UiScreen {

    private enum State {
        LOADING,
        ERROR
    }

    private State state = State.LOADING;
    private String errorMessage = "";
    private boolean loadStarted;

    public BootScreen(App app) {
        super(app);
    }

    @Override
    public void onShow() {
        if (!loadStarted) {
            loadStarted = true;
            load();
        }
    }

    private void load() {
        state = State.LOADING;
        errorMessage = "";
        invalidate();
        app.saves().profile()
                .thenCompose(profile -> app.saves().loadSettings(profile.id())
                        .thenApply(values -> new BootData(profile, values)))
                .whenComplete((data, error) -> app.post(() -> {
                    if (error != null) {
                        state = State.ERROR;
                        errorMessage = SaveFailures.message(error);
                        invalidate();
                        return;
                    }
                    app.setProfile(data.profile());
                    app.settings().applyFrom(data.values());
                    app.settings().bind(data.profile().id());
                    app.screens().replace(new MainMenuScreen(app));
                }));
    }

    @Override
    protected void layout(float width, float height) {
        float logoSize = Math.min(280f, Math.min(height * 0.33f, width * 0.3f));
        float logoY = height * 0.20f;
        if (layoutRenderer.hasArt(UiArt.LOGO)) {
            art(new Rect((width - logoSize) / 2f, logoY, logoSize, logoSize),
                    UiArt.LOGO, 0xFFFFFFFF);
            label(new Rect(0f, logoY + logoSize - 4f, width, 36f),
                    str("app.subtitle"), 22f, app.theme().textSecondary(), TextAlign.CENTER);
        } else {
            float titleSize = Math.min(76f, width / 13f);
            title(new Rect(0f, logoY + 20f, width, titleSize + 12f), str("app.title"),
                    titleSize);
            label(new Rect(0f, logoY + 44f + titleSize, width, 36f),
                    str("app.subtitle"), 22f, app.theme().textSecondary(), TextAlign.CENTER);
        }

        if (state == State.LOADING) {
            label(new Rect(0f, height * 0.62f, width, 36f),
                    str("boot.checking"), 22f, app.theme().textSecondary(), TextAlign.CENTER);
            progress(new Rect(width / 2f - 200f, height * 0.69f, 400f, 10f), 1L, 3L);
            return;
        }

        label(new Rect(0f, height * 0.20f, width, 48f),
                str("boot.error"), 32f, app.theme().danger(), TextAlign.CENTER);
        UiLabel message = label(new Rect(width * 0.2f, height * 0.20f + 58f, width * 0.6f, 120f),
                errorMessage, 20f, app.theme().textSecondary(), TextAlign.CENTER);
        message.setMaxWidth(width * 0.6f);

        String retryLabel = str("boot.retry");
        String exitLabel = str("boot.exit");
        float buttonWidth = uniformButtonWidth(220f, retryLabel, exitLabel);
        float y = height * 0.52f;
        button(new Rect(width / 2f - buttonWidth - 10f, y, buttonWidth, 52f),
                retryLabel, UiButton.Style.PRIMARY, this::load).setIcon(UiArt.REFRESH);
        button(new Rect(width / 2f + 10f, y, buttonWidth, 52f),
                exitLabel, UiButton.Style.SECONDARY, app::exit).setIcon(UiArt.EXIT);
    }

    private record BootData(Profile profile, Map<String, String> values) {
    }
}
