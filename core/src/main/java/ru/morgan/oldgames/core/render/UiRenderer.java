package ru.morgan.oldgames.core.render;

/**
 * Плоский 2D-слой интерфейса. Координаты и размеры — в dp, начало координат —
 * левый верхний угол. Платформенный бэкенд сам переводит dp в пиксели и учитывает
 * DPI/масштаб UI.
 *
 * <p>Методы {@link #surface}, {@link #art} и варианты с {@link FontFace} имеют
 * реализации по умолчанию: бэкенд, которому художественные плитки не нужны
 * (или тестовый), продолжает работать, рисуя только текст и прямоугольники.</p>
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

    /**
     * Строка выбранным шрифтом. Бэкенды без отдельных шрифтов рисуют её
     * основным шрифтом.
     */
    default void text(String text, float x, float y, float sizeDp, int argb,
                      TextAlign align, FontFace face) {
        text(text, x, y, sizeDp, argb, align);
    }

    float textWidth(String text, float sizeDp);

    /** Ширина строки выбранным шрифтом. */
    default float textWidth(String text, float sizeDp, FontFace face) {
        return textWidth(text, sizeDp);
    }

    float lineHeight(float sizeDp);

    /** Высота строки выбранным шрифтом. */
    default float lineHeight(float sizeDp, FontFace face) {
        return lineHeight(sizeDp);
    }

    /**
     * Художественная поверхность (панель, плитка кнопки, рамка фокуса).
     * По умолчанию ничего не рисуется — фон остаётся прозрачным.
     */
    default void surface(UiSurface surface, float x, float y, float width, float height) {
        // Бэкенд без художественных плиток обходится без фона.
    }

    /** Значок или логотип из набора интерфейса; {@code argb} — оттенок и прозрачность. */
    default void art(UiArt art, float x, float y, float width, float height, int argb) {
        // Бэкенд без атласа значков не рисует изображение.
    }

    /**
     * Есть ли в бэкенде изображение. Экраны используют это, чтобы показать
     * текстовый заголовок, если логотип не загрузился.
     */
    default boolean hasArt(UiArt art) {
        return false;
    }

    /** Логическая ширина экрана в dp. */
    float width();

    /** Логическая высота экрана в dp. */
    float height();

    /** Ограничивает последующую отрисовку прямоугольником (dp). */
    void pushClip(float x, float y, float width, float height);

    void popClip();
}
