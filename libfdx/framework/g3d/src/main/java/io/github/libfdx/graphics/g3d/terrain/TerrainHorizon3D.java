package io.github.libfdx.graphics.g3d.terrain;

import io.github.libfdx.math.BoundingBox;
import java.util.Arrays;

/**
 * Conservative CPU occlusion for solid Y-up landscapes. Begin with the eye, supply guaranteed
 * solid cylinders from the terrain, then finish and test world bounds. A column must be fully
 * covered down to the eye or the clip plane. Do not supply tiles with holes, uncertain elevations
 * or missing geometry. Only upward sightlines are rejected. Turning in place needs no rebuild.
 *
 * <p>The optional second eye shares XZ and has an independent height and horizontal lower clip
 * plane (for example, a water reflection). For unrelated cameras use separate horizons. Single
 * thread, allocation-free after construction. No terrain, bounds or camera objects are retained.</p>
 */
public final class TerrainHorizon3D {
    private final int bins;
    private final double toBin, marginXZ, marginY, minimumDistance;
    private final double[] ranges, tops, secondary;
    private double x, y, z, secondY, clipHeight, clipStart;
    private boolean paired, building, ready;
    private int revision = 1;

    /**
     * Ranges are increasing positive horizontal distances in world units. A column is used only
     * beyond the first band containing its far edge. Margins bound allowed eye drift between
     * rebuilds and also protect against roundoff. Skip columns closer than minimumDistance.
     */
    public TerrainHorizon3D(int azimuthBins, double[] ranges, double marginXZ, double marginY, double minimumDistance) {
        if (azimuthBins < 4 || ranges.length == 0 || azimuthBins > Integer.MAX_VALUE / ranges.length
                || marginXZ < 0 || marginY < 0 || minimumDistance < 0
                || !Double.isFinite(marginXZ + marginY + minimumDistance)) {
            throw new IllegalArgumentException("Invalid terrain horizon size or margins");
        }
        this.ranges = ranges.clone();
        double previous = 0;
        for (double distance : this.ranges) {
            if (!(distance > previous) || !Double.isFinite(distance)) {
                throw new IllegalArgumentException("Expected increasing, positive distances");
            }
            previous = distance;
        }
        this.marginXZ = marginXZ;
        this.marginY = marginY;
        this.minimumDistance = minimumDistance;
        bins = azimuthBins;
        toBin = bins / (2 * Math.PI);
        tops = new double[bins * ranges.length];
        secondary = new double[tops.length];
    }

