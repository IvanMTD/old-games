package ru.morgan.oldgames.core.game.pong;

import ru.morgan.oldgames.core.render.Hall;
import ru.morgan.oldgames.core.render.Material;
import ru.morgan.oldgames.core.render.Renderer;
import ru.morgan.oldgames.core.render.WorldScale;

/**
 * Гном-щитоносец: воин с большим круглым золотым щитом. Если в поставке есть
 * треллис-модель игрока {@code player_trellis_animated} или противника
 * {@code berserker_trellis_animated}, фигуру рисует она: риг на 34 кости
 * (включая пальцы), клипы {@code combat posture}, {@code beating},
 * {@code move up}, {@code move down} и {@code super strike}.
 * Фолбэки: анимированный гном {@code dwarf_warrior_animated} (клипы
 * {@code Blocking}, {@code Guard_Shuffle}, {@code Block_Hit}), статичный
 * блокаут {@code dwarf_warrior}, прежняя модель {@code gnome_guard} и,
 * наконец, процедурная фигура в золотых доспехах из примитивов ядра. У
 * треллис-моделей новый щит — часть GLB: он жёстко скинен на кость кисти
 * {@code forearm.L.001} и повторяет её движение, не деформируя вершины.
 * У фолбэков щит, искры и выпад по-прежнему рисуются кодом.
 *
 * <p>Гном стоит за щитом: щитовая рука вынесена вперёд, ладонь лежит на
 * тыльной плоскости щита, свободная рука согнута — локоть за корпусом, кисть
 * на уровне пояса. В покое щит плавно покачивается, при ударе гном подаётся
 * корпусом, а щит наклоняется к нему и возвращается пружиной.</p>
 */
final class PongGnome {

