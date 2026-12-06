package ru.morgan.oldgames.desktop;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.ObjDoubleConsumer;
import java.util.function.Supplier;
import java.util.Set;

import org.junit.jupiter.api.Test;

import ru.morgan.oldgames.core.input.Action;
import ru.morgan.oldgames.core.input.InputState;
import ru.morgan.oldgames.core.loop.FixedStep;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DesktopLauncherInputTest {

    private static final InputState CLICK = new InputState(0f, 0f, 0.5f, 0.5f,
            false, false, false, Set.of(Action.CLICK), Set.of());

    @Test
    void clickOnFrameWithoutSimulationStepIsNotLost() {
        FixedStep fixedStep = new FixedStep();
        AtomicInteger pending = new AtomicInteger(1);
        AtomicInteger activations = new AtomicInteger();
        Supplier<InputState> pollInput = () -> pending.getAndUpdate(value -> Math.max(0, value - 1)) > 0
                ? CLICK
                : InputState.IDLE;
        ObjDoubleConsumer<InputState> step = (input, dt) -> {
            if (input.isPressed(Action.CLICK)) {
                activations.incrementAndGet();
            }
        };

        // 165 Гц: шаг 1/60 с выполняется примерно в каждом третьем кадре.
        for (int frame = 0; frame < 33; frame++) {
            DesktopLauncher.advanceSteps(fixedStep, 1d / 165d, pollInput, step);
        }

        assertEquals(1, activations.get());
    }

    @Test
    void clickIsDeliveredOnceWhenFrameRunsSeveralSteps() {
        FixedStep fixedStep = new FixedStep();
        AtomicInteger pending = new AtomicInteger(1);
        AtomicInteger activations = new AtomicInteger();
        Supplier<InputState> pollInput = () -> pending.getAndUpdate(value -> Math.max(0, value - 1)) > 0
                ? CLICK
                : InputState.IDLE;
        ObjDoubleConsumer<InputState> step = (input, dt) -> {
            if (input.isPressed(Action.CLICK)) {
                activations.incrementAndGet();
            }
        };

        // Длинный кадр: 0.05 с — три шага симуляции на один опрос ввода.
        DesktopLauncher.advanceSteps(fixedStep, 0.05d, pollInput, step);

        assertEquals(1, activations.get());
    }
}
