package icu.ringona.maxinjury;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.utils.TimeUtils;
import org.jbox2d.common.Vec2;
import org.jbox2d.dynamics.Fixture;

/** Screen coordinates are top-left pixels for both backends. UI pointers are handled separately. */
final class GameInput extends InputAdapter {
    private final MaxInjuryGame game;
    private final Vec2 screen = new Vec2(), hit = new Vec2();
    private final Vec2 swipeHit = new Vec2(), dragLocal = new Vec2();
    private final LimbPicker picker = new LimbPicker();
    private final SwipeHistory trail = new SwipeHistory();
    private int finger = -1, second = -1;
    private float startX, startY, previousX, previousY, panY, panZ, turn, offsetU, offsetY;
    private float pinchX, pinchY, pinchDistance;
    private long downTime;
    private Actor limb, device, tappedDevice;
    private boolean movingObject, pinching;

    GameInput(MaxInjuryGame game) { this.game = game; }

    private static float pixels(float dp) { return dp * Gdx.graphics.getDensity(); }

    private static long eventMillis() {
        long t = Gdx.input.getCurrentEventTime();
        return (t > 0 ? t : TimeUtils.nanoTime()) / 1_000_000;
    }

    void cancel() {
        finger = second = -1;
        limb = device = tappedDevice = null;
        movingObject = pinching = false;
        if (game.world != null) {
            game.world.dragged = null;
            game.world.jetpack.aim(0, 0);
        }
    }

    private boolean accepts() {
        PlayWorld w = game.world;
        return w != null && !game.ui.overlayOpen() &&
                (game.screen == MaxInjuryGame.Screen.GAME || game.screen == MaxInjuryGame.Screen.EDITOR) &&
                w.state != PlayWorld.State.PAUSED && w.state != PlayWorld.State.RESULTS;
    }

    @Override public boolean keyDown(int keycode) {
        if (keycode != Input.Keys.BACK && keycode != Input.Keys.ESCAPE) return false;
        game.back();
        return true;
    }

    @Override public boolean touchDown(int x, int y, int pointer, int button) {
        if (!accepts()) return false;
        PlayWorld w = game.world;
        if (pinching) return false;
        if (finger != -1) {
            if (second != -1 || !w.overview()) return false;
            second = pointer;
            pinchX = x;
            pinchY = y;
            pinchDistance = (float) Math.hypot(x - previousX, y - previousY);
            pinching = true;
            movingObject = false;
            return true;
        }
        finger = pointer;
        startX = previousX = x;
        startY = previousY = y;
        downTime = eventMillis();
        trail.start(x, y, downTime);
        begin(w);
        return true;
    }

    @Override public boolean touchDragged(int x, int y, int pointer) {
        if (!accepts() || (pointer != finger && pointer != second)) return false;
        if (pinching) {
            if (pointer == second) { pinchX = x; pinchY = y; }
            else { previousX = x; previousY = y; }
            if (finger != -1 && second != -1) {
                float next = (float) Math.hypot(pinchX - previousX, pinchY - previousY);
                if (next > 1 && pinchDistance > 1) {
                    SceneCamera c = game.renderer.camera;
                    c.eyeX = game.world.plane + Pose.clamp((c.eyeX - game.world.plane) * pinchDistance / next, 5, 350);
                    c.update(game.world);
                }
                pinchDistance = next;
            }
        } else {
            long time = eventMillis();
            trail.record(x, y, time);
            move(game.world, x, y, time);
        }
        return true;
    }