    static final String MODEL_ID = "gnome_guard";
    /**
     * Треллис-берсерк — наша модель по референс-листу: один меш из
     * image-to-3D, риг на 34 кости (как у игрока) и те же пять клипов Понга,
     * атлас 2048². Основной противник; собран в
     * {@code D:\BLENDER\berserker_gnome\trellis-b8130515}.
     */
    static final String TRELLIS_MODEL_ID = "berserker_trellis_animated";
    /**
     * Треллис-модель игрока — первый гном оператора: один меш из image-to-3D,
     * риг на 34 кости и пять клипов Понга, атлас 2048². Собрана в
     * {@code D:\BLENDER\dwarf_warrior\trellis-bfcd5000}; исправленный скелет и
     * анимацию оператор прислал в {@code player_trellis_anim_fix.blend}.
     */
    static final String PLAYER_TRELLIS_MODEL_ID = "player_trellis_animated";
    /** Анимированный гном-воин по референсу: риг, клипы и albedo-атлас. */
    static final String ANIMATED_MODEL_ID = "dwarf_warrior_animated";
    /** Статичный блокаут по референсу (T-поза, без рига) — первый фолбэк. */
    static final String STATIC_MODEL_ID = "dwarf_warrior";
    /** Клип боевой стойки: дыхание и покачивание, базовая петля. */
    static final String CLIP_IDLE = "combat posture";
    /** Клип отбивания: рука и корпус выносятся навстречу мячу. */
    static final String CLIP_DEFLECT = "beating";
    /** Шаг вверх по экрану — клавиша W. */
    static final String CLIP_MOVE_UP = "move up";
    /** Шаг вниз по экрану — клавиша S. */
    static final String CLIP_MOVE_DOWN = "move down";
    /** Супер-удар: замах и выпад щитом. */
    static final String CLIP_SUPER_STRIKE = "super strike";
    /**
     * Рост гнома по конвенции мира — 1,50 м ({@link WorldScale}). У треллис-
     * моделей щит входит в GLB, поэтому он одного размера на всех уровнях, а
     * зона удара по-прежнему задаётся уровнем (см. {@code PongScene}).
     */
    static final float HEIGHT_UNITS = WorldScale.units(WorldScale.GNOME_HEIGHT_METERS);
    private static final float NOMINAL_HEIGHT = 2.9f;
    private static final float SHIELD_ARM_REACH = 1.20f;
    /**
     * Фолбэк без щита в GLB: корпус отстоит от линии удара на 1,25 мировых
     * единиц (0,375 м), а нарисованный кодом щит стоит на самой линии.
     * Клип ставит кисть щитовой руки на плоскость щита (запястье в
     * 0,303 м, ладонь в 0,351 м перед началом модели), а задняя плоскость
     * щита — это {@code PADDLE_X + 0.08} (толщина 0,2, сдвиг 0,02). Числа
     * клипа и это смещение связаны: менять их нужно вместе.
     */
    private static final float BODY_BEHIND_PADDLE = 1.25f;
    /** Смещение фолбэк-корпуса к ближнему краю стола: гном чуть впереди щита. */
    private static final float NEAR_SIDE_OFFSET = 0.90f;
    /**
     * Треллис-модели несут новый щит в кисти. Он глубже нарисованного кодом:
     * нос (львиная морда) выступает на 0,27 м впереди кисти, поэтому корпус
     * отодвинут от линии удара, чтобы мяч на контакте касался носа, а не
     * проходил сквозь него. Щит надет на кисть: его центр на ладони, пальцы
     * проходят в лямку на обратной стороне, а мяч поднят на ту же высоту
     * ({@code PongArena.BALL_CENTER_Y}). Число выведено из модели:
     * {@code player_trellis_animated.glb}, поза {@code combat posture}, кадр 1 —
     * нос в 0,693 м перед началом модели, масштаб 3,33 ед./м.
     */
    private static final float BODY_BEHIND_PADDLE_SHIELD = 2.03f;
    private static final float SHIELD_DEPTH = 0.20f;
    /**
     * Гном стоит на полу зала, а не на уровне столешницы: раньше корпус
     * висел на высоте стола, и боец казался стоящим на его краю на носках.
     * Ноги ставятся на верх ковра — видимую поверхность у стола, — чтобы
     * каблуки не уходили в ковёр.
     */
    static final float GROUND_Y = Hall.CARPET_TOP_Y;
    /**
     * Насколько гном отодвинут от стола: пятки не нависают над кромкой. Щит
     * висит на кисти и смещается вместе с телом — зазор до мяча на контакте
     * доли сантиметра и не читается.
     */
    private static final float BACK_OFFSET = 0.12f;
    /** Замах супер-удара: щит уходит к груди и раскрывается на выпаде. */
    private static final float CHARGE_PULL = 0.20f;
    /** Наклон щита на замахе; больше 0,2 рад протаскивает щит сквозь кисть. */
    private static final float CHARGE_TILT = 0.20f;
    private static final float SUPER_THRUST = 0.48f;
    private static final float SUPER_ARM_EXTRA = 0.30f;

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
     * Поза скелетной модели: основной клип, перекрывающий клип и их веса.
     * {@code blend} — вес {@code blendClip}; 0 — только основной клип.
     * {@code charge} — замах супер-удара (0..1), {@code power} — сила
     * супер-выпада, {@code move}/{@code step} — фаза бокового шага для
     * покачивания корпуса.
     */
    record GnomePose(String clip, double clipTime, String blendClip,
                     double blendTime, float blend, float bash, float tilt,
                     float charge, float power, float move, float step) {
    }

