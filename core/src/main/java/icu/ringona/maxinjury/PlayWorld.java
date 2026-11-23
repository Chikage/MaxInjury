package icu.ringona.maxinjury;

import org.jbox2d.callbacks.ContactImpulse;
import org.jbox2d.callbacks.ContactListener;
import org.jbox2d.collision.Manifold;
import org.jbox2d.collision.WorldManifold;
import org.jbox2d.common.Vec2;
import org.jbox2d.dynamics.*;
import org.jbox2d.dynamics.contacts.Contact;
import org.jbox2d.dynamics.joints.RevoluteJointDef;

import java.util.*;

/**
 * Owns one course. Simulation time, including fuses and pickup timers, advances only in fixed
 * steps.
 */
final class PlayWorld implements ContactListener {
    enum State {
        PREVIEW,
        ARMED,
        PLAYING,
        PAUSED,
        RESULTS
    }

    interface Audio {
        void play(String name, float volume);
    }

    // The IPA's sound table alternates these eight samples on substantial limb impacts.
    private static final String[] IMPACT_SOUNDS = {
        "sound_fall_single_0", "sound_fall_single_1", "sound_fall_single_2", "sound_fall_single_3",
        "data_sound_bhit0", "data_sound_bhit1", "data_sound_bhit6", "data_sound_bhit7"
    };
    static final float STEP = 1f / 60;
    static final Set<String> SENSORS =
            new HashSet<>(Arrays.asList("goal", "swipe", "swipepower", "zerogravity", "jetpack", "bombred"));
    static final Set<String> DEVICES =
            new HashSet<>(
                    Arrays.asList(
                            "shotgun", "glove", "electricRound", "electricFlat", "flamethrower"));
    final GameData.Level level;
    final World physics;
    final List<Actor> actors = new ArrayList<>(), devices = new ArrayList<>();
    final List<GlassShard> shards = new ArrayList<>();
    private final GameData.Prop glassDefinition;
    private final Random glassRandom;
    private final List<Actor> movingActors = new ArrayList<>();
    final Ragdoll doll;
    final Slope slope;
    final WornEquipment backpack, helmet;
    final Effects effects;
    final float plane, spawnZ;
    private final Audio audio;
    private final PickupSweep pickups;
    private final DevicePhysics devicePhysics = new DevicePhysics();
    private final Map<Actor, GloveStroke> gloves = new IdentityHashMap<>();
    private final Random audioRandom = new Random();
    private final Random scoreRandom;
    private int previousImpactSound = -1;
    State state = State.PREVIEW;
    private State beforePause;
    int damage, swipes, bonus;
    private int damageRemainder;
    int totalPanes;
    private int brokenPanes;
    private float lastShock = Float.NEGATIVE_INFINITY;
    boolean passed, powered, practice;
    final Jetpack jetpack = new Jetpack();
    float gauge, weightless, time;
    private float nextExhaust, flameClock;
    float focusY, focusZ, distance;
    float previousFocusY, previousFocusZ, previousDistance;
    Actor goal, dragged;
    private final Vec2 dragTarget = new Vec2(), force = new Vec2();
    private final Map<Contact, Hit> fresh = new IdentityHashMap<>();
    private final List<Hit> hits = new ArrayList<>();
    private final WorldManifold manifold = new WorldManifold();
    private float playTime, rest, sinceSwipe, sinceSound, gaugeDirection = 1, steerX, steerY;
    private boolean crossed;

    private static final class GloveStroke {
        final Vec2 start = new Vec2(), direction = new Vec2();
        boolean active;
        int hits, touchedThisInterval;
        float nextContact;
    }

