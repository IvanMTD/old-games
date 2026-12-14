package ru.morgan.oldgames.core.render;

import org.joml.Vector3f;

/**
 * Контракт рендера для игр и экранов. Ядро и игры зависят только от этого
 * интерфейса; LWJGL/OpenGL, GLES и Metal реализуют его на своей платформе.
 *
 * <p>Примитивы передаются в мировых координатах, Y — вверх. Эмиссия
 * {@code emissive} добавляет цвет поверх освещения (светящийся мяч, факелы).</p>
 */
public interface Renderer {

    /** Начало кадра: очистка буфера, настройка проекции под текущий размер окна. */
    void beginFrame();

    /** Пользовательский масштаб UI (0.8–1.4); dp пересчитываются в пиксели. */
    void setUiScale(float scale);

    /**
     * Включает или выключает offset-parallax по height-картам материалов.
     * Платформы без параллакса метод игнорируют.
     */
    default void setParallaxEnabled(boolean enabled) {
    }

    void setCamera(Camera camera);

    void setLighting(Lighting lighting);

    /**
     * Параллелепипед по центру и половинам размеров.
     */
    void drawBox(float cx, float cy, float cz,
                 float halfX, float halfY, float halfZ,
                 float red, float green, float blue, float emissive);

    /**
     * Параллелепипед с материалом. Бэкенд может наложить на грань процедурную
     * текстуру; {@code castsShadow=false} исключает объект из карты теней —
     * так делают пол, стены и потолок, чтобы не гасить весь зал.
     */
    default void drawBox(float cx, float cy, float cz,
                         float halfX, float halfY, float halfZ,
                         float red, float green, float blue, float emissive,
                         Material material, boolean castsShadow) {
        drawBox(cx, cy, cz, halfX, halfY, halfZ, red, green, blue, emissive);
    }

    /**
     * Параллелепипед с поворотом вокруг оси Z на {@code rollZ} радиан —
     * наклон деталей щита. Платформы без поворота рисуют его без наклона.
     */
    default void drawBox(float cx, float cy, float cz,
                         float halfX, float halfY, float halfZ,
                         float red, float green, float blue, float emissive,
                         Material material, boolean castsShadow, float rollZ) {
        drawBox(cx, cy, cz, halfX, halfY, halfZ, red, green, blue, emissive,
                material, castsShadow);
    }

    /**
     * Параллелепипед с наклоном вокруг X ({@code pitchX}) и Z ({@code rollZ}):
     * так покачивается столешница над полем, когда мяч бьёт в её сектор.
     * Платформы без наклона рисуют его ровно.
     */
    default void drawBox(float cx, float cy, float cz,
                         float halfX, float halfY, float halfZ,
                         float red, float green, float blue, float emissive,
                         Material material, boolean castsShadow,
                         float rollZ, float pitchX) {
        drawBox(cx, cy, cz, halfX, halfY, halfZ, red, green, blue, emissive,
                material, castsShadow, rollZ);
    }

    void drawSphere(float cx, float cy, float cz, float radius,
                    float red, float green, float blue, float emissive);

    /** Сфера с материалом. */
    default void drawSphere(float cx, float cy, float cz, float radius,
                            float red, float green, float blue, float emissive,
                            Material material) {
        drawSphere(cx, cy, cz, radius, red, green, blue, emissive);
    }

    /**
     * Сфера с материалом и флагом теней. {@code castsShadow=false} — объект не
     * попадает в карты теней: огненный мяч сам источник света, и его ядро не
     * должно заслонять свой же свет.
     */
    default void drawSphere(float cx, float cy, float cz, float radius,
                            float red, float green, float blue, float emissive,
                            Material material, boolean castsShadow) {
        drawSphere(cx, cy, cz, radius, red, green, blue, emissive, material);
    }

    /** Цилиндр с осью Y, центр — {@code (cx, cy, cz)}. */
    void drawCylinder(float cx, float cy, float cz, float radius, float height,
                      float red, float green, float blue, float emissive);

    /** Цилиндр с материалом; {@code castsShadow} — участие в карте теней. */
    default void drawCylinder(float cx, float cy, float cz, float radius, float height,
                              float red, float green, float blue, float emissive,
                              Material material, boolean castsShadow) {
        drawCylinder(cx, cy, cz, radius, height, red, green, blue, emissive);
    }

    /**
     * Круглый диск (щит) в плоскости YZ с нормалью по X. {@code radius} — радиус
     * в метрах, {@code thickness} — полная толщина по X. Платформы без поддержки
     * диска пропускают вызов.
     */
    default void drawDisc(float cx, float cy, float cz, float radius, float thickness,
                          float red, float green, float blue, float emissive,
                          Material material, boolean castsShadow) {
        // Платформы без дисков рисуют щит другими примитивами.
    }

    /**
     * Круглый диск с наклоном вокруг оси Z на {@code rollZ} радиан. Нужен
     * щиту, который подаётся в сторону гнома при ударе.
     */
    default void drawDisc(float cx, float cy, float cz, float radius, float thickness,
                          float red, float green, float blue, float emissive,
                          Material material, boolean castsShadow, float rollZ) {
        drawDisc(cx, cy, cz, radius, thickness, red, green, blue, emissive,
                material, castsShadow);
    }