    @Override public boolean touchUp(int x, int y, int pointer, int button) {
        if (!accepts() || (pointer != finger && pointer != second)) return false;
        if (pinching) {
            if (pointer == finger) finger = -1;
            if (pointer == second) second = -1;
            if (finger == -1 && second == -1) pinching = false;
            return true;
        }
        PlayWorld w = game.world;
        boolean armed = w.state == PlayWorld.State.ARMED;
        if (game.screen == MaxInjuryGame.Screen.EDITOR && game.adding != null
                && Math.hypot(x - startX, y - startY) < pixels(14)) place(w, x, y);
        else if (!w.overview()) {
            if (tappedDevice != null && Math.hypot(x - startX, y - startY) < pixels(10)) w.fire(tappedDevice, false);
            else if (device == null && w.canSwipe()) {
                SceneCamera camera = game.renderer.camera;
                trail.record(x, y, eventMillis());
                Actor picked = picker.firstHit(w.doll.byId, camera, startX, startY, x, y, swipeHit);
                if (picked == null && w.dragged != null) {
                    picked = w.dragged;
                    picked.body.getWorldPointToOut(dragLocal, swipeHit);
                }
                w.swipe(picked, x - trail.oldestX(), y - trail.oldestY(), camera.height, swipeHit);
            }
        }
        finger = -1;
        movingObject = false;
        device = limb = tappedDevice = null;
        w.dragged = null;
        if (armed && w.state == PlayWorld.State.PLAYING) game.ui.build();
        return true;
    }

    @Override public boolean touchCancelled(int x, int y, int pointer, int button) {
        if (pointer != finger && pointer != second) return false;
        finger = second = -1;
        pinching = movingObject = false;
        device = limb = tappedDevice = null;
        if (game.world != null) game.world.dragged = null;
        return true;
    }

    private void begin(PlayWorld w) {
        SceneCamera c = game.renderer.camera;
        panY = c.eyeY;
        panZ = c.eyeZ;
        if (game.screen == MaxInjuryGame.Screen.EDITOR) {
            if (game.adding != null) return;
            game.selection = -1;
            float nearest = pixels(38);
            for (int i = 0; i < w.level.objects.size(); i++) {
                GameData.Placement p = w.level.objects.get(i);
                float[] m = p.pose.m;
                if (p.kind.equals("background")
                        || p.kind.equals("ground")
                        || !c.project(m[9], m[10], m[11], screen)) continue;
                float gap = (float) Math.hypot(startX - screen.x, startY - screen.y);
                if (gap < nearest) {
                    nearest = gap;
                    game.selection = i;
                }
            }
            if (game.selection >= 0) {
                float[] m = w.level.objects.get(game.selection).pose.m;
                if (c.intersect(startX, startY, m[9], hit)) {
                    offsetU = -m[11] - hit.x;
                    offsetY = m[10] - hit.y;
                    movingObject = true;
                }
            }
            game.ui.build();
        } else if (!w.overview()) {
            if (w.canSwipe()) limb = picker.firstHit(w.doll.byId, c, startX, startY, startX, startY, swipeHit);
            // A tap can activate an overlapping device while a swipe can still throw the limb.
            tappedDevice = hitBody(w.devices, c, startX, startY);
            if (limb == null) device = tappedDevice;
            if (limb == null && device == null && w.canSwipe())
                limb = nearest(w.doll.limbs, Math.max(pixels(28), c.height * 0.10f));
            if (limb == null && device == null)
                device = nearest(w.devices, Math.max(pixels(24), c.height * 0.08f));
            if (device != null) {
                turn = device.angle();
                tappedDevice = device;
            }
        }
    }

    static Actor hitBody(Iterable<Actor> list, SceneCamera c, float screenX, float screenY) {
        Actor closest = null;
        float distance = Float.POSITIVE_INFINITY;
        Vec2 hit = new Vec2(), screen = new Vec2();
        for (Actor actor : list) {
            if (!actor.visible || actor.body == null || !c.intersect(screenX, screenY, actor.depth(), hit)) continue;
            actor.toPhysicsPoint(hit, c.interpolation);
            for (Fixture f = actor.body.getFixtureList(); f != null; f = f.getNext()) {
                if (f.testPoint(hit) && c.project(actor, screen)) {
                    float gap = (float) Math.hypot(screenX - screen.x, screenY - screen.y);
                    if (gap < distance) { distance = gap; closest = actor; }
                    break;
                }
            }
        }
        return closest;
    }

    private Actor nearest(Iterable<Actor> list, float limit) {
        Actor best = null;
        for (Actor a : list) {
            if (!a.visible || !game.renderer.camera.project(a, screen))
                continue;
            float gap = (float) Math.hypot(startX - screen.x, startY - screen.y);
            if (gap < limit) {
                limit = gap;
                best = a;
            }
        }
        return best;
    }

