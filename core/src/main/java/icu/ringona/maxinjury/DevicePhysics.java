package icu.ringona.maxinjury;

import org.jbox2d.collision.RayCastInput;
import org.jbox2d.collision.RayCastOutput;
import org.jbox2d.common.Vec2;
import org.jbox2d.dynamics.Fixture;

/** Original device impulses and direct score awards projected into the course plane. */
final class DevicePhysics {
    private static final float RANGE = 20;
    private static final float SIN = (float) Math.sin(Math.toRadians(10));
    private static final float COS = (float) Math.cos(Math.toRadians(10));
    private static final float[][] RAYS = {
        {0, 0, -1}, {SIN, 0, -COS}, {-SIN, 0, -COS}, {0, SIN, -COS}, {0, -SIN, -COS}
    };
    private final RayCastInput ray = new RayCastInput();
    private final RayCastOutput intersection = new RayCastOutput();
    private final Actor[] struck = new Actor[RAYS.length];
    private final Vec2[] points = {new Vec2(), new Vec2(), new Vec2(), new Vec2(), new Vec2()};
    private final float[] fractions = new float[RAYS.length];
    private final Vec2 direction = new Vec2(), impulse = new Vec2(), point = new Vec2();

    // 1.1.1 0xb6f34: center and four rays spread ten degrees about the authored barrel axes.
    boolean aim(Actor gun, Actor[] limbs) {
        float[] m = gun.pose.m;
        float c = (float) Math.cos(gun.angle()), s = (float) Math.sin(gun.angle());
        ray.p1.set(-gun.z(), gun.y());
        boolean hit = false;
        for (int i = 0; i < RAYS.length; i++) {
            float[] axis = RAYS[i];
            float y = m[1] * axis[0] + m[4] * axis[1] + m[7] * axis[2];
            float z = m[2] * axis[0] + m[5] * axis[1] + m[8] * axis[2];
            float u = -s * y - c * z, v = c * y - s * z;
            struck[i] = null;
            if (i == 0) direction.set(u, v);
            float length = (float) Math.hypot(u, v);
            if (length < 0.0001f) continue;
            // The physics and the rendered meshes share these projected Y/Z coordinates.
            float du = RANGE * u, dv = RANGE * v;
            ray.p2.set(ray.p1.x + du, ray.p1.y + dv);
            ray.maxFraction = 1;
            for (Actor limb : limbs) {
                for (Fixture f = limb.body.getFixtureList(); f != null; f = f.getNext()) {
                    float fraction;
                    if (f.testPoint(ray.p1)) fraction = 0;
                    else if (f.raycast(intersection, ray, 0)) fraction = intersection.fraction;
                    else continue;
                    if (fraction >= ray.maxFraction) continue;
                    ray.maxFraction = fraction;
                    struck[i] = limb;
                }
            }
            if (struck[i] != null) {
                fractions[i] = ray.maxFraction;
                points[i].set(ray.p1.x + du * ray.maxFraction, ray.p1.y + dv * ray.maxFraction);
                hit = true;
            }
        }
        return hit;
    }

    int fire(Ragdoll doll) {
        doll.activate();
        int score = 0;
        for (int i = 0; i < struck.length; i++) {
            if (struck[i] == null) continue;
            float remaining = 1 - fractions[i], strength = 70 * remaining;
            // 0xb7174..0xb71ec and 0xb731c..0xb73ac. Cap the points, not the impulse.
            float injury = Math.min(17.5f, strength);
            struck[i].markInjury(injury);
            score += (int) (injury * (struck[i].kind.equals("head") ? 40 : 20));
            for (Actor limb : doll.limbs) {
                float amount = limb == struck[i] ? strength : 20 * remaining;
                impulse.set(direction.x * amount, direction.y * amount);
                limb.body.applyLinearImpulse(impulse, points[i]);
            }
        }
        return score;
    }

    // 0xb7624..0xb772c (black) and 0xb97ac..0xb98b8 (red). Each limb scores independently.
    int blast(Actor bomb, Actor target) {
        float dx = bomb.z() - target.z(), dy = target.y() - bomb.y();
        float squared = dx * dx + dy * dy;
        if (squared >= 100) return 0;
        float falloff = 1 - squared / 100, strength = 80 * falloff * falloff;
        if (target.limb && bomb.kind.equals("bomb") && dy > -1 && Math.abs(dx) < 1.5f) dy += 5;
        float length = (float) Math.hypot(dx, dy);
        if (length > 0.001f) {
            float magnitude = target.limb ? strength : strength * 10;
            impulse.set(dx / length * magnitude, dy / length * magnitude);
            target.body.applyLinearImpulse(impulse, target.body.getWorldCenter());
        }
        if (!target.limb) return 0;
        target.markInjury(strength);
        return (int) (7 * strength);
    }

    // flame particle contact 0xb9448..0xb9524, including the original velocity-dependent push.
    int burn(Ragdoll doll, Effects.Particle p) {
        float x = -p.z, y = p.y, vx = -p.vz, vy = p.vy;
        float dx = x + doll.torso.z(), dy = y - doll.torso.y();
        if (dx * dx + dy * dy >= 4) return 0;
        int score = 0;
        point.set(x, y);
        float speed = (float) Math.hypot(vx, vy);
        for (Actor limb : doll.byId) {
            dx = x + limb.z();
            dy = y - limb.y();
            float squared = dx * dx + dy * dy;
            if (squared >= 2.5f) continue;
            doll.activate();
            float overlap = 2.5f - squared;
            float amount = 0.2f * overlap * overlap;
            Vec2 velocity = limb.body.getLinearVelocity();
            float along = speed == 0 ? 0 : (velocity.x * vx + velocity.y * vy) / speed;
            if (along < 0) amount *= -10 * along;
            impulse.set(vx * amount, vy * amount);
            limb.body.applyLinearImpulse(impulse, point);
            float injury = squared * 10;
            limb.markInjury(injury);
            score += (int) (injury * 0.2f);
            // The original normalizes the particle velocity in-place for the next overlapping limb.
            if (speed > 0) {
                vx /= speed;
                vy /= speed;
                speed = 1;
            }
        }
        return score;
    }
}
