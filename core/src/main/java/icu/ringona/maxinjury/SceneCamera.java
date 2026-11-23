package icu.ringona.maxinjury;

import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.math.collision.Ray;

import org.jbox2d.common.Vec2;

final class SceneCamera {
    private static final float FIELD_OF_VIEW = 23.5f;
    private static final float HEIGHT_AT_UNIT_DISTANCE = 2 * (float) Math.tan(Math.toRadians(FIELD_OF_VIEW * .5));
    int width = 1, height = 1;
    final Matrix4 combined = new Matrix4();
    private final Matrix4 view = new Matrix4(), inverse = new Matrix4();
    private final Vector3 eye = new Vector3(), target = new Vector3(), preview = new Vector3();
    float eyeX, eyeY, eyeZ;
    float interpolation = 1, followDistance;
    private float dirX, dirY, dirZ;
    private boolean opening;
    static final float INTRO_DURATION = .8f;

    void open(PlayWorld world) {
        GameData.Level l = world.level;
        opening = false;
        eyeX = l.introEye[0];
        eyeY = l.introEye[1];
        eyeZ = l.introEye[2];
        // The authored preview target stays on the play plane even on long, side-on courses.
        dirX = l.look[0] - l.eye[0];
        dirY = l.look[1] - l.eye[1];
        dirZ = l.look[2] - l.eye[2];
        if (dirX == 0 && dirY == 0 && dirZ == 0) {
            dirX = -(float) Math.sin(l.yaw);
            dirZ = (float) Math.cos(l.yaw);
        }
        update(world);
    }

    void beginIntro(PlayWorld world) {
        opening = true;
        update(world);
    }

    void resize(int w, int h) {
        width = Math.max(1, w);
        height = Math.max(1, h);
    }

    void update(PlayWorld w) {
        update(w, 1);
    }

    void update(PlayWorld w, float interpolation) {
        this.interpolation = interpolation;
        followDistance = w.distance;
        if (w.overview()) {
            eye.set(eyeX, eyeY, eyeZ);
            target.set(eye).add(dirX, dirY, dirZ);
        } else {
            float y = w.focusY, z = w.focusZ;
            if (interpolation < 1) {
                y = MathUtils.lerp(w.previousFocusY, y, interpolation);
                z = MathUtils.lerp(w.previousFocusZ, z, interpolation);
                followDistance = MathUtils.lerp(w.previousDistance, followDistance, interpolation);
            }
            y = Math.max(2, y);
            eye.set(w.plane + followDistance, y + 0.65f, z);
            target.set(w.plane, y, z);
            if (opening) {
                float t = MathUtils.clamp((w.time - (1 - interpolation) * PlayWorld.STEP) / INTRO_DURATION, 0, 1);
                opening = t < 1;
                float from = 1 - t * t * (3 - 2 * t);
                float depth = Math.abs(dirX) > .001f ? Math.max(1, (w.plane - eyeX) / dirX) : 1;
                eye.lerp(preview.set(eyeX, eyeY, eyeZ), from);
                target.lerp(preview.add(dirX * depth, dirY * depth, dirZ * depth), from);
            }
        }
        view.setToLookAt(eye, target, Vector3.Y);
        combined.setToProjection(0.1f, 1600, FIELD_OF_VIEW, (float) width / height).mul(view);
        inverse.set(combined).inv();
    }

    boolean project(Actor actor, Vec2 result) {
        return project(actor.depth(), actor.renderY(interpolation), actor.renderZ(interpolation), result);
    }

    boolean project(float x, float y, float z, Vec2 result) {
        float[] vp = combined.val;
        float w = vp[3] * x + vp[7] * y + vp[11] * z + vp[15];
        if (w <= 0.1f) return false;
        result.x = width * (0.5f + 0.5f * (vp[0] * x + vp[4] * y + vp[8] * z + vp[12]) / w);
        result.y = height * (0.5f - 0.5f * (vp[1] * x + vp[5] * y + vp[9] * z + vp[13]) / w);
        return true;
    }

    void screenRay(float sx, float sy, Ray ray) {
        ray.origin.set(eye);
        ray.direction.set(2 * sx / width - 1, 1 - 2 * sy / height, 1).prj(inverse).sub(eye).nor();
    }

    static float worldHeightAtDistance(float distance) {
        return distance * HEIGHT_AT_UNIT_DISTANCE;
    }

    // Intersect a screen ray with an authored depth. Return planar (right, up) coordinates.
    boolean intersect(float sx, float sy, float depth, Vec2 result) {
        float x = 2 * sx / width - 1, y = 1 - 2 * sy / height;
        float[] m = inverse.val;
        float a = m[0] * x + m[4] * y + m[12], b = m[1] * x + m[5] * y + m[13];
        float c = m[2] * x + m[6] * y + m[14], w = m[3] * x + m[7] * y + m[15];
        float denominator = m[8] - depth * m[11];
        if (Math.abs(denominator) < 0.00001f) return false;
        float t = (depth * w - a) / denominator, scale = w + t * m[11];
        if (scale <= 0) return false;
        result.set(-(c + t * m[10]) / scale, (b + t * m[9]) / scale);
        return true;
    }
}
