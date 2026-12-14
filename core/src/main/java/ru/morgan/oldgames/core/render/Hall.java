package ru.morgan.oldgames.core.render;

import org.joml.Vector3f;

/**
 * Средневековый зал — общий фон меню и арен игр. Стены, стол и трон собраны из
 * примитивов, напольные канделябры — CC0-модель Poly Haven; свечи, пламя и свет
 * рисуются кодом, чтобы у каждой свечи были своё пламя и свой источник.
 *
 * <p>Стиль — тёплый каменный зал: напольные канделябры со свечами, деревянный
 * стол, красные знамёна с логотипом игры на дальней стене. Стены и стволы
 * колонн оштукатурены, но местами штукатурка обсыпалась и обнажила кирпичную
 * кладку: маску сколов смешивает платформа, поэтому повтор сколов не задан
 * геометрией. Окон нет: свет дают свечи и огненный мяч, поэтому «солнце» и
 * отражения окружения выключены. В игре главный источник — огненный мяч: он
 * один строит тени канделябров, колонн, стола и гномов, а свечи лишь чуть
 * горят и теней не дают ({@link #candleFillLight(boolean)}). В меню мяча нет, поэтому
 * там свечи светят в полную силу. Текстуры и тени рисует платформа по
 * подсказке {@link Material}; ядро задаёт только форму и палитру.</p>
 */
public final class Hall {

    private static final String CANDELABRA_MODEL = "brass_candelabra";
    private static final Vector3f CANDLE_COLOR = new Vector3f(1.0f, 0.48f, 0.14f);
    /** Три свечи на канделябре: две на рожках и одна на вершине стойки. */
    private static final int CANDLES_PER_STAND = 3;
    /**
     * Высота латунной стойки в мировых единицах (1 единица = 0,3 м, см.
     * {@link WorldScale}); это 0,87 м. Свечи в модели — отдельная геометрия,
     * поэтому её размеры ниже заданы в долях этой высоты.
     */
    private static final float CANDELABRA_HEIGHT = 2.90f;
    /**
     * Верхняя плоскость пола: на ней стоят канделябры и гномы Понга. Пол
     * зала — единственная «земля» сцены, поэтому высоту отдают наружу, чтобы
     * бойцы не висели на уровне столешницы.
     */
    public static final float FLOOR_Y = -1.70f;
    /**
     * Верх красного ковра у стола: гномы Понга стоят именно на этой видимой
     * поверхности, иначе каблуки уходят в ковёр, а не «проваливаются» и не
     * висят над полом.
     */
    public static final float CARPET_TOP_Y = FLOOR_Y + 0.047f;
    /** Центр трона по Z и верх мягкого сиденья: на него садится маг. */
    public static final float THRONE_Z = -9.6f;
    public static final float THRONE_SEAT_TOP_Y = 0.04f;
    /** Верх каменного пьедестала трона: на нём стоят пятки мага. */
    public static final float THRONE_PEDESTAL_TOP_Y = -1.46f;
    /** Положения свечей в долях высоты модели (замерены по glTF-узлу 02). */
    private static final float[] CANDLE_X = {-0.410f, -0.001f, 0.407f};
    private static final float[] CANDLE_BASE = {0.921f, 0.989f, 0.919f};
    /** Восковая свеча и её пламя — по таблице пропорций {@link WorldScale}. */
    private static final float CANDLE_HEIGHT_UNITS =
            WorldScale.units(WorldScale.CANDLE_HEIGHT_METERS);
    private static final float CANDLE_RADIUS_UNITS =
            WorldScale.units(WorldScale.CANDLE_DIAMETER_METERS) * 0.5f;
    private static final float FLAME_HEIGHT_UNITS =
            WorldScale.units(WorldScale.FLAME_HEIGHT_METERS);
    private static final float FLAME_WIDTH_UNITS =
            WorldScale.units(WorldScale.FLAME_WIDTH_METERS);
    /** Свет одной свечи в меню: там, кроме свечей, источника нет. */
    private static final float CANDLE_LIGHT_SCALE = 0.52f;
    /**
     * Свечи в игре лишь чуть горят: основной свет и тени даёт огненный мяч,
     * поэтому вклад свечей снижен в шесть с половиной раз.
     */
    private static final float CANDLE_FILL_SCALE = 0.08f;
    private static final float CANDLE_LIGHT_RADIUS = 24f;
    /**
     * Наклон столешницы от удара мяча: стол «висит в воздухе», поэтому удар
     * в один из четырёх секторов легко наклоняет доску в эту сторону, а
     * пружина возвращает её обратно. Жёсткость и затухание дают заметный
     * кивок примерно за 0,2 с и полный возврат за 0,6–0,8 с.
     */
    private static final float ROCK_STIFFNESS = 90f;
    private static final float ROCK_DAMPING = 8f;
    private static final float ROCK_IMPULSE = 0.42f;
    private static final float ROCK_MAX_TILT = 0.03f;
    private static final float[] WAX = {0.93f, 0.89f, 0.76f};
    /** Цвет запасной стойки из примитивов (когда модели нет в поставке). */
    private static final float[] BRASS = {0.76f, 0.55f, 0.23f};
    /**
     * Знамя с логотипом на месте прежних окон: полотнище, древко и логотип.
     * Размер полотнища берётся из конвенции мира (1,2 × 2,4 м): оно висит в
     * верхней части стены и по высоте сопоставимо с гномом.
     */
    private static final float BANNER_X = 16.5f;
    private static final float BANNER_CENTER_Y = 4.20f;
    private static final float BANNER_HALF_WIDTH =
            WorldScale.units(WorldScale.BANNER_WIDTH_METERS) * 0.5f;
    private static final float BANNER_HALF_HEIGHT =
            WorldScale.units(WorldScale.BANNER_HEIGHT_METERS) * 0.5f;
    private static final float BANNER_Z = -21.26f;
    private static final float[] BANNER_RED = {0.74f, 0.05f, 0.055f};
    private static final float[] BANNER_GOLD = {0.92f, 0.72f, 0.22f};
    private static final float[][] CANDELABRA_POSITIONS = {
            {-12.5f, 0f, -8.5f},
            {12.5f, 0f, -8.5f},
            {-12.5f, 0f, 8.5f},
            {12.5f, 0f, 8.5f}
    };
    private static final float[][] COLUMN_POSITIONS = {
            {-14f, -10.5f},
            {14f, -10.5f},
            {-14f, 10.5f},
            {14f, 10.5f}
    };

