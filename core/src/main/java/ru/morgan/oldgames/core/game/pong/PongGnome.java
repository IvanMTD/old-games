package ru.morgan.oldgames.core.game.pong;

import ru.morgan.oldgames.core.render.Material;
import ru.morgan.oldgames.core.render.Renderer;

/**
 * Гном-щитоносец: крупный коренастый воин в золотых доспехах с большим круглым
 * золотым щитом. Если в поставке есть скелетная модель {@code gnome_guard},
 * фигуру рисует Assimp-анимация ({@code Idle}/{@code Block_Hit}); иначе
 * используется прежняя процедурная фигура из примитивов ядра. Щит, искры и
 * выпад всегда рисуются кодом, поэтому щит точно стоит на линии удара.
 *
 * <p>Гном стоит у внешнего края стола, за игровым полем: тело уходит за стол, а
 * вытянутая рука выставляет щит на линию удара. В спокойном состоянии щит
 * плавно покачивается, при попадании мяча гном делает короткий выпад щитом
 * вперёд.</p>
 */
final class PongGnome {

    static final String MODEL_ID = "gnome_guard";
    private static final float NOMINAL_HEIGHT = 2.9f;
    private static final float SHIELD_ARM_REACH = 1.20f;
    private static final float NEAR_SIDE_OFFSET = 1.30f;
    private static final float SHIELD_DEPTH = 0.20f;
    /** Клип Block_Hit проигрывается ~0,3 с — столько же длится выпад щитом. */
    private static final double BASH_ANIMATION_SECONDS = 0.32d;

    private static final float[] SKIN = {0.82f, 0.58f, 0.42f};
    private static final float[] NOSE = {0.90f, 0.53f, 0.38f};
    private static final float[] BEARD = {0.93f, 0.91f, 0.85f};
    private static final float[] TROUSERS = {0.13f, 0.14f, 0.18f};
    private static final float[] LEATHER = {0.30f, 0.18f, 0.09f};
    private static final float[] LEATHER_DARK = {0.16f, 0.09f, 0.05f};
    private static final float[] TEAL = {0.10f, 0.36f, 0.30f};
    private static final float[] TEAL_DARK = {0.06f, 0.24f, 0.20f};
    private static final float[] IRON = {0.28f, 0.30f, 0.34f};
    private static final float[] GOLD = {0.88f, 0.58f, 0.12f};
    private static final float[] GOLD_BRIGHT = {1.00f, 0.80f, 0.30f};
    private static final float[] GOLD_DARK = {0.50f, 0.30f, 0.05f};
    private static final float[] CREST = {0.55f, 0.08f, 0.07f};
    private static final float[] DARK = {0.06f, 0.05f, 0.04f};

    private PongGnome() {
    }

    /**
     * Рисует щит и гнома. {@code side} — +1 справа, -1 слева; {@code paddleZ} —
     * игровая координата ракетки; {@code bash} — сила выпада щитом (0..1).
     */
    static void draw(Renderer renderer, float side, float paddleZ,
                     float shieldRadius, float bash, double timeSeconds,
                     boolean animated) {
        float phase = side > 0f ? 1.7f : 0.4f;
        // Гном крупнее ракетки и стоит у внешнего края стола: тело уходит за
        // стол, а вытянутая рука выставляет щит на игровое поле.
        float height = Math.max(4.6f, shieldRadius * 2.5f);
        float scale = height / NOMINAL_HEIGHT;
        float bob = 0.045f * (float) Math.sin(timeSeconds * 5.1d + phase);
        float lunge = -side * 0.15f * bash;
        float bodyX = side * (PongArena.PADDLE_X + SHIELD_ARM_REACH * scale - 0.22f)
                + lunge;
        float bodyZ = paddleZ + NEAR_SIDE_OFFSET;
        float baseY = 0.02f + bob;

        drawShield(renderer, side, paddleZ, shieldRadius, bash, timeSeconds, phase);
        if (animated) {
            drawAnimatedBody(renderer, side, bodyX, baseY, bodyZ, height,
                    bash, timeSeconds + phase);
        } else {
            drawBody(renderer, bodyX, baseY, bodyZ, -side, scale);
        }
    }

    /**
     * Скелетная модель вместо процедурной фигуры. Клип Idle покачивает гнома,
     * Block_Hit срабатывает в момент удара по щиту.
     */
    private static void drawAnimatedBody(Renderer renderer, float side,
                                         float bodyX, float baseY, float bodyZ,
                                         float height, float bash,
                                         double timeSeconds) {
        boolean blocking = bash > 0.01f;
        String clip = blocking ? "Block_Hit" : "Idle";
        double clipTime = blocking
                ? (1d - bash) * BASH_ANIMATION_SECONDS
                : timeSeconds;
        // Модель смотрит в +Z; поворот на ±90° разворачивает её к центру стола.
        float yaw = -side * (float) (Math.PI * 0.5d);
        renderer.drawAnimatedModel(MODEL_ID, bodyX, baseY, bodyZ, yaw, height,
                clip, clipTime);
    }

