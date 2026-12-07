package ru.morgan.oldgames.core.progress;

/**
 * Слагаемое итогового счёта уровня для экрана результата: ключ подписи,
 * значение фактора (например, «10:5») и очки в том же масштабе, что и
 * {@code LevelOutcome.score} (уже с множителем уровня). Игра задаёт состав
 * счёта, ядро только показывает его; пустой список — игра не раскладывает счёт.
 */
public record ScorePart(String labelKey, String value, long points) {

    public ScorePart {
        if (labelKey == null || labelKey.isBlank()) {
            throw new IllegalArgumentException("labelKey обязателен");
        }
        if (value == null) {
            throw new IllegalArgumentException("value обязателен");
        }
        if (points < 0L) {
            throw new IllegalArgumentException("points не могут быть отрицательными");
        }
    }
}
