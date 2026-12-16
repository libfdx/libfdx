package io.github.libfdx.samples.cedarinlet.world;

import java.nio.ByteBuffer;

import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.Point;

/** Sparse corrections to the seeded forest where a trunk or branch would intersect its surroundings. */
final class FirLayout {
    static final String FILE = "forest/growth.bin";
    static final int MAGIC = 0x46495231, STRIPS = 4096;
    static final int HEADER = 4 * (STRIPS + 2), ENTRY = 6;
    // Four crown shapes and the two signs of yaw. Larger codes point to
    // a replacement root position and its own orientation after the index.
    static final int MOVED = 16, RECORD = 16;
    private final ByteBuffer data;
    private final int sites;

    FirLayout(byte[] bytes) {
        data = ByteBuffer.wrap(bytes);
        if (bytes.length < HEADER || data.getInt(0) != MAGIC || data.getInt(4) != 0)
            throw new IllegalArgumentException("Invalid fir layout");
        int entries = 0;
        for (int i = 0; i < STRIPS; i++) {
            int end = data.getInt(4 * (i + 2));
            if (end < entries || end > (bytes.length - HEADER) / ENTRY)
                throw new IllegalArgumentException("Invalid fir strip");
            entries = end;
        }
        sites = HEADER + entries * ENTRY;
        if ((bytes.length - sites) % RECORD != 0) throw new IllegalArgumentException("Incomplete fir sites");
    }

    // 1/64 m addresses in 16 m strips. A change on one bank cannot
    // shift all subsequent sites as it would with planting-order indices.
    static int strip(Point p) {
        return (Math.round(p.x() * 64) >> 10) + STRIPS / 2;
    }

    static int key(Point p) {
        return (Math.round(p.x() * 64) & 1023) << 22 | (Math.round(p.z() * 64) & 0x3fffff);
    }

    int lookup(Point p) {
        int strip = strip(p);
        if (strip < 0 || strip >= STRIPS || Math.abs(p.z()) >= 32768) return -1;
        int low = data.getInt((strip + 1) * 4), high = data.getInt((strip + 2) * 4), key = key(p);
        while (low < high) {
            int mid = (low + high) >>> 1;
            int index = HEADER + mid * ENTRY;
            int order = Integer.compareUnsigned(data.getInt(index), key);
            if (order == 0) return data.getShort(index + 4) & 0xffff;
            if (order < 0) low = mid + 1;
            else high = mid;
        }
        return -1;
    }

    Point root(int code) {
        int i = sites + RECORD * (code - MOVED);
        return new Point(data.getFloat(i), data.getFloat(i + 4), data.getFloat(i + 8));
    }

    int choice(int code) {
        return code < MOVED ? code : data.getInt(sites + RECORD * (code - MOVED) + 12);
    }

}
