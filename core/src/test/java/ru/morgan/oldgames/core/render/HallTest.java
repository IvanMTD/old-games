package ru.morgan.oldgames.core.render;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Проверяет, что у каждой свечи зала есть собственный точечный источник. */
class HallTest {

    @Test
    void eachCandleHasItsOwnPointLight() {
        Hall hall = new Hall();

        assertEquals(12, Hall.POINT_LIGHT_COUNT,
                "четыре канделябра по три свечи дают двенадцать источников");
        assertTrue(Hall.POINT_LIGHT_COUNT < Lighting.MAX_POINT_LIGHTS,
                "для огненного мяча должен остаться свободный индекс");

        Set<String> positions = new HashSet<>();
        for (int i = 0; i < Hall.POINT_LIGHT_COUNT; i++) {
            Lighting.PointLight light = hall.lighting().pointLight(i);
            assertNotNull(light, "свеча без источника: " + i);
            assertTrue(light.radius() > 0f, "у свечи нулевой радиус: " + i);
            positions.add(light.position().x + "/" + light.position().y
                    + "/" + light.position().z);
        }
        assertEquals(Hall.POINT_LIGHT_COUNT, positions.size(),
                "у свечей не должны совпадать позиции источников");
    }

    @Test
    void onlyCandlesAndFireballLightTheHall() {
        Hall hall = new Hall();

        assertFalse(hall.lighting().sunEnabled(),
                "«солнце» не должно заполнять зал светом");
        assertFalse(hall.lighting().environmentEnabled(),
                "отражения окружения — тоже не источник света зала");
        assertTrue(hall.lighting().ambient().x < 0.05f,
                "ambient должен только намечать силуэты: "
                        + hall.lighting().ambient().x);
    }
}
