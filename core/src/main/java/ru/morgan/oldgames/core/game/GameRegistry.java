package ru.morgan.oldgames.core.game;

import java.util.Collections;
import java.util.function.Supplier;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Реестр игр. Каждая игра регистрируется одной строкой в {@link #standard()},
 * поэтому добавление игры не меняет ядро.
 */
public final class GameRegistry {

    private final Map<String, Supplier<Game>> factories = new LinkedHashMap<>();

    public void register(String code, Supplier<Game> factory) {
        Objects.requireNonNull(code, "code");
        Objects.requireNonNull(factory, "factory");
        if (factories.putIfAbsent(code, factory) != null) {
            throw new IllegalArgumentException("Игра уже зарегистрирована: " + code);
        }
    }

    public Game create(String code) {
        Supplier<Game> factory = factories.get(code);
        if (factory == null) {
            throw new IllegalArgumentException("Игра не зарегистрирована: " + code);
        }
        return factory.get();
    }

    public boolean isRegistered(String code) {
        return factories.containsKey(code);
    }

    public Set<String> codes() {
        return Collections.unmodifiableSet(factories.keySet());
    }

    /** Стандартный набор игр сборника. Новые игры добавляются сюда одной строкой. */
    public static GameRegistry standard() {
        GameRegistry registry = new GameRegistry();
        registry.register("PONG", ru.morgan.oldgames.core.game.pong.PongGame::new);
        return registry;
    }
}