    /**
     * Экранный (билборд) спрайт в мировых координатах. {@code width}/{@code height} —
     * полный размер в метрах, {@code alpha} — яркость. Пламя и ореол складываются
     * с кадром аддитивно, логотип знамени — обычным альфа-смешиванием.
     */
    default void drawSprite(float cx, float cy, float cz, float width, float height,
                            Sprite sprite, float red, float green, float blue, float alpha) {
        // Платформы без поддержки спрайтов просто пропускают эффект.
    }

    /**
     * Плоский спрайт в плоскости XY (нормаль по Z): логотип лежит на полотнище
     * знамени. В отличие от {@link #drawSprite}, камера его не разворачивает —
     * при косом взгляде он сжимается вместе с тканью, а не «висит» перед ней.
     */
    default void drawSpriteFlat(float cx, float cy, float cz, float width, float height,
                                Sprite sprite, float red, float green, float blue,
                                float alpha) {
        drawSprite(cx, cy, cz, width, height, sprite, red, green, blue, alpha);
    }

    /**
     * Мягкая тень на горизонтальной поверхности: центр в {@code (cx, cy, cz)},
     * размеры по X ({@code width}) и Z ({@code depth}). В отличие от
     * {@link #drawSprite}, квад лежит в плоскости стола и затемняет его
     * обычным альфа-смешиванием. Платформы без такой ориентации пропускают
     * вызов.
     */
    default void drawShadow(float cx, float cy, float cz, float width, float depth,
                            float red, float green, float blue, float alpha) {
        // Платформы без теней-спрайтов пропускают эффект.
    }

    /**
     * Внешняя 3D-модель (glTF-ассет, сконвертированный в {@code assets/models}).
     * Модель нормирована по высоте в 1.0 и стоит на Y=0; {@code yaw} — поворот
     * вокруг вертикали в радианах. Если ассета нет, вызов ничего не рисует.
     */
    default void drawModel(String id, float x, float y, float z,
                           float yaw, float height) {
        // Платформы без моделей рисуют только примитивы.
    }

    /** Есть ли в поставке модель с таким id (для выбора фолбэка). */
    default boolean hasModel(String id) {
        return false;
    }

    /**
     * Скелетная модель с клипом анимации: glTF/FBX/GLB читается Assimp, кости
     * и веса вершин задают позу на момент {@code timeSeconds}. Модель так же
     * нормируется по высоте и стоит на Y=0. Платформы без скиннинга пропускают
     * вызов, а ядро проверяет {@link #hasAnimatedModel} и рисует фолбэк.
     */
    default void drawAnimatedModel(String id, float x, float y, float z,
                                   float yaw, float height,
                                   String clip, double timeSeconds) {
        // Платформы без скелетной анимации рисуют фолбэк примитивами.
    }

    /**
     * Скелетная модель с кросс-фейдом: {@code blend=0} — {@code clip},
     * {@code blend=1} — {@code blendClip}. Платформы без смешивания могут
     * проигнорировать перекрытие и нарисовать основной клип.
     */
    default void drawAnimatedModel(String id, float x, float y, float z,
                                   float yaw, float height,
                                   String clip, double timeSeconds,
                                   String blendClip, double blendTime,
                                   float blend) {
        drawAnimatedModel(id, x, y, z, yaw, height, clip, timeSeconds);
    }

    /**
     * Скелетная модель с дополнительным поворотом одной кости вокруг её
     * сустава в мировых осях модели: {@code turnYaw} — вокруг вертикали
     * (вправо положительный), {@code turnPitch} — наклон вперёд/вниз
     * (вниз положительный). Нужен, чтобы маг следил головой за мячом поверх
     * клипа. Платформы без скелетной анимации пропускают поворот.
     */
    default void drawAnimatedModel(String id, float x, float y, float z,
                                   float yaw, float height,
                                   String clip, double timeSeconds,
                                   String turnBone, float turnYaw, float turnPitch) {
        drawAnimatedModel(id, x, y, z, yaw, height, clip, timeSeconds);
    }

    /** Доступна ли скелетная модель (файл найден и разобран). */
    default boolean hasAnimatedModel(String id) {
        return false;
    }

    /**
     * Мировая точка скелетной модели после скиннинга: {@code localX/localY/localZ}
     * заданы в rest-координатах модели (метры, как в GLB), привязываются к
     * ближайшей вершине меша и движутся вместе с её костями в позе последнего
     * {@link #drawAnimatedModel} для этой модели. Нужна эффектам, которые
     * обязаны держаться на теле в любом клипе (глаза мага). {@code false} —
     * модель не загружена или платформа не умеет скиннинг, тогда вызывающий
     * берёт запасные координаты.
     */
    default boolean animatedSurfacePoint(String id, float localX, float localY,
                                         float localZ, Vector3f out) {
        return false;
    }

    /** Двумерный слой интерфейса поверх сцены. */
    UiRenderer ui();

    /**
     * Соотношение сторон окна (ширина / высота). Нужно ядру, чтобы переводить
     * мировые точки (например, ладонь мага) в экранные координаты HUD.
     */
    default float viewAspect() {
        return 16f / 9f;
    }

    /** Завершение кадра: обмен буферами выполняет платформа. */
    void endFrame();
}
