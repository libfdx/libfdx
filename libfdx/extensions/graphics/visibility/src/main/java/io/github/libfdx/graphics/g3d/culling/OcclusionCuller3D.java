package io.github.libfdx.graphics.g3d.culling;

import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.camera.CameraProjection;
import io.github.libfdx.math.Vector3;
import io.github.libfdx.math.spatial.BoundingBox;
import java.util.ArrayList;

/**
 * Conservative CPU occlusion by static, two-sided opaque quads. Register only surfaces
 * guaranteed to write depth throughout their footprint at the supplied distance.
 * Update after moving the perspective camera. Several panels can hide one bound.
 * Uncertain coverage, including narrow gaps, leaves the bound visible.
 * Single-threaded, application owned, allocation free after setup. No GPU resources.
 */
public final class OcclusionCuller3D {
    // Exhausting this per-query budget keeps the object visible, even for 31 panels.
    private static final int MAX_PIECES = 12;
    private static final int NO_CUT = 6; // More than the five planes of one shadow.
    private final ArrayList<Panel> panels = new ArrayList<>();
    private final FrustumCuller3D frustum = new FrustumCuller3D();
    private final Panel[] selected;
    private final double[] scores;
    private final double[] planes;
    private final double[] rays;
    private int mask;
    private int covered;
    private boolean closed;
    private int pieces;

    /** Limit the cost of a query to the selected number of nearby panels (1 to 31). */
    public OcclusionCuller3D(int budget) {
        if (budget < 1 || budget > 31) throw new IllegalArgumentException("Expected 1 to 31 occluders");
        selected = new Panel[budget];
        scores = new double[budget];
        planes = new double[budget * 20];
        rays = new double[budget * 20];
    }

    /** Copies four vertices in perimeter order. Invalid, nonconvex and warped faces are ignored.
     * Range is measured to the furthest corner and must not exceed the guaranteed opaque LOD.
     * Call update before using the newly registered quad. */
    public boolean addQuad(Vector3 a, Vector3 b, Vector3 c, Vector3 d, double range) {
        if (a == null || b == null || c == null || d == null || !(range > 0)) return false;
        Panel p = new Panel(a, b, c, d, range);
        if (!p.valid()) return false;
        panels.add(p);
        return true;
    }

    /** Disables all tests until the next update. Retains registered surfaces. */
    public void disable() {
        mask = covered = 0;
        closed = false;
    }

    /** Selects the largest projected blockers. Travel bounds the eye displacement in world
     * units while this result can be reused. Use zero for an exact single-frame view.
     * The caller must keep every selected blocker opaque throughout that interval. */
    public void update(Camera camera, double travel) {
        update(camera, travel, Double.POSITIVE_INFINITY);
    }

    /**
     * A finite guard scale restricts queries to the part of each bound inside the
     * perspective view. Use 1 for the current lens and larger scales for overscan.
     * Use only on passes contained by that lens. Infinity tests entire world bounds.
     */
    public void update(Camera camera, double travel, double guardScale) {
        disable();
        if (camera.projection() != CameraProjection.PERSPECTIVE || !(travel >= 0) || !Double.isFinite(travel)
                || !(guardScale >= 1)) return;
        var eye = camera.position();
        var projection = camera.projectionMatrix();
        double w = 1. / projection.get(0, 0), h = 1. / projection.get(1, 1);
        double scale = Double.isFinite(guardScale) ? guardScale : 1;
        double near = camera.near() * Math.sqrt(1 + scale * scale * (w*w + h*h));
        frustum.update(camera);
        int count = 0;
        for (int i = 0; i < panels.size(); i++) {
            Panel p = panels.get(i);
            double x = p.cx - eye.x(), y = p.cy - eye.y(), z = p.cz - eye.z();
            double distance2 = x*x + y*y + z*z;
            double range = p.range - travel;
            if (range <= 0 || distance2 >= range * range) continue;
            double depth = Math.abs(p.nx*x + p.ny*y + p.nz*z);
            // Never use a wall cut by the near plane or too close for a reliable silhouette.
            if (!(depth > near + travel + .02)) continue;
            double score = p.area * depth / (distance2 * Math.sqrt(distance2));
            if (count == selected.length && score <= scores[count - 1] || !frustum.isVisible(p.bounds, null)) continue;
            int j = Math.min(count, selected.length - 1);
            while (j > 0 && scores[j - 1] < score) {
                scores[j] = scores[j - 1];
                selected[j] = selected[j - 1];
                j--;
            }
            selected[j] = p;
            scores[j] = score;
            if (count < selected.length) count++;
        }
        for (int i = 0; i < count; i++) {
            int base = i * 20;
            if (!selected[i].project(planes, base, eye, travel)) continue;
            mask |= 1 << i;
            if (Double.isFinite(guardScale) && projectRays(camera, base, Math.abs(w)*scale, Math.abs(h)*scale))
                covered |= 1 << i;
        }
        // The whole guarded lens is the square [-1,1]² in ray coordinates.
        pieces = MAX_PIECES;
        closed = covered != 0 || Double.isFinite(guardScale) && (mask & (mask - 1)) != 0
                && coversBox(rays, mask, 0, 0, 0, 1, 1, 0, -1);
    }

