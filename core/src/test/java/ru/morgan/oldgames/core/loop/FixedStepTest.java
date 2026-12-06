package ru.morgan.oldgames.core.loop;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FixedStepTest {

    @Test
    void oneSecondIsSixtySteps() {
        FixedStep fixedStep = new FixedStep();
        int[] steps = {0};
        double alpha = 0d;
        for (int frame = 0; frame < 4; frame++) {
            alpha = fixedStep.advance(0.25d, dt -> steps[0]++);
        }
        assertEquals(60, steps[0]);
        assertTrue(alpha >= 0d && alpha < 1d);
    }

    @Test
    void longFrameIsClampedToQuarterSecond() {
        FixedStep fixedStep = new FixedStep();
        int[] steps = {0};
        fixedStep.advance(5d, dt -> steps[0]++);
        assertEquals(15, steps[0]);
    }

    @Test
    void halfStepAccumulatesIntoOneUpdate() {
        FixedStep fixedStep = new FixedStep();
        int[] steps = {0};
        fixedStep.advance(FixedStep.STEP / 2d, dt -> steps[0]++);
        assertEquals(0, steps[0]);
        fixedStep.advance(FixedStep.STEP / 2d, dt -> steps[0]++);
        assertEquals(1, steps[0]);
    }

    @Test
    void negativeFrameTimeIsIgnored() {
        FixedStep fixedStep = new FixedStep();
        int[] steps = {0};
        fixedStep.advance(-1d, dt -> steps[0]++);
        assertEquals(0, steps[0]);
    }
}
