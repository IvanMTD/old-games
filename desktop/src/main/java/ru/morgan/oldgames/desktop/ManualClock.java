package ru.morgan.oldgames.desktop;

import ru.morgan.oldgames.core.platform.Clock;

/** Ручные часы для детерминированных прогонов (скриншоты, будущие тесты). */
public final class ManualClock implements Clock {

    private double now;

    @Override
    public double nowSeconds() {
        return now;
    }

    public void advance(double seconds) {
        now += seconds;
    }
}