    PlayWorld(GameData data, GameData.Level level, Audio audio) {
        this.level = level;
        this.audio = audio;
        scoreRandom = new Random(level.name.hashCode());
        glassRandom = new Random(level.name.hashCode());
        glassDefinition = data.props.get("glass");
        physics = new World(new Vec2(0, level.gravity));
        physics.setContinuousPhysics(true);
        effects = new Effects(data.effects, level.name.hashCode());
        GameData.Placement start = null;
        for (GameData.Placement p : level.objects)
            if (p.kind.equals("ragdoll_max")) {
                start = p;
                break;
            }
        if (start == null) throw new IllegalArgumentException("Missing Max in " + level.name);
        plane = start.pose.m[9];
        spawnZ = start.pose.m[11];
        doll = new Ragdoll(physics, start.pose, data.doll);
        slope = level.slope.length < 2 ? null : new Slope(level.slope, physics);
        backpack = new WornEquipment("wornJetpack", data.props.get("jetpack"), doll.torso, Pose.at(0, .03f, -.45f));
        helmet = new WornEquipment("wornHelmet", data.props.get("zerogravity"), doll.byId[1], Pose.at(0, .02f, 0));
        for (GameData.Placement p : level.objects) {
            if (p == start) continue;
            GameData.Prop def = data.props.get(p.kind);
            if (def == null) throw new IllegalArgumentException("Unknown object " + p.kind);
            Actor actor = new Actor(p.kind, def.mesh, def.texture, p.pose, def.scale, false);
            actors.add(actor);
            if (p.kind.equals("glass")) totalPanes++;
            if (!def.colliders.isEmpty()) {
                actor.createBody(physics, def.mass > 0);
                for (GameData.Collider c : def.colliders)
                    actor.addCollider(c.sphere, c.size, c.pose, SENSORS.contains(p.kind));
                if (def.mass > 0) actor.setMass(def.mass);
                if (p.kind.equals("glove")) {
                    actor.body.setType(BodyType.KINEMATIC);
                    gloves.put(actor, new GloveStroke());
                }
                if (p.kind.equals("spinPanel")) {
                    Body pivot = physics.createBody(new BodyDef());
                    RevoluteJointDef pin = new RevoluteJointDef();
                    pin.initialize(pivot, actor.body, actor.body.getPosition());
                    physics.createJoint(pin);
                    actor.body.setGravityScale(0);
                }
                if (actor.body.getType() != BodyType.STATIC) movingActors.add(actor);
            }
            if (p.kind.equals("goal")) goal = actor;
            if (DEVICES.contains(p.kind)) devices.add(actor);
        }
        actors.addAll(doll.limbs);
        actors.add(backpack);
        actors.add(helmet);
        movingActors.addAll(doll.limbs);
        swipes = level.swipes;
        powered = level.firstPower;
        pickups = new PickupSweep(physics, doll.limbs,
                (limb, sensor) -> hits.add(new Hit(limb, sensor)));
        physics.setContactListener(this);
    }

    void start() {
        start(false);
    }

    void start(boolean practice) {
        if (state != State.PREVIEW) return;
        this.practice = practice;
        // A zero-swipe course still drops Max automatically, even if practice allows input.
        state = swipes > 0 || powered ? State.ARMED : State.PLAYING;
        previousFocusY = focusY = doll.torso.y();
        previousFocusZ = focusZ = spawnZ;
        previousDistance = distance = 15;
        if (state == State.PLAYING) doll.activate();
        else {
            // A helmet placed on Max is already worn at the first swipe in Zero Gravity Helmet.
            pickups.beginStep();
            pickups.endStep();
            for (Hit hit : hits)
                if (hit.other.kind.equals("zerogravity") || hit.other.kind.equals("jetpack")) resolve(hit);
            hits.clear();
        }
    }

    void pause() {
        if (state == State.PAUSED || state == State.RESULTS) return;
        dragged = null;
        jetpack.aim(0, 0);
        beforePause = state;
        state = State.PAUSED;
    }

    void resume() {
        if (state == State.PAUSED) state = beforePause;
    }

    boolean overview() {
        return state == State.PREVIEW || (state == State.PAUSED && beforePause == State.PREVIEW);
    }

    boolean canSwipe() {
        return practice || swipes > 0 || powered;
    }

    int remainingPanes() {
        return totalPanes - brokenPanes;
    }

    float shockTint(float interpolation) {
        // In the 1.1.1 Electric Barriers replay the whole doll goes red on contact, then orange
        // and back to gold. Sample that short recovery on the same clock as the rendered pose.
        float elapsed = time - lastShock - (1 - interpolation) * STEP;
        return Pose.clamp((0.8f - elapsed) / 0.72f, 0, 1);
    }

