package ru.morgan.oldgames.core.game.pong;

import org.junit.jupiter.api.Test;

import ru.morgan.oldgames.core.render.WorldScale;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Рост гнома в Понге задан конвенцией мира, а не размером ракетки уровня:
 * иначе на первом уровне гном вырастал бы, а на десятом — сжимался.
 */
class PongGnomeScaleTest {

    @Test
    void gnomeHasTheConventionHeight() {
        assertEquals(1.50f, WorldScale.meters(PongGnome.HEIGHT_UNITS), 0.01f);
        assertEquals(WorldScale.GNOME_HEIGHT_METERS,
                WorldScale.meters(PongGnome.HEIGHT_UNITS), 1e-4f);
    }
}
