package com.hamza.wakewalk;

/**
 * Counts only real walking, not shaking the phone.
 * A step counts only inside a steady rhythm (one step every 0.3 to 1.1 s, each gap close to the last),
 * and only after 8 such steps in a row. Fast, messy or hard movement (shaking) resets the run.
 * Plain Java so it can be unit tested.
 */
public class StepFilter {
    static final long MIN_GAP = 300, MAX_GAP = 1100, SHAKE_PAUSE = 2000;
    static final int STREAK = 8;
    /** Movement harder than this (m/s², gravity included) is shaking, not walking. */
    static final float SHAKE = 27f;

    long lastStep = -1, lastShake = -100000, lastCounter = -1;
    double avg;
    int run;

    /** Every accelerometer reading. */
    public void accel(long t, float x, float y, float z) {
        if (Math.sqrt(x * x + y * y + z * z) > SHAKE) { lastShake = t; run = 0; avg = 0; }
    }

    /** One step from the step detector, time in ms. Returns how many steps to add now. */
    public int step(long t) {
        long prev = lastStep;
        lastStep = t;
        if (t - lastShake < SHAKE_PAUSE) { run = 0; avg = 0; return 0; }
        long gap = prev < 0 ? -1 : t - prev;
        if (gap < 0 || gap > MAX_GAP) { run = 1; avg = 0; return 0; }   // first step or after a stop: new run
        if (gap < MIN_GAP) { run = 0; avg = 0; return 0; }              // too fast to be walking
        if (avg > 0 && Math.abs(gap - avg) > avg * 0.4) { run = 1; avg = gap; return 0; }  // broken rhythm
        avg = avg == 0 ? gap : avg * 0.7 + gap * 0.3;
        run++;
        if (run < STREAK) return 0;
        return run == STREAK ? STREAK : 1;                              // the first 8 are added together
    }

    /** True while a steady walk is going on (used to keep the alarm quiet). */
    public boolean walking(long t) { return run >= 2 && t - lastStep < 3000; }

    /** Phones with only a step counter: add at most 2.5 steps a second, none while shaking. */
    public int counter(long t, int add) {
        long prev = lastCounter;
        lastCounter = t;
        if (prev < 0 || t - lastShake < SHAKE_PAUSE) return 0;
        lastStep = t; run = Math.max(run, 2);
        return (int) Math.min(add, Math.max(1, (t - prev) * 25 / 10000));
    }
}
