package ru.morgan.oldgames.desktop.gl;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Треллис-берсерк из {@code assets/models/berserker_trellis_animated.glb}
 * читается тем же Assimp-конвейером, что и прежний гном-воин: цельный меш и
 * albedo-атлас 2048². Скелет и клипы у берсерка те же, что у игрока: тикет
 * переносит исправленный 34-костный риг оператора и его пять клипов Понга на
 * вторую модель.
 */
class TrellisBerserkerAnimatedModelTest {

    private static final String[] CLIPS = {"combat posture", "beating",
            "move up", "move down", "super strike"};

    @Test
    void loadsRigClipsAndAlbedo() throws Exception {
        SkinnedModelData data = SkinnedModelData.load(model());

        assertFalse(data.meshes().isEmpty(), "нет мешей со скелетом");
        assertEquals(34, data.boneCount(),
                "риг берсерка повторяет исправленный риг игрока");
        for (String clip : CLIPS) {
            assertTrue(data.clipNames().contains(clip), "нет клипа " + clip);
        }
        assertEquals(1.50f, data.height(), 0.02f,
                "рост гнома по конвенции мира — 1,50 м");

        SkinnedModelData.MeshData mesh = data.meshes().get(0);
        assertNotNull(mesh.texture(), "у берсерка нет albedo-атласа");
        BufferedImage albedo = ImageIO.read(
                new ByteArrayInputStream(mesh.texture().encoded()));
        assertNotNull(albedo, "встроенная текстура не декодируется");
        assertEquals(2048, albedo.getWidth(),
                "в поставке должен быть атлас 2048²");
        assertEquals(2048, albedo.getHeight(), "атлас должен быть квадратным");
        ShieldAttachmentAssertions.assertRigidShield(data);
    }

    @Test
    void skeletonAndClipsMatchThePlayer() throws Exception {
        SkinnedModelData player = SkinnedModelData.load(
                model("player_trellis_animated.glb"));
        SkinnedModelData berserker = SkinnedModelData.load(
                model("berserker_trellis_animated.glb"));

        assertEquals(player.boneCount(), berserker.boneCount(),
                "у берсерка должен быть тот же скелет, что у игрока");
        assertEquals(player.clipNames(), berserker.clipNames(),
                "у берсерка тот же набор клипов, что у игрока");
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
    }

    private static Path model() {
        return model("berserker_trellis_animated.glb");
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
