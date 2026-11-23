package icu.ringona.maxinjury;

import org.jbox2d.common.Vec2;
import org.jbox2d.dynamics.*;
import org.jbox2d.dynamics.joints.RevoluteJointDef;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

final class Ragdoll {
    static final int MIN_WEIGHT_PERCENT = 50, DEFAULT_WEIGHT_PERCENT = 100, MAX_WEIGHT_PERCENT = 150;
    // At a displayed 100%, each limb uses 75% of its authored mass.
    private static final int BASE_MASS_PERCENT = 75;
    static final int BASIS_POINTS_PER_UNIT = 10_000;
    private static final Pose UPRIGHT = Pose.at(0, 0, 0);
    // Two original 1.1.1 idle captures put the hands near the hips, zero to eleven degrees
    // behind the shoulder in side view. Use one relaxed pose for the planar model.
    private static final float ARM_LEAN = (float) Math.toRadians(6);
    final List<Actor> limbs = new ArrayList<>(15);
    // Original ID 200..214 order. Ray ties and successive flame contacts use this ordering.
    final Actor[] byId = new Actor[15];
    final Actor torso;
    private final JSONObject sizes;
    private final World world;
    private final Pose spawn;
    private final Vec2 impulse = new Vec2();
    private boolean dynamic;
    private int weightPercent;

    Ragdoll(World world, Pose spawn, JSONObject sizes) {
        this.world = world;
        this.spawn = spawn;
        this.sizes = sizes;
        float chestW = d("BodyWidth"), chestH = d("BodyHeight");
        torso = part(200, "body", 0, 0, 0, chestW, chestH, d("BodyDepth"), 25, UPRIGHT);
        float headSize = d("HeadThick");
        Actor head = part(201, "head", 0, d("HeadY"), d("HeadZ"), headSize, headSize, headSize, 35, UPRIGHT);
        float hipH = d("HipHeight"), hipY = -(chestH + hipH) / 2 - d("BodyHipGap");
        Actor hip = part(208, "hip", 0, hipY, 0, d("HipWidth"), hipH, d("HipDepth"), 40, UPRIGHT);
        connect(torso, head, 0, chestH / 2, 0, 0.7f, false);
        connect(torso, hip, 0, hipY + hipH / 2, 0, 0.52f, false);
        for (int side : new int[] {-1, 1}) {
            int sideId = side < 0 ? 0 : 1;
            String suffix = side < 0 ? "_l" : "_r";
            Pose armRotation = Pose.aroundZ(-side * (float) Math.PI / 2).turned(ARM_LEAN);
            float alongX = side * armRotation.m[0];
            float alongY = side * armRotation.m[1];
            float alongZ = side * armRotation.m[2];
            float jx = side * chestW / 2, jy = d("ShoulderY"), jz = d("ArmZ");
            Actor parent = torso;
            String[] names = {"arm", "forearm", "hand"};
            String[] prefixes = {"Arm", "ForeArm", "Hand"};
            float[] gaps = {d("ShoulderArmGap"), d("ArmForeArmGap"), d("ForeArmHandGap")};
            float[] masses = {25, 10, 3};
            for (int i = 0; i < names.length; i++) {
                float length = d(prefixes[i] + "Length"), thick = d(prefixes[i] + "Thick");
                float half = (length + gaps[i]) / 2;
                Actor arm =
                        part(
                                202 + 2 * i + sideId,
                                names[i] + suffix,
                                jx + alongX * half,
                                jy + alongY * half,
                                jz + alongZ * half,
                                length,
                                thick,
                                thick,
                                masses[i],
                                armRotation);
                connect(parent, arm, jx, jy, jz, i == 0 ? 1.3f : 1, false);
                jx += alongX * 2 * half;
                jy += alongY * 2 * half;
                jz += alongZ * 2 * half;
                parent = arm;
            }
            float thigh = d("ThighLength"), shin = d("LegLength"), footH = d("FootHeight");
            float thighY = hipY - (hipH + thigh) / 2 - d("HipThighGap");
            float kneeY = thighY - (thigh + d("ThighLegGap")) / 2;
            float shinY = thighY - (thigh + shin) / 2 - d("ThighLegGap");
            float footY = shinY - (shin + footH) / 2 - d("LegFootGap");
            float ux = side * d("ThighX"), lx = side * d("LegX"), lz = d("LegZ");
            Actor upper =
                    part(
                            209 + sideId,
                            "thigh" + suffix,
                            ux,
                            thighY,
                            0,
                            d("ThighThick"),
                            thigh,
                            d("ThighThick"),
                            20,
                            UPRIGHT);
            Actor lower =
                    part(211 + sideId, "leg" + suffix, lx, shinY, lz, d("LegThick"), shin, d("LegThick"), 10, UPRIGHT);
            Actor foot =
                    part(
                            213 + sideId,
                            "foot" + suffix,
                            lx,
                            footY,
                            d("FootZ"),
                            d("FootWidth"),
                            footH,
                            d("FootDepth"),
                            5,
                            UPRIGHT);
            connect(hip, upper, ux, thighY + thigh * 0.46f, 0, 0.95f, false);
            connect(upper, lower, lx, kneeY, lz * 0.5f, 2.1f, true);
            connect(lower, foot, lx, footY + footH / 2, lz, 0.85f, true);
        }
        for (Actor part : limbs) part.body.setType(BodyType.KINEMATIC);
        setWeightPercent(DEFAULT_WEIGHT_PERCENT);
    }

