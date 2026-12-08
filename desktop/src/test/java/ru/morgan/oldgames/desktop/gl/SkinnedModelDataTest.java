package ru.morgan.oldgames.desktop.gl;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Assimp читает CC0-модель, находит скелет и клипы, а поза меняется со временем. */
class SkinnedModelDataTest {

    @Test
    void loadsSkeletonAndAnimationClips() throws Exception {
        SkinnedModelData data = SkinnedModelData.load(model());

        assertFalse(data.meshes().isEmpty(), "нет мешей со скелетом");
        assertTrue(data.boneCount() >= 20, "слишком мало костей: " + data.boneCount());
        assertTrue(data.height() > 1.5f && data.height() < 3.5f,
                "неожиданная высота модели: " + data.height());
        assertTrue(data.clipNames().contains("Idle"), "нет клипа Idle");
        assertTrue(data.clipNames().contains("Block_Hit"), "нет клипа Block_Hit");
        assertNotNull(data.clip("Idle"));
    }

    @Test
    void sideShuffleCombinesStanceAndSpreadsLegs() throws Exception {
        SkinnedModelData data = SkinnedModelData.load(model());
        SkinnedModelData.Clip shuffle = data.clip("Guard_Shuffle");
        assertNotNull(shuffle, "нет клипа бокового шаффла Guard_Shuffle");
        SkinnedModelData.Clip blocking = data.clip("Blocking");

        Integer arm = data.nodeIndex("upperarm.l");
        Integer leg = data.nodeIndex("upperleg.l");
        Integer knee = data.nodeIndex("lowerleg.l");
        assertNotNull(arm, "нет узла upperarm.l");
        assertNotNull(leg, "нет узла upperleg.l");
        assertNotNull(knee, "нет узла lowerleg.l");
        assertSame(blocking.channel(arm), shuffle.channel(arm),
                "верх тела в Guard_Shuffle должен быть из Blocking");
        assertNotSame(blocking.channel(leg), shuffle.channel(leg),
                "ноги в Guard_Shuffle должны быть пересобраны под шаффл");
        assertNotSame(blocking.channel(knee), shuffle.channel(knee),
                "колени в Guard_Shuffle должны подниматься на шаге");

        float[] together = new float[data.boneCount() * 16];
        float[] apart = new float[data.boneCount() * 16];
        data.evaluate(shuffle, 0d, together);
        data.evaluate(shuffle, shuffle.duration() * 0.5d, apart);
        assertFalse(Arrays.equals(together, apart), "ноги шаффла не двигаются");
        for (float value : together) {
            assertTrue(Float.isFinite(value), "в позе Guard_Shuffle есть NaN/Infinity");
        }
        for (float value : apart) {
            assertTrue(Float.isFinite(value), "в позе Guard_Shuffle есть NaN/Infinity");
        }
    }

    @Test
    void skinWeightsAreNormalized() throws Exception {
        SkinnedModelData data = SkinnedModelData.load(model());
        for (SkinnedModelData.MeshData mesh : data.meshes()) {
            for (int vertex = 0; vertex < mesh.weights().length / 4; vertex++) {
                int offset = vertex * 4;
                float sum = mesh.weights()[offset]
                        + mesh.weights()[offset + 1]
                        + mesh.weights()[offset + 2]
                        + mesh.weights()[offset + 3];
                assertTrue(Math.abs(sum - 1f) < 1e-4f,
                        "веса вершины " + vertex + " не нормированы: " + sum);
                for (int slot = 0; slot < 4; slot++) {
                    int bone = mesh.boneIds()[offset + slot];
                    assertTrue(bone >= 0 && bone < data.boneCount(),
                            "кость вне скелета: " + bone);
                }
            }
        }
    }

    @Test
    void idlePoseChangesOverTime() throws Exception {
        SkinnedModelData data = SkinnedModelData.load(model());
        float[] first = new float[data.boneCount() * 16];
        float[] second = new float[data.boneCount() * 16];
        data.evaluate(data.clip("Idle"), 0d, first);
        data.evaluate(data.clip("Idle"), 0.5d, second);

        for (float value : first) {
            assertTrue(Float.isFinite(value), "в матрицах костей есть NaN/Infinity");
        }
        boolean changed = false;
        for (int index = 0; index < first.length; index++) {
            if (Math.abs(first[index] - second[index]) > 1e-4f) {
                changed = true;
                break;
            }
        }
        assertTrue(changed, "поза Idle не меняется со временем");
    }

    @Test
    void headUvSamplesSkinFromPalette() throws Exception {
        SkinnedModelData data = SkinnedModelData.load(model());
        SkinnedModelData.MeshData head = null;
        for (SkinnedModelData.MeshData mesh : data.meshes()) {
            float maxU = 0f;
            float maxV = 0f;
            for (int vertex = 0; vertex < mesh.vertices().length / 8; vertex++) {
                maxU = Math.max(maxU, mesh.vertices()[vertex * 8 + 6]);
                maxV = Math.max(maxV, mesh.vertices()[vertex * 8 + 7]);
            }
            // Меш головы — единственный, чьи UV целиком лежат в левом верхнем
            // углу палитры (кожа, волосы); у тела, рук и ног диапазон шире.
            if (maxU < 0.35f && maxV < 0.25f) {
                head = mesh;
            }
        }
        assertNotNull(head, "в модели нет меша головы");
        assertNotNull(head.texture(), "у головы нет текстуры");
        BufferedImage palette = ImageIO.read(
                new ByteArrayInputStream(head.texture().encoded()));
        assertNotNull(palette, "встроенная текстура не декодируется");

        // Та же выборка, что делает GPU: glTF-UV приходят сверху, поэтому
        // v=0 — верхняя строка изображения (Textures.upload с flipY=false).
        long red = 0L;
        long green = 0L;
        long blue = 0L;
        int count = head.vertices().length / 8;
        for (int vertex = 0; vertex < count; vertex++) {
            float u = head.vertices()[vertex * 8 + 6];
            float v = head.vertices()[vertex * 8 + 7];
            int x = Math.min(palette.getWidth() - 1,
                    Math.max(0, (int) (u * palette.getWidth())));
            int y = Math.min(palette.getHeight() - 1,
                    Math.max(0, (int) (v * palette.getHeight())));
            int rgb = palette.getRGB(x, y);
            red += (rgb >> 16) & 0xFF;
            green += (rgb >> 8) & 0xFF;
            blue += rgb & 0xFF;
        }
        long averageRed = red / count;
        long averageGreen = green / count;
        long averageBlue = blue / count;
        assertTrue(averageRed > 180L,
                "голова выбирает из палитры не кожу, а серую половину: RGB "
                        + averageRed + "," + averageGreen + "," + averageBlue);
        assertTrue(averageRed - averageBlue > 40L,
                "кожа головы потеряла тон: RGB " + averageRed + ","
                        + averageGreen + "," + averageBlue);
    }

    private static Path model() {
        Path root = Path.of("").toAbsolutePath();
        while (root != null && !Files.exists(root.resolve("assets").resolve("manifest.json"))) {
            root = root.getParent();
        }
        assertNotNull(root, "не найден корень репозитория");
        return root.resolve("assets").resolve("models").resolve("gnome_guard.glb");
    }
}
