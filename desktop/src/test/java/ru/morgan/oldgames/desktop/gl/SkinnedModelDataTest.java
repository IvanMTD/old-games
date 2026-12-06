package ru.morgan.oldgames.desktop.gl;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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

    private static Path model() {
        Path root = Path.of("").toAbsolutePath();
        while (root != null && !Files.exists(root.resolve("assets").resolve("manifest.json"))) {
            root = root.getParent();
        }
        assertNotNull(root, "не найден корень репозитория");
        return root.resolve("assets").resolve("models").resolve("gnome_guard.glb");
    }
}
