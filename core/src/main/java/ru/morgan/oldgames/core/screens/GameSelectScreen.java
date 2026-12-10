package ru.morgan.oldgames.core.screens;

import java.util.ArrayList;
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
import ru.morgan.oldgames.core.save.HighScore;
import ru.morgan.oldgames.core.save.SaveFailures;
import ru.morgan.oldgames.core.screen.UiScreen;
import ru.morgan.oldgames.core.ui.Rect;
import ru.morgan.oldgames.core.ui.UiButton;
import ru.morgan.oldgames.core.util.Format;

/** Выбор игры: карточки 7 игр, лучший результат, прогресс N/10 и активное прохождение. */
public final class GameSelectScreen extends UiScreen {

    private List<Card> cards = List.of();
    private boolean loading = true;
    private String error = "";

    public GameSelectScreen(App app) {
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
        CompletableFuture<List<GameInfo>> gamesFuture = app.saves().games();
        CompletableFuture<List<HighScore>> scoresFuture = app.saves().highScores(app.profileId());
        CompletableFuture<List<GameRun>> runsFuture = app.saves().inProgressRuns(app.profileId());
        CompletableFuture<Map<String, Integer>> levelsFuture = app.saves().bestLevels(app.profileId());
        CompletableFuture.allOf(gamesFuture, scoresFuture, runsFuture, levelsFuture)
                .whenComplete((ignored, failure) -> app.post(() -> {
                    loading = false;
                    if (failure != null) {
                        error = SaveFailures.message(failure);
                        invalidate();
                        return;
                    }
                    Map<String, HighScore> scores = new HashMap<>();
                    for (HighScore score : scoresFuture.join()) {
                        scores.put(score.gameCode(), score);
                    }
                    Map<String, GameRun> active = new HashMap<>();
                    for (GameRun run : runsFuture.join()) {
                        active.put(run.gameCode(), run);
                    }
                    Map<String, Integer> levels = levelsFuture.join();
                    List<Card> loaded = new ArrayList<>();
                    for (GameInfo info : gamesFuture.join()) {
                        loaded.add(new Card(info, scores.get(info.code()), active.get(info.code()),
                                levels.getOrDefault(info.code(), 0),
                                app.games().isRegistered(info.code())));
                    }
                    cards = loaded;
                    invalidate();
                }));
    }

    @Override
    protected void layout(float width, float height) {
        titleWithIcon(str("select.title"), 28f, 36f, UiArt.SWORDS, width);
        button(new Rect(24f, 30f, iconButtonWidth(str("common.back"), 170f), 44f),
                str("common.back"), UiButton.Style.QUIET, () -> app.screens().pop())
                .setIcon(UiArt.BACK);

        if (loading) {
            label(new Rect(0f, height / 2f - 20f, width, 40f), str("common.loading"), 24f,
                    app.theme().textSecondary(), TextAlign.CENTER);
            return;
        }
        if (!error.isEmpty()) {
            label(new Rect(width * 0.15f, height / 2f - 60f, width * 0.7f, 60f), error, 22f,
                    app.theme().danger(), TextAlign.CENTER);
            String retryLabel = str("error.retry");
            float retryWidth = iconButtonWidth(retryLabel, 220f);
            button(new Rect((width - retryWidth) / 2f, height / 2f + 10f, retryWidth, 48f),
                    retryLabel, UiButton.Style.PRIMARY, this::load).setIcon(UiArt.REFRESH);
            return;
        }

        int columns = width < 900f ? 1 : width < 1300f ? 2 : 4;
        float margin = 48f;
        float gap = 18f;
        int rows = Math.max(1, (cards.size() + columns - 1) / columns);
        float cardWidth = (width - margin * 2f - gap * (columns - 1)) / columns;
        float available = height - 150f - 40f;
        float cardHeight = Math.min(200f, (available - gap * (rows - 1)) / rows);
        cardHeight = Math.max(120f, cardHeight);
        float startY = 140f;

        for (int index = 0; index < cards.size(); index++) {
            Card card = cards.get(index);
            int column = index % columns;
            int row = index / columns;
            float x = margin + column * (cardWidth + gap);
            float y = startY + row * (cardHeight + gap);
            addCard(card, x, y, cardWidth, cardHeight);
        }
    }

    private void addCard(Card card, float x, float y, float width, float height) {
        int border = card.active() != null ? app.theme().gold() : app.theme().panelBorder();
        panel(new Rect(x, y, width, height), app.theme().panelFill(), border, 2f);
        float padding = 16f;
        label(new Rect(x + padding, y + padding, width - padding * 2f, 36f),
                card.info().title(app.strings().language()), 27f, app.theme().gold(),
                TextAlign.LEFT).setFace(FontFace.DISPLAY);

        String best = card.best() == null
                ? str("select.noBest")
                : format("select.best", Format.score(card.best().bestScore()));
        label(new Rect(x + padding, y + padding + 38f, width - padding * 2f, 26f), best, 18f,
                app.theme().textSecondary(), TextAlign.LEFT);
        label(new Rect(x + padding, y + padding + 66f, width - padding * 2f, 26f),
                format("select.progress", card.bestLevel()), 18f, app.theme().textSecondary(),
                TextAlign.LEFT);
        if (card.active() != null) {
            label(new Rect(x + padding, y + padding + 94f, width - padding * 2f, 26f),
                    format("select.active", card.active().currentLevel()), 18f,
                    app.theme().gold(), TextAlign.LEFT);
        }

        float buttonHeight = 46f;
        float buttonY = y + height - buttonHeight - padding;
        if (card.implemented()) {
            button(new Rect(x + padding, buttonY, width - padding * 2f, buttonHeight),
                    str("common.play"), UiButton.Style.PRIMARY,
                    () -> app.screens().push(new GameIntroScreen(app, card.info())))
                    .setIcon(UiArt.PLAY);
        } else {
            UiButton soon = button(new Rect(x + padding, buttonY, width - padding * 2f, buttonHeight),
                    str("select.soon"), UiButton.Style.QUIET, () -> {
                        // Игра ещё не реализована — карточка только информирует.
                    });
            soon.setEnabled(false);
        }
    }

    private record Card(GameInfo info, HighScore best, GameRun active, int bestLevel,
                        boolean implemented) {
    }
}
