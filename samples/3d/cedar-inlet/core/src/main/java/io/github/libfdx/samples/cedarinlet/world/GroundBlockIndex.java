package io.github.libfdx.samples.cedarinlet.world;

import io.github.libfdx.graphics.g3d.FrustumCuller3D;
import io.github.libfdx.math.BoundingBox;
import io.github.libfdx.math.Vector3;

import java.util.ArrayList;
import java.util.Arrays;

/** Conservative groups of eight by eight catalogue blocks. Ranges retain the original instance order. */
final class GroundBlockIndex {
    private static final int SIDE = 8;
    private final int limit, width;
    private final Sector[] grid;
    private final ArrayList<Sector> sectors = new ArrayList<>();
    private final ArrayList<Span> spans = new ArrayList<>();
    private int blocks;
    int[] ranges = new int[0];
    private int[] horizon = new int[0];

    private static final class Sector {
        final BoundingBox bounds = BoundingBox.of(Vector3.of(Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE),
                Vector3.of(-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE));
        double scale, padding;
        boolean visible;
    }

    private record Span(int first, Sector sector) {}

    GroundBlockIndex(int limit) {
        this.limit = limit;
        width = (2 * limit + SIDE - 1) / SIDE;
        grid = new Sector[width * width];
    }

    void add(int x, int z, BoundingBox bounds, double scale, double padding) {
        int cell = ((z + limit) / SIDE) * width + (x + limit) / SIDE;
        Sector sector = grid[cell];
        if (sector == null) {
            grid[cell] = sector = new Sector();
            sectors.add(sector);
        }
        var lo = sector.bounds.min();
        var hi = sector.bounds.max();
        var a = bounds.min();
        var b = bounds.max();
        lo.set(Math.min(a.x(), lo.x()), Math.min(a.y(), lo.y()), Math.min(a.z(), lo.z()));
        hi.set(Math.max(b.x(), hi.x()), Math.max(b.y(), hi.y()), Math.max(b.z(), hi.z()));
        sector.scale = Math.max(sector.scale, scale);
        sector.padding = Math.max(sector.padding, padding);
        if (spans.isEmpty() || spans.get(spans.size() - 1).sector != sector) spans.add(new Span(blocks, sector));
        blocks++;
    }

    /** Returns the number of start/end entries in ranges. The next view may reuse this storage. */
    int select(FrustumCuller3D frustum, double x, double y, double z, double reach) {
        if (ranges.length < 2 * spans.size()) ranges = new int[2 * spans.size()];
        if (horizon.length < 2 * blocks) horizon = Arrays.copyOf(horizon, 2 * blocks);
        for (int i = 0; i < sectors.size(); i++) {
            var sector = sectors.get(i);
            var lo = sector.bounds.min();
            var hi = sector.bounds.max();
            double dx = Math.max(0, Math.max(lo.x() - x, x - hi.x()));
            double dy = Math.max(0, Math.max(lo.y() - y, y - hi.y()));
            double dz = Math.max(0, Math.max(lo.z() - z, z - hi.z()));
            double far = reach * sector.scale + sector.padding;
            sector.visible = dx*dx + dy*dy + dz*dz <= far*far && frustum.isVisible(sector.bounds, null);
        }
        int count = 0;
        for (int i = 0; i < spans.size(); i++) {
            var span = spans.get(i);
            if (!span.sector.visible) continue;
            int end = i + 1 < spans.size() ? spans.get(i + 1).first : blocks;
            if (count > 0 && ranges[count - 1] == span.first) ranges[count - 1] = end;
            else {
                ranges[count++] = span.first;
                ranges[count++] = end;
            }
        }
        return count;
    }

    boolean hidden(BasinVisibility basin, BoundingBox bounds, int block, boolean reflected) {
        // The terrain horizon depends on the eye position. A camera turn only changes the frustum.
        int revision = basin.revision();
        int slot = block * 2 + (reflected ? 1 : 0);
        int previous = horizon[slot];
        if (Math.abs(previous) != revision) {
            previous = basin.hidden(bounds, reflected) ? -revision : revision;
            horizon[slot] = previous;
        }
        return previous < 0;
    }

}
