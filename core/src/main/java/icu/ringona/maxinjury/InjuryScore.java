package icu.ringona.maxinjury;

import java.util.Random;

/** Scoring rules from Max Injury 2 1.1.1, with one conversion between the two solvers' impulse units. */
final class InjuryScore {
    private InjuryScore() {}

    // One calibration: the original Tutorial-1 4,725-damage reference throw, replayed through
    // the original impulse split. The historical capture gives the displacement but no hit point.
    private static final float JBOX_TO_IMPACT = 0.99756f;

    static float contactImpulse(float impulse) {
        float value = impulse * JBOX_TO_IMPACT;
        return Float.isFinite(value) && value >= 4 ? value : 0;
    }

    static float scoringImpact(float value) {
        // 0xba34 (soft impacts), 0xb8d0 (cap). Tint uses the impulse before this curve.
        if (value < 400) return (float) (400 * Math.pow(value / 400, 1.5));
        return Math.min(value, 3000);
    }

    static int contact(float impact, String limb, boolean movingObstacle) {
        return contact(impact, limb, movingObstacle ? 5 : 3);
    }

    private static int contact(float impact, String limb, int multiplier) {
        // ragdoll_max.xml IDs 200, 201 and 208 have distinct factors at 0xb8f0..0xbae4.
        float bodyFactor;
        switch (limb) {
            case "body": bodyFactor = 1.5f; break;
            case "head": bodyFactor = 2; break;
            case "hip": bodyFactor = 1.3f; break;
            default: bodyFactor = 3;
        }
        return (int) (impact * bodyFactor * multiplier);
    }

    static int glass(float impact, String limb, int brokenPanes, Random random) {
        if (impact <= 0 || brokenPanes == 0) return 0;
        // 0xbf98 uses 10 times the broken-pane count. 0xbafc..0xbbac applies the glass bonus.
        int points = contact(impact, limb, 10 * brokenPanes);
        if (points > 10000) points = (int) (10000 + (random.nextFloat() * 2 - 1) * 2000);
        return 5000 + points;
    }

    static int swipeBonus(int damage, int remaining, int initial, boolean automaticFire) {
        // The original reads autofireon at 0x2bcbc, then chooses its bonus at 0xd828.
        if (initial <= 0) return 0;
        return automaticFire ? remaining * 5000 : (int) ((float) remaining / initial * damage);
    }
}