    /**
     * Рисует гнома со щитом. {@code side} — +1 справа, -1 слева; {@code paddleZ} —
     * игровая координата ракетки; {@code pose} — клипы, выпад и наклон щита.
     */
    static void draw(Renderer renderer, float side, float paddleZ,
                     float shieldRadius, GnomePose pose, double timeSeconds) {
        float phase = side > 0f ? 1.7f : 0.4f;
        // Гном крупнее ракетки и стоит у торца стола, на полу зала: тело ниже
        // столешницы, а щитовая рука выставляет щит на игровое поле.
        float height = HEIGHT_UNITS;
        float scale = height / NOMINAL_HEIGHT;
        float bash = pose.bash();
        float charge = pose.charge();
        float power = pose.power();
        float lunge = -side * 0.15f * bash;
        // У треллис-моделей щит висит на кисти, поэтому корпус и щит двигаются
        // вместе; у фолбэков щит по-прежнему рисуется на линии удара.
        boolean modelShield = holdsModelShield(renderer, side);
        // На замахе корпус отходит от стола, на супер-выпаде подаётся вперёд.
        // Гном стоит за щитом: корпус ближе к линии удара, чем раньше, чтобы
        // вытянутая к щиту рука читалась как хват, а не как доставание.
        float bodyX = side * (PongArena.PADDLE_X
                + (modelShield ? BODY_BEHIND_PADDLE_SHIELD : BODY_BEHIND_PADDLE)
                + BACK_OFFSET)
                + lunge + side * 0.20f * charge;
        // Боковой шаг: корпус покачивается в такт переступанию, щит остаётся
        // на линии удара, поэтому двигается только тело.
        float sway = 0.10f * pose.move()
                * (float) Math.cos(pose.step() * Math.PI * 2d);
        // Щит треллис-модели уже стоит центром на линии ракетки: его rest-поза
        // не входит в bbox модели (см. SkinnedModelData), поэтому корпус не
        // сдвигается вдоль Z. У фолбэка корпус уводится к ближнему краю.
        float sideOffset = modelShield ? 0f : NEAR_SIDE_OFFSET;
        float bodyZ = paddleZ + sideOffset + sway;
        // Ноги стоят на полу: покачивание корпуса в покое даёт сам клип
        // стойки, а код больше не приподнимает бойца над землёй.
        float baseY = GROUND_Y;
        float armReach = SHIELD_ARM_REACH - 0.40f * charge + SUPER_ARM_EXTRA * power;

        if (!modelShield) {
            drawShield(renderer, side, paddleZ, shieldRadius, bash, pose.tilt(),
                    charge, power, timeSeconds, phase);
        }
        // Треллис-модели стоят каждая на своей стороне: игрок — на стороне
        // side < 0, берсерк — на стороне противника side > 0.
        if (side < 0f && renderer.hasAnimatedModel(PLAYER_TRELLIS_MODEL_ID)) {
            drawAnimatedBody(renderer, side, bodyX, baseY, bodyZ, height, pose,
                    PLAYER_TRELLIS_MODEL_ID);
        } else if (side > 0f && renderer.hasAnimatedModel(TRELLIS_MODEL_ID)) {
            drawAnimatedBody(renderer, side, bodyX, baseY, bodyZ, height, pose,
                    TRELLIS_MODEL_ID);
        } else if (renderer.hasAnimatedModel(ANIMATED_MODEL_ID)) {
            drawAnimatedBody(renderer, side, bodyX, baseY, bodyZ, height, pose,
                    ANIMATED_MODEL_ID);
        } else if (renderer.hasModel(STATIC_MODEL_ID)) {
            drawStaticBody(renderer, side, bodyX, baseY, bodyZ, height);
        } else if (renderer.hasAnimatedModel(MODEL_ID)) {
            drawAnimatedBody(renderer, side, bodyX, baseY, bodyZ, height, pose,
                    MODEL_ID);
        } else {
            drawBody(renderer, bodyX, baseY, bodyZ, -side, scale, armReach);
        }
    }

    /**
     * У треллис-моделей щит — часть GLB и уже висит на кисти. Только у
     * фолбэков его приходится рисовать кодом на линии удара.
     */
    private static boolean holdsModelShield(Renderer renderer, float side) {
        return side < 0f
                ? renderer.hasAnimatedModel(PLAYER_TRELLIS_MODEL_ID)
                : renderer.hasAnimatedModel(TRELLIS_MODEL_ID);
    }

    /**
     * Статичный блокаут гнома по референсу: рисуется, если анимированной
     * модели нет, чтобы игра не осталась без гнома.
     */
    private static void drawStaticBody(Renderer renderer, float side,
                                       float bodyX, float baseY, float bodyZ,
                                       float height) {
        // .mesh смотрит в +Z; поворот на ±90° разворачивает её к центру стола.
        float yaw = -side * (float) (Math.PI * 0.5d);
        renderer.drawModel(STATIC_MODEL_ID, bodyX, baseY, bodyZ, yaw, height);
    }

