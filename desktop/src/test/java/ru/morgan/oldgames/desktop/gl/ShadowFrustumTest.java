package ru.morgan.oldgames.desktop.gl;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Отсечение теневых объектов по пирамиде грани кубической карты. Плоскости
 * берутся из матрицы вида-проекции грани; если перепутать её с матрицей модели,
 * отсечение зависит только от размеров самого объекта и молча выбрасывает из
 * карты дальние столбы и трон — их тени пропадают.
 */
class ShadowFrustumTest {

    /** Стандартные ориентации граней кубической карты, как в GlRenderer. */
    private static final int[][] FACE_DIRECTIONS = {
            {1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}
    };
    private static final int[][] FACE_UPS = {
            {0, -1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}, {0, -1, 0}, {0, -1, 0}
    };

    @Test
    void columnFarFromTheFireballStaysInTheFacesAimedAtIt() {
        Matrix4f[] faces = pointShadowFaces(new Vector3f(0f, 1.53f, 0f));
        // Колонна из Hall.drawColumns: центр (14, 4.05, -10.5), высота 10.75.
        Matrix4f column = new Matrix4f().translate(14f, 4.05f, -10.5f)
                .scale(0.82f, 10.75f, 0.82f);

        assertTrue(GlRenderer.casterInFrustum(column, faces[5]), "-Z: колонна перед огнём");
        assertTrue(GlRenderer.casterInFrustum(column, faces[0]),
                "+X: ближний к огню край колонны");
        assertFalse(GlRenderer.casterInFrustum(column, faces[4]),
                "+Z: колонна за спиной огня");
        assertFalse(GlRenderer.casterInFrustum(column, faces[1]),
                "-X: колонна в противоположной стороне");
    }

    @Test
    void throneBackAndBannerAreNotCulledFromTheBackWall() {
        Matrix4f[] faces = pointShadowFaces(new Vector3f(0f, 1.53f, 0f));
        Matrix4f throneBack = new Matrix4f().translate(0f, 1.42f, -10.55f)
                .scale(1.55f, 1.62f, 0.22f);
        Matrix4f banner = new Matrix4f().translate(-7f, 4.20f, -21.26f)
                .scale(0.75f, 1.70f, 0.08f);

        assertTrue(GlRenderer.casterInFrustum(throneBack, faces[5]),
                "спинка трона должна попадать в грань к дальней стене");
        assertTrue(GlRenderer.casterInFrustum(banner, faces[5]),
                "знамя на дальней стене должно попадать в ту же грань");
        assertFalse(GlRenderer.casterInFrustum(throneBack, faces[4]),
                "трон не должен попадать в грань от дальней стены");
    }

    @Test
    void tabletopUnderTheFireballIsKeptForTheLowerFace() {
        Matrix4f[] fromAbove = pointShadowFaces(new Vector3f(0f, 0.34f, 0f));
        Matrix4f tabletop = new Matrix4f().translate(0f, -0.24f, 0f)
                .scale(10.9f, 0.17f, 6.9f);

        assertTrue(GlRenderer.casterInFrustum(tabletop, fromAbove[3]),
                "столешница под огнём должна оставаться в нижней грани: иначе "
                        + "свет мяча пробивает доску и на полу появляется засветка");
    }

    /** Шесть матриц «проекция × вид грани», сдвинутых на позицию огня. */
    private static Matrix4f[] pointShadowFaces(Vector3f light) {
        Matrix4f projection = new Matrix4f().identity()
                .perspective((float) Math.toRadians(90d), 1f, 0.5f, 70f);
        Matrix4f[] faces = new Matrix4f[FACE_DIRECTIONS.length];
        for (int face = 0; face < faces.length; face++) {
            Matrix4f view = new Matrix4f().lookAt(0f, 0f, 0f,
                    FACE_DIRECTIONS[face][0], FACE_DIRECTIONS[face][1],
                    FACE_DIRECTIONS[face][2],
                    FACE_UPS[face][0], FACE_UPS[face][1], FACE_UPS[face][2]);
            faces[face] = new Matrix4f().set(projection).mul(view)
                    .translate(-light.x, -light.y, -light.z);
        }
        return faces;
    }
}
