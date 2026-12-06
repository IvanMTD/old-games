package ru.morgan.oldgames.core.render;

import org.joml.Vector3f;

/**
 * Средневековый зал — общий фон меню и арен игр. Процедурная геометрия вместо
 * glTF-ассетов: в M1 нет паков моделей, зато есть честная 3D-сцена, свет и туман.
 */
public final class Hall {

    private static final Vector3f TORCH_COLOR = new Vector3f(1.0f, 0.52f, 0.18f);

    private final Camera camera = new Camera();
    private final Lighting lighting = new Lighting();
    private final Lighting.PointLight[] torches = new Lighting.PointLight[4];

    public Hall() {
        float[][] torchPositions = {
                {-12.5f, 3.2f, -8.5f},
                {12.5f, 3.2f, -8.5f},
                {-12.5f, 3.2f, 8.5f},
                {12.5f, 3.2f, 8.5f}
        };
        for (int i = 0; i < torchPositions.length; i++) {
            torches[i] = new Lighting.PointLight(
                    new Vector3f(torchPositions[i][0], torchPositions[i][1], torchPositions[i][2]),
                    new Vector3f(TORCH_COLOR), 16f);
            lighting.setPointLight(i, torches[i]);
        }
        lighting.fogDensity(0.010f);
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
        camera.set(sway * 2.6f, 8.6f + lift * 0.25f, 17.5f,
                0f, -0.4f, 0f).fov(52f).clip(0.1f, 120f);
    }

    /**
     * Рисует зал. {@code timeSeconds} управляет мерцанием факелов.
     */
    public void draw(Renderer renderer, double timeSeconds) {
        renderer.setCamera(camera);
        updateTorchFlicker(timeSeconds);
        renderer.setLighting(lighting);

        // Пол и стены.
        renderer.drawBox(0f, -2.2f, 0f, 30f, 1.0f, 30f, 0.15f, 0.14f, 0.13f, 0f);
        renderer.drawBox(0f, 5.5f, -20f, 30f, 11f, 0.6f, 0.12f, 0.115f, 0.11f, 0f);
        renderer.drawBox(-24f, 5.5f, 0f, 0.6f, 11f, 22f, 0.11f, 0.105f, 0.10f, 0f);
        renderer.drawBox(24f, 5.5f, 0f, 0.6f, 11f, 22f, 0.11f, 0.105f, 0.10f, 0f);
        renderer.drawBox(0f, 11f, 0f, 30f, 0.5f, 30f, 0.10f, 0.095f, 0.09f, 0f);

        // Балки потолка.
        for (int i = -1; i <= 1; i++) {
            renderer.drawBox(i * 9f, 9.8f, 0f, 0.45f, 0.45f, 22f, 0.20f, 0.16f, 0.12f, 0f);
        }

        // Колонны.
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sz = -1; sz <= 1; sz += 2) {
                renderer.drawCylinder(sx * 14f, 4.4f, sz * 10.5f, 0.85f, 13.2f,
                        0.23f, 0.21f, 0.19f, 0f);
                renderer.drawBox(sx * 14f, -1.0f, sz * 10.5f, 1.2f, 0.25f, 1.2f,
                        0.26f, 0.24f, 0.21f, 0f);
            }
        }

        // Факелы: древко и пламя.
        for (Lighting.PointLight torch : torches) {
            Vector3f position = torch.position();
            renderer.drawCylinder(position.x, 1.0f, position.z, 0.14f, 4.4f,
                    0.20f, 0.14f, 0.08f, 0f);
            renderer.drawCylinder(position.x, 3.15f, position.z, 0.34f, 0.18f,
                    0.28f, 0.20f, 0.10f, 0f);
            renderer.drawBox(position.x, position.y + 0.25f, position.z,
                    0.16f, 0.34f, 0.16f, 1.0f, 0.55f, 0.16f, 1.8f);
        }

        // Знамёна на дальней стене.
        for (int sx = -1; sx <= 1; sx += 2) {
            renderer.drawBox(sx * 7f, 6.4f, -19.2f, 2.4f, 3.0f, 0.08f,
                    0.34f, 0.08f, 0.08f, 0f);
            renderer.drawBox(sx * 7f, 9.6f, -19.2f, 2.7f, 0.14f, 0.12f,
                    0.42f, 0.32f, 0.12f, 0f);
        }

        // Стол.
        renderer.drawBox(0f, -0.42f, 0f, 10.9f, 0.4f, 6.9f, 0.30f, 0.17f, 0.09f, 0f);
        renderer.drawBox(0f, 0.0f, 0f, 10.6f, 0.05f, 6.6f, 0.36f, 0.21f, 0.11f, 0f);
        renderer.drawBox(0f, 0.02f, 0f, 10.2f, 0.02f, 6.2f, 0.22f, 0.13f, 0.07f, 0f);
        // Золотая окантовка и центральная линия.
        renderer.drawBox(0f, 0.06f, 6.35f, 10.5f, 0.06f, 0.10f, 0.55f, 0.42f, 0.14f, 0f);
        renderer.drawBox(0f, 0.06f, -6.35f, 10.5f, 0.06f, 0.10f, 0.55f, 0.42f, 0.14f, 0f);
        renderer.drawBox(-10.55f, 0.06f, 0f, 0.10f, 0.06f, 6.4f, 0.55f, 0.42f, 0.14f, 0f);
        renderer.drawBox(10.55f, 0.06f, 0f, 0.10f, 0.06f, 6.4f, 0.55f, 0.42f, 0.14f, 0f);
        renderer.drawBox(0f, 0.05f, 0f, 10.3f, 0.02f, 0.05f, 0.55f, 0.42f, 0.14f, 0f);
    }

    private void updateTorchFlicker(double timeSeconds) {
        float flicker = 0.78f + 0.14f * (float) Math.sin(timeSeconds * 6.7d)
                + 0.08f * (float) Math.sin(timeSeconds * 11.3d + 1.7d);
        for (Lighting.PointLight torch : torches) {
            torch.color().set(TORCH_COLOR).mul(flicker);
        }
    }
}
