package ru.morgan.oldgames.core.save;

import java.time.Instant;

/** Одно прохождение игры. */
public record GameRun(long id,
                      long profileId,
                      String gameCode,
                      RunStatus status,
                      int currentLevel,
                      int livesRemaining,
                      long totalScore,
                      long totalTimeMs,
                      long seed,
                      Instant startedAt,
                      Instant updatedAt,
                      Instant finishedAt) {

    /** Жизни нового прохождения; тратятся только на неудачные попытки. */
    public static final int LIVES_PER_RUN = 3;

    public GameRun {
        if (gameCode == null || gameCode.isBlank()) {
            throw new IllegalArgumentException("gameCode обязателен");
        }
        if (status == null) {
            throw new IllegalArgumentException("status обязателен");
        }
        if (currentLevel < 1 || currentLevel > 10) {
            throw new IllegalArgumentException("currentLevel должен быть в диапазоне 1..10");
        }
        if (livesRemaining < 0) {
            throw new IllegalArgumentException("Число жизней не может быть отрицательным");
        }
        if (totalScore < 0L || totalTimeMs < 0L) {
            throw new IllegalArgumentException("Счёт и время не могут быть отрицательными");
        }
    }
}
