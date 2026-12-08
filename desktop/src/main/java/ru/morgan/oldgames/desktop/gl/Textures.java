package ru.morgan.oldgames.desktop.gl;

import java.awt.BasicStroke;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.awt.RenderingHints;
import java.io.InputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.EnumMap;
import java.util.Map;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;

import ru.morgan.oldgames.core.render.Material;

/**
 * Материалы зала. Сначала пробуем бесплатные PBR-наборы из {@code assets/textures}
 * (albedo, normal, roughness, height); если файла нет — рисуем процедурную
 * текстуру Java2D, как в M1. Отдельно загружается CC0 HDRI
 * {@code assets/env/*.hdr} для заполняющего света и отражений.
 *
 * <p>Все внешние текстуры — CC0 (Poly Haven), см. {@code assets/ATTRIBUTION.md}.
 * Нормал- и height-карты участвуют в параллаксе и пофрагментном освещении.</p>
 */
final class Textures implements AutoCloseable {

    private static final int MATERIAL_SIZE = 256;
    /**
     * Маска облупившейся штукатурки: 512² достаточно, чтобы сколы были
     * неровными, но тайл не занимал лишнюю видеопамять.
     */
    private static final int DAMAGE_SIZE = 512;
    /** Крутизна фаски на кромке скола: чем больше, тем заметнее тень облома. */
    private static final double DAMAGE_EDGE_SLOPE = 6d;
    private static final int FLAME_WIDTH = 128;
    private static final int FLAME_HEIGHT = 192;
    private static final int GLOW_SIZE = 128;
    private static final int EMBLEM_SIZE = 256;
    private static final double TAU = Math.PI * 2d;

    /**
     * Набор карт одного материала; {@code pbr=false} — процедурный фолбэк.
     * {@code ao} — карта окружающего затенения (0, если её нет).
     */
    private record Maps(int albedo, int normal, int roughness, int height, int ao,
                        boolean pbr) {
    }

    private final Map<Material, Maps> materials = new EnumMap<>(Material.class);
    private final int white;
    private final int damage;
    private final int flame;
    private final int glow;
    private final int emblem;
    private final int envMap;
    private final int envMipCount;

    Textures() {
        white = upload(solid(0xFFFFFFFF), false, false);
        int flatNormal = upload(solid(0xFF8080FF), false, false);
        int black = upload(solid(0xFF000000), false, false);
        int whiteData = upload(solid(0xFFFFFFFF), false, false);

        materials.put(Material.STONE, loadMaterial("stone", stone(8, 4, 0.55),
                flatNormal, black, whiteData));
        materials.put(Material.STONE_DARK, loadMaterial("stone", stone(6, 3, 0.42),
                flatNormal, black, whiteData));
        materials.put(Material.FLOOR, loadMaterial("floor", floorSlabs(),
                flatNormal, black, whiteData));
        // Штукатурка — отдельный PBR-набор; кирпич под ней берётся из stone и
        // смешивается по процедурной маске облупившейся поверхности.
        materials.put(Material.PLASTER, loadMaterial("plaster", plaster(),
                flatNormal, black, whiteData));
        materials.put(Material.WOOD, loadMaterial("wood", wood(0.60, 0.10),
                flatNormal, black, whiteData));
        materials.put(Material.WOOD_DARK, loadMaterial("wood", wood(0.44, 0.07),
                flatNormal, black, whiteData));
        materials.put(Material.METAL, loadMaterial("metal", metal(0.56, false),
                flatNormal, black, whiteData));
        materials.put(Material.GOLD, loadMaterial("metal", metal(0.72, true),
                flatNormal, black, whiteData));
        // Ткань пока процедурная: в CC0-наборах нет подходящего полотна с
        // displacement-картой, а параллакс на тонкой ткани не читается.
        materials.put(Material.CLOTH, new Maps(upload(cloth(), true, true),
                flatNormal, whiteData, black, 0, false));
        materials.put(Material.NONE, new Maps(white, flatNormal, whiteData, black, 0, false));

        damage = upload(damageMask(), true, false);
        flame = upload(flameImage(), false, false);
        glow = upload(glowImage(), false, false);
        emblem = upload(emblemImage(), false, false);

        Env env = loadEnvironment(Assets.resolve("env", "castle_zavelstein_cellar_1k.hdr"));
        envMap = env.id();
        envMipCount = env.mipCount();
    }

    int id(Material material) {
        return maps(material).albedo();
    }

