package ru.morgan.oldgames.core.save;

import java.time.Instant;

/** Локальный профиль игрока (в v1 — один). */
public record Profile(long id, String displayName, Instant createdAt) {
}