    /** Сколько точечных источников занимает зал: по одному на каждую свечу. */
    public static final int POINT_LIGHT_COUNT =
            CANDELABRA_POSITIONS.length * CANDLES_PER_STAND;

    private final Camera camera = new Camera();
    private final Lighting lighting = new Lighting();
    private final Lighting.PointLight[] candles =
            new Lighting.PointLight[POINT_LIGHT_COUNT];
    /** Яркость свечей: полная в меню, слабая в игре под светом мяча. */
    private float candleLightScale = CANDLE_LIGHT_SCALE;
    /** Наклон столешницы: угол вокруг Z (крен) и вокруг X (тангаж). */
    private float rockRoll;
    private float rockRollVelocity;
    private float rockPitch;
    private float rockPitchVelocity;
    private double rockTime;
    private boolean rockTimeSet;

    public Hall() {
        for (int index = 0; index < candles.length; index++) {
            int stand = index / CANDLES_PER_STAND;
            int slot = index % CANDLES_PER_STAND;
            candles[index] = new Lighting.PointLight(
                    new Vector3f(
                            CANDELABRA_POSITIONS[stand][0] + candleX(slot),
                            candleTopY(slot) + 0.16f,
                            CANDELABRA_POSITIONS[stand][2]),
                    new Vector3f(CANDLE_COLOR), CANDLE_LIGHT_RADIUS);
            lighting.setPointLight(index, candles[index]);
            // Свечи не строят карт теней: единственный источник, от которого
            // идут тени канделябров, колонн, стола и гномов, — огненный мяч.
            // Карту ему назначает сцена Понга.
        }
        // Окон больше нет: единственные источники — свечи и огненный мяч.
        // Небольшой ambient оставляет силуэты, но не спорит с огнём.
        lighting.sunEnabled(false)
                .environmentEnabled(false)
                .fogDensity(0.007f);
        lighting.ambient().set(0.022f, 0.019f, 0.024f);
    }

