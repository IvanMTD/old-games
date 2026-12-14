package ru.morgan.oldgames.core.game.pong;

import java.util.ArrayList;
import java.util.List;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import ru.morgan.oldgames.core.game.HudModel;
import ru.morgan.oldgames.core.render.Camera;
import ru.morgan.oldgames.core.render.Hall;
import ru.morgan.oldgames.core.render.Lighting;
import ru.morgan.oldgames.core.render.Material;
import ru.morgan.oldgames.core.render.Renderer;
import ru.morgan.oldgames.core.render.Sprite;
import ru.morgan.oldgames.core.render.WorldScale;

/**
 * 2.5D-подача Понга: зал, гномы-щитоносцы вместо ракеток и огненный мяч. Щиты
 * стоят на линии удара, покачиваются и делают короткий выпад, когда мяч
 * отскакивает от гнома. Мяч в начале матча — тёмное ядро с тлеющим следом; после
 * ударов о щиты или первого супер-удара он разгорается, и за ним тянется
 * огненный шлейф. Мяч летит по дуге: после удара взлетает, падает на стол и
 * отскакивает; супер-удар идёт прямо, без дуги. Тень на столе показывает его
 * положение по столу, чтобы по 2.5D-картинке читалось, куда он летит.
 */
final class PongScene {

    private static final int BALL_LIGHT = Hall.POINT_LIGHT_COUNT;
    /** Тёплый свет огненного очка на ладони мага во время вручения очка. */
    private static final int MAGE_LIGHT = Hall.POINT_LIGHT_COUNT + 1;
    /** Синий отсвет горящих глаз мага. */
    private static final int EYE_LIGHT = Hall.POINT_LIGHT_COUNT + 2;
    /**
     * Дворф-маг на троне: исправленный риг оператора (41 кость) с сидячей
     * позой. Клипы по 59 кадров при 30 fps (≈1,97 с): петля {@code siting
     * pose} (сидячее дыхание), одноразовый {@code fight} в начале каждого
     * розыгрыша и {@code point on left}/{@code point on right} — маг вытягивает
     * левую (+X, правая сторона экрана) или правую (−X, левая сторона экрана)
     * руку с открытой ладонью в сторону забившего.
     */
    private static final String MAGE_MODEL_ID = "dwarf_mage_animated";
    private static final String MAGE_CLIP_IDLE = "siting pose";
    private static final String MAGE_CLIP_FIGHT = "fight";
    private static final String MAGE_CLIP_POINT_LEFT = "point on left";
    private static final String MAGE_CLIP_POINT_RIGHT = "point on right";
    /** Длительность одноразовых клипов мага: 59 интервалов по 30 fps. */
    private static final double MAGE_FIGHT_SECONDS = 59d / 30d;
    /** Рост мага по замеру rest-позы GLB: 1,50 м + 0,30 м по просьбе оператора. */
    private static final float MAGE_REST_HEIGHT = 1.8f;
    private static final float MAGE_HEIGHT = WorldScale.units(1.8f);
    /**
     * Маг сидит ближе к переднему краю сиденья: так он не упирается спиной и
     * колпаком в спинку трона, а плащ уходит внутрь сиденья.
     */
    private static final float MAGE_Z = Hall.THRONE_Z + 0.80f;
    /**
     * Низ сапог в сидячей позе в локальных координатах GLB (метры, рост 1,8 м):
     * по нему пятки ставятся ровно на пьедестал трона.
     */
    private static final float MAGE_BOOT_LOCAL_Y = 0.1994f;
    private static final float MAGE_BASE_Y = Hall.THRONE_PEDESTAL_TOP_Y
            - MAGE_BOOT_LOCAL_Y * (MAGE_HEIGHT / MAGE_REST_HEIGHT);
    /**
     * Ладонь вытянутой руки в локальных координатах glTF (метры, рост 1,8 м)
     * в середине удержания клипов {@code point on left}/{@code point on right}
     * (кадр 30 из 60). X — вправо по экрану, Y — вверх, Z — к камере.
     */
    private static final float PALM_LEFT_X_LOCAL = 0.6415f;
    private static final float PALM_LEFT_Y_LOCAL = 1.1416f;
    private static final float PALM_LEFT_Z_LOCAL = 0.2036f;
    private static final float PALM_RIGHT_X_LOCAL = -0.7609f;
    private static final float PALM_RIGHT_Y_LOCAL = 1.2103f;
    private static final float PALM_RIGHT_Z_LOCAL = 0.1714f;
    /**
     * Глаза мага на лице под полями шляпы (разметка оператора): rest-точка
     * поверхности модели в координатах glTF (метры, рост 1,8 м). Сфера глаза
     * центрируется на поверхности — половина утоплена в лицо, половина видна.
     */
    private static final float EYE_REST_X = 0.036f;
    private static final float EYE_REST_Y = 1.4022f;
    private static final float EYE_REST_Z = 0.2286f;
    /** Радиус глаза в метрах модели (около 3,7 см в диаметре). */
    private static final float EYE_RADIUS_M = 0.0186f;
    /** Кость головы мага в его риге: её поворачиваем вслед за мячом. */
    private static final String MAGE_HEAD_BONE = "root.006";
    /**
     * Ладонь поднятой левой руки мага в rest-координатах GLB (метры): точка
     * привязывается к ближайшей вершине меша и в клипе {@code fight} следует
     * за рукой. Отсюда вырывается пламя и появляется новый мяч.
     */
    private static final float MAGE_HAND_REST_X = 0.5010f;
    private static final float MAGE_HAND_REST_Y = 1.1766f;
    private static final float MAGE_HAND_REST_Z = -0.0295f;
    /** Сколько длится вспышка пламени из руки в начале розыгрыша. */
    private static final float CONJURE_FLAME_SECONDS = 0.9f;
    /** Следящая за мячом голова: пределы поворота и пружина с запаздыванием. */
    private static final float HEAD_YAW_MAX = 0.30f;
    private static final float HEAD_PITCH_DOWN_MAX = 0.22f;
    private static final float HEAD_PITCH_UP_MAX = 0.10f;
    private static final float HEAD_STIFFNESS = 24f;
    private static final float HEAD_DAMPING = 2f * (float) Math.sqrt(HEAD_STIFFNESS);
    /** Высота и глубина головы мага в мировых координатах для наведения. */
    private static final float HEAD_WORLD_Y = MAGE_BASE_Y
            + 1.35f * (MAGE_HEIGHT / MAGE_REST_HEIGHT);
    private static final float HEAD_WORLD_Z = MAGE_Z
            + 0.07f * (MAGE_HEIGHT / MAGE_REST_HEIGHT);
    /**
     * Запасные координаты глаз в сидячей позе (glTF, метры) — если модель не
     * нарисована или платформа не умеет вернуть скиннингованную точку.
     */
    private static final float EYE_X_LOCAL = 0.036f;
    private static final float EYE_Y_LOCAL = 1.3956f;
    private static final float EYE_Z_LOCAL = 0.1488f;
    /** Сколько искр летит от каждого глаза. */
    private static final int EYE_SPARKS = 10;
    /** Тлеющий след холодного мяча: короткий и тусклый, без пламени. */
    private static final float TRAIL_LIFE = 0.42f;
    private static final float TRAIL_STEP = 0.11f;
    /** Горящий мяч оставляет длинный огненный шлейф. */
    private static final float BURN_TRAIL_LIFE = 0.62f;
    private static final float BURN_TRAIL_STEP = 0.085f;
    /** Супер-мяч оставляет дольше живущий и плотный шлейф. */
    private static final float SUPER_TRAIL_LIFE = 1.05f;
    private static final float SUPER_TRAIL_STEP = 0.05f;
    private static final int MAX_TRAIL = 160;
    private static final Vector3f BALL_COLOR = new Vector3f(1.0f, 0.55f, 0.16f);
    /**
     * Свет огненного мяча — главный в зале: он один строит тени канделябров,
     * колонн, стола и гномов и освещает весь зал, поэтому радиус 52 достаёт до
     * канделябров и дальних стен. Свечи лишь чуть горят и теней не дают.
     */
    private static final float BALL_LIGHT_RADIUS = 52f;
    /** Разгоревшийся мяч — очень яркий: зал живёт его светом и его тенями. */
    private static final float BALL_LIGHT_GAIN = 7.0f;
    /** Доля яркости холодного ядра: до разжигания зал освещён слабо. */
    private static final float BALL_LIGHT_COLD = 0.16f;
    /** Линия, на которой мяч касается ракетки: здесь же стоит плоскость щита. */
    private static final float CONTACT_X = PongArena.PADDLE_X
            - PongArena.PADDLE_HALF_THICKNESS - PongArena.BALL_RADIUS;
    private static final float BASH_DECAY = 3.4f;
    /**
     * Тень на столе лежит чуть выше столешницы и центральной линии: иначе она
     * проваливается в дерево и режется полосой разметки.
     */
    private static final float SHADOW_LAYER_Y = 0.08f;
    /** Размер пятна тени при мяче у стола; выше мяч — пятно шире и бледнее. */
    private static final float SHADOW_SIZE = 1.25f;
    /** Жизнь голубой волны от удара мяча о «магическую» стенку. */
    private static final float RIPPLE_LIFE = 0.55f;
    /** Разлёт кольца волны: размер спрайта в конце жизни. */
    private static final float RIPPLE_SPREAD = 3.4f;
    /** За краем стола тени уже не на что падать. */
    private static final float SHADOW_MAX_X = 10.45f;
    private static final float SHADOW_MAX_Z = 6.45f;
    /**
     * Клипы {@code beating} и {@code super strike} — по 40 кадров при 30 fps
     * (1,33 с). Клип играет один раз от начала до конца, поэтому у отбивания и
     * супер-удара свои таймеры, а {@code bash} остаётся физикой щита.
     */
    private static final float DEFLECT_ANIMATION_SECONDS = 40f / 30f;
    private static final float SUPER_ANIMATION_SECONDS = 40f / 30f;
    /** Клипы шага {@code move up}/{@code move down} — 20 кадров, 0,67 с. */
    private static final float SHUFFLE_CYCLE_SECONDS = 20f / 30f;
    private static final float SHUFFLE_DISTANCE = 1.2f;
    private static final float SHUFFLE_MAX_RATE = 2.6f;
    private static final float MOVE_SPEED_THRESHOLD = 0.25f;
    private static final float MOVE_BLEND_RATE = 9f;
    private static final float TILT_STIFFNESS = 150f;
    private static final float TILT_DAMPING = 14f;
    private static final float TILT_IMPULSE = 2.4f;
    private static final float TILT_MAX = 0.22f;
    private static final float CHARGE_RATE = 14f;
    private static final float SUPER_BASH_DECAY = 2.0f;

