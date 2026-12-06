package ru.morgan.oldgames.core.platform;

/** Монотонные часы. Системное время для игровых длительностей не используется. */
@FunctionalInterface
public interface Clock {

    /** Секунды с произвольной эпохи, монотонно возрастают. */
    double nowSeconds();
}
