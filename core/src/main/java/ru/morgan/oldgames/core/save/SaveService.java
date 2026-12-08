package ru.morgan.oldgames.core.save;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.Map;
import java.util.Optional;

/**
 * Асинхронная обёртка над {@link SaveRepository}. Все операции с БД идут в одном
 * фоновом потоке; UI получает {@link CompletableFuture} и не блокирует кадр.
 */
public final class SaveService implements AutoCloseable {

    private static final Logger LOG = Logger.getLogger(SaveService.class.getName());

    private final SaveRepository repository;
    private final Executor executor;
    private final Object profileLock = new Object();

    private CompletableFuture<Profile> profileFuture;

    public SaveService(SaveRepository repository, Executor executor) {
        this.repository = repository;
        this.executor = executor;
    }

    private <T> CompletableFuture<T> supply(Supplier<T> action) {
        return CompletableFuture.supplyAsync(action, executor);
    }

    public CompletableFuture<Profile> profile() {
        synchronized (profileLock) {
            if (profileFuture == null || profileFuture.isCompletedExceptionally()) {
                profileFuture = supply(repository::loadOrCreateProfile);
            }
            return profileFuture;
        }
    }

    public CompletableFuture<List<GameInfo>> games() {
        return supply(repository::findGames);
    }

    public CompletableFuture<List<GameRun>> inProgressRuns(long profileId) {
        return supply(() -> repository.findInProgressRuns(profileId));
    }

    public CompletableFuture<GameRun> startRun(long profileId, String gameCode, long seed) {
        return supply(() -> repository.startRun(profileId, gameCode, seed));
    }

    public CompletableFuture<Void> completeLevel(long runId, int levelNo, long score,
                                                 long timeMs, int attempts) {
        return supply(() -> {
            repository.completeLevel(runId, levelNo, score, timeMs, attempts);
            return null;
        });
    }

    public CompletableFuture<Void> setLives(long runId, int lives) {
        return supply(() -> {
            repository.setLives(runId, lives);
            return null;
        });
    }

    public CompletableFuture<Void> markRunLost(long runId) {
        return supply(() -> {
            repository.markRunLost(runId);
            return null;
        });
    }

    public CompletableFuture<Optional<GameRun>> findRun(long runId) {
        return supply(() -> repository.findRun(runId));
    }

    public CompletableFuture<List<LevelResult>> results(long runId) {
        return supply(() -> repository.findResults(runId));
    }

    public CompletableFuture<List<HighScore>> highScores(long profileId) {
        return supply(() -> repository.findHighScores(profileId));
    }

    public CompletableFuture<Map<String, Integer>> bestLevels(long profileId) {
        return supply(() -> repository.bestLevels(profileId));
    }

    public CompletableFuture<Optional<HighScore>> highScore(long profileId, String gameCode) {
        return supply(() -> repository.findHighScore(profileId, gameCode));
    }

    public CompletableFuture<List<GameRun>> completedRuns(long profileId, String gameCode) {
        return supply(() -> repository.findCompletedRuns(profileId, gameCode));
    }

    public CompletableFuture<Void> abandonRun(long runId) {
        return supply(() -> {
            repository.abandonRun(runId);
            return null;
        });
    }

    public CompletableFuture<Void> deleteRun(long runId) {
        return supply(() -> {
            repository.deleteRun(runId);
            return null;
        });
    }

    public CompletableFuture<Void> resetProgress(long profileId) {
        return supply(() -> {
            repository.resetProgress(profileId);
            return null;
        });
    }

    public CompletableFuture<Map<String, String>> loadSettings(long profileId) {
        return supply(() -> repository.loadSettings(profileId));
    }

    public CompletableFuture<Void> saveSettings(long profileId, Map<String, String> values) {
        return supply(() -> {
            repository.saveSettings(profileId, values);
            return null;
        });
    }

    @Override
    public void close() {
        if (executor instanceof ExecutorService executorService) {
            executorService.shutdown();
            try {
                if (!executorService.awaitTermination(2L, TimeUnit.SECONDS)) {
                    executorService.shutdownNow();
                }
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                executorService.shutdownNow();
            }
        }
        try {
            repository.close();
        } catch (RuntimeException ex) {
            LOG.log(Level.WARNING, "Не удалось закрыть хранилище", ex);
        }
    }
}
