package ru.morgan.oldgames.core.save;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Хранилище прогресса. Реализации: H2 на десктопе, SQLite на мобильных — один
 * контракт и одна схема (docs/02-database.md §7).
 */
public interface SaveRepository extends AutoCloseable {

    Profile loadOrCreateProfile();

    List<GameInfo> findGames();

    List<GameRun> findInProgressRuns(long profileId);

    GameRun startRun(long profileId, String gameCode, long seed);

    void completeLevel(long runId, int levelNo, long score, long timeMs, int attempts);

    /**
     * Записывает остаток жизней после неудачной попытки. Значение абсолютное,
     * поэтому повтор после сбоя записи идемпотентен.
     */
    void setLives(long runId, int lives);

    /** Помечает прохождение проигранным: жизни закончились. */
    void markRunLost(long runId);

    Optional<GameRun> findRun(long runId);

    List<LevelResult> findResults(long runId);

    List<HighScore> findHighScores(long profileId);

    /** Лучший закрытый уровень по каждой игре (для карточек N/10). */
    Map<String, Integer> bestLevels(long profileId);

    Optional<HighScore> findHighScore(long profileId, String gameCode);

    List<GameRun> findCompletedRuns(long profileId, String gameCode);

    void abandonRun(long runId);

    void deleteRun(long runId);

    void resetProgress(long profileId);

    Map<String, String> loadSettings(long profileId);

    void saveSettings(long profileId, Map<String, String> values);

    @Override
    void close();
}
