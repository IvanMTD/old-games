package ru.morgan.oldgames.desktop.gl;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Регресс на GPU-скиннинг: {@code glVertexAttribIPointer} требует целочисленный
 * {@code ivec4 aBoneIds}. С {@code vec4} поза не доходила до GPU, и модель
 * оставалась в bind pose; CPU-тест матриц это не ловил.
 */
class SkinningShaderTest {

    @Test
    void boneIdsAreIntegerAttributesInBothShaders() throws IOException {
        String source = Files.readString(projectRoot()
                .resolve(Path.of("desktop", "src", "main", "java", "ru", "morgan",
                        "oldgames", "desktop", "gl", "GlRenderer.java")));

        assertEquals(2, count(source, "in ivec4 aBoneIds"),
                "оба шейдера (основной и теневой) должны читать ivec4 aBoneIds");
        assertFalse(source.contains("in vec4 aBoneIds"),
                "vec4 aBoneIds несовместим с glVertexAttribIPointer");
        assertTrue(source.contains("VERTEX_3D"), "нет основного вершинного шейдера");
        assertTrue(source.contains("VERTEX_DEPTH"), "нет теневого вершинного шейдера");
    }

    private static int count(String text, String needle) {
        int count = 0;
        int from = 0;
        while ((from = text.indexOf(needle, from)) >= 0) {
            count++;
            from += needle.length();
        }
        return count;
    }

    private static Path projectRoot() {
        Path root = Path.of("").toAbsolutePath();
        while (root != null
                && !Files.exists(root.resolve("assets").resolve("manifest.json"))) {
            root = root.getParent();
        }
        assertTrue(root != null, "не найден корень репозитория");
        return root;
    }
}
