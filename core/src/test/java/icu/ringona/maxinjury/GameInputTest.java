package icu.ringona.maxinjury;

import static org.junit.Assert.*;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import org.jbox2d.common.Vec2;
import org.junit.Test;

public class GameInputTest {
    @Test public void introMovesFromTheAuthoredPreviewToThePlayableCameraOnSimulationTime() throws Exception {
        GameData data = new GameData(Files.readString(Path.of("assets/game/levels.json")),
                Files.readString(Path.of("assets/game/effects.json")));
        GameData.Level level = data.levels.stream().filter(l -> l.name.equals("40 Zero Gravity Helmet")).findFirst().get();
        PlayWorld w = new PlayWorld(data, level, (name, volume) -> {});
        SceneCamera camera = new SceneCamera();
        camera.resize(1080, 540);
        camera.open(w);
        assertEquals(level.introEye[2], camera.eyeZ, 0);
        assertNotEquals(level.eye[2], camera.eyeZ, .01f);
        float[] preview = camera.combined.val.clone();
        w.start();
        camera.beginIntro(w);
        assertArrayEquals(preview, camera.combined.val, .001f);
        for (int i = 0; i < 24; i++) w.step(0);
        camera.update(w);
        com.badlogic.gdx.math.collision.Ray center = new com.badlogic.gdx.math.collision.Ray();
        camera.screenRay(540, 270, center);
        assertEquals((level.introEye[0] + w.plane + w.distance) / 2, center.origin.x, .01);
        Vec2 position = new Vec2(), point = new Vec2();
        assertTrue(camera.project(w.doll.torso, position));
        assertTrue(camera.intersect(position.x, position.y, w.plane, point));
        assertEquals(-w.doll.torso.z(), point.x, .005);
        w.pause();
        for (int i = 0; i < 80; i++) w.step(0);
        float[] paused = camera.combined.val.clone();
        camera.update(w);
        assertArrayEquals(paused, camera.combined.val, 0);
        w.resume();
        for (int i = 0; i < 25; i++) w.step(0);
        camera.update(w);
        camera.screenRay(540, 270, center);
        assertEquals(w.plane + w.distance, center.origin.x, .001f);
        assertEquals(w.focusZ, center.origin.z, .001f);
    }

    @Test public void releaseUsesRecentMotionAtEitherTouchEventRate() {
        for (int interval : new int[] {4, 16}) {
            SwipeHistory history = new SwipeHistory();
            history.start(0, 0, 1000);
            for (int t = interval; t < 240; t += interval) history.record(t, -t * .5f, 1000 + t);
            history.record(240, -120, 1240);
            assertEquals(6000f / 34, history.oldestX(), .001f);
            assertEquals(-3000f / 34, history.oldestY(), .001f);
            history.record(240, -120, 3000);
            assertEquals(240, history.oldestX(), 0);
            history.start(4, 6, 4000);
            history.record(24, 13, 4015);
            assertEquals(4, history.oldestX(), 0);
        }
    }

    @Test public void sameGameSecondAtBothPhoneRefreshRatesAndNoCatchUpAfterPause() {
        for (int rate : new int[] {30, 60, 90, 120}) {
            SimulationClock clock = new SimulationClock();
            int steps = 0;
            for (int frame = 0; frame <= rate; frame++) steps += clock.advance(frame * 1_000_000_000L / rate);
            assertEquals("refresh " + rate, 60, steps);
            clock.advance(1_001_000_000L);
            clock.reset();
            assertEquals(0, clock.advance(75_000_000_000L));
            assertEquals(1, clock.advance(75_017_000_000L));
            assertEquals(7, clock.advance(76_017_000_000L));
        }
    }

    @Test public void highRefreshFramesInterpolateTheLastTickAndResetUsesTheCurrentPose() {
        SimulationClock clock = new SimulationClock();
        assertEquals(0, clock.advance(0));
        assertEquals(0, clock.advance(8_333_333L));
        assertEquals(1, clock.interpolation(), 0);
        assertEquals(1, clock.advance(16_666_667L));
        assertEquals(0, clock.interpolation(), .000001f);
        assertEquals(0, clock.advance(25_000_000L));
        assertEquals(.5f, clock.interpolation(), .000001f);
        clock.reset();
        assertEquals(0, clock.advance(75_000_000_000L));
        assertEquals(1, clock.interpolation(), 0);
    }

