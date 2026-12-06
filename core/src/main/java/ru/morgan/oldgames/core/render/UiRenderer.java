package ru.morgan.oldgames.core.render;

/**
 * Плоский 2D-слой интерфейса. Координаты и размеры — в dp, начало координат —
 * левый верхний угол. Платформенный бэкенд сам переводит dp в пиксели и учитывает
 * DPI/масштаб UI.
 */
public interface UiRenderer {

    /** Заливка прямоугольника. Цвет — ARGB. */
    void rect(float x, float y, float width, float height, int argb);

    /** Рамка толщиной {@code thickness} dp. */
    void rectOutline(float x, float y, float width, float height, float thickness, int argb);

    /**
     * Строка текста. {@code y} — верх строки, {@code sizeDp} — кегль в dp.
     * {@code align} задаёт выравнивание относительно {@code x}.
     */
    void text(String text, float x, float y, float sizeDp, int argb, TextAlign align);

    float textWidth(String text, float sizeDp);

    float lineHeight(float sizeDp);

    /** Логическая ширина экрана в dp. */
    float width();

    /** Логическая высота экрана в dp. */
    float height();

    /** Ограничивает последующую отрисовку прямоугольником (dp). */
    void pushClip(float x, float y, float width, float height);

    void popClip();
}