    static int clampWeightPercent(int percent) {
        return Math.max(MIN_WEIGHT_PERCENT, Math.min(MAX_WEIGHT_PERCENT, percent));
    }

    int weightPercent() { return weightPercent; }

    int weightBasisPoints() { return weightPercent * BASE_MASS_PERCENT; }

    float weightScale() { return (float) weightBasisPoints() / BASIS_POINTS_PER_UNIT; }

    void setWeightPercent(int percent) {
        percent = clampWeightPercent(percent);
        if (percent == weightPercent) return;
        weightPercent = percent;
        float scale = weightScale();
        for (Actor part : limbs) part.setMassScale(scale);
    }

    private float d(String key) {
        return (float) sizes.optDouble(key);
    }

    private Actor part(
            int id,
            String name,
            float x,
            float y,
            float z,
            float w,
            float h,
            float depth,
            float mass,
            Pose rotation) {
        Pose pose = spawn.times(Pose.at(x, y, z)).times(rotation);
        Actor part = new Actor(name, "rd3_" + name, "max", pose, 0.1f, true);
        part.createBody(world, true);
        part.addCollider(name.equals("head"), new float[] {w, h, depth}, Pose.at(0, 0, 0), false);
        part.setMass(mass);
        byId[id - 200] = part;
        limbs.add(part);
        return part;
    }

    private void connect(Actor a, Actor b, float x, float y, float z, float range, boolean hinge) {
        Vec2 anchor = new Vec2(-spawn.point(2, x, y, z), spawn.point(1, x, y, z));
        RevoluteJointDef pin = new RevoluteJointDef();
        pin.initialize(a.body, b.body, anchor);
        pin.enableLimit = true;
        pin.lowerAngle = hinge && spawn.m[0] < 0 ? -0.15f : -range;
        pin.upperAngle = hinge && spawn.m[0] >= 0 ? 0.15f : range;
        world.createJoint(pin);
    }

    void glove(Actor selected, float nx, float ny, boolean strong) {
        activate();
        // 0xb4ef4..0xb4f7c uses the authored limb masses. Keep that punch impulse at every weight.
        for (Actor part : limbs) {
            float speed = (part == selected ? (strong ? 50 : 3) : (strong ? 10 : 1)) / weightScale();
            push(part, nx * speed, ny * speed);
        }
    }

    void throwAt(Actor selected, Vec2 point, float ux, float uy, float magnitude) {
        activate();
        for (Actor part : limbs) {
            Vec2 velocity = part.body.getLinearVelocity();
            float opposing = velocity.x * ux + velocity.y * uy;
            if (opposing < 0) part.body.setLinearVelocity(
                    impulse.set(velocity.x - opposing * ux, velocity.y - opposing * uy));
        }
        // 0x77608..0x777b4: the large impulse goes through the torso center. Two smaller
        // impulses share the ray intersection. Its Y/Z offset supplies the in-plane torque.
        // The original third impulse also jitters its depth by ±0.5, outside this plane.
        impulse.set(0.8f * magnitude * ux, 0.8f * magnitude * uy);
        torso.body.applyLinearImpulse(impulse, torso.body.getWorldCenter());
        impulse.set(0.1f * magnitude * ux, 0.1f * magnitude * uy);
        selected.body.applyLinearImpulse(impulse, point);
        impulse.set(0.2f * magnitude * ux, 0.2f * magnitude * uy);
        torso.body.applyLinearImpulse(impulse, point);
    }

    void activate() {
        if (dynamic) return;
        for (Actor part : limbs) part.body.setType(BodyType.DYNAMIC);
        dynamic = true;
    }

    int shock(float nx, float ny) {
        activate();
        int points = 0;
        float kickSpeed = 15 / weightScale();
        for (Actor part : limbs) {
            Vec2 velocity = part.body.getLinearVelocity();
            float inward = Math.min(0, velocity.x * nx + velocity.y * ny);
            // 0xb509c..0xb51a4 cancels inward speed before the kick of 15 at reference mass.
            push(part, nx * (kickSpeed - inward), ny * (kickSpeed - inward));
            float injury = part.body.getMass() * kickSpeed;
            points += Math.round(injury);
        }
        return points;
    }

    private void push(Actor part, float vx, float vy) {
        float mass = part.body.getMass();
        impulse.set(mass * vx, mass * vy);
        part.body.applyLinearImpulse(impulse, part.body.getWorldCenter());
    }

    void accelerate(float ax, float ay, float seconds) {
        if (ax == 0 && ay == 0) return;
        float dt = seconds / weightScale();
        for (Actor part : limbs) push(part, ax * dt, ay * dt);
    }

    void gravity(boolean enabled) {
        for (Actor part : limbs) part.body.setGravityScale(enabled ? 1 : 0);
    }
}
