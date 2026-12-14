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

    /**
     * Огненная надпись-анонс начала розыгрыша («Сражайтесь!» / «Fight!»).
     * {@code progress} — доля времени жизни от 0 до 1: бэкенд сам делает
     * вспышку в начале, мерцание и затухание в конце. По умолчанию рисуется
     * обычным текстом, чтобы тестовые бэкенды не ломались.
     */
    default void fireText(String text, float centerX, float y, float sizeDp,
                          float progress, double timeSeconds) {
        if (text == null || text.isEmpty() || progress < 0f || progress > 1f) {
            return;
        }
        float fade = Math.min(1f, Math.min(progress / 0.12f, (1f - progress) / 0.22f));
        int alpha = Math.max(0, Math.min(255, Math.round(fade * 255f)));
        text(text, centerX, y, sizeDp, (alpha << 24) | 0x00FF8A1E,
                TextAlign.CENTER, FontFace.DISPLAY);
    }

    /**
     * Вспышка в месте прибытия очка (HUD): мягкий расходящийся ореол с искрами.
     * {@code progress} — доля времени жизни 0..1. По умолчанию — слабый огонёк
     * через {@link #fireOrb}, чтобы не перекрывать цифру счёта.
     */
    default void fireBurst(float centerX, float centerY, float radiusDp,
                           float progress, double timeSeconds) {
        if (progress < 0f || progress > 1f) {
            return;
        }
        fireOrb(centerX, centerY, radiusDp * (0.8f + 0.6f * progress), "",
                0.55f * (1f - progress), timeSeconds);
    }

    /**
     * Огненный шар-очко: светящийся ореол, ядро и, если задан {@code label},
     * цифра очка в центре. {@code alpha} — общая яркость 0..1.
     */
    default void fireOrb(float centerX, float centerY, float radiusDp, String label,
                         float alpha, double timeSeconds) {
        if (alpha <= 0f || radiusDp <= 0f) {
            return;
        }
        int a = Math.max(0, Math.min(255, Math.round(Math.min(1f, alpha) * 220f)));
        rect(centerX - radiusDp, centerY - radiusDp, radiusDp * 2f, radiusDp * 2f,
                (a << 24) | 0x00FF8A1E);
        if (label != null && !label.isEmpty()) {
            text(label, centerX, centerY - radiusDp * 0.62f, radiusDp * 1.25f,
                    (Math.max(0, Math.min(255, Math.round(Math.min(1f, alpha) * 255f))) << 24)
                            | 0x00FFF2C0,
                    TextAlign.CENTER, FontFace.DISPLAY);
        }
    }
}
