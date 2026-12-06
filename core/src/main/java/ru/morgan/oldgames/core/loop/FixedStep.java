package ru.morgan.oldgames.core.loop;

import java.util.function.DoubleConsumer;

/**
 * Фиксированный шаг симуляции 1/60 с и интерполяция рендера. Длинный кадр
 * отбрасывается (не более 0.25 с), чтобы не было «спирали смерти».
 */
public final class FixedStep {

    public static final double STEP = 1d / 60d;
    public static final double MAX_FRAME = 0.25d;
    private static final int MAX_STEPS_PER_FRAME = 64;

    private double accumulator;

    /**
     * Принимает длительность кадра и вызывает {@code update} нужное число раз.
     *
     * @return коэффициент интерполяции рендера {@code alpha} в диапазоне [0, 1)
     */
    public double advance(double frameTime, DoubleConsumer update) {
        double clamped = Math.min(Math.max(frameTime, 0d), MAX_FRAME);
        accumulator += clamped;
        int steps = 0;
        while (accumulator >= STEP && steps < MAX_STEPS_PER_FRAME) {
            update.accept(STEP);
            accumulator -= STEP;
            steps++;
        }
        if (steps >= MAX_STEPS_PER_FRAME) {
            accumulator = 0d;
        }
        return accumulator / STEP;
    }

    public void reset() {
        accumulator = 0d;
    }
}
