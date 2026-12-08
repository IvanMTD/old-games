package ru.morgan.oldgames.desktop.data;

import java.io.InputStream;
import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.Map;
import java.util.Optional;

import org.h2.tools.RunScript;

import ru.morgan.oldgames.core.save.GameInfo;
import ru.morgan.oldgames.core.save.GameRun;
import ru.morgan.oldgames.core.save.HighScore;
import ru.morgan.oldgames.core.save.LevelResult;
import ru.morgan.oldgames.core.save.Profile;
import ru.morgan.oldgames.core.save.RunStatus;
import ru.morgan.oldgames.core.save.SaveException;
import ru.morgan.oldgames.core.save.SaveRepository;

/**
 * H2-хранилище десктопа: файловый режим, миграции из db/migration, один
 * долгоживущий поток соединения (SaveService). Транзакция — один чекпойнт.
 */
public final class H2SaveRepository implements SaveRepository {

    public static final int SCHEMA_VERSION = 2;

    private static final Logger LOG = Logger.getLogger(H2SaveRepository.class.getName());

    private static final String RUN_COLUMNS = "id, profile_id, game_code, status, current_level,"
            + " lives_remaining, total_score, total_time_ms, seed, started_at, updated_at,"
            + " finished_at";

    private final Connection connection;

    private H2SaveRepository(Connection connection) {
        this.connection = connection;
    }

    /** Открывает файловую БД в каталоге данных приложения и применяет миграции. */
    public static H2SaveRepository openFile(Path dataDir) {
        try {
            Files.createDirectories(dataDir);
            Path databaseBase = dataDir.resolve("oldgames");
            Path databaseFile = dataDir.resolve("oldgames.mv.db");
            if (Files.exists(databaseFile)) {
                Files.copy(databaseFile, dataDir.resolve("oldgames.mv.db.bak"),
                        StandardCopyOption.REPLACE_EXISTING);
            }
            String url = "jdbc:h2:file:" + databaseBase.toAbsolutePath()
                    + ";DB_CLOSE_ON_EXIT=FALSE;AUTO_SERVER=FALSE;WRITE_DELAY=0";
            Connection connection = DriverManager.getConnection(url, "sa", "");
            H2SaveRepository repository = new H2SaveRepository(connection);
            repository.migrate();
            return repository;
        } catch (IOException ex) {
            throw new SaveException("Не удалось подготовить каталог данных: " + dataDir, ex);
        } catch (SQLException ex) {
            throw new SaveException("Не удалось открыть базу данных", ex);
        }
    }

    /** In-memory БД для тестов (та же схема и миграции). */
    public static H2SaveRepository openMemory(String name) {
        try {
            Connection connection = DriverManager.getConnection(
                    "jdbc:h2:mem:" + name + ";DB_CLOSE_DELAY=-1", "sa", "");
            H2SaveRepository repository = new H2SaveRepository(connection);
            repository.migrate();
            return repository;
        } catch (SQLException ex) {
            throw new SaveException("Не удалось открыть тестовую БД", ex);
        }
    }

