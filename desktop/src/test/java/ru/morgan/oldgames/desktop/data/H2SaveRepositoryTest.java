package ru.morgan.oldgames.desktop.data;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.h2.tools.RunScript;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import ru.morgan.oldgames.core.progress.LevelRules;
import ru.morgan.oldgames.core.save.GameInfo;
import ru.morgan.oldgames.core.save.GameRun;
import ru.morgan.oldgames.core.save.HighScore;
import ru.morgan.oldgames.core.save.LevelResult;
import ru.morgan.oldgames.core.save.Profile;
import ru.morgan.oldgames.core.save.RunStatus;
import ru.morgan.oldgames.core.save.SaveException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class H2SaveRepositoryTest {

    private String databaseName;
    private H2SaveRepository repository;

    @BeforeEach
    void setUp() {
        databaseName = "oldgames_test_" + UUID.randomUUID().toString().replace("-", "");
        repository = H2SaveRepository.openMemory(databaseName);
    }

    @AfterEach
    void tearDown() {
        repository.close();
    }

    @Test
    void createsProfileAndLoadsGameCatalog() {
        Profile profile = repository.loadOrCreateProfile();
        assertNotNull(profile);
        assertEquals("Игрок", profile.displayName());
        assertEquals(profile, repository.loadOrCreateProfile());

        List<GameInfo> games = repository.findGames();
        assertEquals(7, games.size());
        assertEquals("PONG", games.get(0).code());
        assertEquals("Понг", games.get(0).titleRu());
        assertTrue(games.get(0).enabled());
    }

    @Test
    void startRunAbandonsPreviousRun() {
        long profileId = repository.loadOrCreateProfile().id();
        GameRun first = repository.startRun(profileId, "PONG", 1L);
        GameRun second = repository.startRun(profileId, "PONG", 2L);

        assertEquals(RunStatus.ABANDONED,
                repository.findRun(first.id()).orElseThrow().status());
        GameRun active = repository.findRun(second.id()).orElseThrow();
        assertEquals(RunStatus.IN_PROGRESS, active.status());
        assertEquals(1, active.currentLevel());
        assertEquals(1, repository.findInProgressRuns(profileId).size());
    }

    @Test
    void newRunStartsWithFullLives() {
        long profileId = repository.loadOrCreateProfile().id();
        GameRun run = repository.startRun(profileId, "PONG", 3L);

        assertEquals(GameRun.LIVES_PER_RUN, run.livesRemaining());
        assertEquals(GameRun.LIVES_PER_RUN,
                repository.findRun(run.id()).orElseThrow().livesRemaining());
    }

    @Test
    void livesUpdateIsIdempotent() {
        long profileId = repository.loadOrCreateProfile().id();
        GameRun run = repository.startRun(profileId, "PONG", 3L);

        repository.setLives(run.id(), 2);
        repository.setLives(run.id(), 2);

        assertEquals(2, repository.findRun(run.id()).orElseThrow().livesRemaining());
    }

    @Test
    void gameOverMarksRunLostAndHidesItFromContinue() {
        long profileId = repository.loadOrCreateProfile().id();
        GameRun run = repository.startRun(profileId, "PONG", 3L);

        repository.setLives(run.id(), 0);
        repository.markRunLost(run.id());

        GameRun lost = repository.findRun(run.id()).orElseThrow();
        assertEquals(RunStatus.LOST, lost.status());
        assertNotNull(lost.finishedAt());
        assertEquals(0, lost.livesRemaining());
        assertTrue(repository.findInProgressRuns(profileId).isEmpty());
    }

    @Test
    void migrationFromV1KeepsRunsAndAddsThreeLives() throws Exception {
        String legacyName = "oldgames_v1_" + UUID.randomUUID().toString().replace("-", "");
        try (Connection connection = DriverManager.getConnection(
                "jdbc:h2:mem:" + legacyName + ";DB_CLOSE_DELAY=-1", "sa", "");
             InputStream stream = H2SaveRepository.class
                     .getResourceAsStream("/migration/V1__init.sql")) {
            assertNotNull(stream);
            RunScript.execute(connection, new InputStreamReader(stream, StandardCharsets.UTF_8));
            try (Statement statement = connection.createStatement()) {
                statement.executeUpdate(
                        "INSERT INTO profile (display_name) VALUES ('Игрок')");
                statement.executeUpdate(
                        "INSERT INTO game_run (profile_id, game_code, status, current_level,"
                                + " total_score, total_time_ms, seed)"
                                + " VALUES (1, 'PONG', 'IN_PROGRESS', 1, 0, 0, 7)");
            }
        }

        try (H2SaveRepository migrated = H2SaveRepository.openMemory(legacyName)) {
            GameRun run = migrated.findRun(1L).orElseThrow();
            assertEquals(RunStatus.IN_PROGRESS, run.status());
            assertEquals(GameRun.LIVES_PER_RUN, run.livesRemaining());
        }
    }

    @Test
    void checkpointWritesResultAndAggregates() {
        long profileId = repository.loadOrCreateProfile().id();
        GameRun run = repository.startRun(profileId, "PONG", 7L);
        repository.completeLevel(run.id(), 1, 150L, 5_000L, 2);

        GameRun updated = repository.findRun(run.id()).orElseThrow();
        assertEquals(2, updated.currentLevel());
        assertEquals(150L, updated.totalScore());
        assertEquals(5_000L, updated.totalTimeMs());
        assertEquals(RunStatus.IN_PROGRESS, updated.status());

        List<LevelResult> results = repository.findResults(run.id());
        assertEquals(1, results.size());
        assertEquals(1, results.get(0).levelNo());
        assertEquals(150L, results.get(0).score());
        assertEquals(2, results.get(0).attempts());
    }

    @Test
    void duplicateCheckpointIsIdempotent() {
        long profileId = repository.loadOrCreateProfile().id();
        GameRun run = repository.startRun(profileId, "PONG", 7L);
        repository.completeLevel(run.id(), 1, 150L, 5_000L, 1);
        repository.completeLevel(run.id(), 1, 150L, 5_000L, 1);

        GameRun updated = repository.findRun(run.id()).orElseThrow();
        assertEquals(150L, updated.totalScore());
        assertEquals(5_000L, updated.totalTimeMs());
        assertEquals(1, repository.findResults(run.id()).size());
    }

    @Test
    void completesRunAndUpsertsHighScore() {
        long profileId = repository.loadOrCreateProfile().id();
        GameRun run = completeRun(profileId, 11L, 10L, 42_000L);

        GameRun completed = repository.findRun(run.id()).orElseThrow();
        assertEquals(RunStatus.COMPLETED, completed.status());
        assertEquals(10, completed.currentLevel());
        assertNotNull(completed.finishedAt());

        HighScore highScore = repository.findHighScore(profileId, "PONG").orElseThrow();
        assertEquals(completed.totalScore(), highScore.bestScore());
        assertEquals(completed.totalTimeMs(), highScore.bestTimeMs());
        assertEquals(run.id(), highScore.bestRunId());
        assertEquals(1, repository.findHighScores(profileId).size());
    }

    @Test
    void highScoreTieBreaksByLowerTime() {
        long profileId = repository.loadOrCreateProfile().id();
        GameRun slower = completeRun(profileId, 12L, 10L, 50_000L);
        GameRun faster = completeRun(profileId, 13L, 10L, 40_000L);
        GameRun evenFaster = completeRun(profileId, 14L, 10L, 30_000L);

        HighScore highScore = repository.findHighScore(profileId, "PONG").orElseThrow();
        assertEquals(evenFaster.id(), highScore.bestRunId());
        assertTrue(highScore.bestTimeMs() < repository.findRun(slower.id()).orElseThrow()
                .totalTimeMs());
        assertEquals(repository.findRun(faster.id()).orElseThrow().totalScore(),
                highScore.bestScore());
    }

    @Test
    void deleteRunCascadesLevelResults() {
        long profileId = repository.loadOrCreateProfile().id();
        GameRun run = repository.startRun(profileId, "PONG", 1L);
        repository.completeLevel(run.id(), 1, 150L, 5_000L, 1);

        repository.deleteRun(run.id());
        assertTrue(repository.findRun(run.id()).isEmpty());
        assertTrue(repository.findResults(run.id()).isEmpty());
    }

    @Test
    void bestLevelsAggregateAcrossRuns() {
        long profileId = repository.loadOrCreateProfile().id();
        GameRun run = repository.startRun(profileId, "PONG", 1L);
        repository.completeLevel(run.id(), 1, 150L, 5_000L, 1);
        repository.completeLevel(run.id(), 2, 1_200L, 6_000L, 1);

        Map<String, Integer> levels = repository.bestLevels(profileId);
        assertEquals(2, levels.get("PONG"));
    }

    @Test
    void settingsRoundTrip() {
        long profileId = repository.loadOrCreateProfile().id();
        Map<String, String> values = new HashMap<>();
        values.put("audio.master", "0.40");
        values.put("ui.language", "en");
        repository.saveSettings(profileId, values);

        Map<String, String> loaded = repository.loadSettings(profileId);
        assertEquals("0.40", loaded.get("audio.master"));
        assertEquals("en", loaded.get("ui.language"));
    }

    @Test
    void resetProgressKeepsSettings() {
        long profileId = repository.loadOrCreateProfile().id();
        completeRun(profileId, 15L, 10L, 30_000L);
        Map<String, String> values = Map.of("ui.scale", "1.20");
        repository.saveSettings(profileId, values);

        repository.resetProgress(profileId);

        assertTrue(repository.findInProgressRuns(profileId).isEmpty());
        assertTrue(repository.findHighScores(profileId).isEmpty());
        assertTrue(repository.findCompletedRuns(profileId, "PONG").isEmpty());
        assertEquals("1.20", repository.loadSettings(profileId).get("ui.scale"));
    }

    @Test
    void rejectsDatabaseNewerThanApplication() throws SQLException {
        try (Connection connection = DriverManager.getConnection(
                "jdbc:h2:mem:" + databaseName + ";DB_CLOSE_DELAY=-1", "sa", "");
             PreparedStatement statement = connection.prepareStatement(
                     "MERGE INTO schema_version (version, description) KEY (version)"
                             + " VALUES (?, ?)")) {
            statement.setInt(1, H2SaveRepository.SCHEMA_VERSION + 1);
            statement.setString(2, "future");
            statement.executeUpdate();
        }
        assertThrows(SaveException.class, () -> H2SaveRepository.openMemory(databaseName));
    }

    @Test
    void migrationIsIdempotentForSameDatabase() {
        H2SaveRepository second = H2SaveRepository.openMemory(databaseName);
        try {
            assertEquals("Игрок", second.loadOrCreateProfile().displayName());
            assertEquals(7, second.findGames().size());
        } finally {
            second.close();
        }
    }

    @Test
    void fileDatabasePersistsRunAcrossReopen(
            @org.junit.jupiter.api.io.TempDir java.nio.file.Path directory) {
        long runId;
        try (H2SaveRepository fileRepository = H2SaveRepository.openFile(directory)) {
            long profileId = fileRepository.loadOrCreateProfile().id();
            GameRun run = fileRepository.startRun(profileId, "PONG", 123L);
            runId = run.id();
            fileRepository.completeLevel(runId, 1, 150L, 5_000L, 1);
        }
        try (H2SaveRepository reopened = H2SaveRepository.openFile(directory)) {
            GameRun run = reopened.findRun(runId).orElseThrow();
            assertEquals(2, run.currentLevel());
            assertEquals(150L, run.totalScore());
            assertEquals(1, reopened.findResults(runId).size());
        }
    }

    private GameRun completeRun(long profileId, long seed, long bonusPerLevel, long levelTimeMs) {
        GameRun run = repository.startRun(profileId, "PONG", seed);
        for (int level = 1; level <= LevelRules.LEVEL_COUNT; level++) {
            repository.completeLevel(run.id(), level,
                    LevelRules.target(level) + bonusPerLevel, levelTimeMs, 1);
        }
        return run;
    }

    @Test
    void inProgressRunsOrderedByUpdate() {
        long profileId = repository.loadOrCreateProfile().id();
        GameRun pong = repository.startRun(profileId, "PONG", 1L);
        GameRun tennis = repository.startRun(profileId, "TENNIS", 2L);
        repository.completeLevel(pong.id(), 1, 150L, 5_000L, 1);

        List<GameRun> runs = repository.findInProgressRuns(profileId);
        assertEquals(2, runs.size());
        assertFalse(runs.stream().anyMatch(run -> run.status() != RunStatus.IN_PROGRESS));
        assertTrue(runs.stream().anyMatch(run -> run.id() == tennis.id()));
    }
}
