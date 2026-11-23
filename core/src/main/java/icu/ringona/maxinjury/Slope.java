package icu.ringona.maxinjury;

import com.badlogic.gdx.utils.FloatArray;
import com.badlogic.gdx.utils.ShortArray;
import org.jbox2d.dynamics.World;

/** The original course ribbon uses a 10 by 1 section with the arrows on its camera-facing edge. */
final class Slope {
    private static final short[] FACES = {
        0, 2, 1, 2, 3, 1, 4, 6, 5, 6, 7, 5, 8, 10, 9, 10, 11, 9, 0, 1, 4, 0, 4, 5, 3, 2, 6, 2, 7, 6
    };
    private static final float SEAM = 30f / 256;
    final float[] vertices;
    final short[] indices;

    Slope(float[][] points, World physics) {
        float[] origin = points[0];
        Actor surface = new Actor("slope", null, "world_slope", Pose.at(origin[0], origin[1], origin[2]), 1, false);
        surface.createBody(physics, false);
        FloatArray positions = new FloatArray();
        ShortArray triangles = new ShortArray();
        float u = 0;
        for (int i = 1; i < points.length; i++) {
            float[] a = points[i - 1], b = points[i];
            float dy = b[1] - a[1], dz = b[2] - a[2];
            float length = (float) Math.hypot(dy, dz);
            if (length < .01f) continue;
            float ny = -dz / length, nz = dy / length;
            float nextU = u + (float) Math.hypot(length, b[0] - a[0]) / 2.5f;
            int first = positions.size / 8;
            for (short index : FACES) triangles.add((short) (first + index));
            // The top and underside share the broad grey strip. The narrow strip carries the arrows.
            for (int face = 0; face < 3; face++) {
                edge(positions, a, ny, nz, u, face);
                edge(positions, b, ny, nz, nextU, face);
            }
            float midY = .5f * (a[1] + b[1]) - origin[1], midZ = .5f * (a[2] + b[2]) - origin[2];
            surface.addCollider(false, new float[] {10, 1, length},
                    Pose.at(0, midY, midZ).turned((float) Math.atan2(dy, -dz)), false);
            u = nextU;
        }
        vertices = positions.toArray();
        indices = triangles.toArray();
    }

    private static void edge(FloatArray out, float[] p, float ny, float nz, float u, int face) {
        if (face == 2) {
            vertex(out, p, 5, -.5f, ny, nz, 1, 0, 0, u, SEAM);
            vertex(out, p, 5, .5f, ny, nz, 1, 0, 0, u, 0);
        } else {
            int side = face == 0 ? 1 : -1;
            vertex(out, p, side * 5, side * .5f, ny, nz, 0, side * ny, side * nz, u, 1);
            vertex(out, p, -side * 5, side * .5f, ny, nz, 0, side * ny, side * nz, u, SEAM);
        }
    }

    private static void vertex(FloatArray out, float[] p, float x, float h, float ny, float nz,
            float nxFace, float nyFace, float nzFace, float u, float v) {
        out.add(p[0] + x, p[1] + h * ny, p[2] + h * nz);
        out.add(nxFace, nyFace, nzFace);
        out.add(u, v);
    }
}
