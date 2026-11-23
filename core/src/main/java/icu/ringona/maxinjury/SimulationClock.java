package icu.ringona.maxinjury;

/** Converts monotonic render timestamps into 60 Hz physics ticks without display-rate drift. */
final class SimulationClock {
    private static final long SECOND = 1_000_000_000L;
    private long previous = -1, remainder;
    private boolean stepped;

    int advance(long now) {
        if (previous < 0) {
            previous = now;
            return 0;
        }
        long elapsed = Math.min(120_000_000L, Math.max(0, now - previous));
        previous = now;
        remainder += elapsed * 60;
        int steps = (int) (remainder / SECOND);
        remainder %= SECOND;
        stepped |= steps > 0;
        return steps;
    }

    float interpolation() {
        return stepped ? remainder / (float) SECOND : 1;
    }

    void reset() {
        previous = -1;
        remainder = 0;
        stepped = false;
    }
}