    /**
     * Скелетная модель: базовый клип стойки/шага и перекрытие с кросс-фейдом.
     * Смешивание делает SkinnedModelData.
     */
    private static void drawAnimatedBody(Renderer renderer, float side,
                                         float bodyX, float baseY, float bodyZ,
                                         float height, GnomePose pose,
                                         String modelId) {
        // Модель смотрит в +Z; поворот на ±90° разворачивает её к центру стола.
        float yaw = -side * (float) (Math.PI * 0.5d);
        String clip = legacyClip(modelId, pose.clip());
        String blendClip = legacyClip(modelId, pose.blendClip());
        if (blendClip == null || pose.blend() <= 0f) {
            renderer.drawAnimatedModel(modelId, bodyX, baseY, bodyZ, yaw, height,
                    clip, pose.clipTime());
        } else {
            renderer.drawAnimatedModel(modelId, bodyX, baseY, bodyZ, yaw, height,
                    clip, pose.clipTime(),
                    blendClip, pose.blendTime(), pose.blend());
        }
    }

    /**
     * У треллис-моделей пять клипов оператора, у старых фолбэков — прежние
     * имена. Неизвестное имя в {@code SkinnedModel} молча падает в первый клип,
     * поэтому для фолбэков переводим имена сами: иначе гном-воин и рыцарь
     * потеряли бы стойку, удар и шаг.
     */
    private static String legacyClip(String modelId, String clip) {
        if (clip == null || PLAYER_TRELLIS_MODEL_ID.equals(modelId)
                || TRELLIS_MODEL_ID.equals(modelId)) {
            return clip;
        }
        return switch (clip) {
            case CLIP_IDLE -> "Blocking";
            case CLIP_DEFLECT, CLIP_SUPER_STRIKE -> "Block_Hit";
            case CLIP_MOVE_UP, CLIP_MOVE_DOWN -> "Guard_Shuffle";
            default -> clip;
        };
    }

    private static void drawShield(Renderer renderer, float side, float paddleZ,
                                   float radius, float bash, float tilt,
                                   float charge, float power,
                                   double timeSeconds, float phase) {
        float facing = -side;
        float sway = 0.035f * (float) Math.sin(timeSeconds * 2.3d + phase);
        float x = side * (PongArena.PADDLE_X - 0.02f - 0.22f * bash
                - SUPER_THRUST * power + CHARGE_PULL * charge);
        float y = radius + 0.02f + sway + 0.10f * bash - 0.10f * charge;
        float z = paddleZ;
        // Наклон к гному: положительный tilt двигает верх щита к телу, на
        // замахе щит дополнительно доворачивается к груди.
        float roll = -side * (tilt + CHARGE_TILT * charge);
        float cos = (float) Math.cos(roll);
        float sin = (float) Math.sin(roll);

        // Толстая золотая кромка, поле и утопленное кольцо: щит читается как
        // кованая пластина с рельефом, а не как плоский блин.
        renderer.drawDisc(x, y, z, radius, SHIELD_DEPTH,
                GOLD[0], GOLD[1], GOLD[2], 0.24f, Material.GOLD, true, roll);
        drawTiltedDisc(renderer, x, y, z, facing * 0.02f, 0f, cos, sin, roll,
                radius * 0.97f, 0.19f,
                GOLD[0], GOLD[1], GOLD[2], 0.22f);
        drawTiltedDisc(renderer, x, y, z, facing * 0.04f, 0f, cos, sin, roll,
                radius * 0.84f, 0.17f,
                GOLD_DARK[0], GOLD_DARK[1], GOLD_DARK[2], 0.14f);
        drawTiltedDisc(renderer, x, y, z, facing * 0.06f, 0f, cos, sin, roll,
                radius * 0.76f, 0.15f,
                GOLD[0], GOLD[1], GOLD[2], 0.22f);

        // Золотой крест и выпуклый умбон.
        float crossX = x + facing * 0.14f * cos;
        float crossY = y + facing * 0.14f * sin;
        renderer.drawBox(crossX, crossY, z,
                0.03f, radius * 0.58f, radius * 0.055f,
                GOLD_BRIGHT[0], GOLD_BRIGHT[1], GOLD_BRIGHT[2], 0.26f,
                Material.GOLD, true, roll);
        renderer.drawBox(crossX, crossY, z,
                0.03f, radius * 0.055f, radius * 0.58f,
                GOLD_BRIGHT[0], GOLD_BRIGHT[1], GOLD_BRIGHT[2], 0.26f,
                Material.GOLD, true, roll);
        drawTiltedDisc(renderer, x, y, z, facing * 0.15f, 0f, cos, sin, roll,
                radius * 0.27f, 0.10f,
                GOLD_BRIGHT[0], GOLD_BRIGHT[1], GOLD_BRIGHT[2], 0.26f);
        drawTiltedSphere(renderer, x, y, z, facing * 0.20f, 0f, cos, sin,
                radius * 0.13f,
                GOLD_BRIGHT[0], GOLD_BRIGHT[1], GOLD_BRIGHT[2], 0.28f,
                Material.GOLD);
        drawTiltedSphere(renderer, x, y, z, facing * 0.26f, 0f, cos, sin,
                radius * 0.055f,
                GOLD_DARK[0], GOLD_DARK[1], GOLD_DARK[2], 0.12f,
                Material.GOLD);
        if (bash > 0.01f || power > 0.01f) {
            // Короткий блик на умбоне в момент удара; у супер-удара он крупнее.
            drawTiltedSphere(renderer, x, y, z,
                    facing * (0.30f + 0.16f * power), 0f, cos, sin,
                    radius * (0.055f + 0.05f * power),
                    1.0f, 0.94f, 0.68f, 2.0f * bash + 2.4f * power, Material.NONE);
        }

        // Заклёпки по кромке.
        for (int rivet = 0; rivet < 12; rivet++) {
            double angle = rivet * Math.PI / 6d;
            float dy = (float) Math.cos(angle) * radius * 0.91f;
            float rz = z + (float) Math.sin(angle) * radius * 0.91f;
            float dx = facing * 0.14f;
            renderer.drawSphere(x + dx * cos - dy * sin,
                    y + dx * sin + dy * cos, rz, radius * 0.032f,
                    GOLD_BRIGHT[0], GOLD_BRIGHT[1], GOLD_BRIGHT[2], 0.22f,
                    Material.GOLD);
        }
    }

