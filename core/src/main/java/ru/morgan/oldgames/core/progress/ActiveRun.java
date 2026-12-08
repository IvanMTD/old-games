package ru.morgan.oldgames.core.progress;

import ru.morgan.oldgames.core.save.GameRun;

/** Активное прохождение в памяти ядра (снимок строки {@code game_run}). */
public record ActiveRun(long runId, long profileId, String gameCode, long seed,
                        int currentLevel, int livesRemaining, long totalScore,
                        long totalTimeMs) {

    public static ActiveRun from(GameRun run) {
        return new ActiveRun(run.id(), run.profileId(), run.gameCode(), run.seed(),
                run.currentLevel(), run.livesRemaining(), run.totalScore(), run.totalTimeMs());
    }

    public ActiveRun advanced(int newLevel, long addedScore, long addedTimeMs) {
        return new ActiveRun(runId, profileId, gameCode, seed,
                Math.min(LevelRules.LEVEL_COUNT, newLevel), livesRemaining,
                totalScore + addedScore, totalTimeMs + addedTimeMs);
    }

    public ActiveRun withLives(int newLives) {
        return new ActiveRun(runId, profileId, gameCode, seed, currentLevel,
                Math.max(0, newLives), totalScore, totalTimeMs);
    }
}
