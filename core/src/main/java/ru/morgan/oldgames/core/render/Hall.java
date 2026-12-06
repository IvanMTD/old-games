package ru.morgan.oldgames.core.render;

import org.joml.Vector3f;

/**
 * Средневековый зал — общий фон меню и арен игр. Процедурная геометрия вместо
 * glTF-ассетов: в M1 нет паков моделей, зато есть честная 3D-сцена, свет и туман.
 *
 * <p>Стиль — тёплый каменный зал: факелы с живым пламенем, деревянный стол,
 * знамёна и ночные окна. Текстуры и тени рисует платформа по подсказке
 * {@link Material}; ядро задаёт только форму и палитру.</p>
 */
public final class Hall {

    private static final Vector3f TORCH_COLOR = new Vector3f(1.0f, 0.48f, 0.14f);
    private static final float TORCH_Y = 3.2f;
    private static final float[][] TORCH_POSITIONS = {
            {-12.5f, TORCH_Y, -8.5f},
            {12.5f, TORCH_Y, -8.5f},
            {-12.5f, TORCH_Y, 8.5f},
            {12.5f, TORCH_Y, 8.5f}
    };
    private static final float[][] COLUMN_POSITIONS = {
            {-14f, -10.5f},
            {14f, -10.5f},
            {-14f, 10.5f},
            {14f, 10.5f}
    };

    private final Camera camera = new Camera();
    private final Lighting lighting = new Lighting();
    private final Lighting.PointLight[] torches = new Lighting.PointLight[4];

    public Hall() {
        for (int i = 0; i < TORCH_POSITIONS.length; i++) {
            torches[i] = new Lighting.PointLight(
                    new Vector3f(TORCH_POSITIONS[i][0], TORCH_POSITIONS[i][1],
                            TORCH_POSITIONS[i][2]),
                    new Vector3f(TORCH_COLOR), 18f);
            lighting.setPointLight(i, torches[i]);
        }
        lighting.fogDensity(0.007f);
    }

    public Camera camera() {
        return camera;
    }

    public Lighting lighting() {
        return lighting;
    }

    /** Камера Понга: сверху и чуть с фронта, чтобы читались обе ракетки. */
    public void setupPongCamera() {
        camera.set(0f, 8.8f, 16.0f, 0f, 0f, 0f).fov(50f).clip(0.1f, 120f);
    }

    /** Камера меню: медленное покачивание вокруг стола. */
    public void setupMenuCamera(double timeSeconds) {
        float sway = (float) Math.sin(timeSeconds * 0.22d);
        float lift = (float) Math.cos(timeSeconds * 0.17d);
        camera.set(sway * 2.6f, 8.4f + lift * 0.25f, 17.2f,
                0f, -0.1f, 0f).fov(52f).clip(0.1f, 120f);
    }

    /**
     * Рисует зал. {@code timeSeconds} управляет мерцанием факелов и искрами.
     */
    public void draw(Renderer renderer, double timeSeconds) {
        renderer.setCamera(camera);
        updateTorchFlicker(timeSeconds);
        renderer.setLighting(lighting);

        drawArchitecture(renderer);
        drawColumns(renderer);
        drawTorches(renderer);
        drawTable(renderer);
        drawThrone(renderer);
        drawAtmosphere(renderer, timeSeconds);
    }

