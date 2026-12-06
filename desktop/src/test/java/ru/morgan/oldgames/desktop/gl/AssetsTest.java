package ru.morgan.oldgames.desktop.gl;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Каталог assets находится независимо от рабочего каталога запуска. */
class AssetsTest {

    @Test
    void findsAssetsAboveWorkingDirectory(@TempDir Path temp) throws IOException {
        Path assets = createAssets(temp.resolve("game"));
        Path nested = Files.createDirectories(temp.resolve("game/desktop"));

        assertEquals(assets, Assets.findAssets(nested, null));
    }

    @Test
    void findsAssetsNearCodeWhenWorkingDirectoryIsForeign(@TempDir Path temp)
            throws IOException {
        Path assets = createAssets(temp.resolve("repo"));
        Path workingDir = Files.createDirectories(temp.resolve("elsewhere"));
        Path codeLocation = temp.resolve("repo/desktop/build/classes/java/main");

        assertEquals(assets, Assets.findAssets(workingDir, codeLocation));
    }

    @Test
    void systemPropertyOverridesSearch(@TempDir Path temp) throws IOException {
        Path assets = createAssets(temp.resolve("custom"));
        Path empty = Files.createDirectories(temp.resolve("empty"));
        System.setProperty("oldgames.assets", assets.toString());
        try {
            assertEquals(assets, Assets.findAssets(empty, null));
        } finally {
            System.clearProperty("oldgames.assets");
        }
    }

    @Test
    void returnsNullWhenNoAssetsExist(@TempDir Path temp) throws IOException {
        Path empty = Files.createDirectories(temp.resolve("empty"));

        assertNull(Assets.findAssets(empty, empty.resolve("classes")));
    }

    private static Path createAssets(Path root) throws IOException {
        Path assets = Files.createDirectories(root.resolve("assets"));
        Files.createDirectories(assets.resolve("models"));
        Files.writeString(assets.resolve("manifest.json"), "{}");
        return assets;
    }
}
