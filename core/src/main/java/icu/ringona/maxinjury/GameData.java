package icu.ringona.maxinjury;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class GameData {
    final List<Level> levels = new ArrayList<>();
    final Map<String, Prop> props = new LinkedHashMap<>();
    final JSONObject doll;
    final Level blank;
    final EffectLibrary effects;

    GameData(String catalog, String effectsJson) throws JSONException {
        JSONObject data = new JSONObject(catalog);
        JSONArray list = data.getJSONArray("levels");
        for (int i = 0; i < list.length(); i++) levels.add(new Level(list.getJSONObject(i)));
        JSONObject definitions = data.getJSONObject("groups");
        for (Iterator<String> keys = definitions.keys(); keys.hasNext(); ) {
            String key = keys.next();
            props.put(key, new Prop(definitions.getJSONObject(key)));
        }
        doll = data.getJSONObject("doll");
        blank = new Level(data.getJSONObject("blank"));
        effects = new EffectLibrary(new JSONObject(effectsJson));
    }

    static byte[] read(InputStream stream) throws IOException {
        try (InputStream in = stream;
                ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int count;
            while ((count = in.read(buf)) != -1) out.write(buf, 0, count);
            return out.toByteArray();
        }
    }

    static float[] floats(JSONArray list, int size) throws JSONException {
        if (list.length() != size) throw new JSONException("Expected " + size + " coordinates");
        float[] values = new float[size];
        for (int i = 0; i < size; i++) values[i] = (float) list.getDouble(i);
        return values;
    }

    static final class Level {
        final JSONObject source;
        final String mode;
        String name, customID;
        final int minimum, silver, gold;
        int swipes;
        final boolean firstPower, automaticFire;
        final float gravity, yaw;
        final float[] eye, look, introEye;
        final float[][] slope;
        final List<Placement> objects = new ArrayList<>();

        Level(JSONObject json) throws JSONException {
            source = json;
            name = json.getString("name");
            mode = json.getString("mode");
            customID = json.optString("customID", "");
            minimum = json.getInt("minimum");
            silver = json.getInt("silver");
            gold = json.getInt("gold");
            swipes = json.getInt("swipes");
            firstPower = json.getBoolean("firstPower");
            automaticFire = json.getBoolean("automaticFire");
            gravity = (float) json.getDouble("gravity");
            yaw = (float) json.getDouble("yaw");
            eye = floats(json.getJSONArray("eye"), 3);
            look = floats(json.getJSONArray("look"), 3);
            JSONArray intro = json.optJSONArray("introEye");
            float[] start = intro == null ? eye : floats(intro, 3);
            // Several original courses leave the intro eye at the origin. Older custom levels omit it.
            introEye = start[0] == 0 && start[1] == 0 && start[2] == 0 ? eye : start;
            JSONArray points = json.optJSONArray("slope");
            slope = new float[points == null ? 0 : points.length()][];
            for (int i = 0; i < slope.length; i++) slope[i] = floats(points.getJSONArray(i), 3);
            JSONArray placements = json.getJSONArray("objects");
            for (int i = 0; i < placements.length(); i++) {
                JSONObject obj = placements.getJSONObject(i);
                objects.add(
                        new Placement(
                                obj.getString("kind"), Pose.read(obj.getJSONArray("transform"))));
            }
        }

        String id() {
            return customID.isEmpty() ? name : customID;
        }

        JSONObject json() throws JSONException {
            JSONObject result = new JSONObject(source.toString());
            result.put("name", name).put("swipes", swipes).put("customID", customID);
            JSONArray placements = new JSONArray();
            for (Placement p : objects) {
                JSONArray matrix = new JSONArray();
                for (float value : p.pose.m) matrix.put((double) value);
                placements.put(new JSONObject().put("kind", p.kind).put("transform", matrix));
            }
            return result.put("objects", placements);
        }

        Level copy() throws JSONException {
            return new Level(json());
        }
    }

    static final class Placement {
        final String kind;
        Pose pose;

        Placement(String kind, Pose pose) {
            this.kind = kind;
            this.pose = pose;
        }
    }

    static final class Collider {
        final boolean sphere;
        final float[] size;
        final Pose pose;

        Collider(JSONObject json) throws JSONException {
            sphere = json.getString("kind").equals("sphere");
            size = floats(json.getJSONArray("size"), 3);
            pose =
                    Pose.read(json.getJSONArray("body"))
                            .times(Pose.read(json.getJSONArray("local")));
        }
    }

    static final class Prop {
        final String mesh, texture;
        final float scale, mass;
        final List<Collider> colliders = new ArrayList<>();

        Prop(JSONObject json) throws JSONException {
            mesh = json.isNull("mesh") ? null : json.getString("mesh");
            texture = json.isNull("texture") ? null : json.getString("texture");
            scale = (float) json.getDouble("scale");
            mass = (float) json.optDouble("mass", 0);
            JSONArray shapes = json.getJSONArray("shapes");
            for (int i = 0; i < shapes.length(); i++)
                colliders.add(new Collider(shapes.getJSONObject(i)));
        }
    }
}
