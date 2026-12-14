package ru.morgan.oldgames.core.game.pong;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import ru.morgan.oldgames.core.render.Hall;
import ru.morgan.oldgames.core.render.Lighting;
import ru.morgan.oldgames.core.render.Renderer;
import ru.morgan.oldgames.core.render.Sprite;
import ru.morgan.oldgames.core.render.WorldScale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PongSceneTest {

    @Test
    void wallHitSpawnsBlueWaveOnWallPlane() {
        Calls calls = new Calls();
        PongScene scene = new PongScene();
        // Первый кадр задаёт время сцены, в которое родится волна.
        scene.render(calls.renderer(), 0f, PongArena.BALL_CENTER_Y, 0f,
                0f, 0f, 1.8f, 1d, false, true);

        scene.onWallHit(4f, PongArena.BALL_CENTER_Y, 5.68f);
        scene.render(calls.renderer(), 0f, PongArena.BALL_CENTER_Y, 0f,
                0f, 0f, 1.8f, 1.05d, false, true);

        assertFalse(calls.waves.isEmpty(),
                "от удара о стенку должна расходиться волна");
        WaveCall wave = calls.waves.get(calls.waves.size() - 1);
        assertEquals(4f, wave.x(), 1e-4f, "волна в точке удара по X");
        assertEquals(5.68f, wave.z(), 1e-4f, "волна на плоскости стенки");
        assertTrue(wave.blue() > wave.red(),
                "волна голубая: r=" + wave.red() + " b=" + wave.blue());
    }

    @Test
    void ballShadowLiesOnTableUnderBallAndFadesWithHeight() {
        Calls calls = new Calls();
        PongScene scene = new PongScene();

        scene.render(calls.renderer(), 3f, PongArena.BALL_CENTER_Y, -2f,
                0f, 0f, 1.8f, 1d, false, true);
        ShadowCall high = calls.lastShadow();

        // Второй кадр: мяч у стола на отскоке — тень плотнее и меньше.
        scene.render(calls.renderer(), 3f, PongArena.BALL_GROUND_Y, -2f,
                0f, 0f, 1.8f, 1.1d, false, true);
        ShadowCall low = calls.lastShadow();

        assertEquals(3f, high.x(), 1e-4f, "тень стоит под мячом по X");
        assertEquals(-2f, high.z(), 1e-4f, "тень стоит под мячом по Z");
        assertTrue(high.y() > PongArena.TABLE_TOP_Y && high.y() < 0.2f,
                "тень лежит на столе, а не в воздухе: " + high.y());
        assertTrue(low.alpha() > high.alpha(),
                "у стола тень плотнее: " + low.alpha() + " vs " + high.alpha());
        assertTrue(low.width() < high.width(),
                "у стола пятно меньше: " + low.width() + " vs " + high.width());
    }

    @Test
    void trailResumesRightAfterServeTeleport() {
        Calls calls = new Calls();
        PongScene scene = new PongScene();
        // Первый кадр — мяч у левого щита; подача телепортирует его в центр.
        scene.render(calls.renderer(), -9f, PongArena.BALL_CENTER_Y, 2f,
                0f, 0f, 1.8f, 1d, false, true);
        scene.render(calls.renderer(), 0f, PongArena.BALL_CENTER_Y, 0f,
                0f, 0f, 1.8f, 1.02d, false, true);
        assertEquals(0, scene.trailSize(), "после подачи старый шлейф сброшен");

        scene.render(calls.renderer(), 0.12f, PongArena.BALL_CENTER_Y, 0.03f,
                0f, 0f, 1.8f, 1.04d, false, true);
        assertTrue(scene.trailSize() > 0,
                "новый шлейф начинается сразу после подачи, а не через полстола");
    }

    @Test
    void fireballIsTheMainLightAndTheOnlyShadowCaster() {
        Calls calls = new Calls();
        new PongScene().render(calls.renderer(), 0f, PongArena.BALL_CENTER_Y, 0f,
                0f, 0f, 1.8f, 1d, false, true);

        Lighting lighting = calls.lastLighting();
        Lighting.PointLight ball = lighting.pointLight(Hall.POINT_LIGHT_COUNT);
        // Радиус мяча достаёт до канделябров и дальних стен зала.
        assertTrue(ball.radius() >= 40f,
                "свет мяча должен освещать весь зал: " + ball.radius());
        assertTrue(lighting.pointShadowGroup(Hall.POINT_LIGHT_COUNT) >= 0,
                "тени канделябров, колонн и стола идут от мяча");
        assertEquals(-1, lighting.pointShadowGroup(0),
                "свечи теней не строят");

        float candle = lighting.pointLight(0).color().x;
        assertTrue(ball.color().x > candle * 5f,
                "мяч — главный источник, свеча лишь чуть горит: "
                        + ball.color().x + " vs " + candle);
    }

    @Test
    void coldBallHasNoFlame() {
        Calls calls = new Calls();
        new PongScene().render(calls.renderer(), 0f, PongArena.BALL_CENTER_Y, 0f,
                0f, 0f, 1.8f, 1d, false, false);
        assertTrue(calls.flamesNearBall(0f, 0f).isEmpty(),
                "мяч не разгорелся — пламени у ядра быть не должно");
    }

    @Test
    void burningBallDrawsFlame() {
        Calls calls = new Calls();
        new PongScene().render(calls.renderer(), 0f, PongArena.BALL_CENTER_Y, 0f,
                0f, 0f, 1.8f, 1d, false, true);
        assertFalse(calls.flamesNearBall(0f, 0f).isEmpty(),
                "после разжигания у ядра рисуется пламя");
    }

    @Test
    void mageSitsOnThroneAndPointsAtTheScorer() {
        Calls calls = new Calls();
        calls.animatedModel = true;
        PongScene scene = new PongScene();
        scene.render(calls.renderer(), 0f, PongArena.BALL_CENTER_Y, 0f,
                0f, 0f, 1.8f, 1d, false, true);
        assertEquals("dwarf_mage_animated", calls.animatedId,
                "на троне сидит дворф-маг");
        assertEquals("siting pose", calls.animatedClip,
                "в покое маг сидит на троне");
        assertEquals(WorldScale.units(1.8f), calls.animatedHeight, 1e-4f,
                "маг вырос на 0,3 м — его рост 1,8 м");

        scene.onGoal(1, 1d);
        scene.render(calls.renderer(), 0f, PongArena.BALL_CENTER_Y, 0f,
                0f, 0f, 1.8f, 1.5d, false, true);
        assertEquals("point on right", calls.animatedClip,
                "игроку слева — правая рука мага указывает на левую сторону экрана");
        assertTrue(scene.awardAnchorX() < 0.5f,
                "ладонь указывающей руки слева по экрану: " + scene.awardAnchorX());

        scene.onGoal(-1, 3d);
        scene.render(calls.renderer(), 0f, PongArena.BALL_CENTER_Y, 0f,
                0f, 0f, 1.8f, 3.5d, false, true);
        assertEquals("point on left", calls.animatedClip,
                "сопернику справа — левая рука мага указывает на правую сторону экрана");
        assertTrue(scene.awardAnchorX() > 0.5f,
                "ладонь указывающей руки справа по экрану: " + scene.awardAnchorX());

        scene.render(calls.renderer(), 0f, PongArena.BALL_CENTER_Y, 0f,
                0f, 0f, 1.8f, 5.2d, false, true);
        assertEquals("siting pose", calls.animatedClip,
                "после клипа указания маг возвращается к позе на троне");
    }

    @Test
    void magePlaysFightAtStartOfRoundThenReturnsToIdle() {
        Calls calls = new Calls();
        calls.animatedModel = true;
        PongScene scene = new PongScene();
        scene.onRoundStart(1d);
        scene.render(calls.renderer(), 0f, PongArena.BALL_CENTER_Y, 0f,
                0f, 0f, 1.8f, 1.2d, false, true);
        assertEquals("fight", calls.animatedClip,
                "в начале розыгрыша маг играет fight");
        assertEquals(0.2d, calls.animatedTime, 1e-6d,
                "клип боя идёт с момента начала розыгрыша");

        scene.render(calls.renderer(), 0f, PongArena.BALL_CENTER_Y, 0f,
                0f, 0f, 1.8f, 3.2d, false, true);
        assertEquals("siting pose", calls.animatedClip,
                "после клипа боя маг возвращается к сидячей позе");
        assertEquals(3.2d - 1d - 59d / 30d, calls.animatedTime, 1e-6d,
                "idle продолжается с нейтральной позы, а не прыгает");
    }

    @Test
    void mageHandBurstsFlameWhenConjuringNewBall() {
        Calls calls = new Calls();
        PongScene scene = new PongScene();
        scene.onRoundStart(1d);
        // Запасная точка руки (без платформы скиннинга) — точка создания мяча.
        scene.render(calls.renderer(), PongArena.CONJURE_X, PongArena.CONJURE_Y,
                PongArena.CONJURE_Z, 0f, 0f, 1.8f, 1.15d, false, false, false);
        assertFalse(calls.flamesNearBall(PongArena.CONJURE_X,
                        PongArena.CONJURE_Z).isEmpty(),
                "в начале розыгрыша из поднятой руки мага вырывается пламя");
        float lit = calls.lastLighting()
                .pointLight(Hall.POINT_LIGHT_COUNT + 1).color().x;
        assertTrue(lit > 0.5f,
                "пламя в руке подсвечивает мага: " + lit);

        Calls later = new Calls();
        scene.render(later.renderer(), 0f, PongArena.BALL_CENTER_Y, 0f,
                0f, 0f, 1.8f, 1d + 1.05d, false, false, true);
        assertTrue(later.flamesNearBall(PongArena.CONJURE_X,
                        PongArena.CONJURE_Z).isEmpty(),
                "после короткой вспышки пламя из руки гаснет");
    }

    @Test
    void mageHeadFollowsBallWithSlightLag() {
        Calls calls = new Calls();
        PongScene scene = new PongScene();
        double time = 1d;
        for (int frame = 0; frame < 60; frame++) {
            scene.render(calls.renderer(), -8f, PongArena.BALL_CENTER_Y, 0f,
                    0f, 0f, 1.8f, time, false, true);
            time += 1d / 60d;
        }
        assertTrue(scene.headYaw() < -0.15f,
                "мяч слева — голова повёрнута к нему: " + scene.headYaw());
        assertTrue(scene.headPitch() > 0f,
                "голова чуть опущена к мячу на столе: " + scene.headPitch());

        float before = scene.headYaw();
        scene.render(calls.renderer(), 8f, PongArena.BALL_CENTER_Y, 0f,
                0f, 0f, 1.8f, time, false, true);
        time += 1d / 60d;
        assertEquals(before, scene.headYaw(), 0.05f,
                "голова поворачивается за мячом с запаздыванием, а не мгновенно");

        for (int frame = 0; frame < 60; frame++) {
            scene.render(calls.renderer(), 8f, PongArena.BALL_CENTER_Y, 0f,
                    0f, 0f, 1.8f, time, false, true);
            time += 1d / 60d;
        }
        assertTrue(scene.headYaw() > 0.15f,
                "мяч справа — голова поворачивается вправо: " + scene.headYaw());
    }

    @Test
    void mageEyesBurnWithBlueFire() {
        Calls calls = new Calls();
        new PongScene().render(calls.renderer(), 0f, PongArena.BALL_CENTER_Y, 0f,
                0f, 0f, 1.8f, 1d, false, true);
        List<SphereCall> eyes = new ArrayList<>();
        for (SphereCall sphere : calls.spheres) {
            if (sphere.blue() > 0.8f && sphere.emissive() >= 2f) {
                eyes.add(sphere);
            }
        }
        assertEquals(2, eyes.size(),
                "у мага должно быть два горящих глаза-сферы на лице");
        assertTrue(eyes.get(0).x() * eyes.get(1).x() < 0f,
                "глаза по обе стороны лица");
        float eyeY = (eyes.get(0).y() + eyes.get(1).y()) * 0.5f;
        float eyeZ = (eyes.get(0).z() + eyes.get(1).z()) * 0.5f;
        assertTrue(eyeY > 1.5f && eyeZ < -7f, "глаза на лице мага");
        boolean blueHalo = false;
        int flyingSparks = 0;
        for (SpriteCall sprite : calls.sprites) {
            if (!(Math.abs(sprite.x()) < 1.5f && sprite.z() < -7f
                    && sprite.blue() > sprite.red() * 1.5f
                    && sprite.blue() > 0.5f)) {
                continue;
            }
            if (Math.abs(sprite.y() - eyeY) < 0.25f) {
                blueHalo = true;
            }
            if (sprite.y() - eyeY > 0.35f) {
                flyingSparks++;
            }
        }
        assertTrue(blueHalo, "глаза мага должны гореть синим огнём");
        assertTrue(flyingSparks >= 4,
                "от глаз должны лететь голубые искры вверх: " + flyingSparks);
    }

    /** Вызов тени на столе: записаны позиция, размер и прозрачность. */
    private record ShadowCall(float x, float y, float z, float width, float alpha) {
    }

    /** Вызов волны: точка на плоскости стенки и цвет. */
    private record WaveCall(float x, float y, float z, float red, float blue) {
    }

    /** Рендерер-заглушка: запоминает тени, волны и пламя, остальное пропускает. */
    private static final class Calls implements InvocationHandler {
        private final List<ShadowCall> shadows = new ArrayList<>();
        private final List<WaveCall> waves = new ArrayList<>();
        private final List<SpriteCall> sprites = new ArrayList<>();
        private final List<SphereCall> spheres = new ArrayList<>();
        private Lighting lighting;
        private boolean animatedModel;
        private String animatedId;
        private String animatedClip;
        private double animatedTime;
        private float animatedHeight;

        private Renderer renderer() {
            return (Renderer) Proxy.newProxyInstance(
                    Renderer.class.getClassLoader(),
                    new Class<?>[]{Renderer.class}, this);
        }

        /** Освещение последнего кадра: сцена передаёт его в рендерер. */
        private Lighting lastLighting() {
            assertFalse(lighting == null, "сцена должна передать освещение");
            return lighting;
        }

        private ShadowCall lastShadow() {
            assertFalse(shadows.isEmpty(), "сцена должна рисовать тень мяча");
            return shadows.get(shadows.size() - 1);
        }

        /** Пламя в метре от мяча: пламя свечей зала сюда не попадает. */
        private List<SpriteCall> flamesNearBall(float x, float z) {
            List<SpriteCall> found = new ArrayList<>();
            for (SpriteCall call : sprites) {
                if (call.sprite() != Sprite.FLAME) {
                    continue;
                }
                float dx = call.x() - x;
                float dz = call.z() - z;
                if (dx * dx + dz * dz < 1f) {
                    found.add(call);
                }
            }
            return found;
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) {
            String name = method.getName();
            if ("setLighting".equals(name)) {
                lighting = (Lighting) args[0];
            } else if ("hasAnimatedModel".equals(name)) {
                return animatedModel;
            } else if ("drawAnimatedModel".equals(name)) {
                if ("dwarf_mage_animated".equals(args[0])) {
                    animatedId = (String) args[0];
                    animatedHeight = (Float) args[5];
                    animatedClip = (String) args[6];
                    animatedTime = (Double) args[7];
                }
            } else if ("drawShadow".equals(name)) {
                shadows.add(new ShadowCall((Float) args[0], (Float) args[1],
                        (Float) args[2], (Float) args[3], (Float) args[8]));
            } else if ("drawSpriteFlat".equals(name)
                    && args[5] == Sprite.WAVE) {
                waves.add(new WaveCall((Float) args[0], (Float) args[1],
                        (Float) args[2], (Float) args[6], (Float) args[8]));
            } else if ("drawSprite".equals(name)) {
                sprites.add(new SpriteCall((Float) args[0], (Float) args[1],
                        (Float) args[2], (Sprite) args[5], (Float) args[6],
                        (Float) args[7], (Float) args[8]));
            } else if ("drawSphere".equals(name)) {
                spheres.add(new SphereCall((Float) args[0], (Float) args[1],
                        (Float) args[2], (Float) args[3], (Float) args[4],
                        (Float) args[5], (Float) args[6], (Float) args[7]));
            }
            Class<?> type = method.getReturnType();
            if (type == boolean.class) {
                return false;
            }
            if (type == int.class) {
                return 0;
            }
            if (type == float.class) {
                return 0f;
            }
            return null;
        }
    }

    /** Вызов спрайта: позиция на сцене, тип и цвет. */
    private record SpriteCall(float x, float y, float z, Sprite sprite,
                              float red, float green, float blue) {
    }

    /** Вызов сферы: позиция, радиус, цвет и эмиссия. */
    private record SphereCall(float x, float y, float z, float radius,
                              float red, float green, float blue, float emissive) {
    }
}
