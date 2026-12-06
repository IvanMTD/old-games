package ru.morgan.oldgames.core.game;

/**
 * Итог уровня, который возвращает игра. Порог и вердикт проверяет ядро
 * ({@code RunService}), игра только сообщает цель и факт её выполнения.
 */
public record LevelOutcome(Status status, long score, long timeMs) {

    public enum Status {
        RUNNING,
        COMPLETED,
        FAILED
    }

    public LevelOutcome {
        if (status == null) {
            throw new IllegalArgumentException("status обязателен");
        }
        if (score < 0) {
            throw new IllegalArgumentException("score не может быть отрицательным");
        }
        if (timeMs < 0) {
            throw new IllegalArgumentException("timeMs не может быть отрицательным");
        }
    }

    public static LevelOutcome running() {
        return new LevelOutcome(Status.RUNNING, 0L, 0L);
    }

    public static LevelOutcome completed(long score, long timeMs) {
        return new LevelOutcome(Status.COMPLETED, score, timeMs);
    }

    public static LevelOutcome failed(long score, long timeMs) {
        return new LevelOutcome(Status.FAILED, score, timeMs);
    }

    public boolean finished() {
        return status != Status.RUNNING;
    }
}
