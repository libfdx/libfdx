package io.github.libfdx.graphics.g3d.culling;

import io.github.libfdx.math.Vector3;
import io.github.libfdx.math.spatial.BoundingBox;
import java.util.ArrayList;
import java.util.Arrays;

/**
 * Conservative broad phase over an append-only list of blocks or draw items.
 * Caller-defined group IDs can represent spatial cells, sections of a building
 * or clusters of related instances. Every member of a visible group is a candidate.
 * The result retains the original submission order even when groups interleave.
 * Appends copy bounds and must not overlap reads. Use separate selections per view.
 */
public final class InstanceRangeIndex {
    private final Group[] byId;
    private final ArrayList<Group> groups = new ArrayList<>();
    private final ArrayList<Span> spans = new ArrayList<>();
    private int count;

    private static final class Group {
        final BoundingBox bounds = BoundingBox.of(Vector3.of(Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE),
                Vector3.of(-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE));
        final int index;
        double scale, padding;

        Group(int index) {
            this.index = index;
        }

    }

    private record Span(int first, Group group) {}

    /** One worker's reusable scratch space and results. Grows only when the source index grows. */
    public static final class Selection {
        private int[] ranges = new int[0];
        private boolean[] visible = new boolean[0];
        private int size;

        public int rangeCount() {
            return size / 2;
        }

        /** Borrowed read-only start/end pairs, valid until the next selection. End indices are exclusive. */
        public int[] ranges() {
            return ranges;
        }

        /** Reserve for the current index before entering a render loop. */
        public void reserve(InstanceRangeIndex index) {
            if (ranges.length < 2 * index.spans.size()) ranges = Arrays.copyOf(ranges, 2 * index.spans.size());
            if (visible.length < index.groups.size()) visible = new boolean[index.groups.size()];
        }

    }

    /** Group IDs are in [0, groupCount). Empty groups are never visited. */
    public InstanceRangeIndex(int groupCount) {
        if (groupCount < 0) throw new IllegalArgumentException("Negative group capacity");
        byId = new Group[groupCount];
    }

    /** Number of appended items. */
    public int size() {
        return count;
    }

    /**
     * Append an item with finite world bounds and a non-negative visibility distance of
     * reach * scale + padding. The group keeps the union box and the largest values of
     * both factors. Returns the item's stable index.
     */
    public int add(int groupId, BoundingBox bounds, double scale, double padding) {
        var a = bounds.min();
        var b = bounds.max();
        if (!Float.isFinite(a.x()) || !Float.isFinite(a.y()) || !Float.isFinite(a.z())
                || !Float.isFinite(b.x()) || !Float.isFinite(b.y()) || !Float.isFinite(b.z())
                || a.x() > b.x() || a.y() > b.y() || a.z() > b.z()
                || !Double.isFinite(scale) || !Double.isFinite(padding) || scale < 0 || padding < 0)
            throw new IllegalArgumentException("Invalid bounds or distance factors");
        Group group = byId[groupId];
        if (group == null) {
            byId[groupId] = group = new Group(groups.size());
            groups.add(group);
        }
        var lo = group.bounds.min();
        var hi = group.bounds.max();
        lo.set(Math.min(a.x(), lo.x()), Math.min(a.y(), lo.y()), Math.min(a.z(), lo.z()));
        hi.set(Math.max(b.x(), hi.x()), Math.max(b.y(), hi.y()), Math.max(b.z(), hi.z()));
        group.scale = Math.max(group.scale, scale);
        group.padding = Math.max(group.padding, padding);
        if (spans.isEmpty() || spans.get(spans.size() - 1).group != group) spans.add(new Span(count, group));
        return count++;
    }

    /**
     * Write merged ranges for the eye and updated frustum. Positive infinity disables
     * distance culling. The frustum is borrowed for this call and may be null for a
     * distance-only query.
     */
    public void select(Selection result, FrustumCuller3D frustum, double x, double y, double z, double reach) {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z) || !(reach >= 0))
            throw new IllegalArgumentException("Invalid eye or visibility distance");
        result.reserve(this);
        for (int i = 0; i < groups.size(); i++) {
            var group = groups.get(i);
            var lo = group.bounds.min();
            var hi = group.bounds.max();
            double dx = Math.max(0, Math.max(lo.x() - x, x - hi.x()));
            double dy = Math.max(0, Math.max(lo.y() - y, y - hi.y()));
            double dz = Math.max(0, Math.max(lo.z() - z, z - hi.z()));
            double far = reach * group.scale + group.padding;
            result.visible[i] = (reach == Double.POSITIVE_INFINITY || dx * dx + dy * dy + dz * dz <= far * far)
                    && (frustum == null || frustum.isVisible(group.bounds, null));
        }
        int[] ranges = result.ranges;
        int size = 0;
        for (int i = 0; i < spans.size(); i++) {
            var span = spans.get(i);
            if (!result.visible[span.group.index]) continue;
            int end = i + 1 < spans.size() ? spans.get(i + 1).first : count;
            if (size > 0 && ranges[size - 1] == span.first) ranges[size - 1] = end;
            else {
                ranges[size++] = span.first;
                ranges[size++] = end;
            }
        }
        result.size = size;
    }

}