    void swipe(Actor part, float dx, float dy, float viewportHeight) {
        if (part != null) swipe(part, dx, dy, viewportHeight, part.body.getWorldCenter());
    }

    static float swipeReach(float logicalLength) {
        // 1.1.1 ARMv7 0x76f34 and 0x77340. Also used to sample across the body.
        return Math.min(120, logicalLength * logicalLength / 120);
    }

    void swipe(Actor part, float dx, float dy, float viewportHeight, Vec2 worldHit) {
        if (part == null || !canSwipe() || (state != State.PLAYING && state != State.ARMED)) return;
        float unit = 320 / Math.max(1, viewportHeight);
        dx *= unit;
        dy *= unit;
        float length = (float) Math.hypot(dx, dy);
        if (!Float.isFinite(length) || length < 8) return;
        // The gesture handler doubles the remapped vector at 0x77320, then scales it
        // at 0xe1ec / 0xe4cc. The positive-impulse floor at 0x775a8 is 1500.
        float magnitude = Math.max(1500, 2 * (powered ? 12 + 22 * gauge : 12) * swipeReach(length));
        Vec2 point = powered ? doll.torso.body.getWorldCenter() : worldHit;
        doll.throwAt(part, point, dx / length, -dy / length, magnitude);
        if (!practice && !powered) swipes--; // 0xe4b4..0xe4d0: practice bypasses the counter.
        state = State.PLAYING;
        rest = 0;
        sinceSwipe = 0;
        powered = false;
        dragged = null;
        audio.play("sound_pk_swipe", 0.35f);
    }

    void drag(Actor part, float u, float y) {
        if (!canSwipe() || (state != State.PLAYING && state != State.ARMED)) return;
        if (state == State.ARMED) {
            doll.activate();
            state = State.PLAYING;
        }
        dragged = part;
        dragTarget.set(u, y);
    }

    private static final class Hit {
        final Actor limb, other;
        float u, y, impulse, nx, ny;
        float incomingU, incomingY;

        Hit(Actor limb, Actor other) {
            this.limb = limb;
            this.other = other;
            u = -other.z();
            y = other.y();
            if (other.kind.equals("glass")) {
                Vec2 velocity = limb.body.getLinearVelocity();
                incomingU = velocity.x;
                incomingY = velocity.y;
            }
        }
    }

    @Override
    public void beginContact(Contact contact) {
        if (state != State.PLAYING) return;
        Actor a = (Actor) contact.getFixtureA().getBody().getUserData(),
                b = (Actor) contact.getFixtureB().getBody().getUserData();
        if (a == null || b == null || a.limb == b.limb) return;
        Hit hit = new Hit(a.limb ? a : b, a.limb ? b : a);
        hits.add(hit);
        fresh.put(contact, hit);
    }

    @Override
    public void postSolve(Contact contact, ContactImpulse impulse) {
        Hit hit = fresh.get(contact);
        if (hit == null) {
            Actor a = (Actor) contact.getFixtureA().getBody().getUserData();
            Actor b = (Actor) contact.getFixtureB().getBody().getUserData();
            if (a != null && b != null && ((a.limb && gloves.containsKey(b)) || (b.limb && gloves.containsKey(a)))) {
                hit = new Hit(a.limb ? a : b, a.limb ? b : a);
                fresh.put(contact, hit);
                hits.add(hit);
            }
        }
        if (hit == null || impulse.count == 0) return;
        contact.getWorldManifold(manifold);
        hit.u = manifold.points[0].x;
        hit.y = manifold.points[0].y;
        float sign = contact.getFixtureA().getBody() == hit.limb.body ? -1 : 1;
        hit.nx = sign * manifold.normal.x;
        hit.ny = sign * manifold.normal.y;
        for (int i = 0; i < impulse.count; i++)
            hit.impulse +=
                    (float) Math.hypot(impulse.normalImpulses[i], impulse.tangentImpulses[i]);
    }

    @Override
    public void endContact(Contact contact) {
        fresh.remove(contact);
    }

