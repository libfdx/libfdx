package io.github.libfdx.graphics.g3d.terrain;

import io.github.libfdx.math.spatial.BoundingBox;
import java.util.Arrays;

/**
 * Conservative CPU occlusion for solid Y-up landscapes. Begin with the eye, supply guaranteed
 * solid cylinders from the terrain, then finish and test world bounds. A column must be fully
 * covered down to the eye or the clip plane. Do not supply tiles with holes, uncertain elevations
 * or missing geometry. By default only upward sightlines are rejected. A continuous height
 * field can also occlude downhill targets. Turning in place needs no rebuild.
 *
 * <p>The optional second eye shares XZ and has an independent height and horizontal lower clip
 * plane (for example, a water reflection). For unrelated cameras use separate horizons. Single
 * thread, allocation-free after construction. No terrain, bounds or camera objects are retained.</p>
 */
public final class TerrainHorizon3D {
    /** Conservative height of a solid landscape, evaluated synchronously during a build. */
    @FunctionalInterface
    public interface HeightField {
        /**
         * Lower bound on the surface over the entire horizontal disk, including every rendered
         * detail level. Return a non-finite value for holes, uncovered edges or unknown terrain.
         */
        double minimumHeight(double x, double z, double radius);

    }

    private final int bins;
    private final double toBin, marginXZ, marginY, minimumDistance;
    private final double[] ranges, tops, secondary;
    private double x, y, z, secondY, clipHeight, clipStart, solidBase, nearestBand;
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
        solidBase = nearestBand = Double.POSITIVE_INFINITY;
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
        // A descending ray may only graze the cylinder. The far rim would
        // overestimate its angular height, hiding targets visible over that edge.
        double top = (roof - y) / (roof < y ? near : far);
        double second = paired && near >= clipStart && roof > clipHeight
                ? (roof - secondY) / far : Double.NEGATIVE_INFINITY;
        int range = 0;
        while (ranges[range] < far) range++;
        nearestBand = Math.min(nearestBand, ranges[range]);
        double center = Math.atan2(dz, dx) * toBin, span = Math.asin(radius / distance) * toBin;
        int first = (int) Math.ceil(center - span), end = (int) Math.floor(center + span);
        for (int i = first; i < end; i++) {
            int bin = range * bins + Math.floorMod(i, bins);
            tops[bin] = Math.max(tops[bin], top);
            if (paired) secondary[bin] = Math.max(secondary[bin], second);
        }
    }

    /**
     * Supplement any supplied columns with a continuous height field and publish. The field
     * and every supplied column must be solid down to solidBase. This permits downward rays
     * from the primary eye as long as they stay above that base up to the blocker. The clipped
     * eye still requires rising rays. The field is sampled once per bin and range, never retained.
     */
    public void finish(HeightField field, double solidBase) {
        if (!building) throw new IllegalStateException("Call begin before finish");
        if (!Double.isFinite(solidBase)) throw new IllegalArgumentException("Expected a finite solid base");
        this.solidBase = solidBase;
        // At a fixed distance the chord from the bin centre to either extreme bounds
        // every direction in that bin. Include the entire eye translation allowance.
        double chord = 2 * Math.sin(Math.PI * .5 / bins);
        for (int bin = 0; bin < bins; bin++) {
            double angle = (bin + .5) / toBin;
            double dx = Math.cos(angle), dz = Math.sin(angle);
            for (int band = 0; band < ranges.length; band++) {
                double d = ranges[band];
                if (d < minimumDistance) continue;
                double height = field.minimumHeight(x + dx * d, z + dz * d, marginXZ + d * chord);
                if (!Double.isFinite(height) || height < solidBase) continue;
                if (d < nearestBand) nearestBand = d;
                double roof = height - marginY;
                int i = band * bins + bin;
                tops[i] = Math.max(tops[i], (roof - y) / d);
                if (paired && d >= clipStart && roof > clipHeight)
                    secondary[i] = Math.max(secondary[i], (roof - secondY) / d);
            }
        }
        finish();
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
        return bounds != null && bounds.max().y() < occlusionHeight(bounds, second, bounds.max().y());
    }

    /**
     * World Y below which geometry inside the supplied bounds is fully hidden. A child can be
     * skipped only when its highest point is strictly below the result. Returns negative infinity
     * when no common height is guaranteed. Valid only for this horizon and the specified eye.
     */
    public double occlusionHeight(BoundingBox bounds, boolean second) {
        return bounds == null ? Double.NEGATIVE_INFINITY : occlusionHeight(bounds, second, bounds.min().y());
    }

    private double occlusionHeight(BoundingBox bounds, boolean second, double minimumUsefulHeight) {
        if (!ready || second && !paired) return Double.NEGATIVE_INFINITY;
        var lo = bounds.min();
        var hi = bounds.max();
        if (!(lo.x() <= hi.x() && lo.y() <= hi.y() && lo.z() <= hi.z())
                || !Float.isFinite(lo.y()) || !Float.isFinite(hi.y())) return Double.NEGATIVE_INFINITY;
        // Enlarge the footprint by the full allowed eye travel. A circumscribed sphere can
        // include the viewer even when a long, narrow patch lies entirely beyond the ridge.
        double x0 = lo.x() - x - marginXZ, x1 = hi.x() - x + marginXZ;
        double z0 = lo.z() - z - marginXZ, z1 = hi.z() - z + marginXZ;
        double dx = Math.max(0, Math.max(x0, -x1)), dz = Math.max(0, Math.max(z0, -z1));
        double squared = dx * dx + dz * dz;
        if (!(squared > nearestBand * nearestBand)) return Double.NEGATIVE_INFINITY;
        double near = Math.sqrt(squared);
        double far = Math.sqrt(Math.max(x0 * x0, x1 * x1) + Math.max(z0 * z0, z1 * z1));
        if (!Double.isFinite(far)) return Double.NEGATIVE_INFINITY;
        int band = 0;
        while (band + 1 < ranges.length && ranges[band + 1] < near) band++;
        double eye = second ? secondY : y;
        double low = (lo.y() - marginY - eye) / far;
        if (second) {
            double lowerLimit = Double.isFinite(solidBase) ? Math.max(clipHeight, solidBase) : clipHeight;
            if (!(low > 0) || eye - marginY + (clipStart - marginXZ) * low <= lowerLimit) return Double.NEGATIVE_INFINITY;
        } else if (Double.isFinite(solidBase) && eye - marginY < solidBase) {
            // Even rising rays might pass underneath the surveyed volume.
            return Double.NEGATIVE_INFINITY;
        } else if (!(low > 0)) {
            // The blocker lies no farther away than ranges[band]. Interpolate along the
            // lowest possible descending segment, including targets straddling the base.
            double bottom = eye - marginY;
            if (bottom < solidBase || bottom + Math.min(0, lo.y() - bottom) * ranges[band] / near < solidBase)
                return Double.NEGATIVE_INFINITY;
        }
        double rise = minimumUsefulHeight + marginY - eye;
        double required = rise / (rise < 0 ? far : near);
        // The two tangent corners bound every ray. When the box straddles the X axis
        // both corners lie on the nearer edge. Unwrap the interval across negative X.
        double startX = z0 >= 0 ? x1 : z1 <= 0 ? x0 : x0 > 0 ? x0 : x1;
        double endX = z0 >= 0 ? x0 : z1 <= 0 ? x1 : startX;
        double start = Math.atan2(startX >= 0 ? z0 : z1, startX);
        double end = Math.atan2(endX >= 0 ? z1 : z0, endX);
        if (end < start) end += 2 * Math.PI;
        int first = (int) Math.floor(start * toBin), last = (int) Math.floor(end * toBin);
        double[] horizon = second ? secondary : tops;
        int base = band * bins, bin = Math.floorMod(first, bins);
        double slope = Double.POSITIVE_INFINITY;
        for (int i = first; i <= last; i++) {
            slope = Math.min(slope, horizon[base + bin]);
            if (required >= slope) return Double.NEGATIVE_INFINITY;
            if (++bin == bins) bin = 0;
        }
        // Each direction can have a different blocker. Use the lowest silhouette over
        // the entire box and the nearer (rising) or farther (falling) end of its footprint.
        return eye - marginY + slope * (slope < 0 ? far : near);
    }

}
