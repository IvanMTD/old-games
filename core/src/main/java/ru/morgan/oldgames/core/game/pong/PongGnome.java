package ru.morgan.oldgames.core.game.pong;

import ru.morgan.oldgames.core.render.Material;
import ru.morgan.oldgames.core.render.Renderer;

/**
 * Стилизованный игровой гном-щитоносец: коренастая фигура в кольчуге, с большими
 * ушами, латунными очками и гребнистым шлемом, с большим круглым красно-золотым
 * щитом. Собран из примитивов ядра, поэтому не зависит от файлов моделей и может
 * двигать щитом в такт отбиванию.
 *
 * <p>Поза: гном стоит на столе чуть позади и сбоку от щита, выставив щит на
 * линию удара. В спокойном состоянии щит плавно покачивается, при попадании
 * мяча гном делает короткий выпад щитом вперёд.</p>
 */
final class PongGnome {

    private static final float NOMINAL_HEIGHT = 2.9f;
    private static final float NEAR_SIDE_OFFSET = 1.30f;
    private static final float BODY_BACK_OFFSET = 1.30f;
    private static final float SHIELD_DEPTH = 0.20f;

    private static final float[] SKIN = {0.80f, 0.58f, 0.43f};
    private static final float[] NOSE = {0.88f, 0.52f, 0.38f};
    private static final float[] BEARD = {0.91f, 0.89f, 0.82f};
    private static final float[] STEEL = {0.58f, 0.61f, 0.68f};
    private static final float[] IRON = {0.30f, 0.31f, 0.34f};
    private static final float[] GOLD = {0.85f, 0.56f, 0.12f};
    private static final float[] LEATHER = {0.28f, 0.17f, 0.09f};
    private static final float[] TUNIC = {0.16f, 0.22f, 0.40f};
    private static final float[] CHAIN = {0.44f, 0.46f, 0.52f};
    private static final float[] SHIELD_FACE = {0.55f, 0.12f, 0.09f};
    private static final float[] CREST = {0.58f, 0.09f, 0.08f};
    private static final float[] LENS = {0.12f, 0.30f, 0.42f};
    private static final float[] DARK = {0.05f, 0.04f, 0.03f};

    private PongGnome() {
    }

    /**
     * Рисует щит и гнома. {@code side} — +1 справа, -1 слева; {@code paddleZ} —
     * игровая координата ракетки; {@code bash} — сила выпада щитом (0..1).
     */
    static void draw(Renderer renderer, float side, float paddleZ,
                     float shieldRadius, float bash, double timeSeconds) {
        float phase = side > 0f ? 1.7f : 0.4f;
        float height = Math.max(3.3f, shieldRadius * 1.8f);
        float scale = height / NOMINAL_HEIGHT;
        float bob = 0.045f * (float) Math.sin(timeSeconds * 5.1d + phase);
        float lunge = -side * 0.15f * bash;
        float bodyX = side * (PongArena.PADDLE_X + BODY_BACK_OFFSET) + lunge;
        float bodyZ = paddleZ + NEAR_SIDE_OFFSET;
        float baseY = 0.02f + bob;

        drawShield(renderer, side, paddleZ, shieldRadius, bash, timeSeconds, phase);
        drawBody(renderer, bodyX, baseY, bodyZ, -side, scale);
    }

    private static void drawShield(Renderer renderer, float side, float paddleZ,
                                   float radius, float bash, double timeSeconds,
                                   float phase) {
        float facing = -side;
        float sway = 0.035f * (float) Math.sin(timeSeconds * 2.3d + phase);
        float x = side * (PongArena.PADDLE_X - 0.02f - 0.22f * bash);
        float y = radius + 0.02f + sway + 0.10f * bash;
        float z = paddleZ;

        // Золотая кромка, железное кольцо, красно-дощатое поле: три слоя, чтобы
        // читался именно щит, а не глухая стенка.
        renderer.drawDisc(x, y, z, radius, SHIELD_DEPTH,
                GOLD[0], GOLD[1], GOLD[2], 0.22f, Material.NONE, true);
        renderer.drawDisc(x + facing * 0.03f, y, z, radius * 0.93f, 0.18f,
                IRON[0], IRON[1], IRON[2], 0f, Material.NONE, true);
        renderer.drawDisc(x + facing * 0.06f, y, z, radius * 0.86f, 0.16f,
                SHIELD_FACE[0], SHIELD_FACE[1], SHIELD_FACE[2], 0.04f,
                Material.WOOD, true);

        // Золотой крест и стальной умбон.
        float front = x + facing * 0.15f;
        renderer.drawBox(front, y, z,
                0.02f, radius * 0.60f, radius * 0.07f,
                GOLD[0], GOLD[1], GOLD[2], 0.22f, Material.NONE, true);
        renderer.drawBox(front, y, z,
                0.02f, radius * 0.07f, radius * 0.60f,
                GOLD[0], GOLD[1], GOLD[2], 0.22f, Material.NONE, true);
        // Умбон: плоская золотая накладка, низкий купол и красный камень.
        // Выступ подобран так, чтобы в покое купол не врезался в мяч на линии
        // контакта; иначе мяч визуально тонул в щите за кадр до отскока.
        renderer.drawDisc(x + facing * 0.10f, y, z, radius * 0.24f, 0.10f,
                GOLD[0], GOLD[1], GOLD[2], 0.22f, Material.NONE, true);
        renderer.drawSphere(x + facing * 0.12f, y, z, radius * 0.12f,
                GOLD[0], GOLD[1], GOLD[2], 0.22f, Material.NONE);
        renderer.drawSphere(x + facing * 0.16f, y, z, radius * 0.05f,
                CREST[0], CREST[1], CREST[2], 0.25f, Material.NONE);
        if (bash > 0.01f) {
            // Короткий блик на умбоне в момент удара.
            renderer.drawSphere(x + facing * 0.20f, y, z, radius * 0.055f,
                    1.0f, 0.94f, 0.68f, 2.0f * bash, Material.NONE);
        }

        // Заклёпки по полю.
        for (int rivet = 0; rivet < 8; rivet++) {
            double angle = rivet * Math.PI / 4d;
            float ry = y + (float) Math.cos(angle) * radius * 0.74f;
            float rz = z + (float) Math.sin(angle) * radius * 0.74f;
            renderer.drawSphere(x + facing * 0.16f, ry, rz, radius * 0.035f,
                    GOLD[0], GOLD[1], GOLD[2], 0.16f, Material.NONE);
        }
    }

