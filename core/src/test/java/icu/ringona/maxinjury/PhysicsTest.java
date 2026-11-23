package icu.ringona.maxinjury;

import static org.junit.Assert.*;

import org.jbox2d.common.Vec2;
import org.jbox2d.dynamics.contacts.ContactEdge;
import org.json.JSONObject;
import org.junit.BeforeClass;
import org.junit.Test;

import java.nio.file.*;
import java.util.*;

public class PhysicsTest {
    private static GameData data;
    private static final Path ASSETS = Paths.get("assets/game");
    // Pitch of the horizontal treads at X=0 in the rendered meshes, inside the decorative rails.
    // The original collision boxes use a pitch of 0.5333.
    private static final float MESH_STEP = 0.5328f;

    @BeforeClass
    public static void load() throws Exception {
        data =
                new GameData(
                        new String(
                                Files.readAllBytes(ASSETS.resolve("levels.json")),
                                java.nio.charset.StandardCharsets.UTF_8),
                        new String(
                                Files.readAllBytes(ASSETS.resolve("effects.json")),
                                java.nio.charset.StandardCharsets.UTF_8));
    }

    private PlayWorld world(GameData.Level level) {
        return new PlayWorld(data, level, (name, volume) -> {});
    }

    private PlayWorld original(String name) {
        return world(data.levels.stream().filter(l -> l.name.equals(name)).findFirst().get());
    }

    private GameData.Placement at(String kind, float depth, float y, float z) {
        return new GameData.Placement(kind, Pose.at(depth, y, z));
    }

    private PlayWorld fixture(GameData.Placement... placements) throws Exception {
        return fixture((name, volume) -> {}, placements);
    }

    private PlayWorld fixture(PlayWorld.Audio audio, GameData.Placement... placements) throws Exception {
        JSONObject j = data.blank.json().put("gravity", -8).put("swipes", 0);
        GameData.Level l = new GameData.Level(j);
        l.objects.clear();
        Collections.addAll(l.objects, placements);
        PlayWorld w = new PlayWorld(data, l, audio);
        w.start();
        return w;
    }

    private static void steps(PlayWorld w, int n, float tilt) {
        for (int i = 0; i < n; i++) w.step(tilt);
    }

    private static long collected(PlayWorld w, String kind) {
        return w.actors.stream().filter(p -> p.kind.equals(kind) && !p.visible).count();
    }

    @Test
    public void stairCollidersMeetEveryVisibleTreadIncludingMirroredAndRotatedStairs()
            throws Exception {
        Pose upright = Pose.at(0, 0, 0);
        assertStairTreads("stairsA", 8, -1, upright);
        assertStairTreads("stairsB", 16, -1, upright);
        assertStairTreads("stairsC", 32, -1, upright);
        assertStairTreads("stairsBm", 16, 1, upright);
        assertStairTreads("stairsA", 8, -1, Pose.at(0, 6, -3).turned(0.45f));
    }

    private void assertStairTreads(String kind, int count, int direction, Pose pose)
            throws Exception {
        PlayWorld w = fixture(at("ragdoll_max", 0, 100, 100), new GameData.Placement(kind, pose));
        Actor stairs = w.actors.get(0);
        for (int i = 0; i < count; i++) {
            float z = direction * (i - 0.5f) * MESH_STEP;
            float y = (i + 1) * MESH_STEP;
            Vec2 expected = inPlayPlane(pose, y, z);
            Vec2 hit = new Vec2(Float.NaN, Float.NaN);
            w.physics.raycast(
                    (fixture, point, normal, fraction) -> {
                        if (fixture.getBody() != stairs.body) return -1;
                        hit.set(point);
                        return fraction;
                    },
                    inPlayPlane(pose, y + 2, z),
                    inPlayPlane(pose, y - 2, z));
            String tread = kind + " tread " + (i + 1);
            assertEquals(tread, expected.x, hit.x, 0.02f);
            assertEquals(tread, expected.y, hit.y, 0.02f);
        }
    }

    private static Vec2 inPlayPlane(Pose pose, float y, float z) {
        return new Vec2(-pose.point(2, 0, y, z), pose.point(1, 0, y, z));
    }

    @Test public void originalRampSectionsShareTheirVisibleSurfaceWithTheSolver() throws Exception {
        int courses = 0, points = 0;
        for (GameData.Level l : data.levels) {
            if (l.slope.length == 0) continue;
            courses++;
            points += l.slope.length;
            PlayWorld w = world(l);
            for (int i = 1; i < l.slope.length; i++) {
                float[] a = l.slope[i - 1], b = l.slope[i];
                Vec2 center = new Vec2(-(a[2] + b[2]) / 2, (a[1] + b[1]) / 2);
                Vec2 normal = new Vec2(a[1] - b[1], a[2] - b[2]);
                normal.normalize();
                Vec2 hit = new Vec2(Float.NaN, Float.NaN);
                w.physics.raycast((f, p, n, fraction) -> {
                    Actor actor = (Actor) f.getBody().getUserData();
                    if (actor == null || !actor.kind.equals("slope")) return -1;
                    hit.set(p);
                    return fraction;
                }, center.add(normal), center.sub(normal));
                int topA = (i - 1) * 12 * 8, topB = topA + 2 * 8;
                assertEquals(l.name, -(w.slope.vertices[topA + 2] + w.slope.vertices[topB + 2]) / 2, hit.x, .003);
                assertEquals(l.name, (w.slope.vertices[topA + 1] + w.slope.vertices[topB + 1]) / 2, hit.y, .003);
                assertEquals(l.name, 10, w.slope.vertices[topA] - w.slope.vertices[topA + 8], .001);
            }
        }
        assertEquals(12, courses);
        assertEquals(175, points);

        GameData.Level level = original("1 A Gentle Intro").level.copy();
        level.objects.clear();
        level.objects.add(at("ragdoll_max", 0, 8, 5));
        level.swipes = 0;
        PlayWorld w = world(level);
        w.start();
        for (Actor part : w.doll.limbs) part.body.setLinearVelocity(new Vec2(-4, 0));
        boolean landed = false;
        for (int step = 0; step < 85; step++) {
            w.step(0);
            for (Actor limb : w.doll.limbs) {
                for (ContactEdge e = limb.body.getContactList(); e != null; e = e.next) {
                    Actor other = (Actor) e.other.getUserData();
                    if (other != null && other.kind.equals("slope") && e.contact.isTouching()) landed = true;
                }
            }
        }
        assertTrue("Max made contact with the ramp", landed);
        assertTrue("Max moved downhill on the ramp", w.doll.torso.z() > 8 && w.doll.torso.y() > 2);
        assertEquals(0, data.blank.slope.length);
        assertArrayEquals(data.blank.eye, data.blank.introEye, 0);
    }