    private void drawArchitecture(Renderer renderer) {
        // Пол, ковёр, стены и потолок не отбрасывают тень: иначе зал целиком
        // оказывается в собственной тени.
        renderer.drawBox(0f, -2.2f, 0f, 25f, 0.5f, 22.5f,
                0.44f, 0.41f, 0.37f, 0f, Material.FLOOR, false);
        renderer.drawBox(0f, -1.665f, 0f, 13.5f, 0.012f, 9.5f,
                0.52f, 0.11f, 0.09f, 0f, Material.CLOTH, false);
        renderer.drawBox(0f, -1.648f, 0f, 13.5f, 0.006f, 0.10f,
                0.80f, 0.58f, 0.20f, 0f, Material.GOLD, false);
        renderer.drawBox(0f, -1.648f, 0f, 0.10f, 0.006f, 9.5f,
                0.80f, 0.58f, 0.20f, 0f, Material.GOLD, false);

        renderer.drawBox(0f, 4.5f, -22f, 25f, 6.2f, 0.45f,
                0.43f, 0.40f, 0.37f, 0f, Material.STONE, false);
        renderer.drawBox(-25f, 4.5f, 0f, 0.45f, 6.2f, 22f,
                0.40f, 0.37f, 0.35f, 0f, Material.STONE_DARK, false);
        renderer.drawBox(25f, 4.5f, 0f, 0.45f, 6.2f, 22f,
                0.40f, 0.37f, 0.35f, 0f, Material.STONE_DARK, false);
        renderer.drawBox(0f, 10.9f, 0f, 25f, 0.35f, 22f,
                0.30f, 0.23f, 0.17f, 0f, Material.WOOD_DARK, false);

        // Плинтусы и карнизы.
        renderer.drawBox(0f, -1.38f, -21.45f, 25f, 0.34f, 0.18f,
                0.32f, 0.21f, 0.13f, 0f, Material.WOOD_DARK, false);
        renderer.drawBox(-24.45f, -1.38f, 0f, 0.18f, 0.34f, 22f,
                0.32f, 0.21f, 0.13f, 0f, Material.WOOD_DARK, false);
        renderer.drawBox(24.45f, -1.38f, 0f, 0.18f, 0.34f, 22f,
                0.32f, 0.21f, 0.13f, 0f, Material.WOOD_DARK, false);
        renderer.drawBox(0f, 10.15f, -21.45f, 25f, 0.18f, 0.22f,
                0.45f, 0.32f, 0.17f, 0f, Material.WOOD, false);
        renderer.drawBox(-24.45f, 10.15f, 0f, 0.22f, 0.18f, 22f,
                0.45f, 0.32f, 0.17f, 0f, Material.WOOD, false);
        renderer.drawBox(24.45f, 10.15f, 0f, 0.22f, 0.18f, 22f,
                0.45f, 0.32f, 0.17f, 0f, Material.WOOD, false);

        // Пилястры на дальней стене.
        for (int x = -20; x <= 20; x += 10) {
            renderer.drawBox(x, 4.5f, -21.32f, 0.45f, 6.2f, 0.24f,
                    0.50f, 0.47f, 0.43f, 0f, Material.STONE, false);
            renderer.drawBox(x, -1.25f, -21.22f, 0.70f, 0.24f, 0.38f,
                    0.55f, 0.51f, 0.45f, 0f, Material.STONE, false);
            renderer.drawBox(x, 10.25f, -21.22f, 0.70f, 0.24f, 0.38f,
                    0.55f, 0.51f, 0.45f, 0f, Material.STONE, false);
        }

        // Ночные окна с золотыми рамами.
        for (int sx = -1; sx <= 1; sx += 2) {
            float x = sx * 16.5f;
            renderer.drawBox(x, 5.6f, -21.50f, 2.6f, 3.6f, 0.06f,
                    0.10f, 0.15f, 0.27f, 0.55f, Material.NONE, false);
            renderer.drawBox(x, 9.35f, -21.32f, 2.85f, 0.16f, 0.16f,
                    0.80f, 0.58f, 0.20f, 0f, Material.GOLD, false);
            renderer.drawBox(x, 1.85f, -21.32f, 2.85f, 0.16f, 0.16f,
                    0.80f, 0.58f, 0.20f, 0f, Material.GOLD, false);
            renderer.drawBox(x - 2.7f, 5.6f, -21.32f, 0.16f, 3.6f, 0.16f,
                    0.80f, 0.58f, 0.20f, 0f, Material.GOLD, false);
            renderer.drawBox(x + 2.7f, 5.6f, -21.32f, 0.16f, 3.6f, 0.16f,
                    0.80f, 0.58f, 0.20f, 0f, Material.GOLD, false);
            renderer.drawBox(x, 5.6f, -21.34f, 0.08f, 3.6f, 0.10f,
                    0.80f, 0.58f, 0.20f, 0f, Material.GOLD, false);
        }

        // Знамёна: полотнище, перекладина и гербовая бляха.
        for (int sx = -1; sx <= 1; sx += 2) {
            float x = sx * 7f;
            renderer.drawBox(x, 8.55f, -21.18f, 1.62f, 0.09f, 0.12f,
                    0.86f, 0.64f, 0.24f, 0f, Material.GOLD, true);
            renderer.drawBox(x, 6.15f, -21.26f, 1.45f, 2.25f, 0.08f,
                    0.56f, 0.10f, 0.09f, 0f, Material.CLOTH, true);
            renderer.drawBox(x, 3.82f, -21.24f, 1.50f, 0.09f, 0.10f,
                    0.86f, 0.64f, 0.24f, 0f, Material.GOLD, true);
            renderer.drawBox(x, 6.15f, -21.14f, 0.52f, 0.52f, 0.04f,
                    0.86f, 0.64f, 0.24f, 0f, Material.GOLD, true);
            renderer.drawBox(x, 6.15f, -21.09f, 0.24f, 0.24f, 0.03f,
                    0.56f, 0.10f, 0.09f, 0f, Material.CLOTH, true);
        }

        // Балки потолка.
        for (int x = -9; x <= 9; x += 9) {
            renderer.drawBox(x, 10.55f, 0f, 0.42f, 0.42f, 22f,
                    0.36f, 0.25f, 0.15f, 0f, Material.WOOD, false);
        }
        for (int sz = -10; sz <= 10; sz += 20) {
            renderer.drawBox(0f, 10.55f, sz, 25f, 0.28f, 0.28f,
                    0.36f, 0.25f, 0.15f, 0f, Material.WOOD, false);
        }
    }