    @Override
    public void preSolve(Contact contact, Manifold oldManifold) {}

    private void hide(Actor actor) {
        actor.visible = false;
        actor.body.setActive(false);
    }

    private void resolve(Hit hit) {
        Actor prop = hit.other;
        if (!prop.visible) return;
        String k = prop.kind;
        // Solver impulses already reflect body mass. Evaluate the original thresholds and
        // scoring curve at reference weight, then scale the award once, like device damage.
        float weightScale = doll.weightScale();
        float impulse = InjuryScore.contactImpulse(hit.impulse / weightScale);
        if (impulse > 0) hit.limb.markInjury(0.1f * impulse * weightScale);
        if (k.equals("goal")) return;
        if (k.equals("bomb") || k.equals("bombred")) {
            if (prop.collected) return;
            armBomb(prop, k.equals("bomb") ? 0.3f : 0.1f);
            return;
        } else if (SENSORS.contains(k) || k.equals("glass")) {
            if (prop.collected) return;
            prop.collected = true;
            hide(prop);
            switch (k) {
                case "swipe":
                    swipes = Math.min(99, swipes + 1);
                    audio.play("sound_pk_swipe", 0.72f);
                    break;
                case "swipepower":
                    powered = true;
                    audio.play("sound_pk_powerswipe", 0.72f);
                    break;
                case "zerogravity":
                    weightless = Math.min(495, weightless + 5);
                    doll.gravity(false);
                    helmet.visible = true;
                    audio.play("sound_zerog", 0.72f);
                    break;
                case "jetpack":
                    jetpack.collect();
                    backpack.visible = true;
                    break;
                case "glass":
                    brokenPanes++;
                    for (int i = 0; i < GlassShard.MESHES.length; i++)
                        shards.add(new GlassShard(prop, i, glassDefinition.colliders.get(i), hit.u, hit.y,
                                hit.incomingU, hit.incomingY, glassRandom));
                    audio.play("sound_glass", 0.72f);
                    break;
            }
        } else if (DEVICES.contains(k)) {
            activate(prop, true, hit);
            if (k.equals("glove")) {
                gloveContact(prop, hit.limb);
                return;
            }
            if (k.startsWith("electric")) return;
        }
        float impact = InjuryScore.scoringImpact(impulse);
        int points = k.equals("glass")
                ? InjuryScore.glass(impact, hit.limb.kind, brokenPanes, scoreRandom)
                : InjuryScore.contact(impact, hit.limb.kind, prop.body.getType() == BodyType.DYNAMIC);
        if (points > 0) {
            award(points, hit.y, -hit.u, k.equals("glass") ? Effects.ScoreKind.GLASS : Effects.ScoreKind.CONTACT);
            if (impact > 50 && sinceSound > 0.15f) {
                int choice;
                do {
                    choice = Math.round(audioRandom.nextFloat() * (IMPACT_SOUNDS.length - 1));
                } while (choice == previousImpactSound);
                previousImpactSound = choice;
                audio.play(IMPACT_SOUNDS[choice], Math.min(1, impact / 500 * 1.2f));
                sinceSound = 0;
            }
        }
    }

    void fire(Actor device, boolean alignedOnly) {
        activate(device, alignedOnly, null);
    }

