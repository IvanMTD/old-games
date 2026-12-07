package ru.morgan.oldgames.core.progress;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.List;
import java.util.logging.Logger;
import java.util.Objects;
import java.util.Optional;

import ru.morgan.oldgames.core.game.BasicGameContext;
import ru.morgan.oldgames.core.game.Game;
import ru.morgan.oldgames.core.game.GameRegistry;
import ru.morgan.oldgames.core.game.LevelConfig;
import ru.morgan.oldgames.core.game.LevelOutcome;
import ru.morgan.oldgames.core.platform.Audio;
import ru.morgan.oldgames.core.platform.Clock;
import ru.morgan.oldgames.core.save.GameRun;
import ru.morgan.oldgames.core.save.LevelResult;
import ru.morgan.oldgames.core.save.RunStatus;
import ru.morgan.oldgames.core.save.SaveException;
import ru.morgan.oldgames.core.save.SaveService;

/**
 * Ведёт активное прохождение: новый старт, продолжение, попытки уровня,
 * проверка порога и чекпойнт. Игра не знает о БД — вердикт выносит это ядро.
 */
public final class RunService {

    private static final Logger LOG = Logger.getLogger(RunService.class.getName());

    private final SaveService saves;
    private final GameRegistry games;
    private final Clock clock;
    private final Audio audio;

    private volatile ActiveRun run;
    private int attemptNo = 1;
    private GameSession session;

    public RunService(SaveService saves, GameRegistry games, Clock clock, Audio audio) {
        this.saves = saves;
        this.games = games;
        this.clock = clock;
        this.audio = audio;
    }

    public Optional<ActiveRun> activeRun() {
        return Optional.ofNullable(run);
    }

    /** Новое прохождение: прежнее активное прохождение игры помечается ABANDONED. */
    public CompletableFuture<ActiveRun> start(String gameCode) {
        Objects.requireNonNull(gameCode, "gameCode");
        if (!games.isRegistered(gameCode)) {
            throw new IllegalArgumentException("Игра не зарегистрирована: " + gameCode);
        }
        long seed = ThreadLocalRandom.current().nextLong();
        return saves.profile()
                .thenCompose(profile -> saves.startRun(profile.id(), gameCode, seed))
                .thenApply(gameRun -> {
                    disposeSession();
                    this.run = ActiveRun.from(gameRun);
                    this.attemptNo = 1;
                    return this.run;
                });
    }

    /** Продолжение: уровень {@code current_level}, тот же seed прохождения. */
    public CompletableFuture<ActiveRun> resume(long runId) {
        CompletableFuture<Optional<GameRun>> runFuture = saves.findRun(runId);
        CompletableFuture<List<LevelResult>> resultsFuture = saves.results(runId);
        return runFuture.thenCombine(resultsFuture, ResumeCheck::of).thenApply(check -> {
            if (!check.valid()) {
                LOG.warning(() -> "Рассинхронизация прохождения " + runId
                        + ": current_level не соответствует числу закрытых уровней");
                saves.abandonRun(runId);
                throw new SaveException("Данные прохождения повреждены — начните игру заново");
            }
            disposeSession();
            this.run = ActiveRun.from(check.run());
            this.attemptNo = 1;
            return this.run;
        });
    }

    /** Начинает текущий незакрытый уровень. */
    public GameSession beginLevel() {
        ActiveRun current = requireRun();
        return begin(current.currentLevel(), attemptNo, false);
    }

    /** «Заново» из паузы: новая попытка того же уровня, attemptNo++. */
    public GameSession restartLevel() {
        ActiveRun current = requireRun();
        attemptNo++;
        return begin(current.currentLevel(), attemptNo, false);
    }

    /** Тренировочный повтор уже закрытого уровня: результат в БД не пишется. */
    public GameSession beginTraining(int levelNo) {
        requireRun();
        if (levelNo < 1 || levelNo > LevelRules.LEVEL_COUNT) {
            throw new IllegalArgumentException("levelNo должен быть в диапазоне 1..10");
        }
        return begin(levelNo, 1, true);
    }

    private GameSession begin(int levelNo, int attempt, boolean training) {
        ActiveRun current = requireRun();
        disposeSession();

        Game game = games.create(current.gameCode());
        LevelConfig config = game.levelConfig(current.seed(), levelNo);
        if (config.levelNo() != levelNo
                || config.scoreTarget() != LevelRules.target(levelNo)
                || config.scoreMultiplier() != LevelRules.multiplier(levelNo)) {
            throw new IllegalStateException("Игра " + current.gameCode()
                    + " вернула конфигурацию уровня, не совпадающую с LevelRules");
        }
        BasicGameContext context = new BasicGameContext(
                audio, config.scoreTarget(), config.scoreMultiplier(), config.seed(), clock);
        session = new GameSession(game, config, context, attempt, training);
        return session;
    }

