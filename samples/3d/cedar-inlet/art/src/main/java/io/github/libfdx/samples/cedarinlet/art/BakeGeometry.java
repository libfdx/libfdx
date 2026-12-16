package io.github.libfdx.samples.cedarinlet.art;

import java.util.Arrays;
import java.util.Comparator;

/** Static mesh intersection shared by offline lighting bakes. Coordinates here are Z up. */
final class BakeGeometry {
    static V floorRay(double phase, int sample, int samples) {
        double angle = phase + sample * 2.399963229728653;
        double t = (sample + .5) / samples;
        return new V((float) (Math.cos(angle) * Math.sqrt(t)),
                (float) (Math.sin(angle) * Math.sqrt(t)), (float) Math.sqrt(1 - t));
    }

    static float filterFloor(float[] field, int width, int height, int x, int y) {
        float sum = 0;
        for (int dy = -1; dy <= 1; dy++) {
            int row = Math.clamp(y + dy, 0, height - 1) * width;
            for (int dx = -1; dx <= 1; dx++) {
                float weight = (2 - Math.abs(dx)) * (2 - Math.abs(dy)) / 16f;
                sum += weight * field[row + Math.clamp(x + dx, 0, width - 1)];
            }
        }
        return sum;
    }

    static class Facet {
        final V a, ab, ac, center, min, max;
        final boolean panel;

        Facet(V a, V b, V c, boolean panel) {
            this.a = a;
            this.panel = panel;
            ab = b.minus(a);
            ac = c.minus(a);
            V opposite = panel ? b.add(ac) : a;
            center = panel ? b.add(c).mul(.5f) : a.add(b).add(c).mul(1f / 3);
            min = a.min(b).min(c).min(opposite);
            max = a.max(b).max(c).max(opposite);
        }

        void intersect(Ray ray) {
            V p = ray.dir.cross(ac);
            float det = ab.dot(p);
            if (Math.abs(det) < 1e-9f) return;
            V t = ray.origin.minus(a);
            float u = t.dot(p) / det;
            if (u < 0 || u > 1) return;
            V q = t.cross(ab);
            float v = ray.dir.dot(q) / det;
            if (v < 0 || v > (panel ? 1 : 1 - u)) return;
            float d = ac.dot(q) / det;
            if (d < .0001f || d >= ray.distance) return;
            ray.distance = d;
            ray.nearest = this;
            ray.u = u;
            ray.v = v;
        }

    }

    static class Ray {
        V origin, dir, inverse;
        Facet nearest;
        float distance, u, v;

        void trace(Node tree, V direction) {
            nearest = null;
            distance = Float.MAX_VALUE;
            dir = direction;
            inverse = new V(1 / dir.x, 1 / dir.y, 1 / dir.z);
            tree.trace(this);
        }

    }

    static final class Node {
        final V min, max;
        final Node left, right;
        final Facet[] leaves;
        final int axis;

        Node(Facet[] faces, int first, int end) {
            V low = faces[first].min, high = faces[first].max;
            for (int i = first + 1; i < end; i++) {
                low = low.min(faces[i].min);
                high = high.max(faces[i].max);
            }
            min = low;
            max = high;
            V span = max.minus(min);
            axis = span.x > span.y && span.x > span.z ? 0 : span.y > span.z ? 1 : 2;
            if (end - first <= 6) {
                leaves = Arrays.copyOfRange(faces, first, end);
                left = right = null;
            } else {
                leaves = null;
                Arrays.sort(faces, first, end, Comparator.comparingDouble(f -> f.center.get(axis)));
                int mid = (first + end) >>> 1;
                left = new Node(faces, first, mid);
                right = new Node(faces, mid, end);
            }
        }

        void trace(Ray ray) {
            V a = min.minus(ray.origin).product(ray.inverse);
            V b = max.minus(ray.origin).product(ray.inverse);
            V lo = a.min(b), hi = a.max(b);
            float entry = Math.max(lo.x, Math.max(lo.y, lo.z));
            float exit = Math.min(hi.x, Math.min(hi.y, hi.z));
            if (entry > exit || exit < 0 || entry >= ray.distance) return;
            if (leaves != null) {
                for (Facet f : leaves) f.intersect(ray);
            } else if (ray.dir.get(axis) > 0) {
                left.trace(ray);
                right.trace(ray);
            } else {
                right.trace(ray);
                left.trace(ray);
            }
        }

    }

    static final class V {
        final float x, y, z;

        V(float x, float y, float z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        float get(int i) {
            return i == 0 ? x : i == 1 ? y : z;
        }

        float dot(V v) {
            return x * v.x + y * v.y + z * v.z;
        }

        float length() {
            return (float) Math.sqrt(dot(this));
        }

        V unit() {
            return mul(1 / Math.max(.0000001f, length()));
        }

        V mul(float k) {
            return new V(x * k, y * k, z * k);
        }

        V product(V v) {
            return new V(x * v.x, y * v.y, z * v.z);
        }

        V cross(V v) {
            return new V(y * v.z - z * v.y, z * v.x - x * v.z, x * v.y - y * v.x);
        }

        V add(V v) {
            return new V(x + v.x, y + v.y, z + v.z);
        }

        V minus(V v) {
            return new V(x - v.x, y - v.y, z - v.z);
        }

        V min(V v) {
            return new V(Math.min(x, v.x), Math.min(y, v.y), Math.min(z, v.z));
        }

        V max(V v) {
            return new V(Math.max(x, v.x), Math.max(y, v.y), Math.max(z, v.z));
        }

    }

}