    /**
     * Свечи «чуть горят»: в игре основной свет и все тени даёт огненный мяч,
     * а свечи только намечают себя и теней не строят. В меню мяча нет, поэтому
     * там свечи остаются полным источником ({@code fill=false}, по умолчанию).
     */
    public Hall candleFillLight(boolean fill) {
        candleLightScale = fill ? CANDLE_FILL_SCALE : CANDLE_LIGHT_SCALE;
        return this;
    }

    /** Смещение свечи по X от оси канделябра: левая, центральная, правая. */
    private static float candleX(int slot) {
        return CANDLE_X[slot] * CANDELABRA_HEIGHT;
    }

    private static float candleBaseY(int slot) {
        return FLOOR_Y + CANDLE_BASE[slot] * CANDELABRA_HEIGHT;
    }

    private static float candleTopY(int slot) {
        return candleBaseY(slot) + CANDLE_HEIGHT_UNITS;
    }

    public Camera camera() {
        return camera;
    }

    public Lighting lighting() {
        return lighting;
    }

    /**
     * Камера Понга: сверху и чуть с фронта, чтобы читались обе ракетки.
     * {@code yaw} — поворот по дуге в сторону, противоположную мячу (радиус
     * сохраняется), {@code lift} — небольшой подъём камеры в крайних точках дуги.
     */
    public void setupPongCamera(float yaw, float lift) {
        float radius = 16.0f;
        camera.set(radius * (float) Math.sin(yaw), 8.8f + lift,
                radius * (float) Math.cos(yaw), 0f, 0f, 0f)
                .fov(50f).clip(0.1f, 120f);
    }

    /** Камера меню: медленное покачивание вокруг стола. */
    public void setupMenuCamera(double timeSeconds) {
        float sway = (float) Math.sin(timeSeconds * 0.22d);
        float lift = (float) Math.cos(timeSeconds * 0.17d);
        camera.set(sway * 2.6f, 8.4f + lift * 0.25f, 17.2f,
                0f, -0.1f, 0f).fov(52f).clip(0.1f, 120f);
    }

    /**
     * Рисует зал. {@code timeSeconds} управляет мерцанием свечей и искрами.
     */
    public void draw(Renderer renderer, double timeSeconds) {
        renderer.setCamera(camera);
        updateTableRock(timeSeconds);
        updateCandleLights(timeSeconds);
        renderer.setLighting(lighting);

        drawArchitecture(renderer);
        drawColumns(renderer);
        drawCandelabra(renderer);
        drawTable(renderer);
        drawThrone(renderer);
        drawAtmosphere(renderer, timeSeconds);
    }

    /**
     * Удар мяча по столешнице. Доска делится на четыре сектора: за краем
     * сектора стоит знак координаты, и доска наклоняется вниз именно в этот
     * сектор, а пружина возвращает её ровно. {@code strength} — сила удара
     * (0..1,5): вертикальная скорость мяча в момент отскока.
     */
    public void tableHit(float x, float z, float strength) {
        if (Math.abs(x) > 10.6f || Math.abs(z) > 6.6f) {
            // Мимо доски: за краем столешницы качать нечего.
            return;
        }
        float power = Math.max(0f, Math.min(1.5f, strength));
        // Знаки выведены из поворота: roll<0 опускает сторону x>0, pitch>0 —
        // сторону z>0. Сектор задаёт сторону, куда «проваливается» доска.
        float sectorX = x >= 0f ? 1f : -1f;
        float sectorZ = z >= 0f ? 1f : -1f;
        rockRollVelocity -= sectorX * ROCK_IMPULSE * power;
        rockPitchVelocity += sectorZ * ROCK_IMPULSE * power;
    }

    /** Наклон доски в покое — ровно ноль; ступень — только на первом кадре. */
    private void updateTableRock(double timeSeconds) {
        double elapsed = rockTimeSet ? timeSeconds - rockTime : 0d;
        rockTime = timeSeconds;
        rockTimeSet = true;
        float step = (float) Math.max(0d, Math.min(0.1d, elapsed));
        rockRollVelocity += (-ROCK_STIFFNESS * rockRoll
                - ROCK_DAMPING * rockRollVelocity) * step;
        rockRoll += rockRollVelocity * step;
        rockPitchVelocity += (-ROCK_STIFFNESS * rockPitch
                - ROCK_DAMPING * rockPitchVelocity) * step;
        rockPitch += rockPitchVelocity * step;
        rockRoll = Math.max(-ROCK_MAX_TILT, Math.min(ROCK_MAX_TILT, rockRoll));
        rockPitch = Math.max(-ROCK_MAX_TILT, Math.min(ROCK_MAX_TILT, rockPitch));
    }

