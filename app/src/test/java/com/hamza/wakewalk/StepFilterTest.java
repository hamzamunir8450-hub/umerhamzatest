package com.hamza.wakewalk;

import static org.junit.Assert.*;
import org.junit.Test;

public class StepFilterTest {
    static int walk(StepFilter f, long start, int steps, long gap) {
        int got = 0;
        for (int i = 0; i < steps; i++) got += f.step(start + i * gap);
        return got;
    }
    @Test public void normalWalkCounts() {
        StepFilter f = new StepFilter();
        assertEquals(100, walk(f, 0, 100, 550));         // first step only starts the rhythm
    }
    @Test public void slowAndFastWalkCount() {
        assertEquals(50, walk(new StepFilter(), 0, 50, 900));
        assertEquals(50, walk(new StepFilter(), 0, 50, 380));
    }
    @Test public void fastShakingDoesNotCount() {
        assertEquals(0, walk(new StepFilter(), 0, 200, 150));
        assertEquals(0, walk(new StepFilter(), 0, 200, 250));
    }
    @Test public void shortBurstDoesNotCount() {
        StepFilter f = new StepFilter();
        int got = 0;
        for (int b = 0; b < 20; b++) got += walk(f, b * 10000L, 6, 500);   // 6 quick moves, then stop
        assertEquals(0, got);
    }
    @Test public void messyRhythmDoesNotCount() {
        StepFilter f = new StepFilter();
        long[] gaps = {300, 900, 350, 1000, 320, 850, 400, 1050};
        long t = 0; int got = 0;
        for (int i = 0; i < 200; i++) { t += gaps[i % gaps.length]; got += f.step(t); }
        assertEquals(0, got);
    }
    @Test public void hardShakeStopsCounting() {
        StepFilter f = new StepFilter();
        int got = 0;
        for (int i = 0; i < 100; i++) {
            long t = i * 500L;
            f.accel(t - 100, 20f, 25f, 9f);              // strong jolt every step
            got += f.step(t);
        }
        assertEquals(0, got);
    }
    @Test public void normalWalkMovementIsFine() {
        StepFilter f = new StepFilter();
        int got = 0;
        for (int i = 0; i < 100; i++) { long t = i * 550L; f.accel(t - 100, 3f, 15f, 4f); got += f.step(t); }
        assertEquals(100, got);
    }
    @Test public void walkingAgainAfterShakingCounts() {
        StepFilter f = new StepFilter();
        f.accel(0, 30, 30, 30);
        assertEquals(0, walk(f, 100, 3, 500));
        assertTrue(walk(f, 5000, 50, 500) >= 49);
    }
    @Test public void counterOnlyPhonesAreRateLimited() {
        StepFilter f = new StepFilter();
        assertEquals(0, f.counter(0, 10));
        assertEquals(2, f.counter(1000, 50));             // 50 "steps" in 1 s: only 2 count
        f.accel(1500, 30, 30, 30);
        assertEquals(0, f.counter(2000, 3));
    }
}