    private record TrailPoint(float x, float y, float z, double born, float life) {
    }

    /** Точка удара мяча о «магическую» стенку: там расходится волна. */
    private record WallRipple(float x, float y, float z, double born) {
    }

    private final Hall hall = new Hall();
    private final List<TrailPoint> trail = new ArrayList<>();
    private final List<WallRipple> ripples = new ArrayList<>();
    private final Lighting.PointLight ballLight = new Lighting.PointLight(
            new Vector3f(), new Vector3f(BALL_COLOR), BALL_LIGHT_RADIUS);
    private final Lighting.PointLight mageLight = new Lighting.PointLight(
            new Vector3f(), new Vector3f(), 18f);
    private final Lighting.PointLight eyeLight = new Lighting.PointLight(
            new Vector3f(), new Vector3f(), 14f);
    private final Vector3f eyeLeft = new Vector3f();
    private final Vector3f eyeRight = new Vector3f();
    private final Vector3f mageHand = new Vector3f(PongArena.CONJURE_X,
            PongArena.CONJURE_Y, PongArena.CONJURE_Z);
    private float headYaw;
    private float headYawVelocity;
    private float headPitch;
    private float headPitchVelocity;
    private final Matrix4f projectView = new Matrix4f();
    private final Matrix4f projectProj = new Matrix4f();
    private final Vector4f projectClip = new Vector4f();
    private int awardScorer;
    private double awardStartTime = Double.NaN;
    private double fightStartTime = Double.NaN;
    private float anchorX = 0.5f;
    private float anchorY = 0.5f;
    private final GnomeState left = new GnomeState(-1f);
    private final GnomeState right = new GnomeState(1f);
    private final PongCamera camera = new PongCamera();
    private boolean hasLast;
    private float lastX;
    private float lastY;
    private boolean hasPreviousFrame;
    private double previousTime;
    /** Время последнего кадра: волна рождается в момент удара, а не рендера. */
    private double lastRenderTime;

    PongScene() {
        // В игре свечи лишь чуть горят, а единственный источник теней —
        // огненный мяч: тени канделябров, колонн, стола и гномов идут от него.
        hall.candleFillLight(true);
        hall.lighting().setPointShadowGroup(BALL_LIGHT, 0);
        hall.lighting().setPointLight(MAGE_LIGHT, mageLight);
        hall.lighting().setPointLight(EYE_LIGHT, eyeLight);
    }

    void render(Renderer renderer, float ballX, float ballHeight, float ballY,
                float playerY, float aiY, float paddleHalfHeight, double timeSeconds,
                boolean superShot, boolean burning) {
        render(renderer, ballX, ballHeight, ballY, playerY, aiY, paddleHalfHeight,
                timeSeconds, superShot, burning, true);
    }