    private void activate(Actor device, boolean alignedOnly, Hit contact) {
        if (state != State.PLAYING && state != State.ARMED) return;
        if (time - device.lastFire <= 0.7f) return;
        if (device.kind.equals("shotgun")) {
            boolean hit = devicePhysics.aim(device, doll.byId);
            if (alignedOnly && !hit) return;
            device.lastFire = time;
            audio.play("sound_gun", 0.72f);
            effects.emit(device.kind, device, 0, 0, 0, 0.26f, "");
            if (hit) {
                state = State.PLAYING;
                rest = 0;
                int points = devicePhysics.fire(doll);
                if (points > 0) award(points, doll.torso.y(), doll.torso.z(), Effects.ScoreKind.DEVICE);
            }
            return;
        }
        // The device points along its local -Z. Depth is discarded before normalizing or testing
        // range.
        float a = device.angle(), c = (float) Math.cos(a), s = (float) Math.sin(a);
        float ux = s * device.pose.m[7] + c * device.pose.m[8],
                uy = -c * device.pose.m[7] + s * device.pose.m[8];
        float length = Math.max(0.0001f, (float) Math.hypot(ux, uy));
        ux /= length;
        uy /= length;
        float reach = device.kind.equals("flamethrower") ? 9 : 5.5f;
        Actor hit = contact == null ? null : contact.limb;
        if (hit == null) {
            // The torso is first to retain the calibrated impulse for centered hits. A grazing
            // hand or foot can also enter the device's corridor before the torso.
            for (Actor limb : doll.limbs) {
                float dx = device.z() - limb.z(), dy = limb.y() - device.y();
                float along = dx * ux + dy * uy;
                float across = dx * uy - dy * ux;
                if (dx * dx + dy * dy < 9 || (along > 0 && along < reach && Math.abs(across) < 2.1f)) {
                    hit = limb;
                    break;
                }
            }
        }
        if (alignedOnly && hit == null) return;
        if (device.kind.equals("glove")) {
            GloveStroke glove = gloves.get(device);
            if (glove.active) return;
            glove.active = true;
            glove.hits = 0;
            glove.touchedThisInterval = 0;
            glove.nextContact = time;
            glove.start.set(device.body.getPosition());
            glove.direction.set(ux, uy);
            device.lastFire = time;
            audio.play("sound_glove", 0.72f);
            if (hit != null) {
                doll.activate();
                state = State.PLAYING;
                rest = 0;
            }
            return;
        }
        if (device.kind.equals("flamethrower")) {
            boolean alreadyFiring = time - device.lastFire < 2;
            device.lastFire = time;
            if (!alreadyFiring) audio.play("sound_fire", 0.72f);
            effects.ignite(device);
            return;
        }
        device.lastFire = time;
        audio.play("sound_electric", 0.72f);
        if (hit == null) return;
        lastShock = time;
        state = State.PLAYING;
        rest = 0;
        if (contact != null && contact.nx * contact.nx + contact.ny * contact.ny > 0.5f) {
            ux = contact.nx;
            uy = contact.ny;
        }
        award(doll.shock(ux, uy), hit.y(), hit.z(), Effects.ScoreKind.ELECTRIC);
    }

    private void updateGloves() {
        for (Map.Entry<Actor, GloveStroke> entry : gloves.entrySet()) {
            Actor device = entry.getKey();
            GloveStroke stroke = entry.getValue();
            if (!stroke.active) continue;
            float age = time - device.lastFire;
            float distance;
            if (age < 0.3f) {
                Vec2 p = device.body.getPosition();
                float previous = (p.x - stroke.start.x) * stroke.direction.x
                        + (p.y - stroke.start.y) * stroke.direction.y;
                distance = Math.min(3, previous + 10 * STEP);
            } else {
                // 0xb8068: extend at 10 for 0.3 s, hold for one second, return in one second.
                distance = 3 * Pose.clamp(2.3f - age, 0, 1);
            }
            Vec2 p = device.body.getPosition();
            force.set((stroke.start.x + distance * stroke.direction.x - p.x) / STEP,
                    (stroke.start.y + distance * stroke.direction.y - p.y) / STEP);
            if (age > 2.3f && force.lengthSquared() < 0.0001f) {
                stroke.active = false;
                force.setZero();
            }
            device.body.setLinearVelocity(force);
        }
    }

    private void gloveContact(Actor device, Actor limb) {
        GloveStroke stroke = gloves.get(device);
        int mask = limb == doll.torso ? 1 : limb == doll.byId[8] ? 2 : 0;
        if (!stroke.active || time - device.lastFire > 0.4f || mask == 0) return;
        // Repeated 60 Hz solver callbacks for a single limb cannot each count as
        // a fresh stroke contact. Space them at the reference motion update rate.
        if (time >= stroke.nextContact) {
            stroke.touchedThisInterval = 0;
            stroke.nextContact = time + 1f / 34;
        }
        if ((stroke.touchedThisInterval & mask) != 0) return;
        stroke.touchedThisInterval |= mask;
        // 0xb4ed0 grants the full punch on the fifth qualifying contact of one stroke.
        boolean strong = ++stroke.hits == 5;
        doll.glove(limb, stroke.direction.x, stroke.direction.y, strong);
        if (strong) {
            limb.markInjury(2000);
            award(2000, limb.y(), limb.z(), Effects.ScoreKind.DEVICE);
        }
    }