    private static void drawTiltedDisc(Renderer renderer,
                                       float pivotX, float pivotY, float z,
                                       float dx, float dy, float cos, float sin,
                                       float roll, float radius, float thickness,
                                       float red, float green, float blue,
                                       float emissive) {
        renderer.drawDisc(pivotX + dx * cos - dy * sin,
                pivotY + dx * sin + dy * cos, z, radius, thickness,
                red, green, blue, emissive, Material.GOLD, true, roll);
    }

    private static void drawTiltedSphere(Renderer renderer,
                                         float pivotX, float pivotY, float z,
                                         float dx, float dy, float cos, float sin,
                                         float radius,
                                         float red, float green, float blue,
                                         float emissive, Material material) {
        renderer.drawSphere(pivotX + dx * cos - dy * sin,
                pivotY + dx * sin + dy * cos, z, radius,
                red, green, blue, emissive, material);
    }

    private static void drawBody(Renderer renderer, float bodyX, float baseY,
                                 float bodyZ, float facing, float scale,
                                 float armReach) {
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
        // На замахе рука уходит к груди, на супер-выпаде вытягивается дальше.
        float forearm = 0.55f + (armReach - 0.55f) * 0.5f;
        renderer.drawBox(bodyX + facing * 0.55f * s, baseY + 1.34f * s,
                bodyZ + 0.34f * s,
                0.34f * s, 0.10f * s, 0.11f * s,
                TEAL_DARK[0], TEAL_DARK[1], TEAL_DARK[2], 0f, Material.CLOTH, true);
        renderer.drawBox(bodyX + facing * forearm * s, baseY + 1.34f * s,
                bodyZ + 0.34f * s,
                0.16f * s, 0.12f * s, 0.13f * s,
                GOLD[0], GOLD[1], GOLD[2], 0.08f, Material.GOLD, true);
        renderer.drawSphere(bodyX + facing * armReach * s, baseY + 1.34f * s,
                bodyZ + 0.34f * s, 0.13f * s,
                SKIN[0], SKIN[1], SKIN[2], 0f, Material.NONE);
        renderer.drawBox(bodyX + facing * (armReach - 0.04f) * s,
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
