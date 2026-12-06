package ru.morgan.oldgames.core.game;

/**
 * Итог уровня, который возвращает игра. Порог и вердикт проверяет ядро
 * ({@code RunService}), игра только сообщает цель и факт её выполнения.
 * <p>
 * {@code bonus} — очки за победу (уже с множителем уровня), которые игра
 * начислила одним разом в конце уровня и которые уже входят в {@code score}.
 * Нужен, чтобы экран результата показал состав счёта, а не «прыжок» очков;
 * {@code 0}, если бонуса нет.
 */
public record LevelOutcome(Status status, long score, long timeMs, long bonus) {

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
        if (bonus < 0L) {
            throw new IllegalArgumentException("bonus не может быть отрицательным");
        }
        if (bonus > score) {
            throw new IllegalArgumentException("bonus не может быть больше score");
        }
    }

    public static LevelOutcome running() {
        return new LevelOutcome(Status.RUNNING, 0L, 0L, 0L);
    }

    public static LevelOutcome completed(long score, long timeMs) {
        return completed(score, timeMs, 0L);
    }

    public static LevelOutcome completed(long score, long timeMs, long bonus) {
        return new LevelOutcome(Status.COMPLETED, score, timeMs, bonus);
    }

    public static LevelOutcome failed(long score, long timeMs) {
        return new LevelOutcome(Status.FAILED, score, timeMs, 0L);
    }

    public boolean finished() {
        return status != Status.RUNNING;
    }
}
