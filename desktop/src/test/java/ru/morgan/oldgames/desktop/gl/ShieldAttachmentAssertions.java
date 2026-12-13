package ru.morgan.oldgames.desktop.gl;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.HashSet;
import java.util.Set;

import javax.imageio.ImageIO;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Общая проверка нового щита в обоих треллис-GLB: щит — вторая часть модели,
 * со своей текстурой 1024² и жёсткой привязкой всех вершин к одной кости
 * (кисти). Вершины щита не деформируются: в позе меняется только матрица кости.
 */
final class ShieldAttachmentAssertions {

    private ShieldAttachmentAssertions() {
    }

    static void assertRigidShield(SkinnedModelData data) throws Exception {
        assertEquals(2, data.meshes().size(), "в GLB должны быть тело и щит");
        // Rest-поза щита (T-поза) не должна сдвигать центр и рост гнома:
        // в нормировку SkinnedModelData идёт только тело.
        assertEquals(0f, data.centerX(), 0.02f,
                "щит не должен сдвигать центр модели по X");
        assertEquals(0f, data.centerZ(), 0.06f,
                "щит не должен сдвигать центр модели по Z");
        SkinnedModelData.MeshData shield = data.meshes().get(1);
        assertNotNull(shield.texture(), "у щита нет albedo-текстуры");
        BufferedImage albedo = ImageIO.read(
                new ByteArrayInputStream(shield.texture().encoded()));
        assertNotNull(albedo, "текстура щита не декодируется");
        assertEquals(1024, albedo.getWidth(), "у щита атлас 1024²");
        assertEquals(1024, albedo.getHeight(), "атлас щита должен быть квадратным");

        Set<Integer> bones = new HashSet<>();
        float[] weights = shield.weights();
        int[] boneIds = shield.boneIds();
        for (int vertex = 0; vertex < weights.length / 4; vertex++) {
            int offset = vertex * 4;
            int nonZero = 0;
            float sum = 0f;
            int bone = -1;
            for (int slot = 0; slot < 4; slot++) {
                if (weights[offset + slot] > 0f) {
                    nonZero++;
                    sum += weights[offset + slot];
                    bone = boneIds[offset + slot];
                }
            }
            assertEquals(1, nonZero, "вершина щита " + vertex
                    + " деформируется несколькими костями");
            assertEquals(1f, sum, 1e-4f,
                    "вес вершины щита " + vertex + " должен быть ровно 1");
            bones.add(bone);
        }
        assertEquals(1, bones.size(),
                "щит должен быть жёстко привязан к одной кости (кисти)");
    }
}