    private boolean projectRays(Camera camera, int base, double w, double h) {
        var basis = camera.inverseViewMatrix();
        boolean full = true;
        for (int i = base; i < base + 20; i += 4) {
            double x = planes[i], y = planes[i+1], z = planes[i+2];
            double right = x*basis.get(0,0) + y*basis.get(1,0) + z*basis.get(2,0);
            double up = x*basis.get(0,1) + y*basis.get(1,1) + z*basis.get(2,1);
            double back = x*basis.get(0,2) + y*basis.get(1,2) + z*basis.get(2,2);
            rays[i] = w*right;
            rays[i+1] = h*up;
            rays[i+2] = 0;
            rays[i+3] = -back - 1e-5;
            if (!(rays[i+3] > Math.abs(rays[i]) + Math.abs(rays[i+1]))) full = false;
        }
        return full;
    }

    /** True when the selected surfaces block every guarded ray towards the distant sky. */
    public boolean coversView() {
        return closed;
    }

    /** Active blockers for the root of a hierarchy. Valid only until the next update or disable. */
    public int mask() {
        return mask;
    }

    /** Returns -1 if hidden, zero if clear, or a smaller candidate mask for enclosed children.
     * Start with mask(). Never pass a mask from a previous update. */
    public int intersectingOccluders(BoundingBox box, int active) {
        active &= mask;
        if (active == 0 || box == null) return active;
        var lo = box.min();
        var hi = box.max();
        double ex = ((double) hi.x() - lo.x()) * .5;
        double ey = ((double) hi.y() - lo.y()) * .5;
        double ez = ((double) hi.z() - lo.z()) * .5;
        if (ex < 0 || ey < 0 || ez < 0 || !Double.isFinite(ex + ey + ez)) return active;
        return classify(lo.x() + ex, lo.y() + ey, lo.z() + ez, ex, ey, ez, active);
    }

    /** Tests a sphere using its enclosing cube. Invalid or touching spheres stay visible. */
    public boolean hidden(double x, double y, double z, double radius, int active) {
        return radius >= 0 && Double.isFinite(x + y + z + radius)
                && classify(x, y, z, radius, radius, radius, active & mask) < 0;
    }

    private int classify(double x, double y, double z, double ex, double ey, double ez, int active) {
        int remaining = 0, cut = 0, best = NO_CUT;
        next: for (int bits = active; bits != 0; bits &= bits - 1) {
            int base = Integer.numberOfTrailingZeros(bits) * 20;
            int edges = 0;
            // For a full-screen blocker only its depth plane can still split the visible bound.
            int limit = base + ((covered & (bits & -bits)) != 0 ? 4 : 20);
            for (int i = base; i < limit; i += 4) {
                double a = planes[i], b = planes[i + 1], c = planes[i + 2];
                double dist = a*x + b*y + c*z + planes[i + 3];
                double extent = Math.abs(a)*ex + Math.abs(b)*ey + Math.abs(c)*ez;
                if (dist < -extent) continue next;
                if (!(dist > extent)) edges = dist > 0 ? edges + 1 : NO_CUT;
            }
            if (edges == 0) return -1;
            // One of the partial shadows must contain the centre. Reuse the
            // cheapest such cut instead of classifying the root box again.
            if (edges < best) {
                best = edges;
                cut = bits & -bits;
            }
            remaining |= bits & -bits;
        }
        if (cut == 0 || remaining == cut) return remaining;
        pieces = MAX_PIECES;
        return remainders(planes, remaining, cut, x, y, z, ex, ey, ez, -1) ? -1 : remaining;
    }