    private void drawColumns(Renderer renderer) {
        for (float[] position : COLUMN_POSITIONS) {
            float x = position[0];
            float z = position[1];
            renderer.drawBox(x, -1.62f, z, 1.45f, 0.14f, 1.45f,
                    0.56f, 0.52f, 0.46f, 0f, Material.STONE, true);
            renderer.drawBox(x, -1.42f, z, 1.18f, 0.22f, 1.18f,
                    0.60f, 0.55f, 0.48f, 0f, Material.STONE, true);
            renderer.drawCylinder(x, 4.05f, z, 0.82f, 10.75f,
                    0.66f, 0.61f, 0.53f, 0f, Material.STONE, true);
            renderer.drawBox(x, 9.55f, z, 1.10f, 0.24f, 1.10f,
                    0.68f, 0.62f, 0.53f, 0f, Material.STONE, true);
            renderer.drawBox(x, 9.85f, z, 1.35f, 0.20f, 1.35f,
                    0.70f, 0.64f, 0.55f, 0f, Material.STONE, true);
            renderer.drawBox(x, 10.05f, z, 1.55f, 0.16f, 1.55f,
                    0.62f, 0.56f, 0.48f, 0f, Material.STONE, true);
        }
    }

    private void drawTorches(Renderer renderer) {
        boolean model = renderer.hasModel("wooden_candlestick");
        for (int i = 0; i < torches.length; i++) {
            float x = TORCH_POSITIONS[i][0];
            float z = TORCH_POSITIONS[i][2];
            if (model) {
                // CC0-модель канделябра (Poly Haven) вместо собранного из
                // цилиндров шеста: пол на -1.7, верх — на уровне чаши факела.
                renderer.drawModel("wooden_candlestick", x, -1.70f, z, 0f, 4.90f);
                continue;
            }
            renderer.drawBox(x, -1.60f, z, 0.46f, 0.12f, 0.46f,
                    0.30f, 0.26f, 0.22f, 0f, Material.METAL, true);
            renderer.drawCylinder(x, 0.78f, z, 0.12f, 4.90f,
                    0.30f, 0.21f, 0.12f, 0f, Material.WOOD_DARK, true);
            renderer.drawCylinder(x, TORCH_Y, z, 0.34f, 0.22f,
                    0.34f, 0.29f, 0.23f, 0f, Material.METAL, true);
            renderer.drawCylinder(x, TORCH_Y + 0.16f, z, 0.18f, 0.16f,
                    0.88f, 0.72f, 0.42f, 0.05f, Material.GOLD, true);
        }
    }

