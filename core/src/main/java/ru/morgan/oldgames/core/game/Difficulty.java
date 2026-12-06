package ru.morgan.oldgames.core.game;

/** Обобщённая сложность уровня для подсказок UI и баланса. */
public enum Difficulty {
    EASY,
    NORMAL,
    HARD;

    /** Тиры из docs/07-levels.md: 1–3, 4–6, 7–10. */
    public static Difficulty forLevel(int levelNo) {
        if (levelNo <= 3) {
            return EASY;
        }
        if (levelNo <= 6) {
            return NORMAL;
        }
        return HARD;
    }
}
