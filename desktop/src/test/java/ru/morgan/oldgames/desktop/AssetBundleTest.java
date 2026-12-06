package ru.morgan.oldgames.desktop;

import java.io.DataInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Проверяет, что CC0-ассеты из {@code assets/manifest.json} лежат в поставке. */
class AssetBundleTest {

    private static final Pattern PATH = Pattern.compile("\"path\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern TEXTURE = Pattern.compile("\"texture\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern LICENSE = Pattern.compile("\"license\"\\s*:\\s*\"([^\"]+)\"");

    @Test
    void manifestReferencesExistingFiles() throws IOException {
        Path root = repositoryRoot();
        Path assets = root.resolve("assets");
        String manifest = Files.readString(assets.resolve("manifest.json"));

        List<String> paths = new ArrayList<>();
        Matcher pathMatcher = PATH.matcher(manifest);
        while (pathMatcher.find()) {
            paths.add(pathMatcher.group(1));
        }
        Matcher textureMatcher = TEXTURE.matcher(manifest);
        while (textureMatcher.find()) {
            paths.add(textureMatcher.group(1));
        }

        assertFalse(paths.isEmpty(), "в манифесте нет ассетов");
        for (String relative : paths) {
            Path target = assets.resolve(relative);
            assertTrue(Files.isDirectory(target) || Files.isRegularFile(target),
                    "нет ассета: " + target);
        }

        Matcher licenseMatcher = LICENSE.matcher(manifest);
        int licenses = 0;
        while (licenseMatcher.find()) {
            licenses++;
            assertEquals("CC0-1.0", licenseMatcher.group(1));
        }
        assertTrue(licenses > 0, "в манифесте нет лицензий");
    }

    @Test
    void modelsUseOwnMeshFormat() throws IOException {
        Path root = repositoryRoot();
        try (var stream = Files.list(root.resolve("assets").resolve("models"))) {
            for (Path mesh : stream.filter(path -> path.toString().endsWith(".mesh")).toList()) {
                try (DataInputStream in = new DataInputStream(
                        Files.newInputStream(mesh))) {
                    byte[] magic = new byte[4];
                    in.readFully(magic);
                    assertEquals("MESH", new String(magic,
                            java.nio.charset.StandardCharsets.US_ASCII));
                    assertEquals(1, Integer.reverseBytes(in.readInt()));
                    int vertices = Integer.reverseBytes(in.readInt());
                    int indices = Integer.reverseBytes(in.readInt());
                    assertTrue(vertices > 0, "пустая модель: " + mesh);
                    assertTrue(indices > 0 && indices % 3 == 0, "битые индексы: " + mesh);
                }
            }
        }
    }

    private static Path repositoryRoot() {
        Path root = Path.of("").toAbsolutePath();
        while (root != null && !Files.exists(root.resolve("assets").resolve("manifest.json"))) {
            root = root.getParent();
        }
        assertNotNull(root, "не найден корень репозитория с assets/manifest.json");
        return root;
    }
}
