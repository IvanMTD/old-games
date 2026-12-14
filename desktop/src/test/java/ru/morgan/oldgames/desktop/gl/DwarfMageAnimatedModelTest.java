package ru.morgan.oldgames.desktop.gl;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import javax.imageio.ImageIO;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Дворф-маг из {@code assets/models/dwarf_mage_animated.glb}: очищенный от
 * внутреннего мусора меш из {@code D:\BLENDER\dwarf-mage} на исправленном
 * риге оператора ({@code dwarf-mage-fix.blend}, 41 кость) с сидячей позой и
 * четырьмя клипами: {@code siting pose}, {@code fight}, {@code point on left},
 * {@code point on right}. Рост увеличен на 0,30 м — до 1,80 м.
 */
class DwarfMageAnimatedModelTest {

    private static final String[] CLIPS = {
            "siting pose", "fight", "point on left", "point on right"
    };
    private static final float CLIP_SECONDS = 59f / 30f;

    @Test
    void loadsRigClipsAndAlbedo() throws Exception {
        SkinnedModelData data = SkinnedModelData.load(model());

        assertFalse(data.meshes().isEmpty(), "нет мешей со скелетом");
        // Ровно 41 кость рига оператора. Отдельный neutral_bone из прежнего
        // экспорта больше не нужен: после починки скинов у всех вершин есть веса.
        assertEquals(41, data.boneCount(),
                "маг должен сидеть на исправленном 41-костном риге оператора");
        for (String clip : CLIPS) {
            assertTrue(data.clipNames().contains(clip), "нет клипа " + clip);
        }
        assertEquals(1.80f, data.height(), 0.02f,
                "рост модели увеличен на 0,30 м — 1,80 м");

        SkinnedModelData.MeshData mesh = data.meshes().get(0);
        assertNotNull(mesh.texture(), "у мага нет albedo-текстуры");
        BufferedImage albedo = ImageIO.read(
                new ByteArrayInputStream(mesh.texture().encoded()));
        assertNotNull(albedo, "встроенная текстура не декодируется");
        assertEquals(1024, albedo.getWidth(), "текстура мага должна быть 1024²");
        assertEquals(1024, albedo.getHeight(), "текстура должна быть квадратной");
    }

    @Test
    void skeletonUsesTheFixedMageRig() throws Exception {
        SkinnedModelData mage = SkinnedModelData.load(model());

        for (String bone : new String[] {
                "root", "root.005", "root.006",
                "root.005_L.002", "root.005_R.002",
                "root.004_L.001", "root.004_R.001"}) {
            assertTrue(mage.boneNames().contains(bone),
                    "в исправленном риге мага нет кости " + bone);
        }
    }

    @Test
    void headBoneTurnMovesTheFace() throws Exception {
        SkinnedModelData data = SkinnedModelData.load(model());
        assertTrue(data.boneNames().contains("root.006"),
                "в риге мага нет кости головы root.006");
        SkinnedModelData.Clip idle = data.clip("siting pose");
        Vector3f base = new Vector3f();
        Vector3f turned = new Vector3f();
        Vector3f pitched = new Vector3f();
        assertTrue(data.surfacePoint(idle, 1d, null, 0d, 0f,
                -0.036f, 1.4022f, 0.2286f, base));
        assertTrue(data.surfacePoint(idle, 1d, null, 0d, 0f,
                "root.006", 0.30f, 0f,
                -0.036f, 1.4022f, 0.2286f, turned));
        assertTrue(data.surfacePoint(idle, 1d, null, 0d, 0f,
                "root.006", 0f, 0.12f,
                -0.036f, 1.4022f, 0.2286f, pitched));
        assertTrue(turned.distance(base) > 0.02f,
                "поворот головы по вертикали двигает лицо и глаза");
        assertTrue(pitched.distance(base) > 0.005f,
                "наклон головы двигает лицо и глаза");

        float[] pose = new float[data.boneCount() * 16];
        data.evaluateBlend(data.clip("fight"), 0.5d, null, 0d, 0f,
                "root.006", 0.25f, 0.10f, pose);
        for (float value : pose) {
            assertTrue(Float.isFinite(value),
                    "после поворота головы в матрицах костей NaN/Infinity");
        }
    }

    @Test
    void clipsMoveTheSkeletonWithoutNaN() throws Exception {
        SkinnedModelData data = SkinnedModelData.load(model());
        for (String name : CLIPS) {
            SkinnedModelData.Clip clip = data.clip(name);
            float[] first = new float[data.boneCount() * 16];
            float[] second = new float[data.boneCount() * 16];
            data.evaluate(clip, 0d, first);
            data.evaluate(clip, clip.duration() * 0.5d, second);
            for (float value : first) {
                assertTrue(Float.isFinite(value), "в позе " + name
                        + " есть NaN/Infinity");
            }
            assertFalse(Arrays.equals(first, second),
                    "клип " + name + " не двигает скелет");
        }
        for (String name : CLIPS) {
            assertEquals(CLIP_SECONDS, data.clip(name).duration(), 0.05f,
                    "клип " + name + " длится 59 кадров при 30 fps");
        }
    }

    @Test
    void eyePointFollowsTheFaceInClips() throws Exception {
        SkinnedModelData data = SkinnedModelData.load(model());
        SkinnedModelData.Clip idle = data.clip("siting pose");
        SkinnedModelData.Clip fight = data.clip("fight");
        Vector3f left = new Vector3f();
        assertTrue(data.surfacePoint(idle, 0d, null, 0d, 0f,
                -0.036f, 1.4022f, 0.2286f, left), "точка глаза не скиннится");
        assertEquals(-0.036f, left.x, 0.02f, "глаз слева от центра лица");
        assertEquals(1.3956f, left.y, 0.03f, "глаз на лице под шляпой");
        assertEquals(0.1488f, left.z, 0.03f, "глаз на поверхности лица");
        Vector3f fightLeft = new Vector3f();
        assertTrue(data.surfacePoint(fight, 1.0d, null, 0d, 0f,
                -0.036f, 1.4022f, 0.2286f, fightLeft));
        assertTrue(fightLeft.distance(left) > 0.05f,
                "в клипе fight глаз должен двигаться вместе с головой");
    }

    private static Path model() {
        return model("dwarf_mage_animated.glb");
    }

    private static Path model(String file) {
        Path root = Path.of("").toAbsolutePath();
        while (root != null && !Files.exists(root.resolve("assets").resolve("manifest.json"))) {
            root = root.getParent();
        }
        assertNotNull(root, "не найден корень репозитория");
        return root.resolve("assets").resolve("models").resolve(file);
    }
}
