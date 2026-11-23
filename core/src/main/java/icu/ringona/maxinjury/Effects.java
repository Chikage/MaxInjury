package icu.ringona.maxinjury;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

final class Effects {
    private final EffectLibrary library;
    private final Random random;
    private final List<Job> jobs = new ArrayList<>();
    final List<Particle> particles = new ArrayList<>();
    final List<Score> scores = new ArrayList<>();
    private float dustCooldown;

    Effects(EffectLibrary library, long seed) {
        this.library = library;
        random = new Random(seed);
    }

    enum ScoreKind {
        CONTACT, DEVICE, GLASS, ELECTRIC;

        boolean separatePopup() { return this == GLASS || this == ELECTRIC; }
    }

    static final class Score {
        final float x, y, z;
        final ScoreKind kind;
        int points;
        float age;

        Score(float x, float y, float z, int points, ScoreKind kind) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.points = points;
            this.kind = kind;
        }
    }

    static final class Job {
        final EffectLibrary.Mount mount;
        final Actor actor;
        final float x, y, z;
        float age, untilNext, duration;
        int remaining;

        Job(EffectLibrary.Mount mount, Actor actor, float x, float y, float z, float duration) {
            this.mount = mount;
            this.actor = actor;
            this.x = x;
            this.y = y;
            this.z = z;
            this.duration = duration;
            remaining = mount.stream.total;
        }
    }

    static final class Particle {
        final Job job;
        final EffectLibrary.Sheet sheet;
        final float life;
        float age, x, y, z, vx, vy, vz, axisX, axisY, axisZ, size, opacity;
        float previousX, previousY, previousZ, previousAxisX, previousAxisY, previousAxisZ;
        int frame;

        Particle(Job job) {
            this.job = job;
            sheet = job.mount.stream.sheet;
            life =
                    job.mount.stream.life > 0
                            ? job.mount.stream.life
                            : Math.max(job.duration, sheet.frames * sheet.rate);
        }

        private void mount() {
            float[] m = job.mount.local.m;
            Actor actor = job.actor;
            if (actor == null) {
                x = job.x + m[9];
                y = job.y + m[10];
                z = job.z + m[11];
                axisX = m[3];
                axisY = m[4];
                axisZ = m[5];
                return;
            }
            Pose pose = actor.pose;
            float c = (float) Math.cos(actor.angle()), s = (float) Math.sin(actor.angle());
            float py = pose.point(1, m[9], m[10], m[11]) - pose.m[10],
                    pz = pose.point(2, m[9], m[10], m[11]) - pose.m[11];
            x = pose.point(0, m[9], m[10], m[11]);
            y = actor.y() + c * py - s * pz;
            z = actor.z() + s * py + c * pz;
            float dy = pose.point(1, m[3], m[4], m[5]) - pose.m[10],
                    dz = pose.point(2, m[3], m[4], m[5]) - pose.m[11];
            axisX = pose.point(0, m[3], m[4], m[5]) - pose.m[9];
            axisY = c * dy - s * dz;
            axisZ = s * dy + c * dz;
        }
    }

    void emit(
            String name,
            Actor actor,
            float x,
            float y,
            float z,
            float duration,
            String streamPrefix) {
        List<EffectLibrary.Mount> mounts = library.emitters.get(name);
        if (mounts == null) return;
        for (EffectLibrary.Mount mount : mounts) {
            if (mount.stream.name.startsWith(streamPrefix))
                jobs.add(new Job(mount, actor, x, y, z, duration));
        }
    }

    void ignite(Actor device) {
        for (Job job : jobs) {
            if (job.actor == device && job.mount.stream.name.equals("particle_flamethrower")) {
                job.duration = job.age + 2;
                job.remaining = job.mount.stream.total;
                return;
            }
        }
        emit(device.kind, device, 0, 0, 0, 2, "particle_flamethrower");
    }

    void burn(Actor limb) {
        for (Job job : jobs) {
            if (job.actor == limb && job.mount.stream.name.equals("particle_burnt")) {
                job.remaining = job.mount.stream.total;
                return;
            }
        }
        emit("emitter_burnt", limb, 0, 0, 0, Float.POSITIVE_INFINITY, "");
    }

    void stopExhaust(Actor backpack) {
        List<EffectLibrary.Mount> exhaust = library.emitters.get("jetpack");
        for (int i = jobs.size() - 1; i >= 0; i--) {
            Job job = jobs.get(i);
            if (job.actor == backpack && exhaust.contains(job.mount)) jobs.remove(i);
        }
        for (int i = particles.size() - 1; i >= 0; i--) {
            Particle p = particles.get(i);
            if (p.job.actor == backpack && p.job.mount.stream.attached) particles.remove(i);
        }
    }

    void score(float x, float y, float z, int points, ScoreKind kind) {
        if ((kind == ScoreKind.CONTACT || kind == ScoreKind.GLASS) && dustCooldown <= 0) {
            emit("emitter_impact0", null, x, y, z, 0.12f, "");
            dustCooldown = 0.13f;
        }
        if (!kind.separatePopup()) {
            for (int i = scores.size() - 1; i >= 0; i--) {
                Score score = scores.get(i);
                if (!score.kind.separatePopup() && score.age < 0.1f && Math.hypot(score.y - y, score.z - z) < 2) {
                    score.points += points;
                    return;
                }
            }
        }
        scores.add(new Score(x, y, z, points, kind));
    }

    void update(float dt) {
        dustCooldown -= dt;
        for (int j = jobs.size() - 1; j >= 0; j--) {
            Job job = jobs.get(j);
            EffectLibrary.Stream stream = job.mount.stream;
            job.age += dt;
            job.untilNext -= dt;
            if (job.untilNext <= 0) {
                int count =
                        Math.min(
                                job.remaining,
                                stream.lowBurst
                                        + random.nextInt(1 + stream.highBurst - stream.lowBurst));
                // Flame particles also participate in physics. Decorative bursts cannot suppress them.
                boolean flame = stream.name.equals("particle_flamethrower");
                for (int i = 0; i < count && (flame || particles.size() < 190); i++) {
                    Particle p = new Particle(job);
                    p.mount();
                    float a = (random.nextFloat() - 0.5f) * stream.spread,
                            c = (float) Math.cos(a),
                            s = (float) Math.sin(a);
                    float speed =
                            stream.minSpeed
                                    + random.nextFloat() * (stream.maxSpeed - stream.minSpeed);
                    p.vx = p.axisX * speed;
                    p.vy = (c * p.axisY - s * p.axisZ) * speed;
                    p.vz = (s * p.axisY + c * p.axisZ) * speed;
                    particles.add(p);
                }
                job.remaining -= count;
                job.untilNext += Math.max(0.015f, stream.rate);
            }
            if (job.age >= job.duration || job.remaining <= 0) jobs.remove(j);
        }
        for (int i = particles.size() - 1; i >= 0; i--) {
            Particle p = particles.get(i);
            if (p.age >= p.life) {
                particles.remove(i);
                continue;
            }
            EffectLibrary.Stream stream = p.job.mount.stream;
            p.previousX = p.x;
            p.previousY = p.y;
            p.previousZ = p.z;
            p.previousAxisX = p.axisX;
            p.previousAxisY = p.axisY;
            p.previousAxisZ = p.axisZ;
            if (stream.attached) p.mount();
            else {
                float drag = (float) Math.exp(-stream.drag * dt);
                p.vx *= drag;
                p.vy = (p.vy + stream.gravity * dt) * drag;
                p.vz *= drag;
                p.x += p.vx * dt;
                p.y += p.vy * dt;
                p.z += p.vz * dt;
            }
            float t = p.age / p.life;
            int hi = 1;
            while (hi < stream.keys.length - 1 && stream.keys[hi][0] < t) hi++;
            float[] a = stream.keys[hi - 1], b = stream.keys[Math.min(hi, stream.keys.length - 1)];
            float fraction = Pose.clamp((t - a[0]) / Math.max(0.0001f, b[0] - a[0]), 0, 1);
            p.size = a[1] + fraction * (b[1] - a[1]);
            p.opacity = (a[2] + fraction * (b[2] - a[2])) * p.sheet.alpha;
            int frame = (int) (p.age / p.sheet.rate);
            p.frame =
                    p.sheet.start
                            + (p.sheet.loop
                                    ? frame % p.sheet.frames
                                    : Math.min(p.sheet.frames - 1, frame));
            p.age += dt;
        }
        for (int i = scores.size() - 1; i >= 0; i--) {
            if ((scores.get(i).age += dt) > 0.86f) scores.remove(i);
        }
    }
}