    void render(Renderer renderer, float ballX, float ballHeight, float ballY,
                float playerY, float aiY, float paddleHalfHeight, double timeSeconds,
                boolean superShot, boolean burning, boolean ballVisible) {
        lastRenderTime = timeSeconds;
        float dt = hasPreviousFrame
                ? (float) (timeSeconds - previousTime) : 0f;
        dt = Math.max(0f, Math.min(0.1f, dt));
        updateHeadLook(ballX, ballHeight, ballY, dt);
        updateBallLight(ballX, ballHeight, ballY, timeSeconds, superShot, burning);
        if (ballVisible) {
            updateTrail(ballX, ballHeight, ballY, timeSeconds, superShot, burning);
        } else {
            trail.clear();
            hasLast = false;
        }
        camera.update(ballX, dt);
        hall.setupPongCamera(camera.yaw(), camera.lift());
        left.update(dt, playerY);
        right.update(dt, aiY);
        previousTime = timeSeconds;
        hasPreviousFrame = true;
        hall.draw(renderer, timeSeconds);
        drawMage(renderer, timeSeconds);

        // Вместо деревянных ракеток — гномы со щитами. Радиус щита повторяет
        // высоту ракетки уровня, чтобы мяч визуально попадал в щит.
        float shieldRadius = paddleHalfHeight + 0.15f;
        PongGnome.draw(renderer, -1f, playerY, shieldRadius,
                left.pose(timeSeconds), timeSeconds);
        PongGnome.draw(renderer, 1f, aiY, shieldRadius,
                right.pose(timeSeconds), timeSeconds);
        drawBashSparks(renderer);
        drawWallRipples(renderer, timeSeconds);

        if (!ballVisible) {
            return;
        }
        drawBallShadow(renderer, ballX, ballHeight, ballY);
        drawTrail(renderer, timeSeconds);
        drawFireball(renderer, ballX, ballHeight, ballY, timeSeconds, superShot,
                burning);
    }

    /**
     * Маг следит головой за мячом с небольшим запаздыванием: цель — угол на
     * мяч от лица мага, ограниченный парой десятков градусов, а пружина
     * критически задемпфирована, как у камеры. Пока мяча нет (отсчёт), голова
     * спокойно смотрит в центр арены.
     */
    private void updateHeadLook(float ballX, float ballHeight, float ballY, float dt) {
        float dx = ballX;
        float dz = ballY - HEAD_WORLD_Z;
        float horizontal = (float) Math.sqrt(dx * dx + dz * dz);
        float targetYaw = clamp((float) Math.atan2(dx, Math.max(2.5f, dz)),
                -HEAD_YAW_MAX, HEAD_YAW_MAX);
        float targetPitch = clamp((float) Math.atan2(HEAD_WORLD_Y - ballHeight,
                Math.max(1e-3f, horizontal)),
                -HEAD_PITCH_UP_MAX, HEAD_PITCH_DOWN_MAX);
        float yawAccel = (targetYaw - headYaw) * HEAD_STIFFNESS
                - headYawVelocity * HEAD_DAMPING;
        headYawVelocity += yawAccel * dt;
        headYaw += headYawVelocity * dt;
        headYaw = clamp(headYaw, -HEAD_YAW_MAX, HEAD_YAW_MAX);
        float pitchAccel = (targetPitch - headPitch) * HEAD_STIFFNESS
                - headPitchVelocity * HEAD_DAMPING;
        headPitchVelocity += pitchAccel * dt;
        headPitch += headPitchVelocity * dt;
        headPitch = clamp(headPitch, -HEAD_PITCH_UP_MAX, HEAD_PITCH_DOWN_MAX);
    }

    /** Короткая вспышка искр на кромке щита в момент отбивания. */
    private void drawBashSparks(Renderer renderer) {
        drawBashSpark(renderer, -1f, left.bash, left.bashZ, left.superBash);
        drawBashSpark(renderer, 1f, right.bash, right.bashZ, right.superBash);
    }

    private void drawBashSpark(Renderer renderer, float side, float bash, float z,
                               float power) {
        if (bash <= 0f) {
            return;
        }
        float life = 1f - bash;
        float x = side * (CONTACT_X + 0.20f);
        int sparks = power > 0.01f ? 12 : 7;
        float spreadScale = power > 0.01f ? 1.4f : 1f;
        for (int spark = 0; spark < sparks; spark++) {
            float angle = spark * 0.93f + 0.4f;
            float spread = (0.36f + life * 0.80f) * spreadScale;
            renderer.drawSprite(
                    x + side * spread * 0.15f,
                    PongArena.BALL_CENTER_Y + (float) Math.sin(angle) * spread,
                    z + (float) Math.cos(angle) * spread,
                    0.10f, 0.10f, Sprite.GLOW,
                    1.0f, 0.90f, 0.60f, 0.75f * bash);
        }
    }

    /**
     * Голубые волны от удара о стенку: кольцо расходится по плоскости стенки
     * и гаснет, а в точке касания вспыхивает свет. Без этой подсказки отскок
     * от невидимой стенки выглядел как поворот мяча в воздухе.
     */
    private void drawWallRipples(Renderer renderer, double timeSeconds) {
        while (!ripples.isEmpty()
                && timeSeconds - ripples.get(0).born() > RIPPLE_LIFE) {
            ripples.remove(0);
        }
        for (WallRipple ripple : ripples) {
            float t = (float) ((timeSeconds - ripple.born()) / RIPPLE_LIFE);
            float fade = Math.max(0f, 1f - t);
            float size = 0.9f + t * RIPPLE_SPREAD;
            // Плоский спрайт в плоскости XY: волна лежит на плоскости стенки.
            renderer.drawSpriteFlat(ripple.x(), ripple.y(), ripple.z(),
                    size, size, Sprite.WAVE,
                    0.35f, 0.72f, 1.0f, 0.85f * fade * fade);
            renderer.drawSpriteFlat(ripple.x(), ripple.y(), ripple.z(),
                    size * 0.62f, size * 0.62f, Sprite.WAVE,
                    0.55f, 0.85f, 1.0f, 0.55f * fade * fade);
            // Вспышка ровно в точке касания.
            float flash = 0.5f * fade + 0.2f;
            renderer.drawSprite(ripple.x(), ripple.y(), ripple.z(),
                    flash, flash, Sprite.GLOW,
                    0.45f, 0.78f, 1.0f, 0.75f * fade);
        }
    }

    /**
     * Тень на столе под мячом: показывает, где мяч находится по столу, пока
     * он летит по дуге. Чем выше мяч, тем шире и бледнее пятно — по нему
     * читается высота.
     */
    private void drawBallShadow(Renderer renderer, float ballX,
                                float ballHeight, float ballY) {
        if (Math.abs(ballX) > SHADOW_MAX_X || Math.abs(ballY) > SHADOW_MAX_Z) {
            // Гол или полёт из руки мага: мяч вне стола, падать тени некуда.
            return;
        }
        float lift = Math.max(0f, ballHeight - PongArena.BALL_GROUND_Y);
        float spread = 1f + lift * 0.12f;
        float alpha = 0.72f / (1f + lift * 0.16f);
        renderer.drawShadow(ballX, SHADOW_LAYER_Y, ballY,
                SHADOW_SIZE * spread, SHADOW_SIZE * spread,
                0f, 0f, 0f, alpha);
    }

