package icu.ringona.maxinjury;

/** Both platforms feed the horizontal component of gravity in screen coordinates into one filter. */
final class TiltInput {
    static final float EARTH_G = 9.80665f;
    static final float LIMIT = (float) Math.PI / 4;
    static final float DEAD_ZONE = 0.15f;
    float neutral;
    private float reading = Float.NaN;
    private long lastTime;
    private int lastRotation = -1;

    void reset() {
        reading = Float.NaN;
        lastTime = 0;
        lastRotation = -1;
    }

    boolean ready() {
        return Float.isFinite(reading);
    }

    void calibrate() {
        if (ready()) neutral = reading;
    }

    // Android accelerometers point opposite gravity. ROTATION_0 can also be a landscape tablet.
    void sample(float ax, float ay, long nanos, int displayRotation) {
        if (!Float.isFinite(ax) || !Float.isFinite(ay)) return;
        float horizontal;
        switch (displayRotation) {
            case 0:
                horizontal = -ax;
                break;
            case 1:
                horizontal = ay;
                break;
            case 2:
                horizontal = ax;
                break;
            case 3:
                horizontal = -ay;
                break;
            default:
                return;
        }
        sampleHorizontalG(horizontal / EARTH_G, nanos, displayRotation);
    }

    // Positive means screen-right is lower. Orientation changes invalidate the old filter history.
    void sampleHorizontalG(float sample, long nanos, int orientationKey) {
        if (!Float.isFinite(sample) || nanos <= lastTime) return;
        if (ready() && orientationKey == lastRotation) {
            float keep = (float) Math.pow(0.9, (nanos - lastTime) / 50_000_000.0);
            reading = sample + (reading - sample) * keep;
        } else {
            reading = sample;
        }
        lastTime = nanos;
        lastRotation = orientationKey;
    }

    float angle() {
        return ready() ? Pose.clamp(reading - neutral, -LIMIT, LIMIT) : 0;
    }

    float meterFraction() {
        // In the 320-high reference viewport the bar grows about 60 units/g on each 32-unit half.
        return Pose.clamp(angle() * (60f / 32f), -1, 1);
    }

    static float acceleration(float angle, float vx, float vy, boolean weightless) {
        if (Math.abs(angle) < DEAD_ZONE || (!weightless && vy > 0)) return 0;
        float fall = weightless ? 1 : Pose.clamp(-vy / 5, 0.4f, 1);
        float along = angle > 0 ? vx : -vx;
        float steering = Pose.clamp((5 - along) / 10, 0, 1);
        return 200 * (float) Math.sin(angle) * fall * steering;
    }
}