    /** Start a new horizon. Until finish, queries return visible. */
    public void begin(double x, double y, double z) {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
            throw new IllegalArgumentException("Expected a finite eye");
        }
        this.x = x;
        this.y = y;
        this.z = z;
        paired = false;
        building = true;
        ready = false;
        Arrays.fill(tops, Double.NEGATIVE_INFINITY);
        advanceRevision();
    }

    /**
     * Also build a second horizon. Its columns must start at least clipStart from the eye.
     * Only reject a target if the entire ray bundle is above clipHeight by that distance.
     */
    public void begin(double x, double y, double z, double secondY, double clipHeight, double clipStart) {
        if (!Double.isFinite(secondY) || !Double.isFinite(clipHeight)
                || !Double.isFinite(clipStart) || clipStart < marginXZ) {
            throw new IllegalArgumentException("Invalid clipped eye or range");
        }
        begin(x, y, z);
        paired = true;
        this.secondY = secondY;
        this.clipHeight = clipHeight;
        this.clipStart = clipStart;
        Arrays.fill(secondary, Double.NEGATIVE_INFINITY);
    }

    /** Cover only complete angular bins inside the footprint, eroded by the horizontal margin. */
    public void add(double centerX, double centerZ, double radius, double minimumHeight) {
        if (!building) throw new IllegalStateException("Call begin before supplying terrain");
        radius -= marginXZ;
        if (!(radius > 0) || !Double.isFinite(radius) || !Double.isFinite(minimumHeight)) return;
        double dx = centerX - x, dz = centerZ - z;
        double distance = Math.hypot(dx, dz), near = distance - radius, far = distance + radius;
        if (!(near > 0) || near < minimumDistance || far > ranges[ranges.length - 1]) return;
        double roof = minimumHeight - marginY;
        double top = (roof - y) / far;
        double second = paired && near >= clipStart && roof > clipHeight
                ? (roof - secondY) / far : Double.NEGATIVE_INFINITY;
        if (top <= 0 && second <= 0) return;
        int range = 0;
        while (ranges[range] < far) range++;
        double center = Math.atan2(dz, dx) * toBin, span = Math.asin(radius / distance) * toBin;
        int first = (int) Math.ceil(center - span), end = (int) Math.floor(center + span);
        for (int i = first; i < end; i++) {
            int bin = range * bins + Math.floorMod(i, bins);
            tops[bin] = Math.max(tops[bin], top);
            if (paired) secondary[bin] = Math.max(secondary[bin], second);
        }
    }

    /** Publish the completed horizon for any number of queries. */
    public void finish() {
        if (!building) throw new IllegalStateException("Call begin before finish");
        for (int i = bins; i < tops.length; i++) {
            tops[i] = Math.max(tops[i], tops[i - bins]);
            if (paired) secondary[i] = Math.max(secondary[i], secondary[i - bins]);
        }
        building = false;
        ready = true;
        advanceRevision();
    }

    /** Discard on terrain changes. A fresh begin also discards the previous result. */
    public void invalidate() {
        ready = building = false;
        advanceRevision();
    }

    private void advanceRevision() {
        revision = revision == Integer.MAX_VALUE ? 1 : revision + 1;
    }

    /** Positive generation for a caller's optional visibility cache. Compare for equality only. */
    public int revision() {
        return revision;
    }

    /** Check both eyes against the drift margins. Terrain and clip parameters must be unchanged. */
    public boolean covers(double x, double y, double z, double secondY) {
        return ready && Math.hypot(x - this.x, z - this.z) <= marginXZ && Math.abs(y - this.y) <= marginY
                && (!paired || Math.abs(secondY - this.secondY) <= marginY);
    }

    /** Whether the complete bounds are occluded. Unknown, nearby or partially covered boxes stay visible. */
    public boolean hidden(BoundingBox bounds, boolean second) {
        if (!ready || second && !paired) return false;
        var lo = bounds.min();
        var hi = bounds.max();
        if (!(lo.x() <= hi.x() && lo.y() <= hi.y() && lo.z() <= hi.z())) return false;
        double dx = (lo.x() + hi.x()) * .5 - x, dz = (lo.z() + hi.z()) * .5 - z;
        double distance = Math.hypot(dx, dz);
        double radius = .5 * Math.hypot(hi.x() - lo.x(), hi.z() - lo.z()) + marginXZ;
        double near = distance - radius;
        if (!(near > ranges[0]) || !Double.isFinite(distance + radius)) return false;
        int band = 0;
        while (band + 1 < ranges.length && ranges[band + 1] < near) band++;
        double eye = second ? secondY : y;
        double low = (lo.y() - marginY - eye) / (distance + radius);
        if (!(low > 0)) return false;
        if (second && eye - marginY + (clipStart - marginXZ) * low <= clipHeight) return false;
        double high = (hi.y() + marginY - eye) / near;
        double center = Math.atan2(dz, dx) * toBin, span = Math.asin(radius / distance) * toBin;
        int last = (int) Math.floor(center + span);
        double[] horizon = second ? secondary : tops;
        for (int i = (int) Math.floor(center - span); i <= last; i++) {
            int bin = band * bins + Math.floorMod(i, bins);
            if (high >= horizon[bin]) return false;
        }
        return true;
    }

}