    /** Удар мяча о «магическую» стенку сверху или снизу: там расходится волна. */
    void onWallHit(float ballX, float ballHeight, float wallZ) {
        ripples.add(new WallRipple(ballX, ballHeight, wallZ, lastRenderTime));
    }

    /**
     * Мяч отскочил от столешницы: доска на миг наклоняется в сторону упавшего
     * мяча и пружиной возвращается ровно. Геймплей от этого не меняется —
     * это только подача «стол висит в воздухе».
     */
    void onTableHit(float ballX, float ballZ, float strength) {
        hall.tableHit(ballX, ballZ, strength);
    }

    /**
     * Точный удар мяча по щиту из игровой логики ({@code bounceOffPaddle}).
     * {@code direction > 0} — левый гном (мяч уходит вправо), иначе правый.
     */
    void onPaddleHit(float direction, float hitY) {
        if (direction > 0f) {
            left.hit(hitY);
        } else {
            right.hit(hitY);
        }
    }

    /** Пробел в поле удара: гном отводит щит к груди и готовит выпад. */
    void onSuperArmed() {
        left.arm();
    }

    /** Супер-удар: щит резко раскрывается, гном подаётся вперёд. */
    void onSuperStrike(float hitY) {
        left.superHit(hitY);
    }

    /** Замах не дошёл до контакта (гол, подача, смена раунда). */
    void onSuperCancelled() {
        left.cancelCharge();
    }

    /**
     * Гол забит: маг поднимает руку со стороны того, кому присуждено очко
     * (scorer > 0 — игрок слева, scorer < 0 — соперник справа). Клип идёт с
     * момента {@code timeSeconds}; огненное очко и счёт синхронизированы с ним
     * через {@link HudModel}.
     */
    void onGoal(int scorer, double timeSeconds) {
        awardScorer = scorer;
        awardStartTime = timeSeconds;
    }

    /**
     * Начало розыгрыша: маг один раз играет клип {@code fight}, из поднятой
     * руки вырывается пламя, и в ладони вспыхивает новый мяч.
     */
    void onRoundStart(double timeSeconds) {
        fightStartTime = timeSeconds;
    }

    /** Куда сейчас смотрит голова мага (для тестов). */
    float headYaw() {
        return headYaw;
    }

    float headPitch() {
        return headPitch;
    }

    /** Экранная точка ладони мага (доли окна) для огненного очка. */
    float awardAnchorX() {
        return anchorX;
    }

    float awardAnchorY() {
        return anchorY;
    }

    private void drawMage(Renderer renderer, double timeSeconds) {
        double elapsed = Double.isNaN(awardStartTime)
                ? -1d : timeSeconds - awardStartTime;
        boolean granting = awardScorer != 0 && elapsed >= 0d
                && elapsed < HudModel.AWARD_TOTAL_SECONDS;
        if (granting) {
            projectAwardAnchor(renderer, awardScorer);
        }
        String clip = MAGE_CLIP_IDLE;
        double clipTime = timeSeconds;
        if (granting) {
            // Сторона экрана: игрок слева — правая рука мага (локальный
            // −X), соперник справа — левая (+X).
            clip = awardScorer > 0 ? MAGE_CLIP_POINT_RIGHT : MAGE_CLIP_POINT_LEFT;
            clipTime = elapsed;
        } else {
            double fightElapsed = Double.isNaN(fightStartTime)
                    ? -1d : timeSeconds - fightStartTime;
            if (fightElapsed >= 0d && fightElapsed < MAGE_FIGHT_SECONDS) {
                clip = MAGE_CLIP_FIGHT;
                clipTime = fightElapsed;
            } else if (fightElapsed >= MAGE_FIGHT_SECONDS) {
                // Клип боя вернулся в сидячую позу — idle начинается с неё.
                clipTime = fightElapsed - MAGE_FIGHT_SECONDS;
            }
        }
        boolean drawn = renderer.hasAnimatedModel(MAGE_MODEL_ID);
        if (drawn) {
            renderer.drawAnimatedModel(MAGE_MODEL_ID, 0f, MAGE_BASE_Y, MAGE_Z,
                    0f, MAGE_HEIGHT, clip, clipTime,
                    MAGE_HEAD_BONE, headYaw, headPitch);
        }
        resolveEyePositions(renderer, drawn);
        resolveMageHand(renderer, drawn);
        updateMageLights(granting ? awardScorer : 0, granting ? elapsed : 0d,
                timeSeconds);
        drawMageEyes(renderer, timeSeconds);
        drawConjureFlame(renderer, timeSeconds);
    }

    /**
     * Мировая точка ладони поднятой руки мага в текущем клипе: привязана к
     * вершине меша, как и глаза. Без платформы скиннинга — запасная точка
     * создания мяча у руки.
     */
    private void resolveMageHand(Renderer renderer, boolean drawn) {
        if (drawn && renderer.animatedSurfacePoint(MAGE_MODEL_ID,
                MAGE_HAND_REST_X, MAGE_HAND_REST_Y, MAGE_HAND_REST_Z, mageHand)) {
            return;
        }
        mageHand.set(PongArena.CONJURE_X, PongArena.CONJURE_Y, PongArena.CONJURE_Z);
    }

