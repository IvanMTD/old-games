package ru.morgan.oldgames.core.progress;

/** Вердикт уровня по docs/07-levels.md §3.2. */
public enum Verdict {
    /** Цель выполнена, порог набран: результат пишется в БД. */
    PASSED,
    /** Цель выполнена, но счёт ниже порога: уровень переигрывается. */
    MISSED_TARGET,
    /** Поражение: уровень переигрывается. */
    FAILED
}
