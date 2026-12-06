package ru.morgan.oldgames.core.render;

/**
 * Материал поверхности. Ядро описывает, из чего сделана грань, а платформенный
 * бэкенд подбирает под неё процедурную текстуру. {@link #NONE} — гладкая
 * поверхность без детализации (мяч, рукояти).
 */
public enum Material {
    NONE,
    STONE,
    STONE_DARK,
    FLOOR,
    PLASTER,
    WOOD,
    WOOD_DARK,
    METAL,
    GOLD,
    CLOTH
}
