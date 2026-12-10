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
 * Анимированный гном-воин из {@code assets/models/dwarf_warrior_animated.glb}
 * читается тем же Assimp-конвейером, что и прежняя CC0-модель: 22 кости рига,
 * три клипа Понга и albedo-атлас для шейдера скиннинга.
 */
class DwarfWarriorAnimatedModelTest {

    @Test
    void loadsRigClipsAndAlbedo() throws Exception {
        SkinnedModelData data = SkinnedModelData.load(model());

        assertFalse(data.meshes().isEmpty(), "нет мешей со скелетом");
        // У рига 22 узла, но костью Assimp считает только узел с весами
        // вершин: корень иерархии может не попасть в список.
        assertTrue(data.boneCount() >= 20 && data.boneCount() <= 22,
                "неожиданное число костей: " + data.boneCount());
        for (String clip : new String[] {"Blocking", "Guard_Shuffle", "Block_Hit"}) {
            assertTrue(data.clipNames().contains(clip), "нет клипа " + clip);
        }
        assertEquals(1.50f, data.height(), 0.02f,
                "рост гнома по конвенции мира — 1,50 м");

        SkinnedModelData.MeshData mesh = data.meshes().get(0);
        assertNotNull(mesh.texture(), "у гнома нет albedo-атласа");
        BufferedImage albedo = ImageIO.read(
                new ByteArrayInputStream(mesh.texture().encoded()));
        assertNotNull(albedo, "встроенная текстура не декодируется");
        assertEquals(2048, albedo.getWidth(),
                "в поставке должен быть уменьшенный атлас 2048²");
    }

    @Test
    void clipsMoveTheSkeletonWithoutNaN() throws Exception {
        SkinnedModelData data = SkinnedModelData.load(model());
        for (String name : new String[] {"Blocking", "Guard_Shuffle", "Block_Hit"}) {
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
        Path root = Path.of("").toAbsolutePath();
        while (root != null && !Files.exists(root.resolve("assets").resolve("manifest.json"))) {
            root = root.getParent();
        }
        assertNotNull(root, "не найден корень репозитория");
        return root.resolve("assets").resolve("models")
                .resolve("dwarf_warrior_animated.glb");
    }
}