    private void migrate() {
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE IF NOT EXISTS schema_version ("
                    + " version INTEGER NOT NULL,"
                    + " description VARCHAR(255) NOT NULL,"
                    + " applied_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,"
                    + " CONSTRAINT pk_schema_version PRIMARY KEY (version))");
        } catch (SQLException ex) {
            throw new SaveException("Не удалось создать schema_version", ex);
        }
        int current = currentVersion();
        if (current > SCHEMA_VERSION) {
            throw new SaveException("База данных новее приложения: схема " + current
                    + ", поддерживается " + SCHEMA_VERSION + ". Обновите игру.");
        }
        if (current == 0) {
            applyMigration("/migration/V1__init.sql", 1);
            current = 1;
        }
        if (current == 1) {
            applyMigration("/migration/V2__lives.sql", 2);
        }
    }

    private int currentVersion() {
        try (Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery(
                     "SELECT COALESCE(MAX(version), 0) FROM schema_version")) {
            return resultSet.next() ? resultSet.getInt(1) : 0;
        } catch (SQLException ex) {
            throw new SaveException("Не удалось прочитать версию схемы", ex);
        }
    }

    private void applyMigration(String resource, int expectedVersion) {
        String script = readResource(resource);
        try (Reader reader = new StringReader(script)) {
            RunScript.execute(connection, reader);
        } catch (SQLException ex) {
            throw new SaveException("Ошибка миграции " + resource, ex);
        } catch (IOException ex) {
            throw new SaveException("Не удалось прочитать миграцию " + resource, ex);
        }
        int version = currentVersion();
        if (version != expectedVersion) {
            throw new SaveException("Миграция " + resource + " не применилась: версия схемы "
                    + version + " вместо " + expectedVersion);
        }
    }

    private static String readResource(String resource) {
        try (InputStream stream = H2SaveRepository.class.getResourceAsStream(resource)) {
            if (stream == null) {
                throw new SaveException("Не найден ресурс миграции: " + resource);
            }
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new SaveException("Не удалось прочитать миграцию: " + resource, ex);
        }
    }

    @Override
    public Profile loadOrCreateProfile() {
        return inTransaction(() -> {
            try (PreparedStatement select = connection.prepareStatement(
                    "SELECT id, display_name, created_at FROM profile ORDER BY id LIMIT 1");
                 ResultSet resultSet = select.executeQuery()) {
                if (resultSet.next()) {
                    return new Profile(resultSet.getLong(1), resultSet.getString(2),
                            instant(resultSet, 3));
                }
            }
            try (PreparedStatement insert = connection.prepareStatement(
                    "INSERT INTO profile (display_name) VALUES (?)",
                    Statement.RETURN_GENERATED_KEYS)) {
                insert.setString(1, "Игрок");
                insert.executeUpdate();
                try (ResultSet keys = insert.getGeneratedKeys()) {
                    if (!keys.next()) {
                        throw new SaveException("Не удалось создать профиль");
                    }
                    long id = keys.getLong(1);
                    try (PreparedStatement select = connection.prepareStatement(
                            "SELECT id, display_name, created_at FROM profile WHERE id = ?")) {
                        select.setLong(1, id);
                        try (ResultSet resultSet = select.executeQuery()) {
                            if (!resultSet.next()) {
                                throw new SaveException("Профиль не найден после создания");
                            }
                            return new Profile(resultSet.getLong(1), resultSet.getString(2),
                                    instant(resultSet, 3));
                        }
                    }
                }
            }
        });
    }

    @Override
    public List<GameInfo> findGames() {
        List<GameInfo> games = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT code, title_ru, title_en, sort_order, level_count, enabled"
                        + " FROM game ORDER BY sort_order");
             ResultSet resultSet = statement.executeQuery()) {
            while (resultSet.next()) {
                games.add(new GameInfo(resultSet.getString(1), resultSet.getString(2),
                        resultSet.getString(3), resultSet.getInt(4), resultSet.getInt(5),
                        resultSet.getBoolean(6)));
            }
        } catch (SQLException ex) {
            throw new SaveException("Не удалось прочитать список игр", ex);
        }
        return games;
    }

    @Override
    public List<GameRun> findInProgressRuns(long profileId) {
        List<GameRun> runs = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT " + RUN_COLUMNS + " FROM game_run"
                        + " WHERE profile_id = ? AND status = 'IN_PROGRESS'"
                        + " ORDER BY updated_at DESC")) {
            statement.setLong(1, profileId);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    runs.add(run(resultSet));
                }
            }
        } catch (SQLException ex) {
            throw new SaveException("Не удалось прочитать незаконченные прохождения", ex);
        }
        return runs;
    }

    @Override
    public GameRun startRun(long profileId, String gameCode, long seed) {
        return inTransaction(() -> {
            try (PreparedStatement abandon = connection.prepareStatement(
                    "UPDATE game_run SET status = 'ABANDONED', updated_at = CURRENT_TIMESTAMP"
                            + " WHERE profile_id = ? AND game_code = ? AND status = 'IN_PROGRESS'")) {
                abandon.setLong(1, profileId);
                abandon.setString(2, gameCode);
                abandon.executeUpdate();
            }
            long id;
            try (PreparedStatement insert = connection.prepareStatement(
                    "INSERT INTO game_run (profile_id, game_code, status, current_level,"
                            + " lives_remaining, total_score, total_time_ms, seed)"
                            + " VALUES (?, ?, 'IN_PROGRESS', 1, ?, 0, 0, ?)",
                    Statement.RETURN_GENERATED_KEYS)) {
                insert.setLong(1, profileId);
                insert.setString(2, gameCode);
                insert.setInt(3, GameRun.LIVES_PER_RUN);
                insert.setLong(4, seed);
                insert.executeUpdate();
                try (ResultSet keys = insert.getGeneratedKeys()) {
                    if (!keys.next()) {
                        throw new SaveException("Не удалось создать прохождение");
                    }
                    id = keys.getLong(1);
                }
            }
            return selectRun(id).orElseThrow(
                    () -> new SaveException("Прохождение не найдено после создания"));
        });
    }

    @Override
    public void completeLevel(long runId, int levelNo, long score, long timeMs, int attempts) {
        inTransaction(() -> {
            long profileId;
            String gameCode;
            try (PreparedStatement select = connection.prepareStatement(
                    "SELECT profile_id, game_code FROM game_run"
                            + " WHERE id = ? AND status = 'IN_PROGRESS' FOR UPDATE")) {
                select.setLong(1, runId);
                try (ResultSet resultSet = select.executeQuery()) {
                    if (!resultSet.next()) {
                        throw new SaveException("Прохождение неактивно: " + runId);
                    }
                    profileId = resultSet.getLong(1);
                    gameCode = resultSet.getString(2);
                }
            }
            try (PreparedStatement exists = connection.prepareStatement(
                    "SELECT id FROM level_result WHERE run_id = ? AND level_no = ?")) {
                exists.setLong(1, runId);
                exists.setInt(2, levelNo);
                try (ResultSet resultSet = exists.executeQuery()) {
                    if (resultSet.next()) {
                        // Идемпотентность: чекпойнт уже записан.
                        return null;
                    }
                }
            }
            try (PreparedStatement insert = connection.prepareStatement(
                    "INSERT INTO level_result (run_id, level_no, score, time_ms, attempts)"
                            + " VALUES (?, ?, ?, ?, ?)")) {
                insert.setLong(1, runId);
                insert.setInt(2, levelNo);
                insert.setLong(3, score);
                insert.setLong(4, timeMs);
                insert.setInt(5, attempts);
                insert.executeUpdate();
            }
            try (PreparedStatement update = connection.prepareStatement(
                    "UPDATE game_run SET"
                            + " current_level = CASE WHEN ? < 10 THEN ? + 1 ELSE 10 END,"
                            + " total_score = total_score + ?,"
                            + " total_time_ms = total_time_ms + ?,"
                            + " updated_at = CURRENT_TIMESTAMP,"
                            + " status = CASE WHEN ? = 10 THEN 'COMPLETED' ELSE status END,"
                            + " finished_at = CASE WHEN ? = 10 THEN CURRENT_TIMESTAMP"
                            + " ELSE finished_at END"
                            + " WHERE id = ? AND status = 'IN_PROGRESS' AND current_level = ?")) {
                update.setInt(1, levelNo);
                update.setInt(2, levelNo);
                update.setLong(3, score);
                update.setLong(4, timeMs);
                update.setInt(5, levelNo);
                update.setInt(6, levelNo);
                update.setLong(7, runId);
                update.setInt(8, levelNo);
                if (update.executeUpdate() != 1) {
                    throw new SaveException("Уровень уже закрыт или прохождение неактивно");
                }
            }
            if (levelNo == 10) {
                upsertHighScore(profileId, gameCode, runId);
            }
            return null;
        });
    }

    @Override
    public void setLives(long runId, int lives) {
        if (lives < 0) {
            throw new IllegalArgumentException("Число жизней не может быть отрицательным");
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE game_run SET lives_remaining = ?, updated_at = CURRENT_TIMESTAMP"
                        + " WHERE id = ?")) {
            statement.setInt(1, lives);
            statement.setLong(2, runId);
            if (statement.executeUpdate() != 1) {
                throw new SaveException("Прохождение не найдено: " + runId);
            }
        } catch (SQLException ex) {
            throw new SaveException("Не удалось записать остаток жизней", ex);
        }
    }

    @Override
    public void markRunLost(long runId) {
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE game_run SET status = 'LOST', updated_at = CURRENT_TIMESTAMP,"
                        + " finished_at = COALESCE(finished_at, CURRENT_TIMESTAMP)"
                        + " WHERE id = ? AND status = 'IN_PROGRESS'")) {
            statement.setLong(1, runId);
            statement.executeUpdate();
        } catch (SQLException ex) {
            throw new SaveException("Не удалось пометить прохождение проигранным", ex);
        }
    }

    private void upsertHighScore(long profileId, String gameCode, long runId) throws SQLException {
        long totalScore;
        long totalTime;
        try (PreparedStatement select = connection.prepareStatement(
                "SELECT total_score, total_time_ms FROM game_run WHERE id = ?")) {
            select.setLong(1, runId);
            try (ResultSet resultSet = select.executeQuery()) {
                if (!resultSet.next()) {
                    throw new SaveException("Прохождение не найдено: " + runId);
                }
                totalScore = resultSet.getLong(1);
                totalTime = resultSet.getLong(2);
            }
        }

        Long bestScore = null;
        Long bestTime = null;
        try (PreparedStatement select = connection.prepareStatement(
                "SELECT best_score, best_time_ms FROM high_score"
                        + " WHERE profile_id = ? AND game_code = ?")) {
            select.setLong(1, profileId);
            select.setString(2, gameCode);
            try (ResultSet resultSet = select.executeQuery()) {
                if (resultSet.next()) {
                    bestScore = resultSet.getLong(1);
                    bestTime = resultSet.getLong(2);
                }
            }
        }

        boolean better = bestScore == null
                || totalScore > bestScore
                || (totalScore == bestScore && totalTime < bestTime);
        if (!better) {
            return;
        }
        if (bestScore == null) {
            try (PreparedStatement insert = connection.prepareStatement(
                    "INSERT INTO high_score (profile_id, game_code, best_score, best_time_ms,"
                            + " best_run_id) VALUES (?, ?, ?, ?, ?)")) {
                insert.setLong(1, profileId);
                insert.setString(2, gameCode);
                insert.setLong(3, totalScore);
                insert.setLong(4, totalTime);
                insert.setLong(5, runId);
                insert.executeUpdate();
            }
        } else {
            try (PreparedStatement update = connection.prepareStatement(
                    "UPDATE high_score SET best_score = ?, best_time_ms = ?, best_run_id = ?,"
                            + " achieved_at = CURRENT_TIMESTAMP"
                            + " WHERE profile_id = ? AND game_code = ?")) {
                update.setLong(1, totalScore);
                update.setLong(2, totalTime);
                update.setLong(3, runId);
                update.setLong(4, profileId);
                update.setString(5, gameCode);
                update.executeUpdate();
            }
        }
    }

    @Override
    public Optional<GameRun> findRun(long runId) {
        return selectRun(runId);
    }

    private Optional<GameRun> selectRun(long runId) {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT " + RUN_COLUMNS + " FROM game_run WHERE id = ?")) {
            statement.setLong(1, runId);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? Optional.of(run(resultSet)) : Optional.empty();
            }
        } catch (SQLException ex) {
            throw new SaveException("Не удалось прочитать прохождение", ex);
        }
    }

    @Override
    public List<LevelResult> findResults(long runId) {
        List<LevelResult> results = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT id, run_id, level_no, score, time_ms, attempts, completed_at"
                        + " FROM level_result WHERE run_id = ? ORDER BY level_no")) {
            statement.setLong(1, runId);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    results.add(new LevelResult(resultSet.getLong(1), resultSet.getLong(2),
                            resultSet.getInt(3), resultSet.getLong(4), resultSet.getLong(5),
                            resultSet.getInt(6), instant(resultSet, 7)));
                }
            }
        } catch (SQLException ex) {
            throw new SaveException("Не удалось прочитать результаты уровней", ex);
        }
        return results;
    }

    @Override
    public List<HighScore> findHighScores(long profileId) {
        List<HighScore> scores = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT profile_id, game_code, best_score, best_time_ms, best_run_id, achieved_at"
                        + " FROM high_score WHERE profile_id = ? ORDER BY game_code")) {
            statement.setLong(1, profileId);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    scores.add(highScore(resultSet));
                }
            }
        } catch (SQLException ex) {
            throw new SaveException("Не удалось прочитать рекорды", ex);
        }
        return scores;
    }

    @Override
    public Optional<HighScore> findHighScore(long profileId, String gameCode) {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT profile_id, game_code, best_score, best_time_ms, best_run_id, achieved_at"
                        + " FROM high_score WHERE profile_id = ? AND game_code = ?")) {
            statement.setLong(1, profileId);
            statement.setString(2, gameCode);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? Optional.of(highScore(resultSet)) : Optional.empty();
            }
        } catch (SQLException ex) {
            throw new SaveException("Не удалось прочитать рекорд", ex);
        }
    }

    private static HighScore highScore(ResultSet resultSet) throws SQLException {
        long bestRunId = resultSet.getLong(5);
        Long runId = resultSet.wasNull() ? null : bestRunId;
        return new HighScore(resultSet.getLong(1), resultSet.getString(2),
                resultSet.getLong(3), resultSet.getLong(4), runId, instant(resultSet, 6));
    }

    @Override
    public List<GameRun> findCompletedRuns(long profileId, String gameCode) {
        List<GameRun> runs = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT " + RUN_COLUMNS + " FROM game_run"
                        + " WHERE profile_id = ? AND game_code = ? AND status = 'COMPLETED'"
                        + " ORDER BY finished_at DESC")) {
            statement.setLong(1, profileId);
            statement.setString(2, gameCode);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    runs.add(run(resultSet));
                }
            }
        } catch (SQLException ex) {
            throw new SaveException("Не удалось прочитать завершённые прохождения", ex);
        }
        return runs;
    }

    @Override
    public Map<String, Integer> bestLevels(long profileId) {
        Map<String, Integer> levels = new LinkedHashMap<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT r.game_code, MAX(l.level_no) FROM level_result l"
                        + " JOIN game_run r ON r.id = l.run_id"
                        + " WHERE r.profile_id = ? GROUP BY r.game_code")) {
            statement.setLong(1, profileId);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    levels.put(resultSet.getString(1), resultSet.getInt(2));
                }
            }
        } catch (SQLException ex) {
            throw new SaveException("Не удалось прочитать прогресс по играм", ex);
        }
        return levels;
    }

    @Override
    public void abandonRun(long runId) {
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE game_run SET status = 'ABANDONED', updated_at = CURRENT_TIMESTAMP"
                        + " WHERE id = ? AND status = 'IN_PROGRESS'")) {
            statement.setLong(1, runId);
            statement.executeUpdate();
        } catch (SQLException ex) {
            throw new SaveException("Не удалось бросить прохождение", ex);
        }
    }

    @Override
    public void deleteRun(long runId) {
        try (PreparedStatement statement = connection.prepareStatement(
                "DELETE FROM game_run WHERE id = ? AND status IN ('IN_PROGRESS', 'ABANDONED')")) {
            statement.setLong(1, runId);
            statement.executeUpdate();
        } catch (SQLException ex) {
            throw new SaveException("Не удалось удалить прохождение", ex);
        }
    }

    @Override
    public void resetProgress(long profileId) {
        inTransaction(() -> {
            try (PreparedStatement deleteResults = connection.prepareStatement(
                    "DELETE FROM level_result WHERE run_id IN"
                            + " (SELECT id FROM game_run WHERE profile_id = ?)")) {
                deleteResults.setLong(1, profileId);
                deleteResults.executeUpdate();
            }
            try (PreparedStatement deleteScores = connection.prepareStatement(
                    "DELETE FROM high_score WHERE profile_id = ?")) {
                deleteScores.setLong(1, profileId);
                deleteScores.executeUpdate();
            }
            try (PreparedStatement deleteRuns = connection.prepareStatement(
                    "DELETE FROM game_run WHERE profile_id = ?")) {
                deleteRuns.setLong(1, profileId);
                deleteRuns.executeUpdate();
            }
            return null;
        });
    }

    @Override
    public Map<String, String> loadSettings(long profileId) {
        Map<String, String> settings = new HashMap<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT setting_key, setting_value FROM setting WHERE profile_id = ?")) {
            statement.setLong(1, profileId);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    settings.put(resultSet.getString(1), resultSet.getString(2));
                }
            }
        } catch (SQLException ex) {
            throw new SaveException("Не удалось прочитать настройки", ex);
        }
        return settings;
    }

    @Override
    public void saveSettings(long profileId, Map<String, String> values) {
        inTransaction(() -> {
            try (PreparedStatement merge = connection.prepareStatement(
                    "MERGE INTO setting (profile_id, setting_key, setting_value)"
                            + " KEY (profile_id, setting_key) VALUES (?, ?, ?)")) {
                for (Map.Entry<String, String> entry : values.entrySet()) {
                    merge.setLong(1, profileId);
                    merge.setString(2, entry.getKey());
                    merge.setString(3, entry.getValue());
                    merge.addBatch();
                }
                merge.executeBatch();
            }
            return null;
        });
    }

    @Override
    public void close() {
        try {
            connection.close();
        } catch (SQLException ex) {
            throw new SaveException("Не удалось закрыть базу данных", ex);
        }
    }

    private static GameRun run(ResultSet resultSet) throws SQLException {
        return new GameRun(resultSet.getLong(1), resultSet.getLong(2), resultSet.getString(3),
                RunStatus.valueOf(resultSet.getString(4)), resultSet.getInt(5),
                resultSet.getInt(6), resultSet.getLong(7), resultSet.getLong(8),
                resultSet.getLong(9), instant(resultSet, 10), instant(resultSet, 11),
                nullableInstant(resultSet, 12));
    }

    private static Instant instant(ResultSet resultSet, int column) throws SQLException {
        Timestamp timestamp = resultSet.getTimestamp(column);
        if (timestamp == null) {
            throw new SaveException("Ожидалась метка времени в колонке " + column);
        }
        return timestamp.toInstant();
    }

    private static Instant nullableInstant(ResultSet resultSet, int column) throws SQLException {
        Timestamp timestamp = resultSet.getTimestamp(column);
        return timestamp == null ? null : timestamp.toInstant();
    }

    private <T> T inTransaction(SqlWork<T> work) {
        boolean previousAutoCommit;
        try {
            previousAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
        } catch (SQLException ex) {
            throw new SaveException("Не удалось начать транзакцию", ex);
        }
        try {
            T result = work.run();
            connection.commit();
            return result;
        } catch (SQLException ex) {
            rollback();
            throw new SaveException("Ошибка транзакции хранилища", ex);
        } catch (RuntimeException ex) {
            rollback();
            throw ex;
        } finally {
            try {
                connection.setAutoCommit(previousAutoCommit);
            } catch (SQLException ex) {
                LOG.log(Level.WARNING, "Не удалось восстановить autoCommit", ex);
            }
        }
    }

    private void rollback() {
        try {
            connection.rollback();
        } catch (SQLException ex) {
            LOG.log(Level.WARNING, "Не удалось откатить транзакцию", ex);
        }
    }

    @FunctionalInterface
    private interface SqlWork<T> {
        T run() throws SQLException;
    }
}
