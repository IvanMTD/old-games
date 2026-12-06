package ru.morgan.oldgames.core.progress;

/**
 * Отчёт о попытке уровня для экрана результата. {@code baseScore} — очки без
 * множителя (для строки «базовые очки»), {@code score} — с множителем.
 */
public record LevelReport(int levelNo,
                          Verdict verdict,
                          long score,
                          long baseScore,
                          long target,
                          int multiplier,
                          long timeMs,
                          int attempts,
                          boolean training,
                          boolean runCompleted,
                          int nextLevel,
                          boolean newRecord) {

    public boolean passed() {
        return verdict == Verdict.PASSED;
    }

    /** Сколько очков не хватило до порога (0, если порог набран). */
    public long missing() {
        return Math.max(0L, target - score);
    }
}