    /**
     * Пламя из поднятой руки мага в начале розыгрыша: ореол, языки огня и
     * рой искр, вылетающих из ладони. Живёт первую часть розыгрыша —
     * пока маг создаёт новый мяч и отпускает его в центр арены.
     */
    private void drawConjureFlame(Renderer renderer, double timeSeconds) {
        float envelope = conjureEnvelope(timeSeconds);
        if (envelope <= 0f) {
            return;
        }
        double rawElapsed = timeSeconds - fightStartTime;
        float elapsed = (float) Math.max(0d, rawElapsed);
        float t = (float) timeSeconds;
        float flicker = 0.84f + 0.10f * (float) Math.sin(t * 19.3d)
                + 0.06f * (float) Math.sin(t * 31.7d + 0.8d);
        float grow = 0.45f + 0.55f * smoothstep(0f, 0.18f, elapsed);
        float hx = mageHand.x;
        float hy = mageHand.y;
        // Пламя вырывается перед ладонью (к камере), а не внутри корпуса:
        // спрайты с глубиной иначе прячутся за рукой и плащом мага.
        float hz = mageHand.z + 0.95f;

        // Тёплый ореол вокруг ладони и яркое ядро пламени.
        renderer.drawSprite(hx, hy + 0.08f, hz,
                1.70f * grow, 1.45f * grow, Sprite.GLOW,
                1.0f, 0.45f, 0.12f, 0.75f * envelope * flicker);
        renderer.drawSprite(hx, hy, hz + 0.02f,
                0.70f * grow, 0.70f * grow, Sprite.GLOW,
                1.0f, 0.84f, 0.44f, 0.90f * envelope);

        // Языки пламени вырываются вверх и в стороны от ладони.
        renderer.drawSprite(hx, hy + 0.42f * grow, hz,
                0.86f * grow, 1.65f * grow * flicker, Sprite.FLAME,
                1.0f, 0.55f, 0.14f, 0.94f * envelope);
        renderer.drawSprite(hx - 0.16f, hy + 0.24f * grow, hz + 0.02f,
                0.54f * grow, 1.05f * grow, Sprite.FLAME,
                1.0f, 0.78f, 0.34f, 0.86f * envelope);
        renderer.drawSprite(hx + 0.20f, hy + 0.30f * grow, hz,
                0.48f * grow, 0.96f * grow * flicker, Sprite.FLAME,
                1.0f, 0.68f, 0.24f, 0.82f * envelope);
        renderer.drawSprite(hx + 0.02f, hy + 0.16f, hz + 0.05f,
                0.38f * grow, 0.74f * grow, Sprite.FLAME,
                1.0f, 0.94f, 0.60f, 0.86f * envelope);

        // Искры: детерминированный рой, вылетающий из ладони вверх и в стороны.
        for (int i = 0; i < 14; i++) {
            float seed = 17f + i * 23.0f;
            float phase = hash01(seed, 12.9898d, 43758.5453d);
            float speed = 0.80f + 0.60f * hash01(seed, 78.233d, 12345.678d);
            float progress = frac(elapsed * speed + phase);
            float angle = (float) (phase * Math.PI * 2d);
            float dist = 0.15f + 0.95f * progress;
            float sx = hx + (float) Math.cos(angle) * dist * 0.85f;
            float sy = hy + 0.06f + dist * (0.65f + 0.55f * progress);
            float sz = hz + (float) Math.sin(angle) * dist * 0.34f;
            float size = 0.100f * (1f - 0.45f * progress) + 0.02f;
            float alpha = (1f - progress) * envelope * 0.92f;
            float white = hash01(seed, 91.7d, 9182.73d);
            renderer.drawSprite(sx, sy, sz, size, size, Sprite.GLOW,
                    1.0f, 0.55f + 0.32f * white, 0.16f + 0.28f * white, alpha);
        }
    }

    /** Яркость вспышки пламени из руки в начале розыгрыша (0..1). */
    private float conjureEnvelope(double timeSeconds) {
        if (Double.isNaN(fightStartTime)) {
            return 0f;
        }
        double rawElapsed = timeSeconds - fightStartTime;
        if (rawElapsed < 0d || rawElapsed >= CONJURE_FLAME_SECONDS) {
            return 0f;
        }
        float elapsed = (float) rawElapsed;
        float rise = smoothstep(0f, 0.12f, elapsed);
        float fade = 1f - smoothstep(CONJURE_FLAME_SECONDS * 0.45f,
                CONJURE_FLAME_SECONDS, elapsed);
        return rise * fade;
    }

    /**
     * Мировые центры глаз: точки на лице, привязанные к скиннингу модели в
     * текущем клипе, чтобы глаза не отставали от головы в fight/point. Если
     * модель не нарисована или платформа не умеет скиннинг — берём запасные
     * координаты сидячей позы.
     */
    private void resolveEyePositions(Renderer renderer, boolean drawn) {
        float scale = MAGE_HEIGHT / MAGE_REST_HEIGHT;
        if (drawn
                && renderer.animatedSurfacePoint(MAGE_MODEL_ID,
                        -EYE_REST_X, EYE_REST_Y, EYE_REST_Z, eyeLeft)
                && renderer.animatedSurfacePoint(MAGE_MODEL_ID,
                        EYE_REST_X, EYE_REST_Y, EYE_REST_Z, eyeRight)) {
            return;
        }
        float y = MAGE_BASE_Y + EYE_Y_LOCAL * scale;
        float z = MAGE_Z + EYE_Z_LOCAL * scale;
        eyeLeft.set(-EYE_X_LOCAL * scale, y, z);
        eyeRight.set(EYE_X_LOCAL * scale, y, z);
    }

    /**
     * Горящие синим глаза мага: пара светящихся сфер, утопленных наполовину в
     * лицо, яркие ореолы и язычки синего пламени (видно издалека), плюс
     * летящие вверх и в стороны голубые искры. Горят всё время, с лёгким
     * мерцанием.
     */
    private void drawMageEyes(Renderer renderer, double timeSeconds) {
        float scale = MAGE_HEIGHT / MAGE_REST_HEIGHT;
        float radius = EYE_RADIUS_M * scale;
        float t = (float) timeSeconds;
        float midFlicker = 0.82f + 0.10f * (float) Math.sin(t * 9.3d)
                + 0.08f * (float) Math.sin(t * 17.1d + 0.7d);
        // Общее голубое сияние лица, чтобы глаза читались издалека; слабое,
        // чтобы два глаза не сливались в одно белое пятно.
        renderer.drawSprite((eyeLeft.x + eyeRight.x) * 0.5f,
                (eyeLeft.y + eyeRight.y) * 0.5f,
                (eyeLeft.z + eyeRight.z) * 0.5f + 0.12f,
                0.80f, 0.62f, Sprite.GLOW, 0.04f, 0.26f, 1.0f,
                0.16f * midFlicker);
        for (int side = -1; side <= 1; side += 2) {
            Vector3f eye = side < 0 ? eyeLeft : eyeRight;
            float flicker = 0.82f + 0.10f * (float) Math.sin(t * 11.3d + side)
                    + 0.08f * (float) Math.sin(t * 19.7d + side * 2.1d);
            // Сфера глаза: центр на поверхности лица — половина утоплена в меш.
            renderer.drawSphere(eye.x, eye.y, eye.z, radius,
                    0.08f, 0.48f, 1.0f, 3.4f, Material.NONE, false);
            // Ореол: насыщенный синий у глаза и яркая голубая середина.
            renderer.drawSprite(eye.x, eye.y, eye.z + 0.06f, 0.38f, 0.31f,
                    Sprite.GLOW, 0.04f, 0.28f, 1.0f, 0.55f * flicker);
            renderer.drawSprite(eye.x, eye.y, eye.z + 0.07f, 0.19f, 0.155f,
                    Sprite.GLOW, 0.08f, 0.46f, 1.0f, 0.85f * flicker);
            renderer.drawSprite(eye.x, eye.y, eye.z + 0.08f, 0.075f, 0.062f,
                    Sprite.GLOW, 0.45f, 0.85f, 1.0f, 0.92f);
            // Синие язычки пламени над глазами.
            renderer.drawSprite(eye.x, eye.y + 0.13f, eye.z + 0.04f,
                    0.085f, 0.24f, Sprite.FLAME, 0.08f, 0.40f, 1.0f,
                    0.50f * flicker);
            renderer.drawSprite(eye.x, eye.y + 0.21f + 0.03f * flicker,
                    eye.z + 0.04f, 0.05f, 0.13f, Sprite.GLOW,
                    0.20f, 0.58f, 1.0f, 0.40f * flicker);
            // Искры: детерминированный рой, летящий вверх и в стороны.
            for (int i = 0; i < EYE_SPARKS; i++) {
                float seed = side * 37.0f + i * 17.0f;
                float phase = hash01(seed, 12.9898d, 43758.5453d);
                float speed = 0.55f + 0.45f * hash01(seed, 78.233d, 12345.678d);
                float progress = frac(t * speed + phase);
                float angle = (float) (phase * Math.PI * 2d);
                float dirX = side * 0.45f + 0.85f * (float) Math.cos(angle);
                float rise = 0.75f + 0.55f * hash01(seed, 39.425d, 2718.2818d);
                float dist = 0.12f + 0.95f * progress;
                float sx = eye.x + dirX * dist;
                float sy = eye.y + 0.04f + rise * progress
                        - 0.12f * progress * progress;
                float sz = eye.z + 0.10f + 0.16f * progress;
                float size = 0.105f * (1f - 0.50f * progress) + 0.022f;
                float alpha = Math.max(0f, (1f - progress)
                        * (0.78f + 0.22f * (float) Math.sin(t * 23d + i * 1.7d)));
                float white = hash01(seed, 91.7d, 9182.73d);
                renderer.drawSprite(sx, sy, sz, size, size, Sprite.GLOW,
                        0.28f + 0.52f * white, 0.72f + 0.22f * white, 1.0f,
                        alpha);
                if (white > 0.55f) {
                    // Горячая искорка-ядро у части искр.
                    renderer.drawSprite(sx, sy, sz + 0.01f, size * 0.45f,
                            size * 0.45f, Sprite.GLOW, 0.88f, 0.97f, 1.0f,
                            alpha);
                }
            }
        }
    }