    private void armBomb(Actor bomb, float delay) {
        bomb.collected = true;
        bomb.fuse = time + delay;
        audio.play("sound_fuse", 0.72f);
        effects.emit(bomb.kind, bomb, 0, 0, 0, delay, "particle_fuse");
    }

    private boolean updateFuses() {
        boolean pending = false;
        for (Actor p : actors) {
            if (p.fuse < 0) continue;
            if (p.fuse - time > 0.00001f) {
                pending = true;
                continue;
            }
            if (p.blastPulses++ == 0) {
                hide(p);
                audio.play("sound_bomb", 0.72f);
            }
            effects.emit(p.kind, p, 0, 0, 0, 0.1f, "particle_bombexplode");
            int points = 0;
            for (Actor target : actors) {
                if (!target.visible || target.body == null) continue;
                if (target.kind.equals("bombred")) {
                    float dx = p.z() - target.z(), dy = p.y() - target.y();
                    // Type 15 red bombs arm inside two units. The blast itself reaches ten.
                    if (!target.collected && dx * dx + dy * dy < 4) armBomb(target, 0.1f);
                } else if (!target.kind.equals("bomb") && target.body.getType() == BodyType.DYNAMIC) {
                    points += devicePhysics.blast(p, target);
                }
            }
            if (points > 0) award(points, p.y(), p.z(), Effects.ScoreKind.DEVICE);
            p.fuse = p.blastPulses < 3 ? p.fuse + 0.1f : -1;
            if (p.fuse >= 0) pending = true;
        }
        return pending;
    }

    private void updateFlames() {
        // The reference updates particle/limb damage in its motion tick. Keep that cadence
        // independent of both rendering and our 60 Hz constraint solver.
        flameClock += STEP;
        if (flameClock < 1f / 34) return;
        flameClock -= 1f / 34;
        int points = 0;
        for (Effects.Particle particle : effects.particles) {
            if (particle.job.mount.stream.name.equals("particle_flamethrower")
                    && time - particle.job.actor.lastFire < 2)
                points += devicePhysics.burn(doll, particle);
        }
        if (state == State.ARMED && doll.torso.body.getType() == BodyType.DYNAMIC) state = State.PLAYING;
        if (points <= 0) return;
        state = State.PLAYING;
        rest = 0;
        award(points, doll.torso.y(), doll.torso.z(), Effects.ScoreKind.DEVICE);
        effects.burn(doll.torso);
    }

    private void award(int basePoints, float y, float z, Effects.ScoreKind kind) {
        // Keep fractional points between hits, including when the player changes weight.
        long scaledPoints = (long) basePoints * doll.weightBasisPoints() + damageRemainder;
        int points = (int) (scaledPoints / Ragdoll.BASIS_POINTS_PER_UNIT);
        damageRemainder = (int) (scaledPoints % Ragdoll.BASIS_POINTS_PER_UNIT);
        if (points == 0) return;
        damage += points;
        effects.score(plane, y, z, points, kind);
    }