    @Test public void tapsHitTheRenderedDeviceEdgeAtItsOwnDepthInBothLandscapeAspectRatios() throws Exception {
        GameData data = new GameData(Files.readString(Path.of("assets/game/levels.json")),
                Files.readString(Path.of("assets/game/effects.json")));
        GameData.Level level = data.levels.stream().filter(l -> l.name.equals("4 Swipes Collector")).findFirst().get();
        PlayWorld world = new PlayWorld(data, level, (name, volume) -> {});
        world.start();
        Actor glove = new Actor("glove", null, null, Pose.at(world.plane + 3, world.focusY, world.focusZ), 1, false);
        glove.createBody(world.physics, false);
        glove.addCollider(false, new float[] {1, 1, 4}, Pose.at(0, 0, 0), false);
        glove.body.setTransform(glove.body.getPosition(), .32f);
        Vec2 edge = glove.body.getWorldPoint(new Vec2(1.8f, .25f));
        SceneCamera camera = new SceneCamera();
        for (int[] size : new int[][] {{1280, 960}, {2520, 1080}}) {
            camera.resize(size[0], size[1]);
            camera.open(world);
            Vec2 screen = new Vec2(), recovered = new Vec2();
            assertTrue(camera.project(glove.depth(), edge.y, -edge.x, screen));
            assertTrue(camera.intersect(screen.x, screen.y, glove.depth(), recovered));
            assertEquals(edge.x, recovered.x, .002f);
            assertEquals(edge.y, recovered.y, .002f);
            assertSame(glove, GameInput.hitBody(Collections.singletonList(glove), camera, screen.x, screen.y));
            Vec2 outside = glove.body.getWorldPoint(new Vec2(2.3f, 0));
            assertTrue(camera.project(glove.depth(), outside.y, -outside.x, screen));
            assertNull(GameInput.hitBody(Collections.singletonList(glove), camera, screen.x, screen.y));
        }
    }

    @Test public void swipePicksTheFirstVisibleSurfaceAndPreservesTheWorldContactPoint() throws Exception {
        GameData data = new GameData(Files.readString(Path.of("assets/game/levels.json")),
                Files.readString(Path.of("assets/game/effects.json")));
        PlayWorld w = new PlayWorld(data, data.levels.get(0), (name, volume) -> {});
        w.start();
        Actor near = pickBox(w, w.plane + 1), far = pickBox(w, w.plane - 1);
        Actor[] limbs = new Actor[15];
        limbs[8] = far;
        limbs[9] = near;
        LimbPicker picker = new LimbPicker();
        SceneCamera camera = new SceneCamera();
        camera.resize(1080, 540);
        camera.open(w);
        Vec2 center = new Vec2(), left = new Vec2(), right = new Vec2();
        assertTrue(camera.project(near.depth(), near.y(), near.z(), center));
        assertSame(near, picker.firstHit(limbs, camera,
                center.x - 9, center.y, center.x - 120, center.y, left));
        assertSame(near, picker.firstHit(limbs, camera,
                center.x + 9, center.y, center.x + 120, center.y, right));
        assertTrue(left.x < -near.z());
        assertTrue(right.x > -near.z());

        Vec2 crossing = new Vec2();
        assertSame(near, picker.firstHit(limbs, camera,
                center.x - 100, center.y, center.x + 140, center.y, crossing));
        assertTrue(crossing.x < left.x);
        assertNull(picker.firstHit(limbs, camera,
                center.x - 385, center.y, center.x + 150, center.y, crossing));
        limbs[0] = far;
        assertSame(far, picker.firstHit(limbs, camera,
                center.x, center.y, center.x, center.y, crossing));

        assertNotNull(picker.firstHit(w.doll.byId, camera, 450, 272, 174, 153, crossing));
        assertNull(picker.firstHit(w.doll.byId, camera, 400, 272, 124, 153, crossing));
    }

    @Test public void picksTheDisplayedPoseAndAppliesTheHitAtTheSameLocalPoint() throws Exception {
        GameData data = new GameData(Files.readString(Path.of("assets/game/levels.json")),
                Files.readString(Path.of("assets/game/effects.json")));
        PlayWorld world = new PlayWorld(data, data.levels.get(0), (name, volume) -> {});
        world.start();
        world.step(0);
        Actor limb = pickBox(world, world.plane);
        limb.body.setTransform(new Vec2(-world.focusZ - 5, world.focusY), (float) Math.toRadians(170));
        limb.capturePose();
        limb.body.setTransform(new Vec2(-world.focusZ + 5, world.focusY), (float) Math.toRadians(-170));

        SceneCamera camera = new SceneCamera();
        camera.resize(1080, 540);
        camera.open(world);
        camera.update(world, .5f);
        Vec2 screen = new Vec2(), hit = new Vec2();
        assertTrue(camera.project(limb, screen));
        assertSame(limb, GameInput.hitBody(Collections.singletonList(limb), camera, screen.x, screen.y));
        Actor[] limbs = new Actor[15];
        limbs[0] = limb;
        assertSame(limb, new LimbPicker().firstHit(limbs, camera, screen.x, screen.y, screen.x, screen.y, hit));

        Matrix4 model = new Matrix4();
        limb.matrix(model.val, 1, .5f);
        Vector3 surface = new Vector3(0, .1f, .2f).mul(model);
        assertEquals(world.focusY - .1f, surface.y, .0001f);
        assertEquals(world.focusZ - .2f, surface.z, .0001f);
        hit.set(-surface.z, surface.y);
        limb.toPhysicsPoint(hit, .5f);
        Vec2 expected = limb.body.getWorldPoint(new Vec2(-.2f, .1f));
        assertEquals(expected.x, hit.x, .001f);
        assertEquals(expected.y, hit.y, .001f);
    }

    private Actor pickBox(PlayWorld w, float depth) {
        Actor part = new Actor("body", null, null, Pose.at(depth, w.focusY, w.focusZ), 1, true);
        part.createBody(w.physics, false);
        part.addCollider(false, new float[] {.5f, .8f, .8f}, Pose.at(0, 0, 0), false);
        return part;
    }
}
