package ru.morgan.oldgames.core.game;

import java.util.Random;

import ru.morgan.oldgames.core.platform.Audio;
import ru.morgan.oldgames.core.platform.Clock;

/**
 * Реализация {@link GameContext} для одного уровня. Ядро начисляет очки с
 * множителем уровня, считает время от {@link #markStarted()} без пауз и отдаёт
 * игре детерминированный {@link Random}.
 */
public final class BasicGameContext implements GameContext {

    private final Audio audio;
    private final long target;
    private final int multiplier;
    private final Random random;
    private final Clock clock;
    private final String language;
    private final HudModel hud = new HudModel();

    private long score;
    private double startedAt = -1d;
    private double pausedAt = -1d;
    private double pausedTotal;
    private boolean running;

    public BasicGameContext(Audio audio, long target, int multiplier, long seed, Clock clock) {
        this(audio, target, multiplier, seed, clock, "ru");
    }

    public BasicGameContext(Audio audio, long target, int multiplier, long seed, Clock clock,
                            String language) {
        this.audio = audio;
        this.target = target;
        this.multiplier = multiplier;
        this.random = new Random(seed);
        this.clock = clock;
        this.language = "en".equalsIgnoreCase(language) ? "en" : "ru";
    }

    @Override
    public String language() {
        return language;
    }

    /** Запускает таймер уровня (после отсчёта 3–2–1). */
    public void markStarted() {
        if (startedAt < 0d) {
            startedAt = clock.nowSeconds();
            running = true;
        }
    }

    /** Пауза не входит во время уровня (docs/04-save-load.md §4). */
    public void pauseTimer() {
        if (running && pausedAt < 0d) {
            pausedAt = clock.nowSeconds();
            running = false;
        }
    }

    public void resumeTimer() {
        if (!running && pausedAt >= 0d) {
            pausedTotal += clock.nowSeconds() - pausedAt;
            pausedAt = -1d;
            running = true;
        }
    }

    @Override
    public Audio audio() {
        return audio;
    }

    @Override
    public HudModel hud() {
        return hud;
    }

    @Override
    public long score() {
        return score;
    }

    @Override
    public long target() {
        return target;
    }

    @Override
    public int multiplier() {
        return multiplier;
    }

    @Override
    public void addScore(long basePoints) {
        if (basePoints <= 0L) {
            throw new IllegalArgumentException("Базовые очки должны быть положительными");
        }
        score = Math.addExact(score, Math.multiplyExact(basePoints, multiplier));
    }

    @Override
    public Random random() {
        return random;
    }

    @Override
    public double elapsedSeconds() {
        if (startedAt < 0d) {
            return 0d;
        }
        double now = running ? clock.nowSeconds() : pausedAt;
        return Math.max(0d, now - startedAt - pausedTotal);
    }
}
