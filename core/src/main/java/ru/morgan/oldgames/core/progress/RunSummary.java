package ru.morgan.oldgames.core.progress;

import java.util.List;

import ru.morgan.oldgames.core.save.GameRun;
import ru.morgan.oldgames.core.save.LevelResult;

/** Итоги прохождения: агрегаты {@code game_run} и таблица уровней. */
public record RunSummary(GameRun run, List<LevelResult> results) {

    public RunSummary {
        results = List.copyOf(results);
    }
}
