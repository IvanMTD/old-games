package ru.morgan.oldgames.core.save;

import java.time.Instant;

/** Результат успешно пройденного уровня. */
public record LevelResult(long id,
                          long runId,
                          int levelNo,
                          long score,
                          long timeMs,
                          int attempts,
                          Instant completedAt) {

    public LevelResult {
        if (levelNo < 1 || levelNo > 10) {
            throw new IllegalArgumentException("levelNo должен быть в диапазоне 1..10");
        }
        if (score < 0L || timeMs < 0L) {
            throw new IllegalArgumentException("Счёт и время не могут быть отрицательными");
        }
        if (attempts < 1) {
            throw new IllegalArgumentException("attempts должен быть >= 1");
        }
    }
}
