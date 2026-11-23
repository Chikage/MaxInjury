package icu.ringona.maxinjury;

import com.badlogic.gdx.math.Intersector;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.math.collision.BoundingBox;
import com.badlogic.gdx.math.collision.Ray;
import org.jbox2d.common.Vec2;

/** The reference picks against 3D limb volumes before projecting the impulse onto the play plane. */
final class LimbPicker {
    // 1.1.1 table at 0x289784, indexed relative to ragdoll ID 200.
    private static final int[] SWIPE_BODIES = {0, 1, 8, 9, 10, 11, 12};
    private final Ray viewRay = new Ray(), localRay = new Ray();
    private final Matrix4 model = new Matrix4(), inverse = new Matrix4();
    private final Vector3 extent = new Vector3(), low = new Vector3(), surface = new Vector3();
    private final BoundingBox box = new BoundingBox();

    Actor firstHit(Actor[] limbs, SceneCamera camera,
                   float startX, float startY, float endX, float endY, Vec2 worldHit) {
        float cameraDistance = camera.followDistance;
        float dx = endX - startX, dy = endY - startY;
        float length = (float) Math.hypot(dx, dy) * 320 / camera.height;
        float reach = length == 0 ? 0 : PlayWorld.swipeReach(length) / length;
        // 1.1.1 0xa65c enlarges limb shapes for picking as the camera pulls back.
        float scale = 1.5f + (cameraDistance - 15) * (3.5f / 55);
        int samples = length == 0 ? 1 : 10;
        // The reference accepts a near-body throw at x=450 and rejects x=400 in the 1080×540
        // tutorial. Keep exact surface hits first, then allow the Android port's 32 logical
        // units of finger tolerance around the stationary planar pose.
        for (int pass = 0; pass < 2; pass++) {
            float padding = pass == 0 ? 0 : SceneCamera.worldHeightAtDistance(cameraDistance) * (32f / 320);
            for (int sample = 0; sample < samples; sample++) {
                float fraction = sample / 9f * reach;
                camera.screenRay(startX + dx * fraction, startY + dy * fraction, viewRay);
                Actor first = closestOnRay(limbs, scale, padding, camera.interpolation, worldHit);
                if (first != null) return first;
            }
        }
        return null;
    }

    private Actor closestOnRay(Actor[] limbs, float scale, float padding, float interpolation, Vec2 worldHit) {
        Actor closest = null;
        float closestSquared = 200f * 200f;
        for (int id : SWIPE_BODIES) {
            Actor limb = limbs[id];
            if (limb == null || !limb.visible) continue;
            limb.matrix(model.val, 1, interpolation);
            localRay.set(viewRay).mul(inverse.set(model).inv());
            float[] size = limb.limbBounds;
            extent.set(size[0], size[1], size[2]).scl(.5f * scale);
            extent.add(padding, padding, padding);
            boolean hit;
            if (limb.kind.equals("head")) {
                hit = Intersector.intersectRaySphere(localRay, Vector3.Zero, extent.x, surface);
            } else {
                box.set(low.set(extent).scl(-1), extent);
                hit = Intersector.intersectRayBounds(localRay, box, surface);
            }
            if (!hit) continue;
            surface.mul(model);
            float squared = surface.dst2(viewRay.origin);
            if (squared < closestSquared) {
                closestSquared = squared;
                closest = limb;
                worldHit.set(-surface.z, surface.y);
                limb.toPhysicsPoint(worldHit, interpolation);
                // A torso hit takes priority even when a nearer extremity overlaps it.
                if (id == 0) return closest;
            }
        }
        return closest;
    }
}