    @Test
    public void swipesCollectorGloveCarriesMaxOntoTheStairsWithoutCrossingTheUnderside() {
        PlayWorld w = original("4 Swipes Collector");
        // Use the closest setting to the authored mass so the punch lands on these stairs.
        w.doll.setWeightPercent(133);
        Actor stairs =
                w.actors.stream()
                        .filter(a -> a.kind.equals("stairsA") && a.y() > 10)
                        .findFirst()
                        .get();
        w.start();
        w.fire(w.devices.get(0), false);
        boolean touched = false;
        Set<Actor> pastBottom = new HashSet<>();
        for (int frame = 0; frame < 420; frame++) {
            w.step(0);
            for (ContactEdge e = stairs.body.getContactList(); e != null; e = e.next) {
                if (e.contact.isTouching() && w.doll.limbs.contains(e.other.getUserData())) {
                    touched = true;
                }
            }
            for (Actor limb : w.doll.limbs) {
                float uphill = stairs.z() - limb.z();
                if (uphill < -MESH_STEP) pastBottom.add(limb);
                if (!pastBottom.contains(limb)
                        && uphill > -MESH_STEP + 0.05f
                        && uphill < 7 * MESH_STEP - 0.05f) {
                    float underside = stairs.y() + uphill - MESH_STEP;
                    assertTrue(
                            limb.kind + " crossed the stairs at frame " + frame,
                            limb.y() >= underside - 0.10f);
                }
            }
        }
        assertTrue("Max never landed on the stairs", touched);
        assertTrue("Max did not roll off the low end", pastBottom.contains(w.doll.torso));
        assertEquals(2, w.swipes);
    }

    @Test
    public void allCoursesBuildWithOriginalBodiesAndResources() {
        assertEquals(59, data.levels.size());
        int placements = 0;
        for (GameData.Level l : data.levels) {
            PlayWorld w = world(l);
            assertEquals(15, w.doll.limbs.size());
            assertEquals(-8, l.gravity, 0);
            assertTrue(w.physics.getJointCount() >= 14);
            placements += l.objects.size();
            w.start();
            steps(w, 12, 0);
            for (Actor p : w.actors) {
                assertTrue(l.name, Float.isFinite(p.y()) && Float.isFinite(p.z()));
                assertTrue(p.mesh, Files.exists(ASSETS.resolve(p.mesh + ".mesh")));
                assertTrue(p.texture, Files.exists(ASSETS.resolve(p.texture + ".png")));
            }
        }
        assertEquals(2585, placements);
    }

    @Test
    public void allLimbsFallAtCourseGravityWithoutHorizontalOrDepthDrift() throws Exception {
        PlayWorld w = fixture(at("ragdoll_max", 0, 40, 0));
        float[] initial = new float[15];
        for (int i = 0; i < 15; i++) initial[i] = w.doll.limbs.get(i).y();
        steps(w, 60, 0);
        for (int i = 0; i < 15; i++) {
            Actor p = w.doll.limbs.get(i);
            assertEquals(initial[i] - 4, p.y(), 0.12);
            assertEquals(-8, p.body.getLinearVelocity().y, 0.05);
            assertEquals(p.pose.m[11], p.z(), 0.03);
        }
    }

    @Test
    public void weightSurvivesActivationAndChangesInPlaceWhilePaused() {
        PlayWorld reference = original("Tutorial-1 Swipes"), w = world(reference.level);
        reference.doll.activate();
        assertEquals(100, reference.doll.weightPercent());
        assertEquals(18.75f, reference.doll.torso.body.getMass(), .0001f); // 75% of the authored 25.
        w.doll.setWeightPercent(20);
        assertEquals(50, w.doll.weightPercent());
        w.start();
        assertEquals(0, w.doll.torso.body.getMass(), 0); // Remains armed until the first throw.
        w.swipe(w.doll.torso, 120, -60, 320);
        w.pause();
        Vec2 position = new Vec2(w.doll.torso.body.getPosition());
        Vec2 velocity = new Vec2(w.doll.torso.body.getLinearVelocity());
        for (int requested : new int[] {50, 500, 137, 100}) {
            w.doll.setWeightPercent(requested);
            int percent = Math.min(requested, 150);
            assertEquals(percent, w.doll.weightPercent());
            for (int i = 0; i < w.doll.byId.length; i++) {
                Actor base = reference.doll.byId[i], part = w.doll.byId[i];
                assertEquals(base.body.getMass() * percent / 100, part.body.getMass(), .0001f);
                assertEquals(base.body.getInertia() * percent / 100, part.body.getInertia(), .0001f);
            }
            assertEquals(position, w.doll.torso.body.getPosition());
            assertEquals(velocity, w.doll.torso.body.getLinearVelocity());
        }
        w.resume();
        assertEquals(PlayWorld.State.PLAYING, w.state);
        assertEquals(9, w.swipes);
    }

    @Test
    public void heavierDollsFlyLowerAndLandCloserAfterTheSameThrow() throws Exception {
        float previousHeight = Float.POSITIVE_INFINITY, previousRange = Float.POSITIVE_INFINITY;
        for (int percent : new int[] {50, 100, 150}) {
            PlayWorld w = fixture(at("ragdoll_max", 0, 50, 0));
            w.doll.setWeightPercent(percent);
            w.swipes = 1;
            Actor torso = w.doll.torso;
            w.swipe(torso, 100, -100, 320);
            float peak = 0;
            for (int i = 0; i < 900; i++) {
                w.step(0);
                peak = Math.max(peak, torso.y() - 50);
                if (torso.y() <= 50) break;
            }
            assertTrue("returned to launch height", torso.y() <= 50);
            float range = -torso.z();
            assertTrue(peak > 0 && peak < previousHeight);
            assertTrue(range > 0 && range < previousRange);
            previousHeight = peak;
            previousRange = range;
        }
    }

