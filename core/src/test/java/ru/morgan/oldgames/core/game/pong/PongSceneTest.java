package ru.morgan.oldgames.core.game.pong;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import ru.morgan.oldgames.core.render.Renderer;
import ru.morgan.oldgames.core.render.Sprite;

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
                0f, 0f, 1.8f, 1d, false);

        scene.onWallHit(4f, PongArena.BALL_CENTER_Y, 5.68f);
        scene.render(calls.renderer(), 0f, PongArena.BALL_CENTER_Y, 0f,
                0f, 0f, 1.8f, 1.05d, false);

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
                0f, 0f, 1.8f, 1d, false);
        ShadowCall high = calls.lastShadow();

        // Второй кадр: мяч у стола на отскоке — тень плотнее и меньше.
        scene.render(calls.renderer(), 3f, PongArena.BALL_GROUND_Y, -2f,
                0f, 0f, 1.8f, 1.1d, false);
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

    /** Вызов тени на столе: записаны позиция, размер и прозрачность. */
    private record ShadowCall(float x, float y, float z, float width, float alpha) {
    }

    /** Вызов волны: точка на плоскости стенки и цвет. */
    private record WaveCall(float x, float y, float z, float red, float blue) {
    }

    /** Рендерер-заглушка: запоминает тени и волны, остальное пропускает. */
    private static final class Calls implements InvocationHandler {
        private final List<ShadowCall> shadows = new ArrayList<>();
        private final List<WaveCall> waves = new ArrayList<>();

        private Renderer renderer() {
            return (Renderer) Proxy.newProxyInstance(
                    Renderer.class.getClassLoader(),
                    new Class<?>[]{Renderer.class}, this);
        }

        private ShadowCall lastShadow() {
            assertFalse(shadows.isEmpty(), "сцена должна рисовать тень мяча");
            return shadows.get(shadows.size() - 1);
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) {
            if ("drawShadow".equals(method.getName())) {
                shadows.add(new ShadowCall((Float) args[0], (Float) args[1],
                        (Float) args[2], (Float) args[3], (Float) args[8]));
            } else if ("drawSpriteFlat".equals(method.getName())
                    && args[5] == Sprite.WAVE) {
                waves.add(new WaveCall((Float) args[0], (Float) args[1],
                        (Float) args[2], (Float) args[6], (Float) args[8]));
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
}
