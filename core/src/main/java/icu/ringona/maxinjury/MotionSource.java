package icu.ringona.maxinjury;

/** Delivers timestamped acceleration, including gravity, independently of render refresh rate. */
public interface MotionSource {
    boolean available();
    void start(Listener listener);
    void stop();

    interface Listener {
        /** Android-style device axes in m/s², monotonic nanoseconds, and display quarter-turns. */
        void sample(float ax, float ay, long nanos, int quarterTurns);
    }
}