    @Test
    public void weightScalesDeviceKicksSteeringAndDirectDamageOnce() throws Exception {
        for (int percent : new int[] {50, 100, 123, 150}) {
            PlayWorld w = fixture(at("ragdoll_max", 0, 20, 0), at("electricFlat", 0, 20, 0),
                    at("shotgun", 0, 20, 0));
            w.doll.setWeightPercent(percent);
            Actor torso = w.doll.torso;
            float scale = .75f * percent / 100;
            for (Actor part : w.doll.limbs) part.body.setLinearVelocity(new Vec2(-7, 2));
            w.fire(w.devices.get(0), true);
            assertEquals(15 / scale, torso.body.getLinearVelocity().x, .001f);
            assertEquals(2, torso.body.getLinearVelocity().y, .001f);
            assertEquals((int) (3690 * scale), w.damage);

            isolate(w, torso, 0, 20);
            torso.body.setLinearVelocity(new Vec2());
            w.fire(w.devices.get(1), true);
            assertEquals(5 * 70 / (25 * scale), torso.body.getLinearVelocity().x, .001f);
            assertEquals((int) ((3690 + 5 * 350) * scale), w.damage);
            w.doll.glove(torso, 0, 1, true);
            assertEquals(50 / scale, torso.body.getLinearVelocity().y, .001f);
            w.doll.accelerate(0, 12, .25f);
            assertEquals(53 / scale, torso.body.getLinearVelocity().y, .001f);
        }
    }

    @Test
    public void sameSpeedGroundImpactAwardsDamageInProportionToWeight() throws Exception {
        int standard = 0;
        for (int percent : new int[] {100, 50, 150}) {
            PlayWorld w = fixture(at("ragdoll_max", 0, 10, 0), at("ground", 0, 0, 0));
            w.doll.setWeightPercent(percent);
            for (int i = 0; i < 180 && w.damage == 0; i++) w.step(0);
            assertTrue(w.damage > 0);
            if (percent == 100) standard = w.damage;
            assertEquals(standard * percent / 100f, w.damage, 5);
        }
    }

    @Test
    public void tunnelAndShaftPreserveSilhouettesAcrossPausesAndExplosions() {
        PlayWorld tunnel = original("32 Tunnel Run");
        tunnel.start();
        steps(tunnel, 180, 0);
        assertTrue(collected(tunnel, "jetpack") > 0);
        PlayWorld shaft = original("34 Bomb Shaft Ascent");
        shaft.start();
        shaft.swipe(shaft.doll.torso, 0, -0.42f * 320, 320);
        steps(shaft, 18, 0);
        shaft.pause();
        float y = shaft.doll.torso.y();
        steps(shaft, 60, 0);
        assertEquals(y, shaft.doll.torso.y(), 0);
        shaft.resume();
        float peak = y;
        for (int i = 0; i < 216; i++) {
            shaft.step(0);
            float h = shaft.doll.torso.y(), z = shaft.doll.torso.z();
            peak = Math.max(h, peak);
            if (h >= 2 && h <= 26) assertTrue("left shaft: " + z, z >= -4.6 && z <= 3.9);
        }
        assertTrue(peak > 6);
        assertTrue(collected(shaft, "bombred") > 0);
    }

    @Test
    public void depthOffsetPlatformPickupsAndDeviceUseSamePlayPlane() throws Exception {
        PlayWorld w =
                fixture(
                        at("ground", -20, 0, 0),
                        at("ragdoll_max", 0, 13, 0),
                        at("floorB", 12, 7, 0),
                        at("swipe", -10, 10, 0),
                        at("swipe", -10, 10, 9));
        steps(w, 180, 0);
        assertTrue(w.doll.torso.y() > 6);
        assertEquals(1, w.swipes);
        PlayWorld aiming = fixture(at("ragdoll_max", 0, 4, 0), at("shotgun", -18, 4, 4));
        aiming.fire(aiming.devices.get(0), true);
        steps(aiming, 24, 0);
        assertTrue(aiming.damage >= 280);
        assertTrue(aiming.doll.torso.z() < -2);
    }

    @Test
    public void weightlessChargeStacksAndFreezesOnlyTheDoll() throws Exception {
        PlayWorld w =
                fixture(
                        at("ragdoll_max", 0, 150, 0),
                        at("zerogravity", 0, 146.1f, 0),
                        at("zerogravity", 0, 145.4f, 0),
                        at("prop_box_0", 0, 150, 9));
        steps(w, 72, 0);
        assertEquals(2, collected(w, "zerogravity"));
        float charge = w.weightless, vy = w.doll.torso.body.getLinearVelocity().y;
        assertTrue(charge > 8.8);
        w.pause();
        steps(w, 90, 0);
        assertEquals(charge, w.weightless, 0);
        w.resume();
        steps(w, 520, 0);
        assertEquals(vy, w.doll.torso.body.getLinearVelocity().y, 0.12);
        steps(w, 85, 0);
        assertEquals(0, w.weightless, 0);
        assertTrue(w.doll.torso.body.getLinearVelocity().y < vy - 3);
        assertEquals(
                1,
                w.actors.stream()
                        .filter(p -> p.kind.equals("prop_box_0"))
                        .findFirst()
                        .get()
                        .body
                        .getGravityScale(),
                0);
    }

    @Test
    public void tiltRemapsFourRotationsAndUsesSampleTime() {
        float g = TiltInput.EARTH_G;
        for (int rotation = 0; rotation < 4; rotation++) {
            TiltInput t = new TiltInput();
            float ax = new float[] {-g, 0, g, 0}[rotation],
                    ay = new float[] {0, g, 0, -g}[rotation];
            t.sample(0, 0, 1_000_000_000L, rotation);
            t.sample(ax, ay, 1_050_000_000L, rotation);
            assertEquals(0.1, t.angle(), 0.0001);
            assertEquals(0.1875, t.meterFraction(), 0.0001);
            t.sample(-ax, -ay, 1_040_000_000L, rotation);
            t.sample(ax, ay, 1_150_000_000L, rotation);
            assertEquals(1 - 0.729, t.angle(), 0.0001);
            t.calibrate();
            assertEquals(0, t.angle(), 0);
            assertEquals(0, t.meterFraction(), 0);
            t.reset();
            assertFalse(t.ready());
        }
        TiltInput meter = new TiltInput();
        meter.sampleHorizontalG(-.45f, 1, 0);
        assertEquals(-.84375, meter.meterFraction(), .0001);
        meter.sampleHorizontalG(.55f, 2, 1);
        assertEquals(1, meter.meterFraction(), 0);
        float full = 200 * (float) Math.sin(TiltInput.LIMIT);
        assertEquals(full, TiltInput.acceleration(TiltInput.LIMIT, -5, -8, false), 0.001);
        assertEquals(0, TiltInput.acceleration(TiltInput.LIMIT, 5, -8, false), 0);
        assertEquals(0, TiltInput.acceleration(TiltInput.LIMIT, 0, 8, false), 0);
        assertEquals(full * 0.5, TiltInput.acceleration(TiltInput.LIMIT, 0, 8, true), 0.001);
        assertEquals(0, TiltInput.acceleration(0.14f, 0, -8, false), 0);
    }

