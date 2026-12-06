package ru.morgan.oldgames.core.save;

import java.time.Instant;

/** Лучший результат по игре; {@code bestRunId} может быть {@code null} после удаления прохождения. */
public record HighScore(long profileId,
                        String gameCode,
                        long bestScore,
                        long bestTimeMs,
                        Long bestRunId,
                        Instant achievedAt) {
}
