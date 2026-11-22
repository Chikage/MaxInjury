package icu.ringona.maxinjury;

import java.util.Arrays;

/** Resamples touch positions at the original game cadence, independent of the display refresh rate. */
final class SwipeHistory {
    private final float[] xs = new float[3], ys = new float[3];
    private int oldest;
    private long previousTime, nextTick;
    private float previousX, previousY;

    void start(float x, float y, long millis) {
        Arrays.fill(xs, x);
        Arrays.fill(ys, y);
        oldest = 0;
        previousX = x;
        previousY = y;
        previousTime = millis * 34;
        nextTick = previousTime + 1000;
    }

    void record(float x, float y, long millis) {
        long now = millis * 34;
        if (now <= previousTime) return;
        // Only the last three ticks can contribute after an input or rendering stall.
        if (now >= nextTick + 3000) nextTick += ((now - nextTick) / 1000 - 2) * 1000;
        while (nextTick <= now) {
            float delta = (float) (nextTick - previousTime) / (now - previousTime);
            xs[oldest] = previousX + (x - previousX) * delta;
            ys[oldest] = previousY + (y - previousY) * delta;
            oldest = (oldest + 1) % xs.length;
            nextTick += 1000;
        }
        previousX = x;
        previousY = y;
        previousTime = now;
    }

    float oldestX() { return xs[oldest]; }
    float oldestY() { return ys[oldest]; }
}
