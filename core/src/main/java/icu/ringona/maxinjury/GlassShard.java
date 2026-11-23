package icu.ringona.maxinjury;

import java.util.Random;
import org.jbox2d.common.Vec2;
import org.jbox2d.dynamics.Filter;
import org.jbox2d.dynamics.Fixture;

/** One of the five mesh blocks in glass.xml, centered on its corresponding box. */
final class GlassShard extends Actor {
    static final String[] MESHES = {"fx_glassA", "fx_glassB", "fx_glassC", "fx_glassD", "fx_glassE"};
    static final int CATEGORY = 8;
    static final float LIFE = 2.5f;
    private static final Pose LOCAL_CENTER = Pose.at(0, 0, 0);
    final float tumble;
    float age;

    GlassShard(Actor pane, int index, GameData.Collider shape, float hitU, float hitY,
               float incomingU, float incomingY, Random random) {
        super("glassShard", MESHES[index], pane.texture, pane.pose.times(shape.pose), pane.scale, false);
        createBody(pane.body.getWorld(), true);
        body.setBullet(false);
        addCollider(false, shape.size, LOCAL_CENTER, false);
        Fixture fixture = body.getFixtureList();
        Filter filter = fixture.getFilterData();
        filter.categoryBits = CATEGORY;
        filter.maskBits = 4; // Only solid scenery accepts debris. Shards cannot hit Max or trigger devices.
        fixture.setFilterData(filter);
        fixture.setRestitution(0.32f);

        // Carry the pane through the impact, spreading the pieces around the contact point.
        float carry = Math.min(0.55f, 12 / Math.max(1, (float) Math.hypot(incomingU, incomingY)));
        Vec2 center = body.getPosition();
        float du = Pose.clamp(center.x - hitU, -2, 2);
        float dy = Pose.clamp(center.y - hitY, -2, 2);
        body.setLinearVelocity(new Vec2(carry * incomingU + 2 * du + 3 * (random.nextFloat() - 0.5f),
                carry * incomingY + 2 * dy + 1 + 2 * random.nextFloat()));
        float spin = 3 + 6 * random.nextFloat();
        body.setAngularVelocity(random.nextBoolean() ? spin : -spin);
        tumble = 0.6f + 0.8f * random.nextFloat();
        capturePose();
    }

    float opacity(float interpolation) {
        float t = age - (1 - interpolation) * PlayWorld.STEP;
        return Pose.clamp((LIFE - t) / 0.4f, 0, 1);
    }
}
