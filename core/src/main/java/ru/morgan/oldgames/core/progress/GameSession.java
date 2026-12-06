package ru.morgan.oldgames.core.progress;

import ru.morgan.oldgames.core.game.BasicGameContext;
import ru.morgan.oldgames.core.game.Game;
import ru.morgan.oldgames.core.game.LevelConfig;
import ru.morgan.oldgames.core.game.LevelOutcome;
import ru.morgan.oldgames.core.input.InputState;
import ru.morgan.oldgames.core.render.Renderer;

/** Один запуск уровня: игра, её конфигурация, контекст очков и номер попытки. */
public final class GameSession {

    private final Game game;
    private final LevelConfig config;
    private final BasicGameContext context;
    private final int attemptNo;
    private final boolean training;

    private boolean started;
    private LevelReport report;

    GameSession(Game game, LevelConfig config, BasicGameContext context,
                int attemptNo, boolean training) {
        this.game = game;
        this.config = config;
        this.context = context;
        this.attemptNo = attemptNo;
        this.training = training;
    }

    /** Запускает игру; таймер уровня стартует отдельно после отсчёта 3–2–1. */
    public void start() {
        if (started) {
            return;
        }
        started = true;
        game.start(config, context);
    }

    /** Включает таймер уровня и разрешает симуляцию. */
    public void markTimerStarted() {
        context.markStarted();
    }

    /** Останавливает часы уровня на время паузы. */
    public void pauseTimer() {
        context.pauseTimer();
    }

    public void resumeTimer() {
        context.resumeTimer();
    }

    public void update(double fixedDt, InputState input) {
        if (started && report == null) {
            game.update(fixedDt, input);
        }
    }

    public void render(Renderer renderer, double alpha) {
        if (started) {
            game.render(renderer, alpha);
        }
    }

    public Game game() {
        return game;
    }

    public LevelConfig config() {
        return config;
    }

    public BasicGameContext context() {
        return context;
    }

    public int attemptNo() {
        return attemptNo;
    }

    public boolean training() {
        return training;
    }

    public LevelOutcome outcome() {
        return game.outcome();
    }

    LevelReport report() {
        return report;
    }

    void report(LevelReport report) {
        this.report = report;
    }

    /** Время уровня в миллисекундах на момент завершения. */
    public long elapsedMillis() {
        return Math.round(context.elapsedSeconds() * 1000d);
    }

    public void dispose() {
        game.dispose();
    }
}