    void step(float tiltAngle) {
        if (state != State.PLAYING && state != State.ARMED) return;
        for (Actor actor : movingActors) actor.capturePose();
        for (int i = shards.size() - 1; i >= 0; i--) {
            GlassShard shard = shards.get(i);
            if (shard.age >= GlassShard.LIFE) {
                physics.destroyBody(shard.body);
                shards.remove(i);
            } else {
                shard.capturePose();
                shard.age += STEP;
            }
        }
        previousFocusY = focusY;
        previousFocusZ = focusZ;
        previousDistance = distance;
        time += STEP;
        // 0xc35f4..0xc3988: fade each limb on simulation time, not on rendered frames.
        for (Actor limb : doll.limbs) limb.injuryRed = Math.max(0, limb.injuryRed - 0.8f * STEP);
        if (powered) {
            // 0xf484 sets 1.5 units/second; 0xb18e8 clamps and reverses at 0 and 1.
            gauge = Pose.clamp(gauge + 1.5f * STEP * gaugeDirection, 0, 1);
            if (gauge >= 1) gaugeDirection = -1;
            else if (gauge <= 0) gaugeDirection = 1;
        }
        if (level.automaticFire)
            for (Actor device : devices) fire(device, true);
        updateGloves();
        boolean wasWeightless = weightless > 0;
        if (state == State.PLAYING) {
            playTime += STEP;
            sinceSwipe += STEP;
            sinceSound += STEP;
            Vec2 v = doll.torso.body.getLinearVelocity();
            float blend = 1 - (float) Math.pow(0.5, STEP * 34);
            steerX += (v.x - steerX) * blend;
            steerY += (v.y - steerY) * blend;
            if (jetpack.fuel > 0) {
                jetpack.step(doll.torso, wasWeightless, STEP);
                if (jetpack.fuel == 0) {
                    backpack.visible = false;
                    effects.stopExhaust(backpack);
                    effects.emit("emitter_jetpackcrash", backpack, 0, 0, 0, 0.4f, "");
                    nextExhaust = 0;
                } else if (time >= nextExhaust) {
                    effects.emit("jetpack", backpack, 0, 0, 0, 1, "");
                    nextExhaust = time + 1;
                }
            } else {
                doll.accelerate(
                        TiltInput.acceleration(tiltAngle, steerX, steerY, wasWeightless), 0, STEP);
            }
            if (dragged != null) {
                Vec2 p = dragged.body.getPosition(), velocity = dragged.body.getLinearVelocity();
                force.set(
                        ((dragTarget.x - p.x) * 58 - velocity.x * 9) * 40,
                        ((dragTarget.y - p.y) * 58 - velocity.y * 9) * 40);
                dragged.body.applyForceToCenter(force);
            }
        }
        float oldY = doll.torso.y(), oldZ = doll.torso.z();
        if (state == State.PLAYING) pickups.beginStep();
        physics.step(STEP, 8, 12);
        if (wasWeightless) {
            weightless = Math.max(0, weightless - STEP);
            if (weightless == 0) {
                doll.gravity(true);
                helmet.visible = false;
            }
        }
        // Changing fixtures, body types or pickup state inside a Box2D callback would corrupt the
        // step.
        fresh.clear();
        if (state == State.PLAYING) pickups.endStep();
        for (Hit hit : hits) resolve(hit);
        hits.clear();
        boolean fuses = updateFuses();
        effects.update(STEP);
        updateFlames();
        if (state != State.PLAYING) return;
        float y = doll.torso.y(),
                z = doll.torso.z(),
                speed = doll.torso.body.getLinearVelocity().length();
        if (!Float.isFinite(y) || !Float.isFinite(z)) {
            finish(false);
            return;
        }
        // 0xdb64..0xdbdc compares the spawn and rigid body 202 against the signed flag plane.
        if (goal != null && (spawnZ - goal.z()) * (doll.byId[2].z() - goal.z()) < 0)
            crossed = true;
        float smooth = 1 - (float) Math.exp(-5 * STEP);
        focusY += (y - focusY) * smooth;
        focusZ += (z - focusZ) * smooth;
        distance += (Math.min(27, 15 + speed * 0.23f) - distance) * smooth;
        boolean still = Math.max(speed, Math.hypot(y - oldY, z - oldZ) / STEP) < 0.85;
        if (dragged == null && sinceSwipe > 0.65f && weightless == 0 && jetpack.fuel == 0 && still)
            rest += STEP;
        else rest = 0;
        if ((rest > 1.2f && !fuses) || y < -25 || playTime > 100) finish(goal == null || crossed);
    }

    private void finish(boolean reached) {
        bonus = practice ? 0 : InjuryScore.swipeBonus(damage, swipes, level.swipes, level.automaticFire);
        passed = !practice && reached && damage + bonus >= level.minimum;
        state = State.RESULTS;
        dragged = null;
    }
}