    /** Белая 1×1 текстура для мешей без material-карты. */
    int white() {
        return white;
    }

    int normal(Material material) {
        return maps(material).normal();
    }

    int roughness(Material material) {
        return maps(material).roughness();
    }

    int height(Material material) {
        return maps(material).height();
    }

    /** Карта окружающего затенения; белая заглушка, если карты нет. */
    int ao(Material material) {
        int id = maps(material).ao();
        return id != 0 ? id : white;
    }

    /** Кирпич под штукатуркой: та же кладка, что у {@link Material#STONE}. */
    int brickAlbedo() {
        return id(Material.STONE);
    }

    int brickNormal() {
        return normal(Material.STONE);
    }

    int brickRoughness() {
        return roughness(Material.STONE);
    }

    int brickHeight() {
        return height(Material.STONE);
    }

    /** Процедурная маска: где штукатурка, а где обнажившийся кирпич. */
    int damage() {
        return damage;
    }

    boolean hasPbr(Material material) {
        return maps(material).pbr();
    }

    int envMap() {
        return envMap;
    }

    int envMipCount() {
        return envMipCount;
    }

    int flame() {
        return flame;
    }

    int glow() {
        return glow;
    }

    int emblem() {
        return emblem;
    }

    private Maps maps(Material material) {
        return materials.getOrDefault(material, materials.get(Material.NONE));
    }

    @Override
    public void close() {
        java.util.Set<Integer> ids = new java.util.LinkedHashSet<>();
        for (Maps maps : materials.values()) {
            ids.add(maps.albedo());
            ids.add(maps.normal());
            ids.add(maps.roughness());
            ids.add(maps.height());
            if (maps.ao() != 0) {
                ids.add(maps.ao());
            }
        }
        ids.add(white);
        ids.add(damage);
        ids.add(flame);
        ids.add(glow);
        ids.add(emblem);
        if (envMap != 0) {
            ids.add(envMap);
        }
        for (int id : ids) {
            GL11.glDeleteTextures(id);
        }
    }

    // --- Загрузка внешних карт ---

    private static Maps loadMaterial(String folder, BufferedImage fallback,
                                    int flatNormal, int blackHeight, int whiteRough) {
        BufferedImage albedo = read(Assets.resolve("textures", folder, "albedo.jpg"));
        if (albedo == null) {
            return new Maps(upload(fallback, true, true), flatNormal, whiteRough, blackHeight,
                    0, false);
        }
        BufferedImage normal = read(Assets.resolve("textures", folder, "normal.jpg"));
        BufferedImage roughness = read(Assets.resolve("textures", folder, "roughness.jpg"));
        BufferedImage height = read(Assets.resolve("textures", folder, "height.jpg"));
        BufferedImage ao = read(Assets.resolve("textures", folder, "ao.jpg"));
        return new Maps(upload(albedo, true, true),
                normal == null ? flatNormal : upload(normal, true, false),
                roughness == null ? whiteRough : upload(roughness, true, false),
                height == null ? blackHeight : upload(height, true, false),
                ao == null ? 0 : upload(ao, true, false),
                true);
    }

    private static BufferedImage read(Path path) {
        if (!Files.isRegularFile(path)) {
            return null;
        }
        try (InputStream in = Files.newInputStream(path)) {
            return javax.imageio.ImageIO.read(in);
        } catch (IOException ex) {
            return null;
        }
    }

    private record Env(int id, int mipCount) {
    }