    private static void drawShield(Renderer renderer, float side, float paddleZ,
                                   float radius, float bash, double timeSeconds,
                                   float phase) {
        float facing = -side;
        float sway = 0.035f * (float) Math.sin(timeSeconds * 2.3d + phase);
        float x = side * (PongArena.PADDLE_X - 0.02f - 0.22f * bash);
        float y = radius + 0.02f + sway + 0.10f * bash;
        float z = paddleZ;

        // Толстая золотая кромка, поле и утопленное кольцо: щит читается как
        // кованая пластина с рельефом, а не как плоский блин.
        renderer.drawDisc(x, y, z, radius, SHIELD_DEPTH,
                GOLD[0], GOLD[1], GOLD[2], 0.24f, Material.GOLD, true);
        renderer.drawDisc(x + facing * 0.02f, y, z, radius * 0.97f, 0.19f,
                GOLD[0], GOLD[1], GOLD[2], 0.22f, Material.GOLD, true);
        renderer.drawDisc(x + facing * 0.04f, y, z, radius * 0.84f, 0.17f,
                GOLD_DARK[0], GOLD_DARK[1], GOLD_DARK[2], 0.14f,
                Material.GOLD, true);
        renderer.drawDisc(x + facing * 0.06f, y, z, radius * 0.76f, 0.15f,
                GOLD[0], GOLD[1], GOLD[2], 0.22f, Material.GOLD, true);

        // Золотой крест и выпуклый умбон.
        float front = x + facing * 0.14f;
        renderer.drawBox(front, y, z,
                0.03f, radius * 0.58f, radius * 0.055f,
                GOLD_BRIGHT[0], GOLD_BRIGHT[1], GOLD_BRIGHT[2], 0.26f,
                Material.GOLD, true);
        renderer.drawBox(front, y, z,
                0.03f, radius * 0.055f, radius * 0.58f,
                GOLD_BRIGHT[0], GOLD_BRIGHT[1], GOLD_BRIGHT[2], 0.26f,
                Material.GOLD, true);
        renderer.drawDisc(x + facing * 0.15f, y, z, radius * 0.27f, 0.10f,
                GOLD_BRIGHT[0], GOLD_BRIGHT[1], GOLD_BRIGHT[2], 0.26f,
                Material.GOLD, true);
        renderer.drawSphere(x + facing * 0.20f, y, z, radius * 0.13f,
                GOLD_BRIGHT[0], GOLD_BRIGHT[1], GOLD_BRIGHT[2], 0.28f,
                Material.GOLD);
        renderer.drawSphere(x + facing * 0.26f, y, z, radius * 0.055f,
                GOLD_DARK[0], GOLD_DARK[1], GOLD_DARK[2], 0.12f,
                Material.GOLD);
        if (bash > 0.01f) {
            // Короткий блик на умбоне в момент удара.
            renderer.drawSphere(x + facing * 0.30f, y, z, radius * 0.055f,
                    1.0f, 0.94f, 0.68f, 2.0f * bash, Material.NONE);
        }

        // Заклёпки по кромке.
        for (int rivet = 0; rivet < 12; rivet++) {
            double angle = rivet * Math.PI / 6d;
            float ry = y + (float) Math.cos(angle) * radius * 0.91f;
            float rz = z + (float) Math.sin(angle) * radius * 0.91f;
            renderer.drawSphere(x + facing * 0.14f, ry, rz, radius * 0.032f,
                    GOLD_BRIGHT[0], GOLD_BRIGHT[1], GOLD_BRIGHT[2], 0.22f,
                    Material.GOLD);
        }
    }