    private static float hash01(float seed, double factor, double scale) {
        return frac((float) (Math.abs(Math.sin(seed * factor) * scale)));
    }

    private static float frac(float value) {
        return value - (float) Math.floor(value);
    }

    private void updateMageLights(int scorer, double elapsed, double timeSeconds) {
        float scale = MAGE_HEIGHT / MAGE_REST_HEIGHT;
        float t = (float) timeSeconds;
        if (scorer != 0) {
            float x = palmX(scorer) * scale;
            float y = MAGE_BASE_Y + palmY(scorer) * scale;
            float z = MAGE_Z + palmZ(scorer) * scale;
            mageLight.position().set(x, y + 0.18f, z + 0.12f);
            float rise = smoothstep(0.04f, 0.34f, (float) elapsed);
            float fade = 1f - smoothstep(HudModel.AWARD_ARRIVAL_SECONDS,
                    HudModel.AWARD_TOTAL_SECONDS, (float) elapsed);
            float flicker = 0.82f + 0.12f * (float) Math.sin(t * 17.3d)
                    + 0.06f * (float) Math.sin(t * 29.1d + 1.2d);
            mageLight.color().set(1.0f, 0.42f, 0.10f)
                    .mul(1.8f * rise * fade * flicker);
        } else {
            float conjure = conjureEnvelope(timeSeconds);
            if (conjure > 0f) {
                mageLight.position().set(mageHand.x, mageHand.y + 0.18f,
                        mageHand.z + 0.12f);
                float flicker = 0.82f + 0.12f * (float) Math.sin(t * 17.3d)
                        + 0.06f * (float) Math.sin(t * 29.1d + 1.2d);
                mageLight.color().set(1.0f, 0.48f, 0.12f)
                        .mul(2.6f * conjure * flicker);
            } else {
                mageLight.color().set(0f, 0f, 0f);
            }
        }
        float eyeFlicker = 0.80f + 0.12f * (float) Math.sin(t * 9.3d)
                + 0.08f * (float) Math.sin(t * 17.1d + 0.7d);
        eyeLight.position().set((eyeLeft.x + eyeRight.x) * 0.5f,
                (eyeLeft.y + eyeRight.y) * 0.5f + 0.02f,
                (eyeLeft.z + eyeRight.z) * 0.5f + 0.30f);
        eyeLight.color().set(0.16f, 0.48f, 1.0f).mul(1.25f * eyeFlicker);
    }

    /** Ладонь указывающей руки мага: игрок слева — правая рука (−X),
     * соперник справа — левая (+X). */
    private static float palmX(int scorer) {
        return scorer > 0 ? PALM_RIGHT_X_LOCAL : PALM_LEFT_X_LOCAL;
    }

    private static float palmY(int scorer) {
        return scorer > 0 ? PALM_RIGHT_Y_LOCAL : PALM_LEFT_Y_LOCAL;
    }

    private static float palmZ(int scorer) {
        return scorer > 0 ? PALM_RIGHT_Z_LOCAL : PALM_LEFT_Z_LOCAL;
    }