    @Test
    public void swipeUsesLogicalScreenHeightAndSplitsImpulseBetweenTorsoAndHitLimb() {
        for (int height : new int[] {320, 720, 1440}) {
            PlayWorld w = original("Tutorial-1 Swipes");
            w.start();
            Actor selected = w.doll.limbs.get(1);
            w.swipe(selected, -0.4f * height, -0.25f * height, height);
            assertEquals(9, w.swipes);
            float length = (float) Math.hypot(-128, 80);
            for (Actor limb : w.doll.limbs) {
                float fraction = limb == w.doll.torso ? 1 : (limb == selected ? 0.1f : 0);
                float speed = fraction * 2880 / limb.body.getMass();
                assertEquals(speed * -128 / length, limb.body.getLinearVelocity().x, 0.01);
                assertEquals(speed * 80 / length, limb.body.getLinearVelocity().y, 0.01);
            }
            assertEquals(0, selected.body.getAngularVelocity(), 0.001); // hit the head's center
            assertTrue(w.doll.torso.body.getAngularVelocity() > 0);
        }
    }

    @Test
    public void identicalSwipesAtOppositeSidesOfOneLimbProduceOppositeTorques() {
        float[] rotations = new float[2];
        int[] scores = new int[2];
        for (int i = 0; i < 2; i++) {
            PlayWorld w = original("Tutorial-1 Swipes");
            w.start();
            Actor torso = w.doll.torso;
            Vec2 hit = new Vec2(torso.body.getWorldCenter());
            hit.x += i == 0 ? -0.25f : 0.25f;
            w.swipe(torso, -163.6f, -70.4f, 320, hit);
            rotations[i] = torso.body.getAngularVelocity();
            assertEquals(3168 / torso.body.getMass(), torso.body.getLinearVelocity().length(), 0.01);
            steps(w, 1200, 0);
            scores[i] = w.damage;
        }
        assertTrue(rotations[0] < 0);
        assertEquals(-rotations[0], rotations[1], 0.01);
        assertNotEquals(scores[0], scores[1]);
    }

    @Test
    public void swipeFloorCurveLimitAndOpposingVelocityFollowTheOriginalGesture() throws Exception {
        assertEquals(30, PlayWorld.swipeReach(60), 0);
        assertEquals(120, PlayWorld.swipeReach(120), 0);
        assertEquals(120, PlayWorld.swipeReach(240), 0);
        for (float length : new float[] {60, 100, 120, 240}) {
            PlayWorld w = fixture(at("ragdoll_max", 0, 20, 0));
            w.swipes = 1;
            Actor head = w.doll.byId[1], foot = w.doll.byId[13];
            for (Actor part : w.doll.limbs) part.body.setLinearVelocity(new Vec2(-4, 3));
            foot.body.setLinearVelocity(new Vec2(2, 3));
            w.swipe(head, length, 0, 320);
            float magnitude = Math.max(1500, 24 * Math.min(length * length / 120, 120));
            Actor torso = w.doll.torso;
            assertEquals(magnitude, torso.body.getLinearVelocity().x * torso.body.getMass(), 0.1f);
            assertEquals(0.1f * magnitude, head.body.getLinearVelocity().x * head.body.getMass(), 0.1f);
            assertEquals(0, w.doll.byId[2].body.getLinearVelocity().x, 0);
            assertEquals(2, foot.body.getLinearVelocity().x, 0);
            for (Actor part : w.doll.limbs) assertEquals(3, part.body.getLinearVelocity().y, 0.001);
        }
    }

    @Test
    public void powerSwipeUsesMeterAndMovesImpulseApplicationToTorsoCenter() {
        PlayWorld w = original("Tutorial-1 Swipes");
        w.start();
        w.powered = true;
        w.gauge = 1;
        Actor torso = w.doll.torso;
        Vec2 touch = new Vec2(torso.body.getWorldCenter());
        touch.y += 0.4f;
        w.swipe(torso, 120, 0, 320, touch);
        assertEquals(1.1f * (2 * 34 * 120), torso.body.getLinearVelocity().x * torso.body.getMass(), 0.1f);
        assertEquals(0, torso.body.getAngularVelocity(), 0.001);
        assertEquals(10, w.swipes);
        assertFalse(w.powered);
    }

    @Test
    public void redPickupStoresAnIndependentPowerSwipeWithAnOscillatingLinearGauge() throws Exception {
        PlayWorld w = fixture(at("ragdoll_max", 0, 40, 0), at("swipepower", -12, 40, 0));
        w.step(0);
        assertTrue(w.canSwipe());
        assertEquals(0, w.swipes);
        steps(w, 20, 0);
        assertEquals(0.5f, w.gauge, 0.0001f);
        steps(w, 22, 0);
        assertTrue(w.gauge < 1 && w.gauge > 0.9f);
        w.swipe(w.doll.torso, 120, 0, 320);
        assertFalse(w.canSwipe());
        assertEquals(0, w.swipes);
    }

    @Test
    public void idleHandsHangBesideTheHipsInTheProjectedOriginalPose() {
        PlayWorld w = original("Tutorial-1 Swipes");
        for (int side = 0; side < 2; side++) {
            Actor arm = w.doll.byId[2 + side], forearm = w.doll.byId[4 + side];
            Actor hand = w.doll.byId[6 + side], hip = w.doll.byId[8];
            assertTrue(arm.y() > forearm.y() && forearm.y() > hand.y());
            assertTrue(hand.y() < hip.y() && hand.y() > hip.y() - 0.5f);
            assertTrue(Math.abs(hand.z() - arm.z()) < 0.3f);
        }
    }