    private static void drawBody(Renderer renderer, float bodyX, float baseY,
                                 float bodyZ, float facing, float scale) {
        float s = scale;
        // Ноги и сапоги.
        for (int leg = -1; leg <= 1; leg += 2) {
            float legZ = bodyZ + leg * 0.24f * s;
            renderer.drawBox(bodyX + facing * 0.10f * s,
                    baseY + 0.10f * s, legZ,
                    0.34f * s, 0.10f * s, 0.16f * s,
                    LEATHER[0], LEATHER[1], LEATHER[2], 0f, Material.CLOTH, true);
            renderer.drawCylinder(bodyX, baseY + 0.34f * s, legZ,
                    0.15f * s, 0.44f * s,
                    TUNIC[0], TUNIC[1], TUNIC[2], 0f, Material.CLOTH, true);
        }

        // Юбка, кольчуга, пояс и нагрудная пластина.
        renderer.drawCylinder(bodyX, baseY + 0.67f * s, bodyZ,
                0.52f * s, 0.42f * s,
                TUNIC[0], TUNIC[1], TUNIC[2], 0f, Material.CLOTH, true);
        renderer.drawCylinder(bodyX, baseY + 0.47f * s, bodyZ,
                0.55f * s, 0.06f * s,
                GOLD[0], GOLD[1], GOLD[2], 0.16f, Material.NONE, true);
        renderer.drawCylinder(bodyX, baseY + 1.02f * s, bodyZ,
                0.45f * s, 0.55f * s,
                CHAIN[0], CHAIN[1], CHAIN[2], 0f, Material.CLOTH, true);
        renderer.drawCylinder(bodyX, baseY + 0.86f * s, bodyZ,
                0.53f * s, 0.10f * s,
                GOLD[0], GOLD[1], GOLD[2], 0.16f, Material.NONE, true);
        renderer.drawBox(bodyX + facing * 0.46f * s, baseY + 0.86f * s, bodyZ,
                0.05f * s, 0.10f * s, 0.13f * s,
                GOLD[0], GOLD[1], GOLD[2], 0.20f, Material.NONE, true);
        renderer.drawBox(bodyX + facing * 0.36f * s, baseY + 1.06f * s, bodyZ,
                0.08f * s, 0.24f * s, 0.28f * s,
                STEEL[0], STEEL[1], STEEL[2], 0f, Material.NONE, true);

        // Наплечники.
        for (int arm = -1; arm <= 1; arm += 2) {
            renderer.drawSphere(bodyX, baseY + 1.28f * s, bodyZ + arm * 0.50f * s,
                    0.22f * s, STEEL[0], STEEL[1], STEEL[2], 0f, Material.NONE);
        }

        // Рука к щиту: плечо-предплечье вдоль X и кисть у умбона.
        renderer.drawBox(bodyX + facing * 0.70f * s, baseY + 1.35f * s,
                bodyZ + 0.36f * s,
                0.55f * s, 0.10f * s, 0.11f * s,
                LEATHER[0], LEATHER[1], LEATHER[2], 0f, Material.CLOTH, true);
        renderer.drawSphere(bodyX + facing * 1.28f * s, baseY + 1.35f * s,
                bodyZ + 0.36f * s, 0.13f * s,
                SKIN[0], SKIN[1], SKIN[2], 0f, Material.NONE);

        // Вторая рука опущена вдоль тела.
        renderer.drawCylinder(bodyX, baseY + 0.98f * s, bodyZ - 0.52f * s,
                0.12f * s, 0.48f * s,
                TUNIC[0], TUNIC[1], TUNIC[2], 0f, Material.CLOTH, true);
        renderer.drawSphere(bodyX, baseY + 0.74f * s, bodyZ - 0.52f * s,
                0.13f * s, SKIN[0], SKIN[1], SKIN[2], 0f, Material.NONE);

        // Голова, большие уши и нос.
        renderer.drawSphere(bodyX, baseY + 1.86f * s, bodyZ,
                0.44f * s, SKIN[0], SKIN[1], SKIN[2], 0f, Material.NONE);
        for (int ear = -1; ear <= 1; ear += 2) {
            renderer.drawSphere(bodyX - facing * 0.10f * s, baseY + 1.88f * s,
                    bodyZ + ear * 0.44f * s, 0.14f * s,
                    SKIN[0], SKIN[1], SKIN[2], 0f, Material.NONE);
            renderer.drawSphere(bodyX - facing * 0.16f * s, baseY + 1.90f * s,
                    bodyZ + ear * 0.57f * s, 0.08f * s,
                    SKIN[0], SKIN[1], SKIN[2], 0f, Material.NONE);
        }
        renderer.drawSphere(bodyX + facing * 0.45f * s, baseY + 1.80f * s, bodyZ,
                0.17f * s, NOSE[0], NOSE[1], NOSE[2], 0f, Material.NONE);

        // Латунные очки с тёмно-синими стёклами — гном-механик, а не садовый.
        renderer.drawBox(bodyX + facing * 0.40f * s, baseY + 2.00f * s, bodyZ,
                0.03f * s, 0.03f * s, 0.46f * s,
                DARK[0], DARK[1], DARK[2], 0f, Material.CLOTH, true);
        for (int eye = -1; eye <= 1; eye += 2) {
            renderer.drawDisc(bodyX + facing * 0.44f * s, baseY + 2.00f * s,
                    bodyZ + eye * 0.17f * s, 0.105f * s, 0.03f * s,
                    GOLD[0], GOLD[1], GOLD[2], 0f, Material.GOLD, true);
            renderer.drawDisc(bodyX + facing * 0.47f * s, baseY + 2.00f * s,
                    bodyZ + eye * 0.17f * s, 0.072f * s, 0.03f * s,
                    LENS[0], LENS[1], LENS[2], 0.15f, Material.NONE, true);
            renderer.drawBox(bodyX + facing * 0.40f * s, baseY + 2.11f * s,
                    bodyZ + eye * 0.17f * s,
                    0.04f * s, 0.025f * s, 0.08f * s,
                    BEARD[0], BEARD[1], BEARD[2], 0f, Material.NONE, true);
        }

        // Усы, борода и две косы с золотыми кольцами.
        for (int side = -1; side <= 1; side += 2) {
            renderer.drawBox(bodyX + facing * 0.47f * s, baseY + 1.72f * s,
                    bodyZ + side * 0.14f * s,
                    0.10f * s, 0.045f * s, 0.06f * s,
                    BEARD[0], BEARD[1], BEARD[2], 0f, Material.NONE, true);
            renderer.drawCylinder(bodyX + facing * 0.52f * s, baseY + 1.04f * s,
                    bodyZ + side * 0.18f * s, 0.07f * s, 0.42f * s,
                    BEARD[0], BEARD[1], BEARD[2], 0f, Material.NONE, true);
            renderer.drawCylinder(bodyX + facing * 0.52f * s, baseY + 1.24f * s,
                    bodyZ + side * 0.18f * s, 0.085f * s, 0.05f * s,
                    GOLD[0], GOLD[1], GOLD[2], 0.16f, Material.NONE, true);
        }
        renderer.drawSphere(bodyX + facing * 0.30f * s, baseY + 1.50f * s, bodyZ,
                0.35f * s, BEARD[0], BEARD[1], BEARD[2], 0f, Material.NONE);

        // Шлем: золотой обод, стальной купол, наносник и гребень.
        renderer.drawCylinder(bodyX, baseY + 2.20f * s, bodyZ,
                0.47f * s, 0.10f * s,
                GOLD[0], GOLD[1], GOLD[2], 0.20f, Material.NONE, true);
        renderer.drawSphere(bodyX, baseY + 2.22f * s, bodyZ,
                0.42f * s, STEEL[0], STEEL[1], STEEL[2], 0f, Material.NONE);
        renderer.drawBox(bodyX + facing * 0.42f * s, baseY + 2.08f * s, bodyZ,
                0.035f * s, 0.16f * s, 0.05f * s,
                STEEL[0], STEEL[1], STEEL[2], 0f, Material.NONE, true);
        renderer.drawBox(bodyX, baseY + 2.62f * s, bodyZ,
                0.32f * s, 0.14f * s, 0.06f * s,
                CREST[0], CREST[1], CREST[2], 0f, Material.CLOTH, true);
    }
}
