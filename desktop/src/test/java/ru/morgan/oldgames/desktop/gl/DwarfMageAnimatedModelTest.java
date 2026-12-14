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
 * Дворф-маг из {@code assets/models/dwarf_mage_animated.glb}: меш из
 * {@code D:\BLENDER\dwarf-mage}, посаженный на тот же 34-костный скелет, что и
 * гномы-воины, со своими клипами трона.
 */
class DwarfMageAnimatedModelTest {

    private static final String[] CLIPS = {"throne idle", "grant left", "grant right"};

    @Test
    void loadsRigClipsAndAlbedo() throws Exception {
        SkinnedModelData data = SkinnedModelData.load(model());

        assertFalse(data.meshes().isEmpty(), "нет мешей со скелетом");
        assertEquals(34, data.boneCount(),
                "маг должен сидеть на 34-костном риге дворфа-воина");
        for (String clip : CLIPS) {
            assertTrue(data.clipNames().contains(clip), "нет клипа " + clip);
        }
        assertEquals(1.50f, data.height(), 0.02f,
                "рост модели по конвенции мира — 1,50 м");

        SkinnedModelData.MeshData mesh = data.meshes().get(0);
        assertNotNull(mesh.texture(), "у мага нет albedo-текстуры");
        BufferedImage albedo = ImageIO.read(
                new ByteArrayInputStream(mesh.texture().encoded()));
        assertNotNull(albedo, "встроенная текстура не декодируется");
        assertEquals(1024, albedo.getWidth(), "текстура мага должна быть 1024²");
        assertEquals(1024, albedo.getHeight(), "текстура должна быть квадратной");
    }

    @Test
    void skeletonMatchesTheWarrior() throws Exception {
        SkinnedModelData player = SkinnedModelData.load(
                model("player_trellis_animated.glb"));
        SkinnedModelData mage = SkinnedModelData.load(model());

        assertEquals(player.boneCount(), mage.boneCount(),
                "у мага должен быть тот же скелет, что у дворфа-воина");
        assertEquals(player.boneNames(), mage.boneNames(),
                "имена костей мага должны совпадать с ригом воина");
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
        assertEquals(3.0f, data.clip("throne idle").duration(), 0.05f,
                "клип трона — трёхсекундная петля");
        assertEquals(1.8f, data.clip("grant left").duration(), 0.05f,
                "клип вручения очка длится 1,8 с");
        assertEquals(1.8f, data.clip("grant right").duration(), 0.05f,
                "клип вручения очка длится 1,8 с");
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
