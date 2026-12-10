package ru.morgan.oldgames.desktop.gl;

import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Логотип на знамени — картинка {@code assets/branding/logo.png}, которую передал
 * оператор, а не процедурная эмблема. Тест ловит две регрессии: подмену файла
 * и возврат к белому силуэту «серп и молот» — у него прозрачный угол и одна
 * заливка вместо полноцветной картинки.
 */
class BannerLogoTextureTest {

    @Test
    void bannerLogoIsTheProvidedBrandImage() throws IOException {
        BufferedImage expected = readAssetsLogo();
        BufferedImage actual = Textures.bannerLogoImage();

        assertNotNull(actual, "логотип знамени должен читаться из assets/branding/logo.png");
        assertEquals(expected.getWidth(), actual.getWidth());
        assertEquals(expected.getHeight(), actual.getHeight());
        for (int y = 0; y < expected.getHeight(); y++) {
            for (int x = 0; x < expected.getWidth(); x++) {
                assertEquals(expected.getRGB(x, y), actual.getRGB(x, y),
                        "пиксель (" + x + ", " + y + ") не совпал с logo.png");
            }
        }
    }

    @Test
    void bannerLogoIsOpaqueFullColourCard() {
        BufferedImage logo = Textures.bannerLogoImage();

        assertNotNull(logo);
        assertEquals(255, logo.getRGB(0, 0) >>> 24,
                "угол логотипа — непрозрачный пергамент, а не прозрачный фон знака");
        assertTrue(colours(logo) > 1000,
                "логотип полноцветный, а не белая заливка под тонирование");
        assertTrue(Math.abs(logo.getWidth() - logo.getHeight()) <= 10,
                "логотип почти квадратный: билборд знамени его не растягивает");
    }

    private static BufferedImage readAssetsLogo() throws IOException {
        Path path = repositoryRoot().resolve("assets").resolve("branding").resolve("logo.png");
        try (InputStream in = Files.newInputStream(path)) {
            return javax.imageio.ImageIO.read(in);
        }
    }

    private static int colours(BufferedImage image) {
        Set<Integer> colours = new HashSet<>();
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                colours.add(image.getRGB(x, y));
            }
        }
        return colours.size();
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
