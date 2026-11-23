package icu.ringona.maxinjury;

import com.badlogic.gdx.math.MathUtils;
import org.jbox2d.collision.shapes.CircleShape;
import org.jbox2d.collision.shapes.PolygonShape;
import org.jbox2d.collision.shapes.Shape;
import org.jbox2d.common.Vec2;
import org.jbox2d.dynamics.*;

class Actor {
    final String kind, mesh, texture;
    final Pose pose;
    final float scale;
    final boolean limb;
    Body body;
    private float referenceDensity;
    float[] limbBounds;
    boolean visible = true, collected;
    float lastFire = -10, fuse = -1;
    float injuryRed;
    int blastPulses;
    private float previousY, previousZ, previousAngle;
    private boolean hasPreviousPose;

    Actor(String kind, String mesh, String texture, Pose pose, float scale, boolean limb) {
        this.kind = kind;
        this.mesh = mesh;
        this.texture = texture;
        this.pose = pose;
        this.scale = scale;
        this.limb = limb;
    }

    float depth() {
        return pose.m[9];
    }

    float y() {
        return body == null ? pose.m[10] : body.getPosition().y;
    }

    float z() {
        return body == null ? pose.m[11] : -body.getPosition().x;
    }

    float angle() {
        return body == null ? 0 : body.getAngle();
    }

    void capturePose() {
        previousY = y();
        previousZ = z();
        previousAngle = angle();
        hasPreviousPose = true;
    }

    float renderY(float interpolation) {
        float y = y();
        return hasPreviousPose && interpolation < 1 ? MathUtils.lerp(previousY, y, interpolation) : y;
    }

    float renderZ(float interpolation) {
        float z = z();
        return hasPreviousPose && interpolation < 1 ? MathUtils.lerp(previousZ, z, interpolation) : z;
    }

    float renderAngle(float interpolation) {
        float current = angle();
        if (!hasPreviousPose || interpolation >= 1) return current;
        float turn = current - previousAngle;
        if (Math.abs(turn) > Math.PI) turn = (float) Math.IEEEremainder(turn, 2 * Math.PI);
        return previousAngle + turn * interpolation;
    }

    // Keep the point on the same part of the body when applying a hit to the current physics pose.
    void toPhysicsPoint(Vec2 point, float interpolation) {
        if (!hasPreviousPose || interpolation >= 1) return;
        float u = point.x + renderZ(interpolation), v = point.y - renderY(interpolation);
        float turn = angle() - renderAngle(interpolation);
        float c = (float) Math.cos(turn), s = (float) Math.sin(turn);
        point.set(-z() + c * u - s * v, y() + s * u + c * v);
    }

    void createBody(World world, boolean movable) {
        BodyDef def = new BodyDef();
        def.type = movable ? BodyType.DYNAMIC : BodyType.STATIC;
        def.position.set(-pose.m[11], pose.m[10]);
        def.bullet = movable;
        def.angularDamping = 0.36f;
        body = world.createBody(def);
        body.setUserData(this);
    }

    void addCollider(boolean sphere, float[] size, Pose local, boolean sensor) {
        if (limb) limbBounds = size;
        // Bake the authored 3D rotations into the 2D silhouette, even for out-of-plane props.
        Pose shapePose = pose.times(local);
        float ox = pose.m[11] - shapePose.m[11], oy = shapePose.m[10] - pose.m[10];
        Shape shape;
        if (sphere) {
            CircleShape circle = new CircleShape();
            circle.m_radius = size[0] / 2;
            circle.m_p.set(ox, oy);
            shape = circle;
        } else {
            Vec2[] corners = new Vec2[8];
            int count = 0;
            for (int i = 0; i < 8; i++) {
                float x = ((i & 1) == 0 ? -0.5f : 0.5f) * size[0];
                float y = ((i & 2) == 0 ? -0.5f : 0.5f) * size[1];
                float z = ((i & 4) == 0 ? -0.5f : 0.5f) * size[2];
                // Work in body-relative coordinates to preserve precision on long courses.
                float u = ox - shapePose.m[2] * x - shapePose.m[5] * y - shapePose.m[8] * z;
                float v = oy + shapePose.m[1] * x + shapePose.m[4] * y + shapePose.m[7] * z;
                boolean duplicate = false;
                for (int j = 0; j < count; j++) {
                    if (Math.abs(corners[j].x - u) < 0.0001f
                            && Math.abs(corners[j].y - v) < 0.0001f) duplicate = true;
                }
                if (!duplicate) corners[count++] = new Vec2(u, v);
            }
            PolygonShape polygon = new PolygonShape();
            polygon.set(
                    corners, count); // Box2D constructs the convex hull of the projected corners.
            shape = polygon;
        }
        FixtureDef fixture = new FixtureDef();
        fixture.shape = shape;
        fixture.isSensor = sensor;
        fixture.density = 1;
        fixture.friction = limb ? 0.64f : 0.65f;
        fixture.restitution = limb ? 0.13f : 0.12f;
        fixture.filter.categoryBits = limb ? 2 : 4;
        fixture.filter.maskBits = limb ? 4 : (sensor ? 2 : 6);
        if (!sensor && !limb && body.getType() == BodyType.STATIC)
            fixture.filter.maskBits |= GlassShard.CATEGORY;
        body.createFixture(fixture);
    }

    void setMass(float mass) {
        referenceDensity = mass / body.getMass();
        setMassScale(1);
    }

    void setMassScale(float scale) {
        // Fixtures retain their density while the preview body is kinematic and has zero mass.
        for (Fixture f = body.getFixtureList(); f != null; f = f.getNext()) f.setDensity(referenceDensity * scale);
        body.resetMassData();
    }

    // ARMv7 0xb568 (devices) / 0xb894 (contacts): accumulate injury strength per unit limb mass.
    void markInjury(float strength) {
        float mass = body.getMass();
        if (mass > 0 && strength > 0) injuryRed = Math.min(1, injuryRed + strength / mass);
    }

    // Draw and pick the same interpolated rigid transform, including the original mesh depth.
    void matrix(float[] out, float drawScale, float interpolation) {
        float[] m = pose.m;
        float a = renderAngle(interpolation), c = (float) Math.cos(a), s = (float) Math.sin(a);
        for (int i = 0; i < 3; i++) {
            int src = 3 * i, dst = 4 * i;
            out[dst] = drawScale * m[src];
            out[dst + 1] = drawScale * (c * m[src + 1] - s * m[src + 2]);
            out[dst + 2] = drawScale * (s * m[src + 1] + c * m[src + 2]);
            out[dst + 3] = 0;
        }
        out[12] = depth();
        out[13] = renderY(interpolation);
        out[14] = renderZ(interpolation);
        out[15] = 1;
    }
}