    private static Env loadEnvironment(Path path) {
        if (!Files.isRegularFile(path)) {
            return new Env(0, 0);
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer width = stack.mallocInt(1);
            IntBuffer height = stack.mallocInt(1);
            IntBuffer channels = stack.mallocInt(1);
            FloatBuffer pixels = STBImage.stbi_loadf(path.toString(), width, height,
                    channels, 3);
            if (pixels == null) {
                return new Env(0, 0);
            }
            int w = width.get(0);
            int h = height.get(0);
            int id = GL11.glGenTextures();
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, id);
            GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 1);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGB16F, w, h, 0,
                    GL11.GL_RGB, GL11.GL_FLOAT, pixels);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER,
                    GL11.GL_LINEAR_MIPMAP_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER,
                    GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T,
                    GL12.GL_CLAMP_TO_EDGE);
            GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
            STBImage.stbi_image_free(pixels);
            int mips = 1;
            while ((1 << mips) < Math.max(w, h)) {
                mips++;
            }
            return new Env(id, mips);
        }
    }

    // --- Процедурные фолбэки ---

    private static BufferedImage solid(int argb) {
        BufferedImage image = new BufferedImage(4, 4, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 4; y++) {
            for (int x = 0; x < 4; x++) {
                image.setRGB(x, y, argb);
            }
        }
        return image;
    }

    @FunctionalInterface
    private interface PixelShader {
        int color(double u, double v);
    }

    private static BufferedImage generate(int size, PixelShader shader) {
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < size; y++) {
            double v = (y + 0.5d) / size;
            for (int x = 0; x < size; x++) {
                double u = (x + 0.5d) / size;
                image.setRGB(x, y, shader.color(u, v));
            }
        }
        return image;
    }

    private static BufferedImage stone(int rows, int columns, double base) {
        return generate(MATERIAL_SIZE, (u, v) -> {
            int row = (int) Math.floor(v * rows);
            double offset = row % 2 == 0 ? 0d : 0.5d;
            double localU = (u * columns + offset) % 1d;
            double localV = (v * rows) % 1d;
            double noise = noise(u, v);
            double brick = base + 0.16d * noise + 0.05d * Math.sin(TAU * (u * columns + offset) * 0.5d);
            brick += (hash(row, (int) Math.floor(u * columns + offset)) - 0.5d) * 0.09d;
            double mortar = 0.28d + 0.05d * noise;
            double mask = smooth(0.012d, 0.03d, localU)
                    * smooth(0.025d, 0.05d, localV)
                    * smooth(0.012d, 0.03d, 1d - localU)
                    * smooth(0.025d, 0.05d, 1d - localV);
            double value = mix(mortar, brick, mask);
            if (localV < 0.10d) {
                value += 0.05d * mask;
            }
            if (localU < 0.05d) {
                value += 0.03d * mask;
            }
            return gray(value);
        });
    }

    private static BufferedImage floorSlabs() {
        return generate(MATERIAL_SIZE, (u, v) -> {
            int row = (int) Math.floor(v * 4d);
            double offset = row % 2 == 0 ? 0d : 0.5d;
            double localU = (u * 2d + offset) % 1d;
            double localV = (v * 4d) % 1d;
            double noise = noise(u, v);
            double slab = 0.48d + 0.18d * noise;
            slab += (hash(row, (int) Math.floor(u * 2d + offset)) - 0.5d) * 0.10d;
            double crack = Math.abs(noise(u * 3d, v * 2d) - 0.5d);
            if (crack < 0.012d) {
                slab -= 0.12d;
            }
            double seam = smooth(0.008d, 0.025d, localU)
                    * smooth(0.008d, 0.025d, localV)
                    * smooth(0.008d, 0.025d, 1d - localU)
                    * smooth(0.008d, 0.025d, 1d - localV);
            double value = mix(0.24d + 0.05d * noise, slab, seam);
            return gray(value);
        });
    }

    private static BufferedImage plaster() {
        return generate(MATERIAL_SIZE, (u, v) -> {
            double n = noise(u, v);
            double n2 = noise(u * 2d + 0.31d, v * 2d + 0.17d);
            double value = 0.52d + 0.12d * n + 0.04d * Math.sin(TAU * u * 5d + TAU * v * 2d);
            if (Math.abs(n2 - 0.5d) < 0.008d) {
                value -= 0.10d;
            }
            return gray(value);
        });
    }

    /**
     * Маска облупившейся штукатурки: тайловое поле из трёх масштабов шума.
     * Значение выше порога — штукатурка цела, ниже — обнажившийся кирпич.
     * Карта генерируется, а не рисуется художником: так она бесшовно
     * повторяется и не требует отдельной лицензии.
     */
    static BufferedImage damageMask() {
        int size = DAMAGE_SIZE;
        double[][] field = new double[size][size];
        for (int y = 0; y < size; y++) {
            double v = (y + 0.5d) / size;
            for (int x = 0; x < size; x++) {
                field[y][x] = damageFieldAt((x + 0.5d) / size, v);
            }
        }
        // R — поле штукатурки, G/B — касательная норма кромки скола. Нормаль
        // считается здесь, а не в шейдере: иначе на каждый фрагмент уходило
        // бы ещё четыре выборки текстуры ради тонкой фаски облома.
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                double left = field[y][Math.floorMod(x - 1, size)];
                double right = field[y][Math.floorMod(x + 1, size)];
                double up = field[Math.floorMod(y - 1, size)][x];
                double down = field[Math.floorMod(y + 1, size)][x];
                double nx = -(right - left) * 0.5d * DAMAGE_EDGE_SLOPE;
                double ny = -(down - up) * 0.5d * DAMAGE_EDGE_SLOPE;
                double length = Math.sqrt(nx * nx + ny * ny + 1d);
                int r = channel(field[y][x]);
                int g = channel(0.5d + 0.5d * nx / length);
                int b = channel(0.5d + 0.5d * ny / length);
                image.setRGB(x, y, 0xFF000000 | (r << 16) | (g << 8) | b);
            }
        }
        return image;
    }

    private static double damageFieldAt(double u, double v) {
        double coarse = fbm(u, v, 4, 5, 11);
        double mid = fbm(u, v, 11, 4, 23);
        double fine = fbm(u, v, 31, 3, 37);
        double field = 0.50d * coarse + 0.32d * mid + 0.18d * fine;
        // Расширяем контраст: без этого облачная середина даёт вялые сколы.
        return 0.5d + (field - 0.5d) * 1.55d;
    }

    private static double fbm(double u, double v, int baseCells, int octaves, int seed) {
        double sum = 0d;
        double amplitude = 0.5d;
        double total = 0d;
        int cells = baseCells;
        for (int octave = 0; octave < octaves; octave++) {
            sum += amplitude * tileNoise(u, v, cells, seed + octave * 101);
            total += amplitude;
            amplitude *= 0.5d;
            cells *= 2;
        }
        return sum / total;
    }

    /** Периодический value-noise: решётка замыкается по обеим осям. */
    private static double tileNoise(double u, double v, int cells, int seed) {
        double x = u * cells;
        double y = v * cells;
        int x0 = (int) Math.floor(x);
        int y0 = (int) Math.floor(y);
        double fx = fade(x - x0);
        double fy = fade(y - y0);
        int x1 = Math.floorMod(x0 + 1, cells);
        int y1 = Math.floorMod(y0 + 1, cells);
        x0 = Math.floorMod(x0, cells);
        y0 = Math.floorMod(y0, cells);
        double n00 = latticeHash(x0, y0, seed);
        double n10 = latticeHash(x1, y0, seed);
        double n01 = latticeHash(x0, y1, seed);
        double n11 = latticeHash(x1, y1, seed);
        return (n00 + (n10 - n00) * fx) * (1d - fy)
                + (n01 + (n11 - n01) * fx) * fy;
    }

    private static double latticeHash(int a, int b, int seed) {
        double value = Math.sin(a * 127.1d + b * 311.7d + seed * 74.7d) * 43758.5453d;
        return value - Math.floor(value);
    }

    private static double fade(double t) {
        return t * t * (3d - 2d * t);
    }

    private static BufferedImage wood(double base, double grainStrength) {
        return generate(MATERIAL_SIZE, (u, v) -> {
            double plank = 0.33d;
            int index = (int) Math.floor(u / plank);
            double localU = (u / plank) % 1d;
            double seam = smooth(0.006d, 0.022d, localU)
                    * smooth(0.006d, 0.022d, 1d - localU);
            double grain = Math.sin(TAU * (v * 9d + u * 1.2d)
                    + 0.5d * noise(u, v) * TAU
                    + 0.5d * Math.sin(TAU * v * 2.2d + index));
            double value = base + grainStrength * grain + 0.06d * noise(u, v);
            value += (hash(index, 3) - 0.5d) * 0.035d;
            double knotU = (u * 3d) % 1d - 0.5d;
            double knotV = (v * 3d) % 1d - 0.5d;
            double knot = Math.exp(-(knotU * knotU + knotV * knotV) * 40d);
            value += knot * 0.06d;
            value *= mix(0.78d, 1.0d, seam);
            return gray(value);
        });
    }

    private static BufferedImage metal(double base, boolean gold) {
        return generate(MATERIAL_SIZE, (u, v) -> {
            double brushed = Math.sin(TAU * (v * 60d + u * 3d)) * 0.025d;
            double value = base + brushed + 0.05d * noise(u, v);
            if (!gold) {
                double rivetU = Math.abs(((u * 4d) % 1d) - 0.5d);
                double rivetV = Math.abs(((v * 4d) % 1d) - 0.5d);
                double rivet = Math.exp(-(rivetU * rivetU + rivetV * rivetV) * 220d);
                value += rivet * 0.18d;
            } else {
                value += 0.05d * Math.sin(TAU * u * 8d + TAU * v * 3d);
            }
            return gray(value);
        });
    }

    private static BufferedImage cloth() {
        return generate(MATERIAL_SIZE, (u, v) -> {
            double weave = 0.05d * (Math.sin(TAU * u * 90d) + Math.sin(TAU * v * 90d));
            double folds = 0.05d * Math.sin(TAU * u * 6d + TAU * v * 2d);
            double value = 0.55d + weave + folds + 0.06d * noise(u, v);
            return gray(value);
        });
    }

    private static BufferedImage flameImage() {
        BufferedImage image = new BufferedImage(FLAME_WIDTH, FLAME_HEIGHT,
                BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < FLAME_HEIGHT; y++) {
            double v = (y + 0.5d) / FLAME_HEIGHT;
            double fromBottom = 1d - v;
            for (int x = 0; x < FLAME_WIDTH; x++) {
                double u = (x + 0.5d) / FLAME_WIDTH;
                double nx = (u - 0.5d) * 2d;
                double width = 0.20d + 0.66d * Math.pow(fromBottom, 0.75d);
                double center = 0.05d * Math.sin(fromBottom * 9d + 1.3d)
                        + 0.03d * Math.sin(fromBottom * 17d + 4.2d);
                double dx = (nx - center) / width;
                double body = Math.exp(-dx * dx * 2.4d - fromBottom * 1.1d);
                double tongue = Math.exp(-Math.pow((nx - 0.12d * Math.sin(fromBottom * 7d))
                        / (width * 0.45d), 2d) * 5d) * Math.pow(fromBottom, 1.4d);
                double alpha = clamp01(body * 1.15d + tongue * 0.55d);
                double core = Math.exp(-dx * dx * 7d - fromBottom * 2.6d);
                double red = 1.0d;
                double green = 0.22d + 0.62d * core + 0.18d * body;
                double blue = 0.04d + 0.58d * core * core;
                int a = (int) Math.round(alpha * 235d);
                image.setRGB(x, y, (a << 24)
                        | ((int) Math.round(clamp01(red) * 255d) << 16)
                        | ((int) Math.round(clamp01(green) * 255d) << 8)
                        | (int) Math.round(clamp01(blue) * 255d));
            }
        }
        return image;
    }

    private static BufferedImage glowImage() {
        BufferedImage image = new BufferedImage(GLOW_SIZE, GLOW_SIZE,
                BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < GLOW_SIZE; y++) {
            double v = (y + 0.5d) / GLOW_SIZE - 0.5d;
            for (int x = 0; x < GLOW_SIZE; x++) {
                double u = (x + 0.5d) / GLOW_SIZE - 0.5d;
                double distance = Math.sqrt(u * u + v * v) * 2d;
                double alpha = Math.exp(-distance * distance * 4.5d);
                alpha *= clamp01((1d - distance) * 8d);
                int a = (int) Math.round(alpha * 255d);
                image.setRGB(x, y, (a << 24) | 0x00FFFFFF);
            }
        }
        return image;
    }

    /**
     * Золотая эмблема «серп и молот» с прозрачным фоном: белая фигура, цвет ей
     * задаёт тонирование спрайта. Дуга и рукояти рисуются Java2D с
     * антиалиасингом, поэтому на дальней стене они не рассыпаются в ступеньки.
     */
    private static BufferedImage emblemImage() {
        BufferedImage image = new BufferedImage(EMBLEM_SIZE, EMBLEM_SIZE,
                BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(java.awt.Color.WHITE);

        double cx = 118d;
        double cy = 126d;
        double outer = 92d;
        double inner = 70d;
        Path2D.Double blade = new Path2D.Double();
        appendArc(blade, cx, cy, outer, 205d, 15d, true);
        appendArc(blade, cx, cy, inner, 15d, 205d, false);
        blade.closePath();
        g.fill(blade);

        g.setStroke(new BasicStroke(18f, BasicStroke.CAP_ROUND,
                BasicStroke.JOIN_ROUND));
        double startX = cx + Math.cos(Math.toRadians(205d)) * outer;
        double startY = cy - Math.sin(Math.toRadians(205d)) * outer;
        g.draw(new Line2D.Double(startX, startY,
                cx - 86d, cy + 82d));

        g.setStroke(new BasicStroke(20f, BasicStroke.CAP_ROUND,
                BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(cx - 74d, cy + 84d,
                cx + 62d, cy - 58d));
        g.fill(rotatedRect(cx + 86d, cy - 80d, 42d, 15d, 45d));
        g.dispose();
        return image;
    }

    private static void appendArc(Path2D path, double cx, double cy,
                                  double radius, double fromDegrees,
                                  double toDegrees, boolean move) {
        int steps = 40;
        for (int step = 0; step <= steps; step++) {
            double t = step / (double) steps;
            double angle = Math.toRadians(
                    fromDegrees + (toDegrees - fromDegrees) * t);
            double x = cx + Math.cos(angle) * radius;
            double y = cy - Math.sin(angle) * radius;
            if (step == 0 && move) {
                path.moveTo(x, y);
            } else {
                path.lineTo(x, y);
            }
        }
    }

    private static Path2D rotatedRect(double cx, double cy, double halfLength,
                                      double halfThickness, double degrees) {
        double angle = Math.toRadians(degrees);
        double dx = Math.cos(angle) * halfLength;
        double dy = Math.sin(angle) * halfLength;
        double px = -Math.sin(angle) * halfThickness;
        double py = Math.cos(angle) * halfThickness;
        Path2D path = new Path2D.Double();
        path.moveTo(cx - dx - px, cy - dy - py);
        path.lineTo(cx + dx - px, cy + dy - py);
        path.lineTo(cx + dx + px, cy + dy + py);
        path.lineTo(cx - dx + px, cy - dy + py);
        path.closePath();
        return path;
    }

    static int upload(BufferedImage image, boolean repeat, boolean srgb) {
        return upload(image, repeat, srgb, true);
    }

    /**
     * @param flipY переворачивать строки: {@code true} — стандартные UV OpenGL
     *              (v=0 внизу), {@code false} — UV glTF (v=0 сверху), как их
     *              отдаёт Assimp для встроенных текстур.
     */
    static int upload(BufferedImage image, boolean repeat, boolean srgb, boolean flipY) {
        int width = image.getWidth();
        int height = image.getHeight();
        int[] pixels = image.getRGB(0, 0, width, height, null, 0, width);
        ByteBuffer buffer = BufferUtils.createByteBuffer(width * height * 4);
        for (int row = 0; row < height; row++) {
            int y = flipY ? height - 1 - row : row;
            for (int x = 0; x < width; x++) {
                int argb = pixels[y * width + x];
                buffer.put((byte) (argb >> 16));
                buffer.put((byte) (argb >> 8));
                buffer.put((byte) argb);
                buffer.put((byte) (argb >> 24));
            }
        }
        buffer.flip();
        int texture = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 1);
        int internal = srgb ? GL30.GL_SRGB8_ALPHA8 : GL11.GL_RGBA8;
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, internal, width, height, 0,
                GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buffer);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER,
                GL11.GL_LINEAR_MIPMAP_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER,
                GL11.GL_LINEAR);
        int wrap = repeat ? GL11.GL_REPEAT : GL12.GL_CLAMP_TO_EDGE;
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, wrap);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, wrap);
        GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
        return texture;
    }

    private static int gray(double value) {
        int channel = channel(value);
        return 0xFF000000 | (channel << 16) | (channel << 8) | channel;
    }

    private static int channel(double value) {
        return (int) Math.round(clamp01(value) * 255d);
    }

    private static double noise(double u, double v) {
        double n = Math.sin(TAU * u * 3d + 1.7d) * Math.sin(TAU * v * 5d + 0.4d)
                + 0.55d * Math.sin(TAU * u * 7d + 4.1d) * Math.sin(TAU * v * 11d + 2.2d)
                + 0.30d * Math.sin(TAU * u * 13d + 0.7d) * Math.sin(TAU * v * 17d + 5.1d)
                + 0.16d * Math.sin(TAU * u * 29d + 2.9d) * Math.sin(TAU * v * 23d + 1.1d);
        return clamp01(0.5d + n * 0.30d);
    }

    private static double hash(int a, int b) {
        double value = Math.sin(a * 127.1d + b * 311.7d) * 43758.5453d;
        return value - Math.floor(value);
    }

    private static double smooth(double edge0, double edge1, double x) {
        double t = clamp01((x - edge0) / (edge1 - edge0));
        return t * t * (3d - 2d * t);
    }

    private static double mix(double a, double b, double t) {
        return a + (b - a) * t;
    }

    private static double clamp01(double value) {
        return Math.max(0d, Math.min(1d, value));
    }
}
