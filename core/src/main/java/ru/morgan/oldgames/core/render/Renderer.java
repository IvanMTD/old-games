package ru.morgan.oldgames.core.render;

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

    void setCamera(Camera camera);

    void setLighting(Lighting lighting);

    /**
     * Параллелепипед по центру и половинам размеров.
     */
    void drawBox(float cx, float cy, float cz,
                 float halfX, float halfY, float halfZ,
                 float red, float green, float blue, float emissive);

    void drawSphere(float cx, float cy, float cz, float radius,
                    float red, float green, float blue, float emissive);

    /** Цилиндр с осью Y, центр — {@code (cx, cy, cz)}. */
    void drawCylinder(float cx, float cy, float cz, float radius, float height,
                      float red, float green, float blue, float emissive);

    /** Двумерный слой интерфейса поверх сцены. */
    UiRenderer ui();

    /** Завершение кадра: обмен буферами выполняет платформа. */
    void endFrame();
}