    @Test
    public void tutorialSwipeReachesFlagAndBanksOnlyRemainingSwipeBonus() {
        PlayWorld w = original("Tutorial-1 Swipes");
        w.start();
        w.swipe(w.doll.torso, -163.6f, -70.4f, 320);
        steps(w, 1200, 0);
        assertEquals(PlayWorld.State.RESULTS, w.state);
        assertTrue(w.passed);
        // Replaying this swipe at the previous 75% gave 5,652 damage and 5,086 bonus.
        assertEquals("reference tutorial impact score", 5652, w.damage, 10);
        assertEquals("reference tutorial final score", 10738, w.damage + w.bonus, 20);
        assertEquals(w.damage * 9 / 10, w.bonus);
    }

    @Test
    public void zeroSwipePracticeKeepsNormalThrowsAfterUsingAPowerSwipe() {
        PlayWorld practice = original("32 Tunnel Run");
        practice.start(true);
        assertEquals(PlayWorld.State.PLAYING, practice.state);
        assertEquals(0, practice.swipes);
        Actor torso = practice.doll.torso;
        practice.powered = true;
        practice.swipe(torso, 120, 0, 320);
        assertFalse(practice.powered);
        practice.pause();
        practice.resume();
        for (int i = 0; i < 12; i++) {
            float vx = torso.body.getLinearVelocity().x;
            practice.swipe(torso, 120, 0, 320);
            assertTrue(torso.body.getLinearVelocity().x > vx);
        }
        assertEquals(0, practice.swipes);
        practice.drag(torso, 0, 0);
        assertSame(torso, practice.dragged);
        PlayWorld normal = world(practice.level);
        normal.start();
        assertFalse(normal.canSwipe());
    }

    @Test
    public void practiceReplayStillScoresImpactsButCannotPassOrEarnASwipeBonus() {
        PlayWorld w = original("Tutorial-1 Swipes");
        w.start(true);
        w.swipe(w.doll.torso, -163.6f, -70.4f, 320);
        steps(w, 1200, 0);
        assertEquals(PlayWorld.State.RESULTS, w.state);
        assertEquals(5652, w.damage, 10);
        assertEquals(10, w.swipes);
        assertEquals(0, w.bonus);
        assertFalse(w.passed);
    }

    @Test
    public void groundImpactColorsOnlyStruckLimbsAndFadesInSimulationTime() throws Exception {
        PlayWorld w = fixture(at("ragdoll_max", 0, 10, 0), at("ground", 0, 0, 0));
        for (int i = 0; i < 180 && w.damage == 0; i++) w.step(0);
        assertTrue(w.damage > 0);
        Actor foot = w.doll.byId[13];
        float red = foot.injuryRed;
        assertTrue(red > 0 && red <= 1);
        assertEquals(0, w.doll.byId[1].injuryRed, 0);
        Actor ground = w.actors.get(0);
        assertEquals(0, ground.injuryRed, 0);
        ground.body.setActive(false); // No new impacts during the fade.
        w.pause();
        steps(w, 90, 0);
        assertEquals(red, foot.injuryRed, 0);
        w.resume();
        steps(w, 15, 0);
        assertEquals(Math.max(0, red - 0.2f), foot.injuryRed, 0.0001f);
        steps(w, 65, 0);
        assertEquals(0, foot.injuryRed, 0);
    }

    @Test
    public void automaticFireCoursesUseTheOriginalFixedSwipeBonus() {
        for (GameData.Level level : data.levels) {
            if (level.mode.equals("fun")) assertTrue(level.automaticFire);
        }
        assertEquals(4252, InjuryScore.swipeBonus(4725, 9, 10, false));
        assertEquals(10000, InjuryScore.swipeBonus(4725, 2, 3, true));
        assertEquals(0, InjuryScore.swipeBonus(4725, 3, 0, true));
        assertEquals(15, InjuryScore.contact(2, "body", true));
        assertEquals(20, InjuryScore.contact(2, "head", true));
        assertEquals(13, InjuryScore.contact(2, "hip", true));
        assertEquals(30, InjuryScore.contact(2, "foot_r", true));
        assertEquals(0, InjuryScore.contactImpulse(3), 0);
        assertEquals(0, InjuryScore.contactImpulse(Float.NaN), 0);
        assertEquals(0, InjuryScore.scoringImpact(0), 0);
        assertEquals(3000, InjuryScore.scoringImpact(InjuryScore.contactImpulse(1_000_000)), 0);
    }

    @Test
    public void pickupCrossedBetweenTwoStepsIsAwardedInTheFirstStepOnly() throws Exception {
        PlayWorld w = fixture(at("ragdoll_max", 0, 20, 0),
                at("swipe", -15, 20.85f, -1), at("swipe", 12, 23, -1));
        for (Actor limb : w.doll.limbs) limb.body.setLinearVelocity(new Vec2(120, 0));
        assertEquals(0, w.swipes);
        w.step(0);
        assertEquals(1, w.swipes);
        assertEquals(1, collected(w, "swipe"));
        for (Actor limb : w.doll.limbs) assertEquals(0, limb.injuryRed, 0);
        assertTrue(w.doll.torso.body.getWorldCenter().x > 1.8f);
        steps(w, 5, 0);
        assertEquals(1, w.swipes);
    }

    @Test
    public void automaticDeviceRespondsToALimbOnItsFirstTickAndRespectsCooldown() throws Exception {
        GameData.Level l = new GameData.Level(data.blank.json().put("automaticFire", true).put("swipes", 0));
        l.objects.clear();
        l.objects.add(at("ragdoll_max", 0, 10, 0));
        l.objects.add(at("glove", -14, 6.9f, 4));
        List<String> cues = new ArrayList<>();
        PlayWorld w = new PlayWorld(data, l, (name, volume) -> cues.add(name));
        w.start();
        w.step(0);
        assertEquals(1, Collections.frequency(cues, "sound_glove"));
        assertTrue(w.devices.get(0).body.getLinearVelocity().x > 0); // first extension tick
        w.fire(w.devices.get(0), false);
        assertEquals(1, Collections.frequency(cues, "sound_glove"));
    }

    @Test
    public void directFootContactCanFireAnElectrodeOutsideTheTorsoAimCorridor() throws Exception {
        PlayWorld w = fixture(at("ragdoll_max", 0, 10, 0), at("electricFlat", 18, 5.3f, 0));
        Actor plate = w.devices.get(0);
        assertTrue(w.doll.torso.y() - plate.y() > 3);
        w.step(0);
        assertEquals(w.time, plate.lastFire, 0);
        assertEquals(1, w.shockTint(1), 0);
    }

