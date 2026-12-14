package ru.morgan.oldgames.core.game;

import java.util.Random;

import ru.morgan.oldgames.core.platform.Audio;

/**
 * Разрешённые игре возможности. Игра не трогает БД, файлы, экраны и глобальное
 * состояние; за сохранение и вердикты отвечает ядро.
 */
public interface GameContext {

    Audio audio();

    HudModel hud();

    /** Набранные очки уровня уже с множителем. */
    long score();

    /** Порог уровня в очках. */
    long target();

    /** Множитель очков уровня. */
    int multiplier();

    /** Начисляет базовые очки; множитель применяет ядро. */
    void addScore(long basePoints);

    /** Детерминированный генератор от seed уровня. */
    Random random();

    /** Время уровня без пауз, секунды. */
    double elapsedSeconds();

    /** Язык версии игры на момент запуска уровня: "ru" или "en". */
    default String language() {
        return "ru";
    }
}
