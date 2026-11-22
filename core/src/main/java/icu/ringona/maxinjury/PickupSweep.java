package icu.ringona.maxinjury;

import org.jbox2d.callbacks.QueryCallback;
import org.jbox2d.collision.AABB;
import org.jbox2d.collision.TimeOfImpact.*;
import org.jbox2d.common.Sweep;
import org.jbox2d.common.Vec2;
import org.jbox2d.dynamics.*;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Box2D's continuous solver skips sensors. Sweep each limb against the actual projected shapes. */
final class PickupSweep implements QueryCallback {
    interface Listener {
        void crossed(Actor limb, Actor pickup);
    }

    private final World physics;
    private final List<Actor> limbs;
    private final Listener listener;
    private final Vec2[] previous;
    private final float[] angles, radii;
    private final AABB bounds = new AABB();
    private final TOIInput input = new TOIInput();
    private final TOIOutput output = new TOIOutput();
    private final Set<Actor> found = new HashSet<>();
    private Actor limb;

    PickupSweep(World physics, List<Actor> limbs, Listener listener) {
        this.physics = physics;
        this.limbs = limbs;
        this.listener = listener;
        previous = new Vec2[limbs.size()];
        angles = new float[limbs.size()];
        radii = new float[limbs.size()];
        for (int i = 0; i < limbs.size(); i++) {
            Body body = limbs.get(i).body;
            previous[i] = new Vec2();
            input.proxyA.set(body.getFixtureList().getShape(), 0);
            for (int j = 0; j < input.proxyA.getVertexCount(); j++) {
                Vec2 vertex = input.proxyA.getVertex(j);
                radii[i] = Math.max(radii[i], vertex.length() + input.proxyA.m_radius);
            }
        }
        input.tMax = 1;
    }

    void beginStep() {
        for (int i = 0; i < limbs.size(); i++) {
            Body body = limbs.get(i).body;
            previous[i].set(body.getWorldCenter());
            angles[i] = body.getAngle();
        }
    }

    void endStep() {
        found.clear();
        for (int i = 0; i < limbs.size(); i++) {
            limb = limbs.get(i);
            Body body = limb.body;
            Sweep swing = input.sweepA;
            swing.localCenter.set(body.getLocalCenter());
            swing.c0.set(previous[i]);
            swing.c.set(body.getWorldCenter());
            swing.a0 = angles[i];
            swing.a = body.getAngle();
            float r = radii[i];
            bounds.lowerBound.set(Math.min(swing.c0.x, swing.c.x) - r, Math.min(swing.c0.y, swing.c.y) - r);
            bounds.upperBound.set(Math.max(swing.c0.x, swing.c.x) + r, Math.max(swing.c0.y, swing.c.y) + r);
            input.proxyA.set(body.getFixtureList().getShape(), 0);
            physics.queryAABB(this, bounds);
        }
    }

    @Override
    public boolean reportFixture(Fixture fixture) {
        if (!fixture.isSensor()) return true;
        Actor pickup = (Actor) fixture.getBody().getUserData();
        if (pickup.collected || pickup.kind.equals("goal") || found.contains(pickup)) return true;
        // Pickups and red bombs are static. Flags use their own signed course-plane crossing.
        Body body = fixture.getBody();
        Sweep target = input.sweepB;
        target.localCenter.set(body.getLocalCenter());
        target.c0.set(body.getWorldCenter());
        target.c.set(target.c0);
        target.a = target.a0 = body.getAngle();
        input.proxyB.set(fixture.getShape(), 0);
        physics.getPool().getTimeOfImpact().timeOfImpact(output, input);
        if (output.state == TOIOutputState.TOUCHING || output.state == TOIOutputState.OVERLAPPED
                || physics.getPool().getCollision().testOverlap(
                        limb.body.getFixtureList().getShape(), 0, fixture.getShape(), 0,
                        limb.body.getTransform(), body.getTransform())) {
            found.add(pickup);
            listener.crossed(limb, pickup);
        }
        return true;
    }
}