    // A point outside a convex shadow must fail at least one of its five planes.
    // Bound each such remainder separately and prove it covered by other panels.
    // The boxes may overlap. No area, sample count or corner votes can close a gap.
    private boolean coversBox(double[] p, int bits, double x, double y, double z,
                              double ex, double ey, double ez, int outside) {
        if (--pieces <= 0) return false;
        // Prefer a panel covering this entire piece. If the box centre lies outside
        // the previous cut, failing to find a blocker here is conservative.
        int cut = 0, best = NO_CUT;
        next: for (int candidates = bits; candidates != 0; candidates &= candidates - 1) {
            int base = Integer.numberOfTrailingZeros(candidates) * 20;
            int edges = 0;
            for (int i = base; i < base + 20; i += 4) {
                double a = p[i], b = p[i+1], c = p[i+2];
                double d = a*x + b*y + c*z + p[i+3];
                if (!(d > 0)) continue next;
                if (!(d > Math.abs(a)*ex + Math.abs(b)*ey + Math.abs(c)*ez)
                        && !overlap(p, i, outside, x, y, z, ex, ey, ez)) edges++;
            }
            if (edges == 0) return true;
            if (edges < best) {
                cut = candidates & -candidates;
                best = edges;
            }
        }
        return cut != 0 && bits != cut && remainders(p, bits, cut, x, y, z, ex, ey, ez, outside);
    }

    private boolean remainders(double[] p, int bits, int cut, double x, double y, double z,
                               double ex, double ey, double ez, int outside) {
        int base = Integer.numberOfTrailingZeros(cut) * 20;
        for (int i = base; i < base + 20; i += 4) {
            double a = p[i], b = p[i+1], c = p[i+2];
            double ax = Math.abs(a), ay = Math.abs(b), az = Math.abs(c);
            double slack = ax*ex + ay*ey + az*ez - (a*x + b*y + c*z + p[i+3]);
            if (slack < 0 || overlap(p, i, outside, x, y, z, ex, ey, ez)) continue;
            // From the minimum corner moving along any one axis can spend at
            // most 'slack' before entering the plane. Round the remainder out.
            slack += 1e-8;
            double dx = 2*ax*ex > slack ? ex - .5*slack/ax : 0;
            double dy = 2*ay*ey > slack ? ey - .5*slack/ay : 0;
            double dz = 2*az*ez > slack ? ez - .5*slack/az : 0;
            if (!coversBox(p, bits ^ cut, x - Math.copySign(dx,a), y - Math.copySign(dy,b),
                    z - Math.copySign(dz,c), ex - dx, ey - dy, ez - dz, i)) return false;
        }
        return true;
    }

    // The remainder box includes corners beyond the previous cut. A positive
    // combination of the two planes everywhere on this box proves there is no
    // point outside both. Try the weights cancelling each opposing component.
    private static boolean overlap(double[] p, int i, int j, double x, double y, double z,
                                   double ex, double ey, double ez) {
        if (j < 0) return false;
        for (int k = 0; k < 3; k++) {
            if (!(p[i+k]*p[j+k] < 0)) continue;
            double t = -p[i+k]/p[j+k];
            double a = p[i] + t*p[j], b = p[i+1] + t*p[j+1], c = p[i+2] + t*p[j+2];
            double d = a*x + b*y + c*z + p[i+3] + t*p[j+3];
            if (d > Math.abs(a)*ex + Math.abs(b)*ey + Math.abs(c)*ez + (1+t)*1e-8) return true;
        }
        return false;
    }

    private static final class Panel {
        final double[] v;
        final BoundingBox bounds;
        final double nx, ny, nz, cx, cy, cz, area, range;

