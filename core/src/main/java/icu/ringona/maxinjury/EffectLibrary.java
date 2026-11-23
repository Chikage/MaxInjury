package icu.ringona.maxinjury;

import org.json.*;

import java.util.*;

final class EffectLibrary {
    static final class Sheet {
        final String texture;
        final int rows, cols, frames, start, alignmentAxis;
        final float rate, width, height, alpha;
        final boolean loop;

        Sheet(JSONObject j) throws JSONException {
            texture = j.getString("texture");
            rows = j.getInt("rows");
            cols = j.getInt("cols");
            frames = j.getInt("frames");
            start = j.getInt("start");
            alignmentAxis = j.optInt("alignmentAxis", 0);
            rate = f(j, "rate");
            width = f(j, "width");
            height = f(j, "height");
            alpha = f(j, "alpha");
            loop = j.getBoolean("loop");
        }

        float rotation(float right, float up) {
            // Original sprite axes 0, 1 and 2 point right, up and left in the image.
            float axis = alignmentAxis == 0 ? 0 : alignmentAxis == 2 ? 180 : 90;
            return (float) Math.toDegrees(Math.atan2(up, right)) - axis;
        }
    }

    static final class Stream {
        final String name;
        final Sheet sheet;
        final float life, rate, minSpeed, maxSpeed, spread, gravity, drag;
        final int lowBurst, highBurst, total;
        final boolean attached, aligned;
        final float[][] keys;

        Stream(String name, JSONObject j, Sheet sheet) throws JSONException {
            this.name = name;
            this.sheet = sheet;
            life = f(j, "life");
            rate = f(j, "rate");
            minSpeed = f(j, "minivel");
            maxSpeed = f(j, "maxivel");
            spread = (float) Math.toRadians(f(j, "angularrange"));
            gravity = f(j, "gravity");
            drag = f(j, "drag");
            lowBurst = Math.max(1, j.getInt("minburst"));
            highBurst = Math.max(lowBurst, j.getInt("maxburst"));
            total = Math.max(1, j.getInt("total"));
            attached = j.getBoolean("attach");
            aligned = j.optBoolean("aligned", false);
            JSONArray array = j.getJSONArray("keys");
            keys =
                    array.length() == 0
                            ? new float[][] {{0, 1, 1}, {1, 1, 1}}
                            : new float[array.length()][3];
            for (int i = 0; i < array.length(); i++) {
                JSONObject key = array.getJSONObject(i);
                keys[i] = new float[] {f(key, "at"), f(key, "scale"), f(key, "alpha")};
            }
        }
    }

    static final class Mount {
        final Pose local;
        final Stream stream;

        Mount(Pose local, Stream stream) {
            this.local = local;
            this.stream = stream;
        }
    }

    final Map<String, List<Mount>> emitters = new HashMap<>();

    EffectLibrary(JSONObject json) throws JSONException {
        Map<String, Sheet> sheets = new HashMap<>();
        JSONObject sprites = json.getJSONObject("sprites");
        for (Iterator<String> it = sprites.keys(); it.hasNext(); ) {
            String key = it.next();
            sheets.put(key, new Sheet(sprites.getJSONObject(key)));
        }
        Map<String, Stream> streams = new HashMap<>();
        JSONObject definitions = json.getJSONObject("streams");
        for (Iterator<String> it = definitions.keys(); it.hasNext(); ) {
            String key = it.next();
            JSONObject def = definitions.getJSONObject(key);
            streams.put(key, new Stream(key, def, sheets.get(def.getString("sprite"))));
        }
        JSONObject groups = json.getJSONObject("emitters");
        for (Iterator<String> it = groups.keys(); it.hasNext(); ) {
            String key = it.next();
            List<Mount> mounts = new ArrayList<>();
            JSONArray array = groups.getJSONArray(key);
            for (int i = 0; i < array.length(); i++) {
                JSONObject mount = array.getJSONObject(i);
                Pose local = Pose.read(mount.getJSONArray("transform"));
                JSONArray names = mount.getJSONArray("streams");
                for (int n = 0; n < names.length(); n++)
                    mounts.add(new Mount(local, streams.get(names.getString(n))));
            }
            emitters.put(key, mounts);
        }
    }

    private static float f(JSONObject obj, String key) throws JSONException {
        return (float) obj.getDouble(key);
    }
}