    private static void drawBody(Renderer renderer, float bodyX, float baseY,
                                 float bodyZ, float facing, float scale) {
        float s = scale;

        // Ноги: тёмные штаны, тяжёлые сапоги с золотыми носками и наголенниками.
        for (int leg = -1; leg <= 1; leg += 2) {
            float legZ = bodyZ + leg * 0.24f * s;
            renderer.drawCylinder(bodyX, baseY + 0.34f * s, legZ,
                    0.16f * s, 0.44f * s,
                    TROUSERS[0], TROUSERS[1], TROUSERS[2], 0f, Material.CLOTH, true);
            renderer.drawBox(bodyX + facing * 0.10f * s, baseY + 0.09f * s, legZ,
                    0.30f * s, 0.09f * s, 0.17f * s,
                    LEATHER_DARK[0], LEATHER_DARK[1], LEATHER_DARK[2], 0f,
                    Material.CLOTH, true);
            renderer.drawBox(bodyX + facing * 0.30f * s, baseY + 0.07f * s, legZ,
                    0.10f * s, 0.06f * s, 0.15f * s,
                    GOLD_DARK[0], GOLD_DARK[1], GOLD_DARK[2], 0.04f,
                    Material.GOLD, true);
            renderer.drawSphere(bodyX + facing * 0.16f * s, baseY + 0.50f * s, legZ,
                    0.14f * s,
                    GOLD[0], GOLD[1], GOLD[2], 0.08f, Material.GOLD);
            renderer.drawBox(bodyX + facing * 0.16f * s, baseY + 0.28f * s, legZ,
                    0.05f * s, 0.14f * s, 0.13f * s,
                    GOLD[0], GOLD[1], GOLD[2], 0.08f, Material.GOLD, true);
        }

        // Юбка-табард: зелёная ткань с золотым подолом и окантовкой.
        renderer.drawCylinder(bodyX, baseY + 0.66f * s, bodyZ,
                0.52f * s, 0.46f * s,
                TEAL[0], TEAL[1], TEAL[2], 0f, Material.CLOTH, true);
        renderer.drawCylinder(bodyX, baseY + 0.45f * s, bodyZ,
                0.545f * s, 0.06f * s,
                GOLD_DARK[0], GOLD_DARK[1], GOLD_DARK[2], 0.05f,
                Material.GOLD, true);
        renderer.drawBox(bodyX + facing * 0.46f * s, baseY + 0.52f * s, bodyZ,
                0.06f * s, 0.28f * s, 0.22f * s,
                TEAL_DARK[0], TEAL_DARK[1], TEAL_DARK[2], 0f, Material.CLOTH, true);
        for (int hem = -1; hem <= 1; hem += 2) {
            renderer.drawBox(bodyX + facing * 0.46f * s, baseY + 0.52f * s,
                    bodyZ + hem * 0.21f * s,
                    0.07f * s, 0.28f * s, 0.02f * s,
                    GOLD[0], GOLD[1], GOLD[2], 0.08f, Material.GOLD, true);
        }
        renderer.drawBox(bodyX + facing * 0.46f * s, baseY + 0.24f * s, bodyZ,
                0.07f * s, 0.02f * s, 0.22f * s,
                GOLD[0], GOLD[1], GOLD[2], 0.08f, Material.GOLD, true);
        // Боковые набедренники.
        for (int tasset = -1; tasset <= 1; tasset += 2) {
            renderer.drawBox(bodyX + facing * 0.08f * s, baseY + 0.66f * s,
                    bodyZ + tasset * 0.40f * s,
                    0.22f * s, 0.12f * s, 0.10f * s,
                    GOLD[0], GOLD[1], GOLD[2], 0.06f, Material.GOLD, true);
        }

        // Кольчуга под доспехом и золотая кираса поверх неё.
        renderer.drawCylinder(bodyX, baseY + 1.05f * s, bodyZ,
                0.44f * s, 0.62f * s,
                IRON[0], IRON[1], IRON[2], 0f, Material.CLOTH, true);
        renderer.drawCylinder(bodyX, baseY + 0.96f * s, bodyZ,
                0.48f * s, 0.44f * s,
                GOLD[0], GOLD[1], GOLD[2], 0.08f, Material.GOLD, true);
        renderer.drawCylinder(bodyX, baseY + 1.28f * s, bodyZ,
                0.42f * s, 0.08f * s,
                GOLD_DARK[0], GOLD_DARK[1], GOLD_DARK[2], 0.04f,
                Material.GOLD, true);

        // Пояс, пряжка и центральная пластина с ромбом.
        renderer.drawCylinder(bodyX, baseY + 0.74f * s, bodyZ,
                0.50f * s, 0.10f * s,
                LEATHER[0], LEATHER[1], LEATHER[2], 0f, Material.CLOTH, true);
        renderer.drawCylinder(bodyX, baseY + 0.80f * s, bodyZ,
                0.485f * s, 0.05f * s,
                GOLD_DARK[0], GOLD_DARK[1], GOLD_DARK[2], 0.05f,
                Material.GOLD, true);
        renderer.drawBox(bodyX + facing * 0.47f * s, baseY + 0.98f * s, bodyZ,
                0.04f * s, 0.22f * s, 0.08f * s,
                GOLD_BRIGHT[0], GOLD_BRIGHT[1], GOLD_BRIGHT[2], 0.14f,
                Material.GOLD, true);
        renderer.drawBox(bodyX + facing * 0.50f * s, baseY + 1.06f * s, bodyZ,
                0.03f * s, 0.09f * s, 0.09f * s,
                GOLD_BRIGHT[0], GOLD_BRIGHT[1], GOLD_BRIGHT[2], 0.16f,
                Material.GOLD, true);
        renderer.drawBox(bodyX + facing * 0.51f * s, baseY + 0.74f * s, bodyZ,
                0.04f * s, 0.07f * s, 0.09f * s,
                GOLD_BRIGHT[0], GOLD_BRIGHT[1], GOLD_BRIGHT[2], 0.14f,
                Material.GOLD, true);

        // Наплечники: два яруса золотых пластин с заклёпкой-шипом.
        for (int arm = -1; arm <= 1; arm += 2) {
            renderer.drawSphere(bodyX, baseY + 1.30f * s, bodyZ + arm * 0.48f * s,
                    0.26f * s,
                    GOLD[0], GOLD[1], GOLD[2], 0.08f, Material.GOLD);
            renderer.drawSphere(bodyX + facing * 0.04f * s, baseY + 1.20f * s,
                    bodyZ + arm * 0.52f * s, 0.18f * s,
                    GOLD_DARK[0], GOLD_DARK[1], GOLD_DARK[2], 0.03f, Material.GOLD);
            renderer.drawSphere(bodyX, baseY + 1.50f * s, bodyZ + arm * 0.50f * s,
                    0.07f * s,
                    GOLD_BRIGHT[0], GOLD_BRIGHT[1], GOLD_BRIGHT[2], 0.12f,
                    Material.GOLD);
        }

        // Рука к щиту: плечо в кольчуге, золотой наруч и кисть у кромки щита.
        renderer.drawBox(bodyX + facing * 0.55f * s, baseY + 1.34f * s,
                bodyZ + 0.34f * s,
                0.34f * s, 0.10f * s, 0.11f * s,
                TEAL_DARK[0], TEAL_DARK[1], TEAL_DARK[2], 0f, Material.CLOTH, true);
        renderer.drawBox(bodyX + facing * 0.98f * s, baseY + 1.34f * s,
                bodyZ + 0.34f * s,
                0.16f * s, 0.12f * s, 0.13f * s,
                GOLD[0], GOLD[1], GOLD[2], 0.08f, Material.GOLD, true);
        renderer.drawSphere(bodyX + facing * SHIELD_ARM_REACH * s, baseY + 1.34f * s,
                bodyZ + 0.34f * s, 0.13f * s,
                SKIN[0], SKIN[1], SKIN[2], 0f, Material.NONE);
        renderer.drawBox(bodyX + facing * (SHIELD_ARM_REACH - 0.04f) * s,
                baseY + 1.42f * s, bodyZ + 0.34f * s,
                0.06f * s, 0.04f * s, 0.10f * s,
                GOLD_BRIGHT[0], GOLD_BRIGHT[1], GOLD_BRIGHT[2], 0.10f,
                Material.GOLD, true);

        // Вторая рука опущена вдоль тела, с золотым наручем.
        renderer.drawCylinder(bodyX, baseY + 0.98f * s, bodyZ - 0.52f * s,
                0.12f * s, 0.44f * s,
                TEAL_DARK[0], TEAL_DARK[1], TEAL_DARK[2], 0f, Material.CLOTH, true);
        renderer.drawCylinder(bodyX, baseY + 0.74f * s, bodyZ - 0.52f * s,
                0.135f * s, 0.16f * s,
                GOLD[0], GOLD[1], GOLD[2], 0.08f, Material.GOLD, true);
        renderer.drawSphere(bodyX, baseY + 0.64f * s, bodyZ - 0.52f * s,
                0.14f * s, SKIN[0], SKIN[1], SKIN[2], 0f, Material.NONE);

        // Голова, большие уши и нос.
        renderer.drawSphere(bodyX, baseY + 1.86f * s, bodyZ,
                0.44f * s, SKIN[0], SKIN[1], SKIN[2], 0f, Material.NONE);
        for (int ear = -1; ear <= 1; ear += 2) {
            renderer.drawSphere(bodyX - facing * 0.06f * s, baseY + 1.88f * s,
                    bodyZ + ear * 0.44f * s, 0.15f * s,
                    SKIN[0], SKIN[1], SKIN[2], 0f, Material.NONE);
            renderer.drawSphere(bodyX - facing * 0.12f * s, baseY + 1.90f * s,
                    bodyZ + ear * 0.58f * s, 0.08f * s,
                    SKIN[0], SKIN[1], SKIN[2], 0f, Material.NONE);
        }
        renderer.drawSphere(bodyX + facing * 0.45f * s, baseY + 1.80f * s, bodyZ,
                0.17f * s, NOSE[0], NOSE[1], NOSE[2], 0f, Material.NONE);

        // Глаза и кустистые брови под золотым шлемом.
        for (int eye = -1; eye <= 1; eye += 2) {
            renderer.drawSphere(bodyX + facing * 0.40f * s, baseY + 1.94f * s,
                    bodyZ + eye * 0.15f * s, 0.045f * s,
                    DARK[0], DARK[1], DARK[2], 0f, Material.NONE);
            renderer.drawBox(bodyX + facing * 0.39f * s, baseY + 2.01f * s,
                    bodyZ + eye * 0.15f * s,
                    0.03f * s, 0.035f * s, 0.09f * s,
                    BEARD[0], BEARD[1], BEARD[2], 0f, Material.CLOTH, true);
        }

        // Усы, борода и две косы с золотыми кольцами.
        for (int side = -1; side <= 1; side += 2) {
            renderer.drawBox(bodyX + facing * 0.47f * s, baseY + 1.72f * s,
                    bodyZ + side * 0.14f * s,
                    0.10f * s, 0.045f * s, 0.06f * s,
                    BEARD[0], BEARD[1], BEARD[2], 0f, Material.CLOTH, true);
            renderer.drawBox(bodyX + facing * 0.30f * s, baseY + 1.58f * s,
                    bodyZ + side * 0.26f * s,
                    0.12f * s, 0.16f * s, 0.12f * s,
                    BEARD[0], BEARD[1], BEARD[2], 0f, Material.CLOTH, true);
            renderer.drawCylinder(bodyX + facing * 0.52f * s, baseY + 1.04f * s,
                    bodyZ + side * 0.18f * s, 0.07f * s, 0.42f * s,
                    BEARD[0], BEARD[1], BEARD[2], 0f, Material.CLOTH, true);
            renderer.drawCylinder(bodyX + facing * 0.52f * s, baseY + 1.24f * s,
                    bodyZ + side * 0.18f * s, 0.085f * s, 0.05f * s,
                    GOLD[0], GOLD[1], GOLD[2], 0.10f, Material.GOLD, true);
        }
        renderer.drawSphere(bodyX + facing * 0.30f * s, baseY + 1.50f * s, bodyZ,
                0.36f * s, BEARD[0], BEARD[1], BEARD[2], 0f, Material.CLOTH);
        renderer.drawSphere(bodyX + facing * 0.34f * s, baseY + 1.25f * s, bodyZ,
                0.18f * s, BEARD[0], BEARD[1], BEARD[2], 0f, Material.CLOTH);

        // Волосы под шлемом и золотой шлем с наносником, заклёпками и гребнем.
        renderer.drawSphere(bodyX - facing * 0.08f * s, baseY + 1.94f * s, bodyZ,
                0.42f * s, BEARD[0], BEARD[1], BEARD[2], 0f, Material.CLOTH);
        renderer.drawCylinder(bodyX, baseY + 2.10f * s, bodyZ,
                0.46f * s, 0.09f * s,
                GOLD[0], GOLD[1], GOLD[2], 0.10f, Material.GOLD, true);
        renderer.drawSphere(bodyX, baseY + 2.16f * s, bodyZ,
                0.43f * s, GOLD[0], GOLD[1], GOLD[2], 0.08f, Material.GOLD);
        renderer.drawBox(bodyX + facing * 0.43f * s, baseY + 2.04f * s, bodyZ,
                0.04f * s, 0.16f * s, 0.05f * s,
                GOLD_BRIGHT[0], GOLD_BRIGHT[1], GOLD_BRIGHT[2], 0.12f,
                Material.GOLD, true);
        for (int rivet = -1; rivet <= 1; rivet += 2) {
            renderer.drawSphere(bodyX + facing * 0.44f * s, baseY + 2.10f * s,
                    bodyZ + rivet * 0.26f * s, 0.035f * s,
                    GOLD_BRIGHT[0], GOLD_BRIGHT[1], GOLD_BRIGHT[2], 0.14f,
                    Material.GOLD);
        }
        renderer.drawBox(bodyX, baseY + 2.58f * s, bodyZ,
                0.30f * s, 0.12f * s, 0.06f * s,
                CREST[0], CREST[1], CREST[2], 0f, Material.CLOTH, true);
    }
}