    @Test
    public void shockFeedbackRequiresAHitAndFadesOnTheSimulationClock() throws Exception {
        PlayWorld w = fixture(at("ragdoll_max", 0, 100, 0), at("electricRound", 0, 100, -40),
                at("electricRound", 0, 100, 2.8f));
        w.fire(w.devices.get(0), false);
        assertEquals(0, w.shockTint(1), 0);
        assertTrue(w.effects.scores.isEmpty());
        w.fire(w.devices.get(1), false);
        assertEquals(1, w.shockTint(1), 0);
        assertEquals(Effects.ScoreKind.ELECTRIC, w.effects.scores.get(0).kind);
        assertEquals(w.damage, w.effects.scores.get(0).points);
        w.devices.get(1).body.setActive(false);
        steps(w, 15, 0);
        float tint = w.shockTint(1);
        assertTrue(tint > 0 && tint < w.shockTint(0));
        w.pause();
        steps(w, 90, 0);
        assertEquals(tint, w.shockTint(1), 0);
        w.resume();
        steps(w, 40, 0);
        assertEquals(0, w.shockTint(1), 0);
    }

    @Test
    public void aRotatedPaneBreaksOnceAtItsFiveMeshOriginsAndReleasesTheDebris() throws Exception {
        Pose pane = Pose.at(0.4f, 100, 2).turned(0.8f);
        List<String> sounds = new ArrayList<>();
        PlayWorld w = fixture((sound, volume) -> sounds.add(sound),
                at("ragdoll_max", 0, 107, 2), new GameData.Placement("glass", pane));
        int initialBodies = w.physics.getBodyCount();
        assertEquals(1, w.remainingPanes());
        for (int i = 0; i < 150 && w.shards.isEmpty(); i++) w.step(0);
        assertEquals(0, w.remainingPanes());
        assertEquals(5, w.shards.size());
        assertFalse(w.actors.get(0).visible);
        assertTrue(w.effects.scores.stream().anyMatch(s -> s.kind == Effects.ScoreKind.GLASS));
        int scoreAfterBreak = w.damage;
        for (int i = 0; i < w.shards.size(); i++) {
            GlassShard shard = w.shards.get(i);
            Pose origin = pane.times(data.props.get("glass").colliders.get(i).pose);
            assertEquals("fx_glass" + (char) ('A' + i), shard.mesh);
            assertEquals(origin.m[9], shard.depth(), 0.0001f);
            assertEquals(origin.m[10], shard.renderY(0), 0.0001f);
            assertEquals(origin.m[11], shard.renderZ(0), 0.0001f);
            assertEquals(1, shard.opacity(1), 0);
        }
        GlassShard first = w.shards.get(0);
        w.step(0);
        float y = first.y();
        w.pause();
        steps(w, 180, 0);
        assertEquals(y, first.y(), 0);
        assertEquals(5, w.shards.size());
        w.resume();
        steps(w, 138, 0);
        assertNotEquals(y, first.y(), 0.001f);
        assertTrue(first.opacity(1) > 0 && first.opacity(1) < 1);
        steps(w, 20, 0);
        assertTrue(w.shards.isEmpty());
        assertEquals(initialBodies, w.physics.getBodyCount());
        assertEquals(scoreAfterBreak, w.damage);
        assertEquals(1, Collections.frequency(sounds, "sound_glass"));
    }

    @Test
    public void electrodePreservesTangentialSpeedAndAwardsEachLimbsMass() throws Exception {
        PlayWorld w = fixture(at("ragdoll_max", 0, 10, 0));
        for (Actor limb : w.doll.limbs) limb.body.setLinearVelocity(new Vec2(-7, 2));
        assertEquals(3690, w.doll.shock(1, 0));
        for (Actor limb : w.doll.limbs) {
            assertEquals(20, limb.body.getLinearVelocity().x, 0.001f);
            assertEquals(2, limb.body.getLinearVelocity().y, 0.001f);
        }
    }

    // Leave the jointed bodies intact but isolate one ray/particle target before the next step.
    private static void isolate(PlayWorld world, Actor selected, float u, float y) {
        for (Actor part : world.doll.limbs) {
            part.body.setTransform(new Vec2(part == selected ? u : 40, y), 0);
        }
    }

    @Test
    public void shotgunHitsNearestShapeForEachPelletWithHeadMultiplierAndRangeFalloff() throws Exception {
        PlayWorld w = fixture(at("ragdoll_max", 0, 20, 0), at("shotgun", -14, 20, 0));
        Actor head = w.doll.byId[1], torso = w.doll.torso, gun = w.devices.get(0);
        DevicePhysics device = new DevicePhysics();
        isolate(w, head, 0, 20);
        // All five pellets start inside the head, although the torso is farther down the same ray.
        torso.body.setTransform(new Vec2(5, 20), 0);
        assertTrue(device.aim(gun, w.doll.byId));
        assertEquals(5 * 700, device.fire(w.doll));
        assertEquals(1, head.injuryRed, 0); // Repeated pellets accumulate, capped at full red.
        assertEquals(0, torso.injuryRed, 0); // Secondary impulse, not a pellet hit.
        assertEquals(5 * 70f / head.body.getMass(), head.body.getLinearVelocity().x, 0.001f);
        assertEquals(5 * 20f / torso.body.getMass(), torso.body.getLinearVelocity().x, 0.001f);
        isolate(w, torso, 0, 20);
        assertTrue(device.aim(gun, w.doll.byId));
        assertEquals(5 * 350, device.fire(w.doll));
        isolate(w, head, 19, 20);
        assertTrue(device.aim(gun, w.doll.byId));
        // Three of the projected rays reach the head at U=18.7: one central and two oblique.
        float oblique = (float) Math.cos(Math.toRadians(10));
        int expected = (int) (40 * 70 * (1 - 18.7f / 20))
                + 2 * (int) (40 * 70 * (1 - 18.7f / (20 * oblique)));
        assertEquals(expected, device.fire(w.doll));
        isolate(w, head, 20.5f, 20);
        assertFalse(device.aim(gun, w.doll.byId));
        isolate(w, head, -3, 20);
        assertFalse(device.aim(gun, w.doll.byId));
    }

