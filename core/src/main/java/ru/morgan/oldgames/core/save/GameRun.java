package ru.morgan.oldgames.core.save;

import java.time.Instant;

/** Одно прохождение игры. */
public record GameRun(long id,
                      long profileId,
                      String gameCode,
                      RunStatus status,
                      int currentLevel,
                      long totalScore,
                      long totalTimeMs,
                      long seed,
                      Instant startedAt,
                      Instant updatedAt,
                      Instant finishedAt) {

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
        if (totalScore < 0L || totalTimeMs < 0L) {
            throw new IllegalArgumentException("Счёт и время не могут быть отрицательными");
        }
    }
}
