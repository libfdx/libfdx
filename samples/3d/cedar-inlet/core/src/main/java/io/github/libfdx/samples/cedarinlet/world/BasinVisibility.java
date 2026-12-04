package io.github.libfdx.samples.cedarinlet.world;

import io.github.libfdx.math.BoundingBox;
import java.util.Arrays;

/** Conservative terrain horizon for a camera above the lake. */
public final class BasinVisibility {
    private static final int GROUP = 4, SIDE = (MountainBasin.SAMPLES - 1) / GROUP;
    private static final int AZIMUTHS = 256, RANGES = 18;
    private static final double STEP = GROUP * MountainBasin.SPACING;
    private static final double TO_BIN = AZIMUTHS / (2 * Math.PI);
    private static final double MIRROR_START = 240;
    private final float[] floor = new float[SIDE * SIDE];
    private final double[] ranges = new double[RANGES];
    private final double[] tops = new double[RANGES * AZIMUTHS];
    private final double[] mirrorTops = new double[RANGES * AZIMUTHS];
    public boolean enabled = true;
    private double eyeX = Double.NaN, eyeY, eyeZ;
    private int revision = 1;

    BasinVisibility() {
        Arrays.fill(floor, Float.POSITIVE_INFINITY);
        for (int i = 0; i < RANGES; i++) ranges[i] = 70 * Math.pow(1.42, i);
    }

    void cell(int row, int col, double min) {
        int i = row / GROUP * SIDE + col / GROUP;
        floor[i] = Math.min(floor[i], (float) min);
    }

    public void update(double x, double y, double z) {
        if (Math.abs(x-eyeX) + Math.abs(z-eyeZ) < 5 && Math.abs(y-eyeY) < 1) return;
        revision = revision == Integer.MAX_VALUE ? 1 : revision + 1;
        eyeX = x;
        eyeY = y;
        eyeZ = z;
        Arrays.fill(tops, Double.NEGATIVE_INFINITY);
        Arrays.fill(mirrorTops, Double.NEGATIVE_INFINITY);
        // Each cylinder fits inside a surveyed square. Its roof lies below every terrain
        // triangle, including the refined ridge mesh. Erode it by the camera reuse margin.
        double radius = STEP * .5 - 6;
        for (int i = 0; i < floor.length; i++) {
            if (!Float.isFinite(floor[i]) || floor[i] < 4) continue;
            double east = (i % SIDE + .5 - SIDE * .5) * STEP;
            double south = (i / SIDE + .5 - SIDE * .5) * STEP;
            double dx = east * MountainBasin.COS + south * MountainBasin.SIN - x;
            double dz = -east * MountainBasin.SIN + south * MountainBasin.COS - z;
            double distance = Math.hypot(dx, dz), near = distance - radius, far = distance + radius;
            if (near < 8) continue;
            int range = 0;
            while (range < RANGES && ranges[range] < far) range++;
            if (range == RANGES) continue;
            double centre = Math.atan2(dz, dx)*TO_BIN, span = Math.asin(radius/distance)*TO_BIN;
            int first = (int)Math.ceil(centre-span), last = (int)Math.floor(centre+span)-1;
            double top = (floor[i] - 2 - y) / far;
            double mirrorTop = near >= MIRROR_START ? (floor[i] - 2 + y) / far : Double.NEGATIVE_INFINITY;
            if (top <= 0 && mirrorTop <= 0) continue;
            for (int j = first; j <= last; j++) {
                int bin = range * AZIMUTHS + Math.floorMod(j, AZIMUTHS);
                tops[bin] = Math.max(tops[bin], top);
                mirrorTops[bin] = Math.max(mirrorTops[bin], mirrorTop);
            }
        }
        for (int i = AZIMUTHS; i < tops.length; i++) {
            tops[i] = Math.max(tops[i], tops[i - AZIMUTHS]);
            mirrorTops[i] = Math.max(mirrorTops[i], mirrorTops[i - AZIMUTHS]);
        }
    }

    int revision() {
        return revision;
    }

    boolean hidden(BoundingBox bounds, boolean reflected) {
        if (!enabled) return false;
        var lo = bounds.min();
        var hi = bounds.max();
        double dx = (lo.x()+hi.x())*.5-eyeX, dz = (lo.z()+hi.z())*.5-eyeZ;
        double distance = Math.hypot(dx,dz);
        double radius = .5*Math.hypot(hi.x()-lo.x(),hi.z()-lo.z()) + 6;
        double near = distance-radius;
        if (!(near > ranges[0])) return false;
        int band=0;
        while (band+1<RANGES && ranges[band+1] < near) band++;
        double eye = reflected ? -eyeY : eyeY;
        double low = (lo.y()-1-eye)/(distance+radius);
        if (low<=0) return false;
        // A reflected ray may pass beneath clipped terrain. Only use ridges
        // beyond MIRROR_START when the entire box is already above water there.
        if (reflected && eye - 1 + (MIRROR_START - 6) * low <= 1) return false;
        double high = (hi.y()+1-eye)/near;
        double centre = Math.atan2(dz,dx)*TO_BIN, span = Math.asin(radius/distance)*TO_BIN;
        int last = (int)Math.floor(centre+span);
        for (int i=(int)Math.floor(centre-span); i<=last; i++) {
            int bin = band*AZIMUTHS + Math.floorMod(i, AZIMUTHS);
            if (high >= (reflected ? mirrorTops[bin] : tops[bin])) return false;
        }
        return true;
    }

}
