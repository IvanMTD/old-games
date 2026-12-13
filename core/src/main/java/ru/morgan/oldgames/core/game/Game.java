package ru.morgan.oldgames.core.game;

import ru.morgan.oldgames.core.input.InputState;
import ru.morgan.oldgames.core.render.Renderer;

/**
 * Одна классическая игра. Реализация изолирована в своём пакете
 * {@code core/game/<code>/}; регистрация — одна строка в {@link GameRegistry}.
 *
 * <p>Жизненный цикл: {@link #start} → N×(update/render) → {@link #outcome}
 * возвращает COMPLETED/FAILED → {@link #dispose}.</p>
 */
public interface Game {

    /** Стабильный код: PONG, TENNIS, SNAKE, TETRIS, ARKANOID, INVADERS, TANKS. */
    String code();

    /** Количество уровней; по ТЗ — 10. */
    int levelCount();

    /** Конфигурация уровня; детерминирована от (runSeed, levelNo). */
    LevelConfig levelConfig(long runSeed, int levelNo);

    void start(LevelConfig config, GameContext context);

    void update(double fixedDt, InputState input);

    void render(Renderer renderer, double alpha);

    LevelOutcome outcome();

    /**
     * Положение мяча по вертикали поля, если игра ведёт мяч по этой оси.
     * Встроенный режим скриншотов использует подсказку, чтобы вести ракетку за
     * мячом и снять редкий момент вроде супер-удара; на геймплей она не влияет.
     * {@code NaN} — игра такой оси не ведёт.
     */
    default float ballCourtY() {
        return Float.NaN;
    }

    void dispose();
}
