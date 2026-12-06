package ru.morgan.oldgames.desktop.gl;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Геометрия процедурного диска-щита: замкнутая, конечная, с единичными нормалями. */
class MeshesTest {

    @Test
    void discHasClosedFiniteGeometry() {
        int segments = 16;
        Meshes.Data data = Meshes.disc(segments);
        int vertexCount = (segments + 1) * 2 + 2;
        assertEquals(vertexCount * 6, data.vertices().length);
        assertEquals(segments * 12, data.indices().length);

        for (float value : data.vertices()) {
            assertTrue(Float.isFinite(value), "в диске есть NaN/Infinity");
        }
        for (int index : data.indices()) {
            assertTrue(index >= 0 && index < vertexCount, "индекс вне диска: " + index);
        }

        for (int vertex = 0; vertex < vertexCount; vertex++) {
            int offset = vertex * 6;
            float nx = data.vertices()[offset + 3];
            float ny = data.vertices()[offset + 4];
            float nz = data.vertices()[offset + 5];
            assertEquals(1f, Math.sqrt(nx * nx + ny * ny + nz * nz), 1e-5f,
                    "нормаль вершины " + vertex + " не единичная");
        }

        assertEquals(1f, data.vertices()[(vertexCount - 2) * 6], 1e-6f,
                "центр передней крышки должен быть на +X");
        assertEquals(-1f, data.vertices()[(vertexCount - 1) * 6], 1e-6f,
                "центр задней крышки должен быть на -X");
    }
}
