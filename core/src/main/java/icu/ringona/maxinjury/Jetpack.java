package icu.ringona.maxinjury;

import org.jbox2d.common.Vec2;

/**
 * The original thumb pad has 64 units of travel and drives a thruster mounted above Max's torso.
 */
final class Jetpack {
    private static final float REFERENCE_HZ = 34;
    float fuel, right, up;
    private final Vec2 impulse = new Vec2();
    private final Vec2 localMount = new Vec2(), mount = new Vec2();

    void collect() {
        fuel = Math.min(99, fuel + 1);
    }

    void aim(float x, float y) {
        float divisor = Math.max(1, (float) Math.hypot(x, y));
        right = x / divisor;
        up = y / divisor;
    }

    void step(Actor torso, boolean weightless, float dt) {
        float travel = (float) Math.hypot(right, up);
        float burn = 0.0032f * REFERENCE_HZ + 0.0017f * 64 * travel;
        float active = Math.min(dt, fuel / burn);
        Vec2 velocity = torso.body.getLinearVelocity();
        float along = travel == 0 ? 0 : (right * velocity.x + up * velocity.y) / travel;
        float drive = 4 * 64 * Math.max(0, 1 - along / 60);
        float lift = !weightless && up >= 0 ? 60 : 0;
        // Apply at the upper mount so the same impulse also produces the appropriate torque.
        localMount.set(-torso.pose.m[5], torso.pose.m[4]);
        torso.body.getWorldPointToOut(localMount, mount);
        impulse.set(drive * right, lift + 0.3f * drive * up).mulLocal(REFERENCE_HZ * active);
        torso.body.applyLinearImpulse(impulse, mount);
        fuel = Math.max(0, fuel - burn * dt);
        if (fuel == 0) aim(0, 0);
    }
}
