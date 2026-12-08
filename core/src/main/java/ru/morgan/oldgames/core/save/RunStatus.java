package ru.morgan.oldgames.core.save;

/** Статус прохождения (совпадает с CHECK-ограничением в схеме БД). */
public enum RunStatus {
    IN_PROGRESS,
    COMPLETED,
    /** Игрок сам бросил прохождение (начал новое или удалил). */
    ABANDONED,
    /** Жизни закончились: прохождение проиграно, начинать нужно с 1-го уровня. */
    LOST
}