    /**
     * Проверяет итог уровня и при PASSED пишет чекпойнт одной транзакцией.
     * Повторный вызов после успешного сохранения возвращает тот же отчёт.
     */
    public CompletableFuture<LevelReport> submit(GameSession gameSession, long timeMs) {
        if (gameSession == null || gameSession != session) {
            throw new IllegalArgumentException("Сессия уровня не активна");
        }
        LevelReport previous = gameSession.report();
        if (previous != null) {
            return CompletableFuture.completedFuture(previous);
        }
        LevelOutcome outcome = gameSession.outcome();
        if (!outcome.finished()) {
            throw new IllegalStateException("Уровень ещё не завершён");
        }
        if (timeMs < 0L) {
            throw new IllegalArgumentException("Время уровня не может быть отрицательным");
        }
        if (gameSession.training()) {
            return CompletableFuture.completedFuture(trainingReport(gameSession, outcome, timeMs));
        }

        int levelNo = gameSession.config().levelNo();
        long target = gameSession.config().scoreTarget();
        long score = outcome.score();

        if (outcome.status() == LevelOutcome.Status.FAILED) {
            LevelReport report = buildReport(gameSession, Verdict.FAILED, outcome,
                    timeMs, false, false, false);
            gameSession.report(report);
            attemptNo++;
            return CompletableFuture.completedFuture(report);
        }
        if (score < target) {
            LevelReport report = buildReport(gameSession, Verdict.MISSED_TARGET, outcome,
                    timeMs, false, false, false);
            gameSession.report(report);
            attemptNo++;
            return CompletableFuture.completedFuture(report);
        }

        ActiveRun current = requireRun();
        return saves.completeLevel(current.runId(), levelNo, score, timeMs, gameSession.attemptNo())
                .thenCompose(ignored -> {
                    int nextLevel = Math.min(LevelRules.LEVEL_COUNT, levelNo + 1);
                    run = current.advanced(nextLevel, score, timeMs);
                    attemptNo = 1;
                    boolean runCompleted = levelNo == LevelRules.LEVEL_COUNT;
                    if (!runCompleted) {
                        LevelReport report = buildReport(gameSession, Verdict.PASSED, outcome,
                                timeMs, false, false, false);
                        gameSession.report(report);
                        return CompletableFuture.completedFuture(report);
                    }
                    return saves.highScore(current.profileId(), current.gameCode())
                            .thenApply(highScore -> {
                                boolean newRecord = highScore
                                        .map(scoreRow -> scoreRow.bestRunId() != null
                                                && scoreRow.bestRunId() == current.runId())
                                        .orElse(false);
                                LevelReport report = buildReport(gameSession, Verdict.PASSED, outcome,
                                        timeMs, true, true, newRecord);
                                gameSession.report(report);
                                return report;
                            });
                });
    }

    private LevelReport trainingReport(GameSession gameSession, LevelOutcome outcome, long timeMs) {
        Verdict verdict = outcome.status() == LevelOutcome.Status.COMPLETED
                ? Verdict.PASSED : Verdict.FAILED;
        ActiveRun current = requireRun();
        LevelReport report = new LevelReport(gameSession.config().levelNo(), verdict,
                outcome.score(), outcome.bonus(),
                baseScore(outcome.score(), gameSession.config().scoreMultiplier()),
                gameSession.config().scoreTarget(), gameSession.config().scoreMultiplier(),
                timeMs, 1, true,
                gameSession.config().levelNo() == LevelRules.LEVEL_COUNT,
                current.currentLevel(), false, outcome.scoreParts());
        gameSession.report(report);
        return report;
    }

    private LevelReport buildReport(GameSession gameSession, Verdict verdict,
                                    LevelOutcome outcome, long timeMs, boolean runCompleted,
                                    boolean training, boolean newRecord) {
        LevelConfig config = gameSession.config();
        int nextLevel = runCompleted
                ? LevelRules.LEVEL_COUNT
                : Math.min(LevelRules.LEVEL_COUNT, config.levelNo() + 1);
        return new LevelReport(config.levelNo(), verdict, outcome.score(), outcome.bonus(),
                baseScore(outcome.score(), config.scoreMultiplier()), config.scoreTarget(),
                config.scoreMultiplier(), timeMs, gameSession.attemptNo(), training,
                runCompleted, nextLevel, newRecord, outcome.scoreParts());
    }

    private static long baseScore(long score, int multiplier) {
        return multiplier <= 1 ? score : score / multiplier;
    }

    public CompletableFuture<RunSummary> summary() {
        ActiveRun current = requireRun();
        return saves.findRun(current.runId()).thenCombine(saves.results(current.runId()),
                (runOptional, results) -> new RunSummary(
                        runOptional.orElseThrow(() -> new SaveException("Прохождение не найдено")),
                        results));
    }

    /** Завершает игровую сессию (выход в меню); прохождение в БД не меняется. */
    public void leaveSession() {
        disposeSession();
    }

    public void clearActive() {
        disposeSession();
        run = null;
        attemptNo = 1;
    }

    private void disposeSession() {
        if (session != null) {
            session.dispose();
            session = null;
        }
    }

    private ActiveRun requireRun() {
        ActiveRun current = run;
        if (current == null) {
            throw new IllegalStateException("Нет активного прохождения");
        }
        return current;
    }

    private record ResumeCheck(GameRun run, boolean valid) {

        static ResumeCheck of(Optional<GameRun> runOptional, List<LevelResult> results) {
            GameRun gameRun = runOptional.orElseThrow(
                    () -> new SaveException("Прохождение не найдено"));
            if (gameRun.status() != RunStatus.IN_PROGRESS) {
                throw new SaveException("Прохождение уже завершено");
            }
            int closedLevels = results.size();
            boolean valid = closedLevels < LevelRules.LEVEL_COUNT
                    && gameRun.currentLevel() == closedLevels + 1;
            return new ResumeCheck(gameRun, valid);
        }
    }
}