    @Test
    public void bombsScoreEachLimbWithinTenUnitsAndWeightBlackBombsUpward() throws Exception {
        PlayWorld w = fixture(at("ragdoll_max", 0, 20, 0),
                at("bombred", -18, 20, -5), at("bomb", 18, 20, 0));
        Actor red = w.actors.get(0), black = w.actors.get(1), torso = w.doll.torso;
        DevicePhysics device = new DevicePhysics();
        assertEquals(315, device.blast(red, torso)); // 7 * 80 * (1 - 25/100)^2.
        assertEquals(-45f / torso.body.getMass(), torso.body.getLinearVelocity().x, 0.001);
        assertEquals(0, torso.body.getLinearVelocity().y, 0);
        assertEquals(560, device.blast(black, torso));
        assertEquals(80f / torso.body.getMass(), torso.body.getLinearVelocity().y, 0.001);
        torso.body.setTransform(new Vec2(-5, 20), 0);
        assertEquals(0, device.blast(red, torso));
    }

    @Test
    public void bombFusesFreezeOnPauseAndEmitThreePulsesWithOneReport() throws Exception {
        List<String> cues = new ArrayList<>();
        PlayWorld w = fixture((name, volume) -> cues.add(name),
                at("ragdoll_max", 0, 20, 0), at("bombred", 16, 20, 0),
                at("bombred", -16, 20, 1.8f), at("bombred", 0, 20, 4.6f),
                at("bomb", 0, 20, -1.9f));
        Actor red = w.actors.get(0), chain = w.actors.get(1), outside = w.actors.get(2);
        w.step(0);
        assertTrue(red.collected);
        assertTrue(red.body.getFixtureList().isSensor());
        assertFalse(chain.collected);
        steps(w, 5, 0);
        assertEquals(0, red.blastPulses);
        w.pause();
        steps(w, 180, 0);
        assertEquals(0, red.blastPulses);
        w.resume();
        w.step(0);
        assertEquals(1, red.blastPulses);
        assertTrue(chain.collected);
        assertFalse(outside.collected);
        assertFalse(w.actors.get(3).collected);
        assertEquals(2, Collections.frequency(cues, "sound_fuse"));
        assertTrue(w.damage > 0);
        steps(w, 24, 0);
        assertEquals(3, red.blastPulses);
        assertEquals(3, chain.blastPulses);
        assertEquals(2, Collections.frequency(cues, "sound_bomb"));
        assertEquals(w.actors.stream().filter(p -> p.collected).count(),
                Collections.frequency(cues, "sound_fuse"));
        int score = w.damage;
        w.step(0);
        assertEquals(score, w.damage);
    }

    @Test
    public void flamesScoreLiveParticleOverlapAndPushAgainstIncomingLimbVelocity() throws Exception {
        PlayWorld w = fixture(at("ragdoll_max", 0, 20, 0), at("flamethrower", 15, 20, 7));
        Actor torso = w.doll.torso, device = w.devices.get(0);
        w.fire(device, false);
        assertEquals(0, w.damage);
        w.step(0);
        assertEquals(0, w.damage);
        steps(w, 28, 0);
        assertTrue("a visible plume eventually hits Max", w.damage > 0);
        isolate(w, torso, 0, 20);
        torso.body.setLinearVelocity(new Vec2(-3, 0));
        Effects.Particle p = new Effects.Particle(new Effects.Job(
                data.effects.emitters.get("flamethrower").get(0), device, 0, 0, 0, 2));
        p.z = -0.5f;
        p.y = 21;
        p.vz = -20;
        DevicePhysics physics = new DevicePhysics();
        assertEquals(2, physics.burn(w.doll, p)); // squared offset 1.25 gives int(1.25 * 10 * .2).
        assertEquals(7f, torso.body.getLinearVelocity().x, 0.001);
        p.y = 22;
        assertEquals(0, physics.burn(w.doll, p));
        assertEquals(7f, torso.body.getLinearVelocity().x, 0.001);
    }

    @Test public void aBurnEmitsFiveRisingPuffsAndContinuedHeatKeepsOneEmissionClock() {
        Actor torso = original("15 Hot on the Trail").doll.torso;
        Effects fx = new Effects(data.effects, 41);
        fx.burn(torso);
        for (int i = 0; i < 135; i++) fx.update(PlayWorld.STEP);
        assertEquals(5, fx.particles.size());
        for (int i = 0; i < 5; i++) {
            Effects.Particle p = fx.particles.get(i);
            assertEquals(3, p.life, 0);
            assertTrue(p.y > torso.y());
            if (i > 0) assertEquals(.5f, fx.particles.get(i - 1).age - p.age, .018f);
        }
        for (int i = 0; i < 180; i++) fx.update(PlayWorld.STEP);
        assertTrue(fx.particles.isEmpty());

        for (int i = 0; i < 120; i++) {
            fx.burn(torso);
            fx.update(PlayWorld.STEP);
        }
        assertTrue(fx.particles.size() >= 4 && fx.particles.size() <= 5);
        assertSame(fx.particles.get(0).job, fx.particles.get(3).job);
    }

    @Test public void rotatedDevicesOrientDetachedParticlesAtEmission() throws Exception {
        PlayWorld w = fixture(at("ragdoll_max", 0, 20, 0), new GameData.Placement("shotgun", Pose.at(0, 10, 9).turned(.7f)));
        Actor gun = w.devices.get(0);
        w.fire(gun, false);
        w.effects.update(PlayWorld.STEP);
        Effects.Particle flash = w.effects.particles.stream()
                .filter(p -> p.job.mount.stream.name.equals("particle_shotgunflash")).findFirst().get();
        assertTrue(flash.job.mount.stream.aligned);
        assertFalse(flash.job.mount.stream.attached);
        assertEquals(Math.toDegrees(.7), flash.sheet.rotation(-flash.axisZ, flash.axisY), .01);
        gun.body.setTransform(gun.body.getPosition(), 1.1f);
        w.effects.update(PlayWorld.STEP);
        assertEquals(Math.toDegrees(.7), flash.sheet.rotation(-flash.axisZ, flash.axisY), .01);
        assertEquals(0, data.effects.emitters.get("jetpack").get(0).stream.sheet.rotation(0, 1), .001);
        assertEquals(0, data.effects.emitters.get("flamethrower").get(0).stream.sheet.rotation(-1, 0), .001);
    }