    /** Крен доски в радианах: отрицательный — сторона X>0 опущена. */
    public float tableTiltRoll() {
        return rockRoll;
    }

    /** Тангаж доски в радианах: положительный — сторона Z>0 опущена. */
    public float tableTiltPitch() {
        return rockPitch;
    }

    private void drawArchitecture(Renderer renderer) {
        // Пол, ковёр, стены и потолок не отбрасывают тень: иначе зал целиком
        // оказывается в собственной тени.
        renderer.drawBox(0f, FLOOR_Y - 0.5f, 0f, 25f, 0.5f, 22.5f,
                0.44f, 0.41f, 0.37f, 0f, Material.FLOOR, false);
        renderer.drawBox(0f, CARPET_TOP_Y - 0.012f, 0f, 13.5f, 0.012f, 9.5f,
                0.52f, 0.11f, 0.09f, 0f, Material.CLOTH, false);
        renderer.drawBox(0f, FLOOR_Y + 0.052f, 0f, 13.5f, 0.006f, 0.10f,
                0.80f, 0.58f, 0.20f, 0f, Material.GOLD, false);
        renderer.drawBox(0f, FLOOR_Y + 0.052f, 0f, 0.10f, 0.006f, 9.5f,
                0.80f, 0.58f, 0.20f, 0f, Material.GOLD, false);

        // Стены оштукатурены, но местами штукатурка обсыпалась: маску сколов и
        // кирпич под ней смешивает платформа (материал PLASTER).
        renderer.drawBox(0f, 4.5f, -22f, 25f, 6.2f, 0.45f,
                0.78f, 0.74f, 0.66f, 0f, Material.PLASTER, false);
        renderer.drawBox(-25f, 4.5f, 0f, 0.45f, 6.2f, 22f,
                0.72f, 0.68f, 0.61f, 0f, Material.PLASTER, false);
        renderer.drawBox(25f, 4.5f, 0f, 0.45f, 6.2f, 22f,
                0.72f, 0.68f, 0.61f, 0f, Material.PLASTER, false);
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
                    0.74f, 0.70f, 0.63f, 0f, Material.PLASTER, false);
            renderer.drawBox(x, -1.25f, -21.22f, 0.70f, 0.24f, 0.38f,
                    0.55f, 0.51f, 0.45f, 0f, Material.STONE, false);
            renderer.drawBox(x, 10.25f, -21.22f, 0.70f, 0.24f, 0.38f,
                    0.55f, 0.51f, 0.45f, 0f, Material.STONE, false);
        }

        // Знамёна на месте прежних окон: синего света из стекла больше нет,
        // источники — только свечи и огненный мяч. Логотип игры — на крайних.
        for (int sx = -1; sx <= 1; sx += 2) {
            drawLogoBanner(renderer, sx * BANNER_X);
        }

        // Гербовые знамёна: полотнище, перекладины и бляха. Тот же размер,
        // что у знамён с логотипом (1,2 × 2,4 м), — по таблице пропорций зала.
        for (int sx = -1; sx <= 1; sx += 2) {
            float x = sx * 7f;
            renderer.drawBox(x, BANNER_CENTER_Y + BANNER_HALF_HEIGHT + 0.10f, -21.18f,
                    BANNER_HALF_WIDTH + 0.22f, 0.09f, 0.12f,
                    0.86f, 0.64f, 0.24f, 0f, Material.GOLD, true);
            renderer.drawBox(x, BANNER_CENTER_Y, -21.26f,
                    BANNER_HALF_WIDTH, BANNER_HALF_HEIGHT, 0.08f,
                    0.56f, 0.10f, 0.09f, 0f, Material.CLOTH, true);
            renderer.drawBox(x, BANNER_CENTER_Y - BANNER_HALF_HEIGHT + 0.06f, -21.24f,
                    BANNER_HALF_WIDTH + 0.03f, 0.09f, 0.10f,
                    0.86f, 0.64f, 0.24f, 0f, Material.GOLD, true);
            renderer.drawBox(x, BANNER_CENTER_Y, -21.14f, 0.66f, 0.66f, 0.04f,
                    0.86f, 0.64f, 0.24f, 0f, Material.GOLD, true);
            renderer.drawBox(x, BANNER_CENTER_Y, -21.09f, 0.32f, 0.32f, 0.03f,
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

    /**
     * Знамя с логотипом Old Games на дальней стене: красное полотнище на
     * золотом древке, бахрома и логотип игры. Логотип вынесен вперёд
     * полотнища, иначе его дальний край уходит за полотнище.
     */
    private void drawLogoBanner(Renderer renderer, float x) {
        float rodY = BANNER_CENTER_Y + BANNER_HALF_HEIGHT + 0.10f;
        renderer.drawBox(x, rodY, BANNER_Z - 0.03f,
                BANNER_HALF_WIDTH + 0.24f, 0.055f, 0.06f,
                BANNER_GOLD[0], BANNER_GOLD[1], BANNER_GOLD[2], 0.10f,
                Material.GOLD, false);
        for (int sx = -1; sx <= 1; sx += 2) {
            renderer.drawSphere(x + sx * (BANNER_HALF_WIDTH + 0.26f), rodY,
                    BANNER_Z - 0.03f, 0.13f,
                    BANNER_GOLD[0], BANNER_GOLD[1], BANNER_GOLD[2], 0.10f,
                    Material.GOLD);
        }
        renderer.drawBox(x, BANNER_CENTER_Y, BANNER_Z,
                BANNER_HALF_WIDTH, BANNER_HALF_HEIGHT, 0.05f,
                BANNER_RED[0], BANNER_RED[1], BANNER_RED[2], 0f,
                Material.CLOTH, false);
        renderer.drawBox(x, BANNER_CENTER_Y - BANNER_HALF_HEIGHT + 0.055f,
                BANNER_Z + 0.01f, BANNER_HALF_WIDTH * 1.02f, 0.075f, 0.055f,
                BANNER_GOLD[0], BANNER_GOLD[1], BANNER_GOLD[2], 0.10f,
                Material.GOLD, false);
        // Логотип — плоский спрайт в плоскости полотнища: он лежит на ткани и
        // сжимается вместе с ней при косом взгляде. Билборд разворачивался к
        // камере и «висел» перед знаменем, поэтому вынесен вперёд всего на
        // 0,01 единицы от лицевой плоскости — иначе край уходит за ткань.
        // Размер — доля ширины полотнища, чтобы при смене размера знамени
        // логотип не оставался «маркой».
        renderer.drawSpriteFlat(x, BANNER_CENTER_Y - 0.05f, BANNER_Z + 0.06f,
                BANNER_HALF_WIDTH * 1.35f, BANNER_HALF_WIDTH * 1.35f,
                Sprite.BANNER_LOGO, 1f, 1f, 1f, 1f);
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
                    0.74f, 0.69f, 0.61f, 0f, Material.PLASTER, true);
            renderer.drawBox(x, 9.55f, z, 1.10f, 0.24f, 1.10f,
                    0.68f, 0.62f, 0.53f, 0f, Material.STONE, true);
            renderer.drawBox(x, 9.85f, z, 1.35f, 0.20f, 1.35f,
                    0.70f, 0.64f, 0.55f, 0f, Material.STONE, true);
            renderer.drawBox(x, 10.05f, z, 1.55f, 0.16f, 1.55f,
                    0.62f, 0.56f, 0.48f, 0f, Material.STONE, true);
        }
    }

    /**
     * Напольный канделябр: CC0-модель латунной стойки с тремя рожками и
     * отдельные восковые свечи. Свечи, пламя и свет рисуются по замеренным
     * позициям чаш, поэтому у каждой свечи своё пламя и свой источник.
     */
    private void drawCandelabra(Renderer renderer) {
        boolean model = renderer.hasModel(CANDELABRA_MODEL);
        for (float[] position : CANDELABRA_POSITIONS) {
            float x = position[0];
            float z = position[2];
            if (model) {
                renderer.drawModel(CANDELABRA_MODEL, x, FLOOR_Y, z, 0f,
                        CANDELABRA_HEIGHT);
            } else {
                drawCandelabraFallback(renderer, x, z);
            }
            for (int slot = 0; slot < CANDLES_PER_STAND; slot++) {
                drawCandle(renderer, x + candleX(slot), z, slot);
            }
        }
    }

    /**
     * Запасная стойка из примитивов: платформы без поддержки моделей не
     * оставляют свечи висеть в воздухе.
     */
    private void drawCandelabraFallback(Renderer renderer, float x, float z) {
        float barY = candleBaseY(0) - 0.12f;
        renderer.drawCylinder(x, FLOOR_Y + 0.06f, z, 0.60f, 0.12f,
                BRASS[0], BRASS[1], BRASS[2], 0f, Material.GOLD, true);
        renderer.drawCylinder(x, (FLOOR_Y + barY) * 0.5f, z, 0.10f,
                barY - FLOOR_Y, BRASS[0], BRASS[1], BRASS[2], 0f,
                Material.GOLD, true);
        renderer.drawBox(x, barY, z, -CANDLE_X[0] * CANDELABRA_HEIGHT + 0.10f,
                0.06f, 0.06f, BRASS[0], BRASS[1], BRASS[2], 0f,
                Material.GOLD, true);
        for (int slot = 0; slot < CANDLES_PER_STAND; slot++) {
            renderer.drawCylinder(x + candleX(slot), candleBaseY(slot) - 0.04f, z,
                    0.14f, 0.08f, BRASS[0], BRASS[1], BRASS[2], 0.02f,
                    Material.GOLD, true);
        }
    }

    private void drawCandle(Renderer renderer, float x, float z, int slot) {
        float height = CANDLE_HEIGHT_UNITS;
        float base = candleBaseY(slot);
        renderer.drawCylinder(x, base + height * 0.5f, z,
                CANDLE_RADIUS_UNITS, height,
                WAX[0], WAX[1], WAX[2], 0.04f, Material.NONE, true);
        renderer.drawCylinder(x, base + height + 0.04f, z, 0.02f, 0.08f,
                0.08f, 0.06f, 0.05f, 0f, Material.NONE, false);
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

        // Столешница и игровое поле. Верх доски качается от ударов мяча
        // вокруг оси стола, поэтому его части идут через drawTableBox.
        drawTableBox(renderer, 0f, -0.24f, 0f, 10.9f, 0.17f, 6.9f,
                0.56f, 0.33f, 0.16f, Material.WOOD);
        drawTableBox(renderer, 0f, -0.48f, 0f, 10.45f, 0.22f, 6.45f,
                0.40f, 0.24f, 0.12f, Material.WOOD_DARK);
        drawTableBox(renderer, 0f, 0.0f, 0f, 10.6f, 0.035f, 6.6f,
                0.58f, 0.35f, 0.17f, Material.WOOD);
        drawTableBox(renderer, 0f, 0.055f, 6.36f, 10.45f, 0.045f, 0.09f,
                0.88f, 0.66f, 0.24f, Material.GOLD);
        drawTableBox(renderer, 0f, 0.055f, -6.36f, 10.45f, 0.045f, 0.09f,
                0.88f, 0.66f, 0.24f, Material.GOLD);
        drawTableBox(renderer, -10.55f, 0.055f, 0f, 0.09f, 0.045f, 6.45f,
                0.88f, 0.66f, 0.24f, Material.GOLD);
        drawTableBox(renderer, 10.55f, 0.055f, 0f, 0.09f, 0.045f, 6.45f,
                0.88f, 0.66f, 0.24f, Material.GOLD);
        drawTableBox(renderer, 0f, 0.052f, 0f, 10.3f, 0.018f, 0.035f,
                0.88f, 0.66f, 0.24f, Material.GOLD);
    }

    /**
     * Часть столешницы, которая качается вместе с доской. Центр поворачивается
     * вокруг оси стола (0, 0, 0): сначала крен вокруг Z, затем тангаж вокруг X,
     * в том же порядке, в каком их применяет рендерер.
     */
    private void drawTableBox(Renderer renderer, float cx, float cy, float cz,
                              float halfX, float halfY, float halfZ,
                              float red, float green, float blue,
                              Material material) {
        float cosRoll = (float) Math.cos(rockRoll);
        float sinRoll = (float) Math.sin(rockRoll);
        float x = cx * cosRoll - cy * sinRoll;
        float y = cx * sinRoll + cy * cosRoll;
        float cosPitch = (float) Math.cos(rockPitch);
        float sinPitch = (float) Math.sin(rockPitch);
        float tiltedY = y * cosPitch - cz * sinPitch;
        float tiltedZ = y * sinPitch + cz * cosPitch;
        renderer.drawBox(x, tiltedY, tiltedZ, halfX, halfY, halfZ,
                red, green, blue, 0f, material, true, rockRoll, rockPitch);
    }

    private void drawThrone(Renderer renderer) {
        renderer.drawBox(0f, THRONE_PEDESTAL_TOP_Y - 0.12f, -9.6f, 2.9f, 0.12f, 2.0f,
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
        for (int i = 0; i < candles.length; i++) {
            int stand = i / CANDLES_PER_STAND;
            int slot = i % CANDLES_PER_STAND;
            float x = CANDELABRA_POSITIONS[stand][0] + candleX(slot);
            float z = CANDELABRA_POSITIONS[stand][2];
            float flameBase = candleTopY(slot) - 0.02f;
            float phase = i * 0.91f + stand * 0.37f;
            float flicker = 0.82f + 0.10f * (float) Math.sin(t * 7.1d + phase)
                    + 0.08f * (float) Math.sin(t * 12.7d + phase * 2.3d);

            // Световой ореол вокруг пламени не рисуем: широкий аддитивный диск
            // давал лишнее свечение. Пламени и искр достаточно.
            // Пламя свечи ниже и уже прежнего факельного: это не чаша на шесте,
            // а фитиль на восковой свече. Размеры берутся из таблицы пропорций,
            // поэтому пламя не превращается в факел на тонкой свече.
            float height = FLAME_HEIGHT_UNITS
                    + 0.03f * (float) Math.sin(t * 9.3d + phase);
            float width = FLAME_WIDTH_UNITS
                    + 0.012f * (float) Math.sin(t * 11.1d + phase);
            renderer.drawSprite(x, flameBase + height * 0.5f, z,
                    width, height, Sprite.FLAME, 1.0f, 0.40f, 0.10f, 1.0f);
            renderer.drawSprite(x, flameBase + height * 0.42f, z,
                    width * 0.68f, height * 0.72f, Sprite.FLAME,
                    1.0f, 0.72f, 0.25f, 0.95f);
            renderer.drawSprite(x, flameBase + height * 0.28f, z,
                    width * 0.36f, height * 0.44f, Sprite.FLAME,
                    1.0f, 0.95f, 0.65f, 0.90f);

            // Искры, поднимающиеся над фитилём.
            for (int spark = 0; spark < 2; spark++) {
                float life = (t * 0.55f + spark / 2f + i * 0.31f) % 1f;
                float drift = (float) Math.sin(t * 1.9d + spark * 2.3d + phase);
                renderer.drawSprite(
                        x + drift * 0.10f * life,
                        flameBase + 0.08f + life * 0.55f,
                        z + (float) Math.cos(t * 1.4d + spark + phase) * 0.09f * life,
                        0.05f, 0.05f, Sprite.GLOW,
                        1.0f, 0.52f, 0.15f, 0.55f * (1f - life) * flicker);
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

    /**
     * У каждой свечи свой источник: отдельные позиция и мерцание, чтобы пламя
     * читалось как несколько огоньков, а не как один общий свет канделябра.
     * Яркость задаёт {@link #candleFillLight(boolean)}: в игре свечи светят
     * слабо, чтобы основным источником оставался огненный мяч.
     */
    private void updateCandleLights(double timeSeconds) {
        float t = (float) timeSeconds;
        for (int i = 0; i < candles.length; i++) {
            float phase = i * 0.91f;
            float flicker = 0.78f + 0.13f * (float) Math.sin(t * 6.7d + phase)
                    + 0.09f * (float) Math.sin(t * 11.3d + phase * 1.7d);
            candles[i].color().set(CANDLE_COLOR)
                    .mul(flicker * candleLightScale);
        }
    }
}