    /** Проецирует ладонь вытянутой руки мага в экранные доли окна. */
    private void projectAwardAnchor(Renderer renderer, int scorer) {
        float scale = MAGE_HEIGHT / MAGE_REST_HEIGHT;
        float handX = palmX(scorer) * scale;
        float handY = MAGE_BASE_Y + palmY(scorer) * scale;
        float handZ = MAGE_Z + palmZ(scorer) * scale;
        Camera cam = hall.camera();
        cam.view(projectView);
        float aspect = renderer.viewAspect();
        if (!(aspect > 0.05f) || aspect > 50f) {
            aspect = 16f / 9f;
        }
        cam.projection(aspect, projectProj);
        projectClip.set(handX, handY, handZ, 1f).mul(projectView).mul(projectProj);
        if (projectClip.w > 1e-4f) {
            float ndcX = projectClip.x / projectClip.w;
            float ndcY = projectClip.y / projectClip.w;
            anchorX = Math.max(0f, Math.min(1f, (ndcX + 1f) * 0.5f));
            anchorY = Math.max(0f, Math.min(1f, (1f - ndcY) * 0.5f));
        }
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    private static float smoothstep(float edge0, float edge1, float value) {
        if (edge1 <= edge0) {
            return value >= edge1 ? 1f : 0f;
        }
        float k = Math.max(0f, Math.min(1f, (value - edge0) / (edge1 - edge0)));
        return k * k * (3f - 2f * k);
    }

    /** Сколько точек шлейфа живо сейчас (для тестов). */
    int trailSize() {
        return trail.size();
    }

    /** Крен столешницы от ударов мяча (для тестов). */
    float tableTiltRoll() {
        return hall.tableTiltRoll();
    }

    /** Тангаж столешницы от ударов мяча (для тестов). */
    float tableTiltPitch() {
        return hall.tableTiltPitch();
    }

    /** Состояние одного гнома: выпад/наклон, фаза шага и клипы анимации. */
    private static final class GnomeState {
        private float bash;
        private float bashZ;
        private float superBash;
        private float tilt;
        private float tiltVelocity;
        private float phase;
        private float moveBlend;
        private float charge;
        private float chargeTarget;
        private float lastZ = Float.NaN;
        /** Направление последнего шага: +1 — вниз по экрану, -1 — вверх. */
        private float moveDirection = -1f;
        /** Время клипа отбивания; больше длительности — клип не играет. */
        private float deflectTime = Float.POSITIVE_INFINITY;
        /** Время клипа супер-удара; больше длительности — клип не играет. */
        private float superTime = Float.POSITIVE_INFINITY;
        /** Сторона гнома: -1 — игрок, +1 — противник (влияет на шаг). */
        private final float side;

        private GnomeState(float side) {
            this.side = side;
        }

        private void hit(float hitY) {
            bash = 1f;
            bashZ = hitY;
            deflectTime = 0f;
            // Импульс наклоняет щит к телу; пружина возвращает его обратно.
            tiltVelocity += TILT_IMPULSE;
        }

        private void superHit(float hitY) {
            bash = 1f;
            bashZ = hitY;
            superBash = 1f;
            charge = 0f;
            chargeTarget = 0f;
            // Супер-удар перекрывает обычное отбивание своим клипом.
            deflectTime = Float.POSITIVE_INFINITY;
            superTime = 0f;
            tiltVelocity += TILT_IMPULSE * 1.7f;
        }

        private void arm() {
            chargeTarget = 1f;
        }

        private void cancelCharge() {
            chargeTarget = 0f;
        }

        private void update(float dt, float paddleZ) {
            if (Float.isNaN(lastZ)) {
                lastZ = paddleZ;
            }
            float dz = paddleZ - lastZ;
            lastZ = paddleZ;
            float safeDt = Math.max(dt, 1e-4f);
            float speed = Math.abs(dz) / safeDt;
            float target = speed > MOVE_SPEED_THRESHOLD ? 1f : 0f;
            moveBlend += (target - moveBlend) * Math.min(1f, safeDt * MOVE_BLEND_RATE);
            moveBlend = Math.max(0f, Math.min(1f, moveBlend));
            if (moveBlend > 0.01f) {
                // Шаг выбирается по знаку хода ракетки: вверх по экрану — W.
                if (Math.abs(dz) > 1e-5f) {
                    moveDirection = dz >= 0f ? 1f : -1f;
                }
                // Фазу ведём от пройденного пути, но ограничиваем частоту:
                // ракетка ходит быстрее любого шага, иначе ноги «залипают».
                float rate = Math.min(SHUFFLE_MAX_RATE,
                        speed / SHUFFLE_DISTANCE * SHUFFLE_CYCLE_SECONDS);
                phase += rate * safeDt;
            }
            charge += (chargeTarget - charge) * Math.min(1f, safeDt * CHARGE_RATE);
            bash = Math.max(0f, bash - safeDt * BASH_DECAY);
            superBash = Math.max(0f, superBash - safeDt * SUPER_BASH_DECAY);
            deflectTime += safeDt;
            superTime += safeDt;
            float acceleration = -TILT_STIFFNESS * tilt - TILT_DAMPING * tiltVelocity;
            tiltVelocity += acceleration * safeDt;
            tilt += tiltVelocity * safeDt;
            tilt = Math.max(-TILT_MAX, Math.min(TILT_MAX, tilt));
        }

        private PongGnome.GnomePose pose(double timeSeconds) {
            float step = moveBlend > 0.01f
                    ? (phase % SHUFFLE_CYCLE_SECONDS) / SHUFFLE_CYCLE_SECONDS : 0f;
            if (superTime < SUPER_ANIMATION_SECONDS) {
                // Супер-удар идёт своим клипом от начала до конца; щит и выпад
                // по-прежнему считаются кодом.
                return new PongGnome.GnomePose(PongGnome.CLIP_SUPER_STRIKE,
                        superTime, null, 0d, 0f, bash, tilt, charge, superBash,
                        moveBlend, step);
            }
            if (deflectTime < DEFLECT_ANIMATION_SECONDS) {
                // Отбивание: клип руки и корпуса один раз, без кросс-фейда —
                // иначе удар обрывается на середине замаха.
                return new PongGnome.GnomePose(PongGnome.CLIP_DEFLECT,
                        deflectTime, null, 0d, 0f, bash, tilt, charge, superBash,
                        moveBlend, step);
            }
            if (moveBlend > 0.01f) {
                // Клипы шага сделаны для игрока: «move up» уводит левую ногу в
                // сторону +X модели, а противник развёрнут на 180°, поэтому
                // ему нужен зеркальный клип, иначе шаг идёт в другую сторону.
                boolean upClip = (moveDirection < 0f) == (side < 0f);
                String stepClip = upClip
                        ? PongGnome.CLIP_MOVE_UP : PongGnome.CLIP_MOVE_DOWN;
                return new PongGnome.GnomePose(PongGnome.CLIP_IDLE, timeSeconds,
                        stepClip, phase, moveBlend, 0f, tilt, charge, superBash,
                        moveBlend, step);
            }
            return new PongGnome.GnomePose(PongGnome.CLIP_IDLE, timeSeconds,
                    null, 0d, 0f, 0f, tilt, charge, superBash, 0f, 0f);
        }
    }

    private void updateBallLight(float ballX, float ballHeight, float ballY,
                                 double timeSeconds, boolean superShot,
                                 boolean burning) {
        ballLight.position().set(ballX, ballHeight, ballY);
        float flicker = 0.86f + 0.10f * (float) Math.sin(timeSeconds * 13.7d)
                + 0.06f * (float) Math.sin(timeSeconds * 23.1d + 0.9d);
        // Холодное ядро светит вполнакала, а разгоревшийся мяч становится
        // главным источником зала: свечи лишь чуть горят и теней не дают.
        float base = burning ? BALL_LIGHT_GAIN : BALL_LIGHT_GAIN * BALL_LIGHT_COLD;
        float gain = base * (superShot ? 1.55f : 1f);
        ballLight.color().set(BALL_COLOR).mul(flicker * gain);
        hall.lighting().setPointLight(BALL_LIGHT, ballLight);
    }

    private void updateTrail(float ballX, float ballHeight, float ballY,
                             double timeSeconds, boolean superShot, boolean burning) {
        if (!hasLast) {
            hasLast = true;
            lastX = ballX;
            lastY = ballY;
            return;
        }
        float step = superShot ? SUPER_TRAIL_STEP
                : burning ? BURN_TRAIL_STEP : TRAIL_STEP;
        float life = superShot ? SUPER_TRAIL_LIFE
                : burning ? BURN_TRAIL_LIFE : TRAIL_LIFE;
        float dx = ballX - lastX;
        float dy = ballY - lastY;
        float distance = (float) Math.sqrt(dx * dx + dy * dy);
        if (distance > 2.0f) {
            // Подача или новый раунд: старый шлейф не должен тянуться через
            // стол. Последнюю точку обязательно сдвигаем к мячу, иначе новый
            // след не начнётся, пока мяч снова не подойдёт к устаревшей
            // точке, — именно так шлейф и «пропадал» после гола.
            trail.clear();
            lastX = ballX;
            lastY = ballY;
            return;
        }
        if (distance >= step) {
            // Y — высота над столом, Z — игровая координата мяча: если положить
            // их наоборот, шлейф улетает от мяча в сторону. Высота берётся у
            // мяча, поэтому шлейф повторяет дугу и отскок от стола.
            trail.add(new TrailPoint(ballX, ballHeight, ballY,
                    timeSeconds, life));
            lastX = ballX;
            lastY = ballY;
        }
        while (!trail.isEmpty()
                && timeSeconds - trail.get(0).born() > trail.get(0).life()) {
            trail.remove(0);
        }
        while (trail.size() > MAX_TRAIL) {
            trail.remove(0);
        }
    }

    private void drawTrail(Renderer renderer, double timeSeconds) {
        for (int i = 0; i < trail.size(); i++) {
            TrailPoint point = trail.get(i);
            float age = (float) (timeSeconds - point.born());
            float life = Math.max(0f, 1f - age / point.life());
            boolean superPoint = point.life() > BURN_TRAIL_LIFE + 1e-4f;
            boolean hot = point.life() > TRAIL_LIFE + 1e-4f;
            float flicker = 0.85f + 0.15f * (float) Math.sin(timeSeconds * 19d + i * 1.7d);
            float scale = superPoint ? 1.55f : hot ? 1.15f : 0.8f;
            float size = (0.22f + 0.38f * life) * scale;
            float alpha = (superPoint ? 1.35f : hot ? 1.05f : 0.55f) * life * flicker;
            // Тлеющий след холодного мяча — только мягкое свечение; пламя
            // появляется, когда ядро разгорелось.
            renderer.drawSprite(point.x(), point.y() + 0.04f, point.z(),
                    size * 2.8f, size * 2.8f, Sprite.GLOW,
                    1.0f, hot ? 0.45f : 0.32f, 0.12f, 0.55f * alpha);
            if (hot) {
                renderer.drawSprite(point.x(), point.y(), point.z(),
                        size, size * 1.7f, Sprite.GLOW,
                        1.0f, superPoint ? 0.88f : 0.78f,
                        superPoint ? 0.48f : 0.32f, 0.70f * alpha);
            }
        }
    }

    private void drawFireball(Renderer renderer, float ballX, float ballHeight,
                              float ballY, double timeSeconds, boolean superShot,
                              boolean burning) {
        float flicker = 0.88f + 0.12f * (float) Math.sin(timeSeconds * 17.3d);
        if (!burning) {
            drawColdBall(renderer, ballX, ballHeight, ballY, timeSeconds, flicker);
            return;
        }

        // Ядро: тёмно-оранжевая сфера с сильной эмиссией. У супер-мяча ядро
        // белее и ярче, чтобы он читался как отдельный «выстрел». Ядро не
        // отбрасывает тень: мяч сам источник света, иначе он заслонил бы
        // собственную карту теней.
        float emission = superShot ? 4.0f : 2.8f;
        renderer.drawSphere(ballX, ballHeight, ballY,
                PongArena.BALL_RADIUS, 1.0f, superShot ? 0.72f : 0.45f,
                superShot ? 0.32f : 0.10f, emission, Material.NONE, false);

        // Пламя вокруг ядра — коротким огненным венчиком, без длинного языка
        // над мячом: он читался как отдельное свечение.
        float boost = superShot ? 1.45f : 1f;
        float width = 0.85f * flicker * boost;
        float height = 0.80f * flicker * boost;
        renderer.drawSprite(ballX, ballHeight, ballY,
                width, height, Sprite.FLAME, 1.0f, 0.50f, 0.13f, 0.92f);
        renderer.drawSprite(ballX, ballHeight - 0.02f, ballY,
                width * 0.55f, height * 0.8f, Sprite.FLAME,
                1.0f, 0.86f, 0.42f, 0.80f);

        // Пара искр, вылетающих по ходу движения. Отдельного ореола вокруг мяча
        // нет: он давал лишнее свечение поверх пламени.
        int sparks = superShot ? 7 : 4;
        for (int i = 0; i < sparks; i++) {
            float phase = (float) ((timeSeconds * 2.3d + i * 0.25d) % 1d);
            float angle = i * 1.7f + (float) timeSeconds * 4f;
            renderer.drawSprite(
                    ballX + (float) Math.cos(angle) * (0.25f + phase * 0.7f),
                    ballHeight + 0.15f + phase * 0.55f,
                    ballY + (float) Math.sin(angle) * (0.25f + phase * 0.7f),
                    0.10f, 0.10f, Sprite.GLOW,
                    1.0f, 0.60f, 0.18f, 0.7f * (1f - phase));
        }
    }

    /**
     * Холодное ядро: тёмный металл с тёплым ободком и редкими тлеющими
     * искрами. Огня ещё нет — мяч разгорается после ударов о щиты или
     * супер-удара.
     */
    private void drawColdBall(Renderer renderer, float ballX, float ballHeight,
                              float ballY, double timeSeconds, float flicker) {
        renderer.drawSphere(ballX, ballHeight, ballY,
                PongArena.BALL_RADIUS, 0.32f, 0.22f, 0.15f, 0.18f,
                Material.NONE, false);
        renderer.drawSprite(ballX, ballHeight, ballY,
                0.62f, 0.62f, Sprite.GLOW, 1.0f, 0.38f, 0.10f, 0.38f * flicker);
        for (int i = 0; i < 3; i++) {
            float phase = (float) ((timeSeconds * 0.9d + i * 0.33d) % 1d);
            float angle = i * 2.1f + (float) timeSeconds * 2.4f;
            renderer.drawSprite(
                    ballX + (float) Math.cos(angle) * (0.20f + phase * 0.35f),
                    ballHeight + 0.10f + phase * 0.30f,
                    ballY + (float) Math.sin(angle) * (0.20f + phase * 0.35f),
                    0.06f, 0.06f, Sprite.GLOW,
                    1.0f, 0.48f, 0.12f, 0.45f * (1f - phase));
        }
    }
}
