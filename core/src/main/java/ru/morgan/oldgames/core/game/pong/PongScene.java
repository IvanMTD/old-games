package ru.morgan.oldgames.core.game.pong;

import java.util.ArrayList;
import java.util.List;

import org.joml.Vector3f;

import ru.morgan.oldgames.core.render.Hall;
import ru.morgan.oldgames.core.render.Lighting;
import ru.morgan.oldgames.core.render.Material;
import ru.morgan.oldgames.core.render.Renderer;
import ru.morgan.oldgames.core.render.Sprite;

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
    }

    void render(Renderer renderer, float ballX, float ballHeight, float ballY,
                float playerY, float aiY, float paddleHalfHeight, double timeSeconds,
                boolean superShot, boolean burning) {
        lastRenderTime = timeSeconds;
        updateBallLight(ballX, ballHeight, ballY, timeSeconds, superShot, burning);
        updateTrail(ballX, ballHeight, ballY, timeSeconds, superShot, burning);
        float dt = hasPreviousFrame
                ? (float) (timeSeconds - previousTime) : 0f;
        dt = Math.max(0f, Math.min(0.1f, dt));
        camera.update(ballX, dt);
        hall.setupPongCamera(camera.yaw(), camera.lift());
        left.update(dt, playerY);
        right.update(dt, aiY);
        previousTime = timeSeconds;
        hasPreviousFrame = true;
        hall.draw(renderer, timeSeconds);

        // Вместо деревянных ракеток — гномы со щитами. Радиус щита повторяет
        // высоту ракетки уровня, чтобы мяч визуально попадал в щит.
        float shieldRadius = paddleHalfHeight + 0.15f;
        PongGnome.draw(renderer, -1f, playerY, shieldRadius,
                left.pose(timeSeconds), timeSeconds);
        PongGnome.draw(renderer, 1f, aiY, shieldRadius,
                right.pose(timeSeconds), timeSeconds);
        drawBashSparks(renderer);
        drawWallRipples(renderer, timeSeconds);

        drawBallShadow(renderer, ballX, ballHeight, ballY);
        drawTrail(renderer, timeSeconds);
        drawFireball(renderer, ballX, ballHeight, ballY, timeSeconds, superShot,
                burning);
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
        if (Math.abs(ballX) > SHADOW_MAX_X) {
            // Гол: мяч улетел за стол, падать тени некуда.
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
