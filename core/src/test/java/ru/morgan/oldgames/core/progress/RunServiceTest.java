package ru.morgan.oldgames.core.progress;

import java.time.Instant;
import java.util.ArrayList;
import java.util.concurrent.CompletionException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import ru.morgan.oldgames.core.game.Difficulty;
import ru.morgan.oldgames.core.game.Game;
import ru.morgan.oldgames.core.game.GameContext;
import ru.morgan.oldgames.core.game.GameRegistry;
import ru.morgan.oldgames.core.game.LevelConfig;
import ru.morgan.oldgames.core.game.LevelOutcome;
import ru.morgan.oldgames.core.input.InputState;
import ru.morgan.oldgames.core.platform.Clock;
import ru.morgan.oldgames.core.platform.SilentAudio;
import ru.morgan.oldgames.core.render.Renderer;
import ru.morgan.oldgames.core.save.GameInfo;
import ru.morgan.oldgames.core.save.GameRun;
import ru.morgan.oldgames.core.save.HighScore;
import ru.morgan.oldgames.core.save.LevelResult;
import ru.morgan.oldgames.core.save.Profile;
import ru.morgan.oldgames.core.save.RunStatus;
import ru.morgan.oldgames.core.save.SaveRepository;
import ru.morgan.oldgames.core.save.SaveService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RunServiceTest {

    private FakeSaveRepository repository;
    private ScriptedGame scriptedGame;
    private RunService runs;

    @BeforeEach
    void setUp() {
        repository = new FakeSaveRepository();
        SaveService saveService = new SaveService(repository, Runnable::run);
        scriptedGame = new ScriptedGame();
        GameRegistry registry = new GameRegistry();
        registry.register("TEST", () -> scriptedGame);
        Clock clock = () -> 0d;
        runs = new RunService(saveService, registry, clock, new SilentAudio());
    }

    @Test
    void passedLevelWritesCheckpointAndAdvances() {
        runs.start("TEST").join();
        LevelReport report = playAndSubmit(100L, true);
        assertEquals(Verdict.PASSED, report.verdict());
        assertEquals(100L, report.score());
        assertEquals(1, report.attempts());
        assertEquals(2, repository.findRun(reportLevelRunId()).orElseThrow().currentLevel());
        assertEquals(1, repository.findResults(reportLevelRunId()).size());
        assertEquals(100L, repository.findRun(reportLevelRunId()).orElseThrow().totalScore());
    }

    @Test
    void missedTargetDoesNotWriteAndSecondAttemptIsCounted() {
        runs.start("TEST").join();
        LevelReport missed = playAndSubmit(50L, true);
        assertEquals(Verdict.MISSED_TARGET, missed.verdict());
        assertEquals(50L, missed.score());
        assertEquals(1, missed.attempts());
        assertEquals(0, repository.findResults(reportLevelRunId()).size());
        assertEquals(1, repository.findRun(reportLevelRunId()).orElseThrow().currentLevel());

        LevelReport passed = playAndSubmit(100L, true);
        assertEquals(Verdict.PASSED, passed.verdict());
        assertEquals(2, passed.attempts());
        assertEquals(2, repository.findResults(reportLevelRunId()).get(0).attempts());
    }

    @Test
    void failedLevelDoesNotWriteCheckpoint() {
        runs.start("TEST").join();
        LevelReport failed = playAndSubmit(10L, false);
        assertEquals(Verdict.FAILED, failed.verdict());
        assertEquals(0, repository.findResults(reportLevelRunId()).size());
        assertEquals(Verdict.PASSED, playAndSubmit(100L, true).verdict());
    }

    @Test
    void failedAttemptSpendsOneLife() {
        runs.start("TEST").join();
        LevelReport failed = playAndSubmit(10L, false);
        assertEquals(2, failed.livesLeft());
        assertFalse(failed.gameOver());
        assertEquals(2, repository.findRun(reportLevelRunId()).orElseThrow().livesRemaining());
    }

    @Test
    void missedTargetAlsoSpendsLife() {
        runs.start("TEST").join();
        LevelReport missed = playAndSubmit(50L, true);
        assertEquals(Verdict.MISSED_TARGET, missed.verdict());
        assertEquals(2, missed.livesLeft());
        assertEquals(2, repository.findRun(reportLevelRunId()).orElseThrow().livesRemaining());
    }

    @Test
    void passedLevelKeepsLives() {
        runs.start("TEST").join();
        LevelReport report = playAndSubmit(100L, true);
        assertEquals(GameRun.LIVES_PER_RUN, report.livesLeft());
        assertFalse(report.gameOver());
        assertEquals(GameRun.LIVES_PER_RUN,
                repository.findRun(reportLevelRunId()).orElseThrow().livesRemaining());
    }

    @Test
    void thirdFailureEndsRunAsLost() {
        runs.start("TEST").join();
        LevelReport last = null;
        for (int attempt = 0; attempt < GameRun.LIVES_PER_RUN; attempt++) {
            last = playAndSubmit(10L, false);
        }
        assertTrue(last != null);
        assertEquals(0, last.livesLeft());
        assertTrue(last.gameOver());
        assertEquals(RunStatus.LOST,
                repository.findRun(reportLevelRunId()).orElseThrow().status());
        assertThrows(IllegalStateException.class, () -> runs.beginLevel());
    }

    @Test
    void resumeRestoresRemainingLives() {
        runs.start("TEST").join();
        playAndSubmit(10L, false);
        playAndSubmit(10L, false);
        long runId = reportLevelRunId();
        runs.clearActive();

        ActiveRun restored = runs.resume(runId).join();
        assertEquals(1, restored.livesRemaining());
        LevelReport last = playAndSubmit(10L, false);
        assertTrue(last.gameOver());
        assertEquals(RunStatus.LOST,
                repository.findRun(runId).orElseThrow().status());
    }

    @Test
    void manualRestartDoesNotSpendLife() {
        runs.start("TEST").join();
        runs.restartLevel();
        assertEquals(GameRun.LIVES_PER_RUN,
                runs.activeRun().orElseThrow().livesRemaining());
    }

    @Test
    void newRunAfterGameOverStartsFromFirstLevel() {
        runs.start("TEST").join();
        for (int attempt = 0; attempt < GameRun.LIVES_PER_RUN; attempt++) {
            playAndSubmit(10L, false);
        }
        ActiveRun fresh = runs.start("TEST").join();
        assertEquals(1, fresh.currentLevel());
        assertEquals(GameRun.LIVES_PER_RUN, fresh.livesRemaining());
    }

    @Test
    void trainingReplayDoesNotTouchDatabase() {
        runs.start("TEST").join();
        playAndSubmit(100L, true);
        int resultsBefore = repository.findResults(reportLevelRunId()).size();
        long totalBefore = repository.findRun(reportLevelRunId()).orElseThrow().totalScore();

        scriptedGame.scoreBase = 100L;
        GameSession session = runs.beginTraining(1);
        session.start();
        LevelReport report = runs.submit(session, 5_000L).join();

        assertTrue(report.training());
        assertEquals(Verdict.PASSED, report.verdict());
        assertEquals(resultsBefore, repository.findResults(reportLevelRunId()).size());
        assertEquals(totalBefore, repository.findRun(reportLevelRunId()).orElseThrow().totalScore());
    }

    @Test
    void reportCarriesGameWinBonus() {
        runs.start("TEST").join();
        scriptedGame.bonusBase = 25L;
        LevelReport report = playAndSubmit(100L, true);
        assertEquals(125L, report.score());
        assertEquals(25L, report.bonus());
    }

    @Test
    void tenthLevelCompletesRunAndSetsRecord() {
        runs.start("TEST").join();
        LevelReport last = null;
        long expectedTotal = 0L;
        for (int level = 1; level <= LevelRules.LEVEL_COUNT; level++) {
            scriptedGame.scoreBase = LevelRules.baseTarget(level);
            GameSession session = runs.beginLevel();
            session.start();
            last = runs.submit(session, 30_000L).join();
            expectedTotal += LevelRules.target(level);
        }
        assertTrue(last != null);
        assertTrue(last.runCompleted());
        assertTrue(last.newRecord());
        GameRun run = repository.findRun(reportLevelRunId()).orElseThrow();
        assertEquals(RunStatus.COMPLETED, run.status());
        assertEquals(10, run.currentLevel());
        assertEquals(expectedTotal, run.totalScore());
        assertEquals(10, repository.findResults(run.id()).size());
        HighScore highScore = repository.findHighScore(1L, "TEST").orElseThrow();
        assertEquals(expectedTotal, highScore.bestScore());
        assertEquals(run.id(), highScore.bestRunId());
    }

    @Test
    void resumeRestoresLevelFromCheckpoints() {
        runs.start("TEST").join();
        playAndSubmit(100L, true);
        long runId = reportLevelRunId();
        runs.clearActive();

        AssertResume restored = resume(runId);
        assertEquals(2, restored.currentLevel());
    }

    @Test
    void resumeRejectsInconsistentRun() {
        GameRun created = repository.startRun(1L, "TEST", 5L);
        repository.forceLevel(created.id(), 4);
        assertThrows(CompletionException.class, () -> runs.resume(created.id()).join());
        assertEquals(RunStatus.ABANDONED, repository.findRun(created.id()).orElseThrow().status());
    }

    @Test
    void startNewRunAbandonsPreviousInProgress() {
        runs.start("TEST").join();
        long first = reportLevelRunId();
        runs.clearActive();
        runs.start("TEST").join();
        assertEquals(RunStatus.ABANDONED, repository.findRun(first).orElseThrow().status());
    }

    private record AssertResume(long runId, int currentLevel) {
    }

    private AssertResume resume(long runId) {
        ActiveRun run = runs.resume(runId).join();
        return new AssertResume(run.runId(), run.currentLevel());
    }

    private LevelReport playAndSubmit(long baseScore, boolean complete) {
        scriptedGame.scoreBase = baseScore;
        scriptedGame.status = complete
                ? LevelOutcome.Status.COMPLETED : LevelOutcome.Status.FAILED;
        GameSession session = runs.beginLevel();
        session.start();
        return runs.submit(session, 12_000L).join();
    }

    private long reportLevelRunId() {
        return runs.activeRun().orElseThrow().runId();
    }

    private static final class ScriptedGame implements Game {

        private long scoreBase = 100L;
        private long bonusBase = 0L;
        private LevelOutcome.Status status = LevelOutcome.Status.COMPLETED;
        private LevelOutcome outcome = LevelOutcome.running();

        @Override
        public String code() {
            return "TEST";
        }

        @Override
        public int levelCount() {
            return LevelRules.LEVEL_COUNT;
        }

        @Override
        public LevelConfig levelConfig(long runSeed, int levelNo) {
            return new LevelConfig(levelNo, SeedMixer.mix(runSeed, levelNo), Difficulty.NORMAL,
                    LevelRules.target(levelNo), LevelRules.multiplier(levelNo), Map.of());
        }

        @Override
        public void start(LevelConfig config, GameContext context) {
            context.addScore(scoreBase);
            if (bonusBase > 0L) {
                context.addScore(bonusBase);
            }
            if (status == LevelOutcome.Status.COMPLETED) {
                outcome = LevelOutcome.completed(context.score(), 11_000L,
                        bonusBase * context.multiplier());
            } else {
                outcome = LevelOutcome.failed(context.score(), 11_000L);
            }
        }

        @Override
        public void update(double fixedDt, InputState input) {
            // Сценарий управляет итогом сразу в start().
        }

        @Override
        public void render(Renderer renderer, double alpha) {
            // У сценарной игры нет графики.
        }

        @Override
        public LevelOutcome outcome() {
            return outcome;
        }

        @Override
        public void dispose() {
            // Нечего освобождать.
        }
    }

    private static final class FakeSaveRepository implements SaveRepository {

        private final Map<Long, GameRun> runs = new LinkedHashMap<>();
        private final Map<Long, List<LevelResult>> results = new HashMap<>();
        private final Map<String, HighScore> highScores = new HashMap<>();
        private final Map<String, String> settings = new HashMap<>();
        private final Profile profile = new Profile(1L, "Игрок", Instant.now());
        private long nextRunId = 1L;
        private long nextResultId = 1L;

        @Override
        public Profile loadOrCreateProfile() {
            return profile;
        }

        @Override
        public List<GameInfo> findGames() {
            return List.of(new GameInfo("TEST", "Тест", "Test", 1, 10, true));
        }

        @Override
        public List<GameRun> findInProgressRuns(long profileId) {
            List<GameRun> found = new ArrayList<>();
            for (GameRun run : runs.values()) {
                if (run.profileId() == profileId && run.status() == RunStatus.IN_PROGRESS) {
                    found.add(run);
                }
            }
            return found;
        }

        @Override
        public GameRun startRun(long profileId, String gameCode, long seed) {
            for (Map.Entry<Long, GameRun> entry : runs.entrySet()) {
                GameRun run = entry.getValue();
                if (run.profileId() == profileId && run.gameCode().equals(gameCode)
                        && run.status() == RunStatus.IN_PROGRESS) {
                    entry.setValue(abandoned(run));
                }
            }
            Instant now = Instant.now();
            GameRun run = new GameRun(nextRunId++, profileId, gameCode, RunStatus.IN_PROGRESS,
                    1, GameRun.LIVES_PER_RUN, 0L, 0L, seed, now, now, null);
            runs.put(run.id(), run);
            results.put(run.id(), new ArrayList<>());
            return run;
        }

        @Override
        public void completeLevel(long runId, int levelNo, long score, long timeMs, int attempts) {
            GameRun run = require(runId);
            List<LevelResult> levelResults = results.computeIfAbsent(runId, key -> new ArrayList<>());
            boolean exists = levelResults.stream().anyMatch(result -> result.levelNo() == levelNo);
            if (exists) {
                return;
            }
            levelResults.add(new LevelResult(nextResultId++, runId, levelNo, score, timeMs,
                    attempts, Instant.now()));
            int nextLevel = Math.min(LevelRules.LEVEL_COUNT, levelNo + 1);
            boolean completed = levelNo == LevelRules.LEVEL_COUNT;
            GameRun updated = new GameRun(run.id(), run.profileId(), run.gameCode(),
                    completed ? RunStatus.COMPLETED : run.status(), nextLevel,
                    run.livesRemaining(), run.totalScore() + score,
                    run.totalTimeMs() + timeMs, run.seed(),
                    run.startedAt(), Instant.now(), completed ? Instant.now() : null);
            runs.put(runId, updated);
            if (completed) {
                upsertHighScore(updated);
            }
        }

        @Override
        public void setLives(long runId, int lives) {
            GameRun run = require(runId);
            runs.put(runId, new GameRun(run.id(), run.profileId(), run.gameCode(),
                    run.status(), run.currentLevel(), lives, run.totalScore(),
                    run.totalTimeMs(), run.seed(), run.startedAt(), run.updatedAt(),
                    run.finishedAt()));
        }

        @Override
        public void markRunLost(long runId) {
            GameRun run = require(runId);
            if (run.status() == RunStatus.IN_PROGRESS) {
                runs.put(runId, new GameRun(run.id(), run.profileId(), run.gameCode(),
                        RunStatus.LOST, run.currentLevel(), run.livesRemaining(),
                        run.totalScore(), run.totalTimeMs(), run.seed(), run.startedAt(),
                        Instant.now(), Instant.now()));
            }
        }

        private void upsertHighScore(GameRun run) {
            HighScore current = highScores.get(run.gameCode());
            boolean better = current == null
                    || run.totalScore() > current.bestScore()
                    || (run.totalScore() == current.bestScore()
                    && run.totalTimeMs() < current.bestTimeMs());
            if (better) {
                highScores.put(run.gameCode(), new HighScore(run.profileId(), run.gameCode(),
                        run.totalScore(), run.totalTimeMs(), run.id(), Instant.now()));
            }
        }

        @Override
        public Optional<GameRun> findRun(long runId) {
            return Optional.ofNullable(runs.get(runId));
        }

        @Override
        public List<LevelResult> findResults(long runId) {
            return List.copyOf(results.getOrDefault(runId, List.of()));
        }

        @Override
        public List<HighScore> findHighScores(long profileId) {
            return List.copyOf(highScores.values());
        }

        @Override
        public Optional<HighScore> findHighScore(long profileId, String gameCode) {
            return Optional.ofNullable(highScores.get(gameCode));
        }

        @Override
        public List<GameRun> findCompletedRuns(long profileId, String gameCode) {
            List<GameRun> found = new ArrayList<>();
            for (GameRun run : runs.values()) {
                if (run.profileId() == profileId && run.gameCode().equals(gameCode)
                        && run.status() == RunStatus.COMPLETED) {
                    found.add(run);
                }
            }
            return found;
        }

        @Override
        public Map<String, Integer> bestLevels(long profileId) {
            Map<String, Integer> levels = new HashMap<>();
            for (GameRun run : runs.values()) {
                if (run.profileId() != profileId) {
                    continue;
                }
                for (LevelResult result : results.getOrDefault(run.id(), List.of())) {
                    levels.merge(run.gameCode(), result.levelNo(), Math::max);
                }
            }
            return levels;
        }

        @Override
        public void abandonRun(long runId) {
            GameRun run = require(runId);
            if (run.status() == RunStatus.IN_PROGRESS) {
                runs.put(runId, abandoned(run));
            }
        }

        @Override
        public void deleteRun(long runId) {
            runs.remove(runId);
            results.remove(runId);
        }

        @Override
        public void resetProgress(long profileId) {
            runs.clear();
            results.clear();
            highScores.clear();
        }

        @Override
        public Map<String, String> loadSettings(long profileId) {
            return Map.copyOf(settings);
        }

        @Override
        public void saveSettings(long profileId, Map<String, String> values) {
            settings.putAll(values);
        }

        @Override
        public void close() {
            // In-memory реализация ничего не закрывает.
        }

        void forceLevel(long runId, int level) {
            GameRun run = require(runId);
            runs.put(runId, new GameRun(run.id(), run.profileId(), run.gameCode(), run.status(),
                    level, run.livesRemaining(), run.totalScore(), run.totalTimeMs(),
                    run.seed(), run.startedAt(), run.updatedAt(), run.finishedAt()));
        }

        private GameRun require(long runId) {
            GameRun run = runs.get(runId);
            if (run == null) {
                throw new IllegalStateException("Нет прохождения " + runId);
            }
            return run;
        }

        private static GameRun abandoned(GameRun run) {
            return new GameRun(run.id(), run.profileId(), run.gameCode(), RunStatus.ABANDONED,
                    run.currentLevel(), run.livesRemaining(), run.totalScore(),
                    run.totalTimeMs(), run.seed(), run.startedAt(), Instant.now(),
                    run.finishedAt());
        }
    }
}
