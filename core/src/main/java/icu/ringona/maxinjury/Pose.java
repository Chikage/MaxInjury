package icu.ringona.maxinjury;

import org.json.JSONArray;
import org.json.JSONException;

/**
 * The source assets store four columns of three floats. X is visual depth, Y is up, -Z is right.
 */
final class Pose {
    final float[] m;

    private Pose(float[] m) {
        this.m = m;
    }

    static Pose read(JSONArray array) throws JSONException {
        return new Pose(GameData.floats(array, 12));
    }

    static Pose at(float x, float y, float z) {
        return new Pose(new float[] {1, 0, 0, 0, 1, 0, 0, 0, 1, x, y, z});
    }

    static Pose aroundZ(float radians) {
        float c = (float) Math.cos(radians), s = (float) Math.sin(radians);
        return new Pose(new float[] {c, s, 0, -s, c, 0, 0, 0, 1, 0, 0, 0});
    }

    float point(int row, float x, float y, float z) {
        return m[row] * x + m[3 + row] * y + m[6 + row] * z + m[9 + row];
    }

    Pose times(Pose other) {
        float[] result = new float[12], b = other.m;
        for (int col = 0; col < 12; col += 3) {
            for (int row = 0; row < 3; row++) {
                result[col + row] =
                        m[row] * b[col] + m[3 + row] * b[col + 1] + m[6 + row] * b[col + 2];
                if (col == 9) result[col + row] += m[9 + row];
            }
        }
        return new Pose(result);
    }

    Pose turned(float radians) {
        float[] result = m.clone();
        float c = (float) Math.cos(radians), s = (float) Math.sin(radians);
        for (int col = 0; col < 9; col += 3) {
            result[col + 1] = c * m[col + 1] - s * m[col + 2];
            result[col + 2] = s * m[col + 1] + c * m[col + 2];
        }
        return new Pose(result);
    }

    static float clamp(float n, float low, float high) {
        return Math.max(low, Math.min(high, n));
    }
}