    private void drawTable(Renderer renderer) {
        // Ножки-козлы и обвязка.
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sz = -1; sz <= 1; sz += 2) {
                float x = sx * 4.7f;
                float z = sz * 2.6f;
                renderer.drawBox(x, -1.04f, z, 0.33f, 0.62f, 0.33f,
                        0.28f, 0.18f, 0.10f, 0f, Material.WOOD_DARK, true);
                renderer.drawBox(x, -1.60f, z, 0.58f, 0.09f, 0.58f,
                        0.30f, 0.20f, 0.11f, 0f, Material.WOOD_DARK, true);
            }
            renderer.drawBox(0f, -1.35f, sx * 2.6f, 4.7f, 0.13f, 0.20f,
                    0.27f, 0.17f, 0.09f, 0f, Material.WOOD_DARK, true);
            renderer.drawBox(sx * 4.7f, -1.35f, 0f, 0.20f, 0.13f, 2.6f,
                    0.27f, 0.17f, 0.09f, 0f, Material.WOOD_DARK, true);
        }

        // Столешница и игровое поле.
        renderer.drawBox(0f, -0.24f, 0f, 10.9f, 0.17f, 6.9f,
                0.56f, 0.33f, 0.16f, 0f, Material.WOOD, true);
        renderer.drawBox(0f, -0.48f, 0f, 10.45f, 0.22f, 6.45f,
                0.40f, 0.24f, 0.12f, 0f, Material.WOOD_DARK, true);
        renderer.drawBox(0f, 0.0f, 0f, 10.6f, 0.035f, 6.6f,
                0.58f, 0.35f, 0.17f, 0f, Material.WOOD, true);
        renderer.drawBox(0f, 0.055f, 6.36f, 10.45f, 0.045f, 0.09f,
                0.88f, 0.66f, 0.24f, 0f, Material.GOLD, true);
        renderer.drawBox(0f, 0.055f, -6.36f, 10.45f, 0.045f, 0.09f,
                0.88f, 0.66f, 0.24f, 0f, Material.GOLD, true);
        renderer.drawBox(-10.55f, 0.055f, 0f, 0.09f, 0.045f, 6.45f,
                0.88f, 0.66f, 0.24f, 0f, Material.GOLD, true);
        renderer.drawBox(10.55f, 0.055f, 0f, 0.09f, 0.045f, 6.45f,
                0.88f, 0.66f, 0.24f, 0f, Material.GOLD, true);
        renderer.drawBox(0f, 0.052f, 0f, 10.3f, 0.018f, 0.035f,
                0.88f, 0.66f, 0.24f, 0f, Material.GOLD, true);
    }

    private void drawThrone(Renderer renderer) {
        renderer.drawBox(0f, -1.58f, -9.6f, 2.9f, 0.12f, 2.0f,
                0.55f, 0.51f, 0.45f, 0f, Material.STONE, true);
        renderer.drawBox(0f, -0.42f, -9.6f, 1.6f, 0.32f, 1.3f,
                0.34f, 0.22f, 0.12f, 0f, Material.WOOD_DARK, true);
        renderer.drawBox(0f, -0.06f, -9.6f, 1.4f, 0.10f, 1.12f,
                0.54f, 0.10f, 0.09f, 0f, Material.CLOTH, true);
        renderer.drawBox(0f, 1.42f, -10.55f, 1.55f, 1.62f, 0.22f,
                0.32f, 0.20f, 0.11f, 0f, Material.WOOD_DARK, true);
        renderer.drawBox(0f, 1.35f, -10.28f, 1.20f, 1.25f, 0.08f,
                0.54f, 0.10f, 0.09f, 0f, Material.CLOTH, true);
        renderer.drawBox(0f, 3.10f, -10.55f, 1.62f, 0.14f, 0.26f,
                0.86f, 0.64f, 0.24f, 0f, Material.GOLD, true);
        for (int sx = -1; sx <= 1; sx += 2) {
            renderer.drawCylinder(sx * 1.55f, 0.95f, -10.45f, 0.13f, 3.55f,
                    0.34f, 0.22f, 0.12f, 0f, Material.WOOD_DARK, true);
            renderer.drawSphere(sx * 1.55f, 2.78f, -10.45f, 0.19f,
                    0.88f, 0.66f, 0.24f, 0.12f, Material.GOLD);
            renderer.drawBox(sx * 1.55f, 0.30f, -9.55f, 0.15f, 0.12f, 1.05f,
                    0.34f, 0.22f, 0.12f, 0f, Material.WOOD_DARK, true);
        }
    }

    private void drawAtmosphere(Renderer renderer, double timeSeconds) {
        float t = (float) timeSeconds;
        for (int i = 0; i < torches.length; i++) {
            float x = TORCH_POSITIONS[i][0];
            float z = TORCH_POSITIONS[i][2];
            float phase = i * 1.7f;
            float flicker = 0.82f + 0.10f * (float) Math.sin(t * 7.1d + phase)
                    + 0.08f * (float) Math.sin(t * 12.7d + phase * 2.3d);

            // Световой ореол вокруг пламени не рисуем: широкий аддитивный диск
            // давал лишнее свечение над чашей. Пламя и искр достаточно.

            // Пламя: широкий внешний язык, тёплая середина и белое ядро.
            // Высота подобрана под чашу канделябра: без длинного столба огня,
            // который раньше уходил свечением вверх по стене.
            float height = 1.15f + 0.10f * (float) Math.sin(t * 9.3d + phase);
            float width = 0.62f + 0.05f * (float) Math.sin(t * 11.1d + phase);
            renderer.drawSprite(x, TORCH_Y + 0.10f + height * 0.5f, z,
                    width, height, Sprite.FLAME, 1.0f, 0.40f, 0.10f, 1.0f);
            renderer.drawSprite(x, TORCH_Y + 0.08f + height * 0.40f, z,
                    width * 0.66f, height * 0.72f, Sprite.FLAME,
                    1.0f, 0.72f, 0.25f, 0.95f);
            renderer.drawSprite(x, TORCH_Y + 0.06f + height * 0.26f, z,
                    width * 0.34f, height * 0.42f, Sprite.FLAME,
                    1.0f, 0.95f, 0.65f, 0.90f);

            // Искры, поднимающиеся над чашей.
            for (int spark = 0; spark < 5; spark++) {
                float life = (t * 0.45f + spark / 5f + i * 0.31f) % 1f;
                float drift = (float) Math.sin(t * 1.9d + spark * 2.3d + phase);
                renderer.drawSprite(
                        x + drift * 0.24f * life,
                        TORCH_Y + 0.20f + life * 0.95f,
                        z + (float) Math.cos(t * 1.4d + spark + phase) * 0.20f * life,
                        0.08f, 0.08f, Sprite.GLOW,
                        1.0f, 0.52f, 0.15f, 0.70f * (1f - life));
            }
        }

        // Пылинки в косых лучах — лёгкое движение воздуха.
        for (int i = 0; i < 14; i++) {
            float angle = i * 2.399f;
            float radius = 5f + (i % 7) * 2.1f;
            float px = (float) Math.cos(angle) * radius;
            float pz = (float) Math.sin(angle) * radius * 0.7f;
            float py = 1.0f + (0.5f + 0.5f * (float) Math.sin(t * 0.7d + i)) * 5.5f;
            float twinkle = 0.5f + 0.5f * (float) Math.sin(t * 2.2d + i * 1.3d);
            renderer.drawSprite(px, py, pz, 0.05f, 0.05f, Sprite.GLOW,
                    0.95f, 0.78f, 0.48f, 0.10f * twinkle);
        }
    }

    private void updateTorchFlicker(double timeSeconds) {
        float flicker = 0.80f + 0.12f * (float) Math.sin(timeSeconds * 6.7d)
                + 0.08f * (float) Math.sin(timeSeconds * 11.3d + 1.7d);
        for (Lighting.PointLight torch : torches) {
            torch.color().set(TORCH_COLOR).mul(flicker);
        }
    }
}