    private void move(PlayWorld w, float x, float y, long time) {
        float dx = x - startX, dy = y - startY;
        SceneCamera c = game.renderer.camera;
        if (movingObject) {
            GameData.Placement p = w.level.objects.get(game.selection);
            if (c.intersect(x, y, p.pose.m[9], hit)) {
                float ty = hit.y + offsetY, tz = -(hit.x + offsetU);
                float deltaY = ty - p.pose.m[10], deltaZ = tz - p.pose.m[11];
                for (Actor a : w.actors) {
                    if (a.body != null && (a.pose == p.pose || (a.limb && p.kind.equals("ragdoll_max")))) {
                        a.body.setTransform(new Vec2(-a.z() - deltaZ, a.y() + deltaY), a.angle());
                    }
                }
                p.pose.m[10] = ty;
                p.pose.m[11] = tz;
            }
        } else if (w.overview() && game.adding == null) {
            float unit = SceneCamera.worldHeightAtDistance(Math.max(6, c.eyeX - w.plane)) / c.height;
            c.eyeY = panY + dy * unit;
            c.eyeZ = panZ + dx * unit;
            c.update(w);
        } else if (device != null
                && Math.hypot(dx, dy) > pixels(6)
                && c.project(device, screen)) {
            float a = (float) Math.atan2(screen.y - startY, startX - screen.x),
                    b = (float) Math.atan2(screen.y - y, x - screen.x);
            float rotation =
                    Math.hypot(startX - screen.x, startY - screen.y) < pixels(8)
                            ? (float) Math.atan2(dy, dx)
                            : b - a;
            device.body.setTransform(device.body.getPosition(), turn + rotation);
        } else if (!w.overview() && w.canSwipe() && time - downTime > 240
                && Math.hypot(dx, dy) > pixels(5)) {
            if (limb == null) findCrossedLimb(w, x, y);
            if (limb != null && c.intersect(x, y, w.plane, hit)) {
                boolean armed = w.state == PlayWorld.State.ARMED;
                if (w.dragged != limb) {
                    if (c.intersect(previousX, previousY, limb.depth(), swipeHit))
                        limb.toPhysicsPoint(swipeHit, c.interpolation);
                    else swipeHit.set(limb.body.getWorldCenter());
                    limb.body.getLocalPointToOut(swipeHit, dragLocal);
                }
                w.drag(limb, hit.x, hit.y);
                if (armed) game.ui.build();
            }
        }
        previousX = x;
        previousY = y;
    }

    private void findCrossedLimb(PlayWorld w, float x, float y) {
        float dx = x - previousX,
                dy = y - previousY,
                limit = Math.max(pixels(12), game.renderer.camera.height * 0.045f);
        for (Actor a : w.doll.limbs) {
            if (!game.renderer.camera.project(a, screen)) continue;
            float t =
                    Pose.clamp(
                            ((screen.x - previousX) * dx + (screen.y - previousY) * dy)
                                    / Math.max(1, dx * dx + dy * dy),
                            0,
                            1);
            float gap =
                    (float)
                            Math.hypot(
                                    screen.x - previousX - t * dx, screen.y - previousY - t * dy);
            if (gap < limit) {
                limb = a;
                limit = gap;
            }
        }
    }

    private void place(PlayWorld w, float x, float y) {
        if (!game.renderer.camera.intersect(x, y, w.plane, hit)) return;
        GameData.Level draft = w.level;
        GameData.Placement target = null;
        if (game.adding.equals("goal")) {
            for (GameData.Placement p : draft.objects)
                if (p.kind.equals("goal")) {
                    target = p;
                    break;
                }
        }
        if (target == null) {
            target = new GameData.Placement(game.adding, Pose.at(w.plane, hit.y, -hit.x));
            draft.objects.add(target);
        } else {
            target.pose.m[10] = hit.y;
            target.pose.m[11] = -hit.x;
        }
        game.selection = draft.objects.indexOf(target);
        game.adding = null;
        game.replaceWorld(draft, true);
        game.ui.build();
    }
}