    @Test
    public void touchingFlagWithoutCrossingItsPlaneCannotPassAndHeightDoesNotBlockCrossing() throws Exception {
        PlayWorld touching = fixture(at("ragdoll_max", 0, 6, 0), at("goal", 0, 6, 0.2f));
        steps(touching, 300, 0);
        assertEquals(PlayWorld.State.RESULTS, touching.state);
        assertFalse(touching.passed);
        PlayWorld crossing = fixture(at("ragdoll_max", 0, 6, 0), at("goal", 20, 100, 0.2f));
        for (Actor part : crossing.doll.limbs) part.body.setLinearVelocity(new Vec2(-4, 0));
        steps(crossing, 300, 0);
        assertEquals(PlayWorld.State.RESULTS, crossing.state);
        assertTrue(crossing.passed);
        assertEquals(0, crossing.damage);
    }

    @Test
    public void glassUsesTheNumberOfBrokenPanesAndAnImpactWeightedAward() {
        Random random = new Random(3);
        assertEquals(0, InjuryScore.glass(0, "body", 1, random));
        assertEquals(5000 + 150, InjuryScore.glass(10, "body", 1, random));
        assertEquals(5000 + 400, InjuryScore.glass(10, "head", 2, random));
        int exceptional = InjuryScore.glass(1200, "head", 4, random);
        assertTrue(exceptional >= 13000 && exceptional <= 17000);
    }

    @Test
    public void screenGravityAndAndroidSensorUseTheSameFilterAndCalibration() {
        TiltInput mobile = new TiltInput(), android = new TiltInput();
        for (int rotation : new int[] {1, 3}) {
            mobile.reset();
            android.reset();
            for (int i = 1; i <= 5; i++) {
                float g = i < 3 ? 0.2f : 0.7f;
                long nanos = i * 50_000_000L;
                mobile.sampleHorizontalG(g, nanos, rotation);
                android.sample(0, (rotation == 1 ? g : -g) * TiltInput.EARTH_G, nanos, rotation);
                if (i == 2) { mobile.calibrate(); android.calibrate(); }
                assertEquals(android.angle(), mobile.angle(), 0.00001f);
            }
            assertTrue(mobile.angle() > 0);
        }
        mobile.sampleHorizontalG(-0.4f, 300_000_000L, 1);
        assertTrue(mobile.angle() < 0);
    }

    @Test
    public void jetpackSteersAlongTunnelWithStackedFuelAndNoSwipes() {
        PlayWorld w = original("32 Tunnel Run");
        w.start();
        steps(w, 2, 0);
        assertEquals(0, w.swipes);
        assertEquals(7, collected(w, "jetpack"));
        assertTrue(w.jetpack.fuel > 6.9f);
        float initial = w.doll.torso.z();
        w.jetpack.aim(-1, 0);
        steps(w, 90, 0);
        assertTrue("stick did not drive Max down the tunnel", w.doll.torso.z() - initial > 5);
        assertTrue(w.jetpack.fuel > 6 && w.jetpack.fuel < 7);
        float fuel = w.jetpack.fuel;
        w.pause();
        steps(w, 90, 0);
        assertEquals(fuel, w.jetpack.fuel, 0);
        w.resume();
        assertEquals(0, w.jetpack.right, 0);
    }

    @Test public void equipmentFollowsItsLimbAndDisappearsWithTheLastCharge() {
        PlayWorld zero = original("40 Zero Gravity Helmet");
        assertFalse(zero.helmet.visible);
        zero.start();
        assertEquals(PlayWorld.State.ARMED, zero.state);
        assertTrue(zero.helmet.visible);
        assertEquals(5, zero.weightless, 0);
        Actor head = zero.doll.byId[1];
        head.capturePose();
        head.body.setTransform(new Vec2(3, 6), 1.2f);
        assertEquals(head.renderY(.5f) + .02f * Math.cos(.6), zero.helmet.renderY(.5f), .001);
        assertEquals(head.renderZ(.5f) + .02f * Math.sin(.6), zero.helmet.renderZ(.5f), .001);
        zero.pause();
        steps(zero, 330, 0);
        assertEquals(5, zero.weightless, 0);
        zero.resume();
        steps(zero, 301, 0);
        assertFalse(zero.helmet.visible);
        assertEquals(1, head.body.getGravityScale(), 0);

        PlayWorld jet = original("11 Jetpack Training");
        jet.start();
        steps(jet, 4, 0);
        assertTrue(jet.backpack.visible);
        assertTrue(jet.jetpack.fuel > 1);
        Effects.Particle flame = jet.effects.particles.stream()
                .filter(p -> p.job.mount.stream.name.equals("particle_jetpackflame")).findFirst().get();
        assertSame(jet.backpack, flame.job.actor);
        assertTrue(jet.backpack.z() < jet.doll.torso.z() - .3f);
        assertEquals(jet.backpack.z(), flame.z, .04f);
        jet.jetpack.fuel = .00001f;
        jet.step(0);
        assertFalse(jet.backpack.visible);
        assertFalse(jet.effects.particles.stream().anyMatch(p -> p.job.mount.stream.name.equals("particle_jetpackflame")));
        assertTrue(jet.effects.particles.stream().anyMatch(p -> p.job.mount.stream.name.equals("particle_jetpacksmoke")));
    }

    @Test
    public void jetpackUsesStickDirectionAndVerticalComponent() throws Exception {
        PlayWorld right = fixture(at("ragdoll_max", 0, 100, 0));
        PlayWorld up = fixture(at("ragdoll_max", 0, 100, 0));
        right.jetpack.collect();
        up.jetpack.collect();
        right.jetpack.aim(1, 0);
        up.jetpack.aim(0, 1);
        right.jetpack.step(right.doll.torso, false, PlayWorld.STEP);
        up.jetpack.step(up.doll.torso, false, PlayWorld.STEP);
        float lateral = right.doll.torso.body.getLinearVelocity().x;
        float vertical =
                up.doll.torso.body.getLinearVelocity().y
                        - right.doll.torso.body.getLinearVelocity().y;
        assertTrue(lateral > 0);
        assertEquals(0.30f, vertical / lateral, 0.002);
        assertEquals(0, up.doll.torso.body.getLinearVelocity().x, 0);
    }

    @Test
    public void tiltTutorialReversesSwipeDuringDescent() {
        PlayWorld w = original("Tutorial-4 Tilt");
        w.start();
        w.swipe(w.doll.torso, -85, -5, 320);
        float z = w.doll.torso.z();
        steps(w, 51, -0.65f);
        assertTrue(w.doll.torso.z() - z > 3);
        z = w.doll.torso.z();
        steps(w, 51, 0.65f);
        assertTrue(w.doll.torso.z() - z < -1.5);
        assertTrue(w.doll.torso.body.getLinearVelocity().x > 3);
    }
}
