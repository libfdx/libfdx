package io.github.libfdx.samples.cedarinlet.world;

import io.github.libfdx.graphics.camera.Camera;

/** Conservative exterior scissor for the main view. Captures must remain reusable after a turn. */
public final class CabinView {
    private static final SceneryMesh.Point[][] OPENINGS = openings();
    // A convex quad clipped against four side planes gains at most four vertices.
    private final float[] a = new float[8 * 3], b = new float[8 * 3];
    private int left, bottom, right, top;

    private static SceneryMesh.Point[][] openings() {
        var result = new SceneryMesh.Point[Boathouse.WINDOWS.length + 1][];
        // Cover the jambs even when the door is swinging or the viewer is near a reveal.
        result[0] = rectangle(-7.60, -4, -6.35, -4, Landing.PORCH_Y - .08, Landing.PORCH_Y + 2.55);
        for (int i = 0; i < Boathouse.WINDOWS.length; i++) {
            var w = Boathouse.WINDOWS[i];
            double dx = .13 * Math.signum(w.x1() - w.x()), dz = .13 * Math.signum(w.z1() - w.z());
            result[i + 1] = rectangle(w.x() - dx, w.z() - dz, w.x1() + dx, w.z1() + dz,
                    Boathouse.SILL - .13, Boathouse.LINTEL + .13);
        }
        return result;
    }

    private static SceneryMesh.Point[] rectangle(double x, double z, double u, double v, double low, double high) {
        return new SceneryMesh.Point[] { Boathouse.world(x, low, z), Boathouse.world(x, high, z),
                Boathouse.world(u, high, v), Boathouse.world(u, low, v) };
    }

    /** Returns whether the scissor can be used, including an empty view of the exterior. */
    public boolean update(Camera camera, float[] projectionView, int width, int height) {
        var eye = camera.position();
        if (eye.y() < 2 || eye.y() > 4 || Math.abs(eye.x() - Boathouse.X) > 5
                || Math.abs(eye.z() - Boathouse.Z) > 5) return false;
        // Keep the entire near plane inside the shell, even at the wide aspect of a phone.
        float[] m = projectionView;
        double guard = .16 + camera.near() * Math.sqrt(1 + 1 / (m[0] * m[0] + m[4] * m[4] + m[8] * m[8])
                + 1 / (m[1] * m[1] + m[5] * m[5] + m[9] * m[9]));
        if (Math.abs(AlpineShore.cabinX(eye.x(), eye.z()) + 7) > 3 - guard
                || Math.abs(AlpineShore.cabinZ(eye.x(), eye.z()) + 7.2) > 3.2 - guard) return false;
        left = width;
        bottom = height;
        right = top = 0;
        for (var opening : OPENINGS) {
            int n = 0;
            for (var p : opening) {
                a[n++] = m[0] * p.x() + m[4] * p.y() + m[8] * p.z() + m[12];
                a[n++] = m[1] * p.x() + m[5] * p.y() + m[9] * p.z() + m[13];
                a[n++] = m[3] * p.x() + m[7] * p.y() + m[11] * p.z() + m[15];
            }
            // Clip in homogeneous space. Dividing first flips corners behind the eye.
            n = clip(a, b, n, 0, 1);
            n = clip(b, a, n, 0, -1);
            n = clip(a, b, n, 1, 1);
            n = clip(b, a, n, 1, -1);
            for (int i = 0; i < n; i += 3) {
                float w = a[i + 2];
                if (w < .001f) return false;
                int x = (int) ((1 + a[i] / w) * .5f * width);
                int y = (int) ((1 + a[i + 1] / w) * .5f * height);
                left = Math.min(left, Math.max(0, x - 2));
                bottom = Math.min(bottom, Math.max(0, y - 2));
                right = Math.max(right, Math.min(width, x + 3));
                top = Math.max(top, Math.min(height, y + 3));
            }
        }
        return right - left < width || top - bottom < height;
    }

    private static int clip(float[] in, float[] out, int n, int axis, int sign) {
        int end = 0;
        for (int i = 0, j = n - 3; i < n; j = i, i += 3) {
            float from = in[j + 2] + sign * in[j + axis], to = in[i + 2] + sign * in[i + axis];
            if ((from < 0) != (to < 0)) {
                float t = from / (from - to);
                for (int k = 0; k < 3; k++) out[end++] = in[j + k] + t * (in[i + k] - in[j + k]);
            }
            if (to >= 0) {
                for (int k = 0; k < 3; k++) out[end++] = in[i + k];
            }
        }
        return end;
    }

    public boolean empty() {
        return right <= left || top <= bottom;
    }

    public int x() {
        return left;
    }

    public int y() {
        return bottom;
    }

    public int width() {
        return right - left;
    }

    public int height() {
        return top - bottom;
    }

}