        Panel(Vector3 a, Vector3 b, Vector3 c, Vector3 d, double range) {
            v = new double[]{a.x(),a.y(),a.z(), b.x(),b.y(),b.z(), c.x(),c.y(),c.z(), d.x(),d.y(),d.z()};
            cx = (v[0]+v[3]+v[6]+v[9])*.25;
            cy = (v[1]+v[4]+v[7]+v[10])*.25;
            cz = (v[2]+v[5]+v[8]+v[11])*.25;
            double x = v[6]-v[0], y = v[7]-v[1], z = v[8]-v[2];
            double u = v[9]-v[3], t = v[10]-v[4], w = v[11]-v[5];
            double mx = y*w-z*t, my = z*u-x*w, mz = x*t-y*u;
            double length = Math.sqrt(mx*mx+my*my+mz*mz);
            area = length * .5;
            nx = mx/length;
            ny = my/length;
            nz = mz/length;
            double r2 = 0;
            var lo = Vector3.of(a.x(), a.y(), a.z());
            var hi = Vector3.of(a.x(), a.y(), a.z());
            for (int i = 0; i < 12; i += 3) {
                float px = (float)v[i], py = (float)v[i+1], pz = (float)v[i+2];
                lo.set(Math.min(lo.x(),px), Math.min(lo.y(),py), Math.min(lo.z(),pz));
                hi.set(Math.max(hi.x(),px), Math.max(hi.y(),py), Math.max(hi.z(),pz));
                r2 = Math.max(r2, (px-cx)*(px-cx)+(py-cy)*(py-cy)+(pz-cz)*(pz-cz));
            }
            bounds = BoundingBox.of(lo, hi);
            this.range = range - Math.sqrt(r2);
        }

        boolean valid() {
            if (!(area > 1e-8 && range > 0)) return false;
            for (int i = 0; i < 12; i += 3) {
                int j = (i + 3) % 12, k = (i + 6) % 12;
                double x = v[j]-v[i], y = v[j+1]-v[i+1], z = v[j+2]-v[i+2];
                double u = v[k]-v[j], t = v[k+1]-v[j+1], w = v[k+2]-v[j+2];
                if (!(nx*(y*w-z*t) + ny*(z*u-x*w) + nz*(x*t-y*u) > 1e-8)) return false;
                if (Math.abs(nx*x + ny*y + nz*z) > 1e-5) return false;
            }
            return true;
        }

        boolean project(double[] out, int at, Vector3 eye, double travel) {
            double x = cx-eye.x(), y = cy-eye.y(), z = cz-eye.z();
            double depth = nx*x + ny*y + nz*z;
            double direction = Math.copySign(1, depth);
            double a = nx*direction, b = ny*direction, c = nz*direction;
            // Require the entire object behind the face. Sides converge inward to cover
            // any eye in the reuse sphere. At depth D behind the face the worst shift
            // along a side normal is travel * D / (abs(depth) - travel).
            double guard = .002 + Math.abs(depth) * 1e-5;
            double slope = (travel + guard) / (Math.abs(depth) - travel);
            plane(out, at, a, b, c, -guard);
            for (int i = 0; i < 12; i += 3) {
                int j = (i + 3) % 12;
                double u = v[i]-eye.x(), t = v[i+1]-eye.y(), w = v[i+2]-eye.z();
                double dx = v[j]-v[i], dy = v[j+1]-v[i+1], dz = v[j+2]-v[i+2];
                double p = t*dz-w*dy, q = w*dx-u*dz, r = u*dy-t*dx;
                double length = Math.sqrt(p*p+q*q+r*r);
                if (!(length > 1e-9)) return false;
                double sign = Math.copySign(1/length, p*x + q*y + r*z);
                double offset = sign*(p*x + q*y + r*z) - guard;
                if (!(offset > 0)) return false;
                plane(out, at+4+i/3*4, p*sign-slope*a, q*sign-slope*b, r*sign-slope*c, offset);
            }
            return true;
        }

        private void plane(double[] out, int i, double x, double y, double z, double offset) {
            out[i] = x;
            out[i+1] = y;
            out[i+2] = z;
            out[i+3] = offset - (x*cx + y*cy + z*cz);
        }

    }

}
