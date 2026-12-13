package ru.morgan.oldgames.core.game.pong;

import org.junit.jupiter.api.Test;

import ru.morgan.oldgames.core.render.Hall;
import ru.morgan.oldgames.core.render.WorldScale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

    @Test
    void gnomeStandsOnTheHallFloorNotOnTheTable() {
        assertEquals(Hall.CARPET_TOP_Y, PongGnome.GROUND_Y, 1e-4f,
                "ноги гнома стоят на видимой поверхности пола у стола");
        assertTrue(PongGnome.GROUND_Y < PongArena.TABLE_TOP_Y - 1f,
                "гном не висит на уровне столешницы: " + PongGnome.GROUND_Y);
        assertTrue(PongGnome.GROUND_Y >= Hall.FLOOR_Y,
                "ноги не проваливаются под пол: " + PongGnome.GROUND_Y);
    }

    @Test
    void ballFliesAtShieldHandHeight() {
        // Мяч опущен вместе с гномом: кисть на 0,96 м выше ног, это 1,53 над
        // столешницей. Если поднять гнома обратно, щит окажется выше мяча и
        // контакт развалится.
        float handAboveFloor = PongArena.BALL_CENTER_Y - Hall.FLOOR_Y;
        assertEquals(0.96f, WorldScale.meters(handAboveFloor), 0.02f,
                "мяч летит на высоте кисти со щитом");
    }
}
