package ru.morgan.oldgames.core.render;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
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

    @Test
    void candlesDoNotCastShadowsAndLeaveTheBallIndexFree() {
        Hall hall = new Hall();

        for (int index = 0; index < Hall.POINT_LIGHT_COUNT; index++) {
            assertEquals(-1, hall.lighting().pointShadowGroup(index),
                    "свечи не строят карт теней: " + index);
        }
        assertEquals(-1, hall.lighting().pointShadowGroup(Hall.POINT_LIGHT_COUNT),
                "зал не занимает индекс огненного мяча");
    }

    @Test
    void candleFillLightOnlyGlowsWhileTheFireballLightsTheHall() {
        Hall hall = new Hall();
        RecordingRenderer renderer = new RecordingRenderer();
        hall.draw(renderer, 0d);
        float full = candleBrightness(hall);

        Hall gameHall = new Hall();
        gameHall.candleFillLight(true);
        gameHall.draw(renderer, 0d);
        float fill = candleBrightness(gameHall);

        assertTrue(full > 0f, "в меню свечи должны светить");
        assertTrue(fill > 0f, "в игре свечи всё же чуть горят");
        assertTrue(fill < full * 0.5f,
                "в игре свечи заметно слабее мяча: " + fill + " vs " + full);
    }

    /** Суммарная яркость двенадцати источников свечей после кадра. */
    private static float candleBrightness(Hall hall) {
        float sum = 0f;
        for (int index = 0; index < Hall.POINT_LIGHT_COUNT; index++) {
            sum += hall.lighting().pointLight(index).color().x;
        }
        return sum;
    }

    @Test
    void tableAndThroneCastShadowsFromTheFireball() {
        Hall hall = new Hall();
        RecordingRenderer renderer = new RecordingRenderer();
        hall.draw(renderer, 0d);

        // Столешница: доска над осью стола, а не где-то у стены.
        assertTrue(renderer.boxes.stream().anyMatch(box -> box.castsShadow()
                        && box.y() > -0.3f && box.y() < 0.1f && box.z() > -0.5f
                        && box.z() < 0.5f && box.halfZ() > 6f),
                "игровой стол должен отбрасывать тень от мяча");
        // Трон: высокая спинка у дальней стены.
        assertTrue(renderer.boxes.stream().anyMatch(box -> box.castsShadow()
                        && box.z() < -10.4f && box.y() > 1f && box.halfY() > 1f),
                "трон должен отбрасывать тень от мяча");
        // Пол в тенях не участвует, иначе зал целиком уходит в собственный свет.
        assertTrue(renderer.boxes.stream().anyMatch(box -> !box.castsShadow()
                        && box.halfY() < 1f && box.halfZ() > 20f),
                "пол не должен попадать в карту теней");
    }

    @Test
    void tableRocksIntoTheHitSectorAndSettlesBack() {
        Hall hall = new Hall();
        RecordingRenderer renderer = new RecordingRenderer();
        hall.draw(renderer, 0d);

        // Удар в правый передний сектор: доска уходит вниз справа и спереди.
        hall.tableHit(6f, 3f, 1f);
        hall.draw(renderer, 1d / 60d);
        assertTrue(hall.tableTiltRoll() < 0f,
                "удар в правый сектор опускает сторону X>0: " + hall.tableTiltRoll());
        assertTrue(hall.tableTiltPitch() > 0f,
                "удар в передний сектор опускает сторону Z>0: " + hall.tableTiltPitch());

        for (int frame = 2; frame < 200; frame++) {
            hall.draw(renderer, frame / 60d);
        }
        assertEquals(0f, hall.tableTiltRoll(), 1e-3f, "доска возвращается ровно");
        assertEquals(0f, hall.tableTiltPitch(), 1e-3f, "доска возвращается ровно");
    }

    @Test
    void bannerLogoLiesOnTheClothInsteadOfFacingTheCamera() {
        Hall hall = new Hall();
        RecordingRenderer renderer = new RecordingRenderer();

        hall.draw(renderer, 0d);

        List<SpriteCall> logos = renderer.sprites.stream()
                .filter(call -> call.sprite() == Sprite.BANNER_LOGO)
                .toList();
        assertEquals(2, logos.size(), "логотип на двух крайних знамёнах");
        assertTrue(logos.stream().allMatch(SpriteCall::flat),
                "логотип должен лежать на полотнище, а не быть билбордом");
        for (SpriteCall logo : logos) {
            assertTrue(logo.z() < -21.0f && logo.z() > -21.3f,
                    "логотип висит перед тканью: z=" + logo.z());
        }
    }

    /** Записанный вызов спрайта: для логотипа важно, плоский он или нет. */
    private record SpriteCall(float x, float y, float z, Sprite sprite, boolean flat) {
    }

    /** Записанный параллелепипед: нужны высота, глубина и участие в тенях. */
    private record BoxCall(float x, float y, float z, float halfZ, float halfY,
                           boolean castsShadow) {
    }

    /** Рендерер без графики: запоминает спрайты и параллелепипеды, остальное пропускает. */
    private static final class RecordingRenderer implements Renderer {
        private final List<SpriteCall> sprites = new ArrayList<>();
        private final List<BoxCall> boxes = new ArrayList<>();

        @Override
        public void beginFrame() {
        }

        @Override
        public void setUiScale(float scale) {
        }

        @Override
        public void setCamera(Camera camera) {
        }

        @Override
        public void setLighting(Lighting lighting) {
        }

        @Override
        public void drawBox(float cx, float cy, float cz, float halfX, float halfY,
                            float halfZ, float red, float green, float blue,
                            float emissive) {
        }

        @Override
        public void drawBox(float cx, float cy, float cz, float halfX, float halfY,
                            float halfZ, float red, float green, float blue,
                            float emissive, Material material, boolean castsShadow) {
            boxes.add(new BoxCall(cx, cy, cz, halfZ, halfY, castsShadow));
        }

        @Override
        public void drawBox(float cx, float cy, float cz, float halfX, float halfY,
                            float halfZ, float red, float green, float blue,
                            float emissive, Material material, boolean castsShadow,
                            float rollZ, float pitchX) {
            boxes.add(new BoxCall(cx, cy, cz, halfZ, halfY, castsShadow));
        }

        @Override
        public void drawSphere(float cx, float cy, float cz, float radius,
                               float red, float green, float blue, float emissive) {
        }

        @Override
        public void drawCylinder(float cx, float cy, float cz, float radius,
                                 float height, float red, float green, float blue,
                                 float emissive) {
        }

        @Override
        public void drawSprite(float cx, float cy, float cz, float width, float height,
                               Sprite sprite, float red, float green, float blue,
                               float alpha) {
            sprites.add(new SpriteCall(cx, cy, cz, sprite, false));
        }

        @Override
        public void drawSpriteFlat(float cx, float cy, float cz, float width, float height,
                                   Sprite sprite, float red, float green, float blue,
                                   float alpha) {
            sprites.add(new SpriteCall(cx, cy, cz, sprite, true));
        }

        @Override
        public UiRenderer ui() {
            return null;
        }

        @Override
        public void endFrame() {
        }
    }
}
