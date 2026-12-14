package io.github.libfdx.samples.cedarinlet.world;

import io.github.libfdx.math.BoundingBox;
import io.github.libfdx.math.Vector3;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;

/** Planted grass stands in spatial blocks, sharing exact positions between the blade models. */
final class MeadowPatches {
    static final int SIDE = 16, STEP = 6, METRES = SIDE * STEP, MASK_BYTES = SIDE * SIDE / 4, MAGIC = 0x4d475234;
    private static final int MASK_ONLY = 0x4d475233;
    static final int MIN_LOCAL_X = -2, MAX_LOCAL_X = 4, MIN_LOCAL_Z = -4, MAX_LOCAL_Z = 1;
    static final class Block {
        final int x, z, count, mask;
        final BoundingBox bounds;
        final double radius;
        float[] poses;
        int planeCount, selections;
        Block older, newer;

        Block(int x, int z, int count, int mask, float low, float high) {
            this.x = x; this.z = z; this.count = count; this.mask = mask;
            bounds = BoundingBox.of(Vector3.of(x * METRES - 6, low - 6, z * METRES - 6),
                    Vector3.of((x + 1) * METRES + 6, high + 7, (z + 1) * METRES + 6));
            radius = .5 * (bounds.max().y() - bounds.min().y()) + METRES * .71 + 10;
        }

    }
    final ArrayList<Block> blocks = new ArrayList<>();
    private static final int LIMIT = (int) Math.ceil((MountainBasin.SAMPLES - 1) * MountainBasin.SPACING * .5
            * (Math.abs(MountainBasin.COS) + Math.abs(MountainBasin.SIN)) / METRES);
    private final Block[] grid = new Block[4 * LIMIT * LIMIT];
    final GroundBlockIndex visibility = new GroundBlockIndex(LIMIT);
    private final byte[] catalog;
    private final LakeTerrain lake;
    private final double[] plane = new double[3];
    // Share decoded records across both eyes. Trim after a view has finished selecting
    // its blocks so an angle with more than one cacheful cannot evict its own working set.
    private static final int CACHED_STANDS = 393216;
    private Block oldest, newest;
    private int cached, capacity = CACHED_STANDS, mainCount, mirrorCount;
    private final ByteBuffer contacts;
    private final float[] planes = new float[256 * 4];
    private boolean islandsPlanted;

    static boolean local(int x, int z) {
        return x >= MIN_LOCAL_X && x <= MAX_LOCAL_X && z >= MIN_LOCAL_Z && z <= MAX_LOCAL_Z;
    }

    private static int hash(int x, int z) {
        int n = x * 0x9e3779b9 ^ z * 0x27d4eb2d;
        n = (n ^ n >>> 16) * 0x7feb352d;
        n = (n ^ n >>> 15) * 0x846ca68b;
        return n ^ n >>> 16;
    }

    private static float coordinate(int cell, int random) {
        return (float) ((cell + .12 + .76 * ((random & 255) + .5) / 256.) * STEP);
    }

    private static float yaw(int seed) {
        return (float) ((seed >>> 16) * (2 * Math.PI / 65536));
    }

    private static double swath(float x, float z) {
        return .52 + .24 * Math.sin(.079 * x + .043 * z + 1.7 * Math.sin(.021 * z)) + .20 * Math.cos(.042 * z - .036 * x);
    }

    private static double size(int seed, double swath) {
        return (.78 + .88 * ((seed >>> 16 & 255) / 255.)) * (.80 + .39 * swath);
    }

    static final class Planter {
        final float[] poses = new float[SIDE * SIDE * 6];
        final byte[] mask = new byte[MASK_BYTES];
        int count;
        private final double[] plane = new double[3];

        void grow(LakeTerrain lake, int bx, int bz) {
            grow(lake, bx, bz, null, 0);
        }

        void grow(LakeTerrain lake, int bx, int bz, byte[] canopy, int side) {
            count = 0;
            Arrays.fill(mask, (byte) 0);
            boolean local = local(bx, bz);
            for (int site = 0; site < SIDE * SIDE; site++) {
                int ix = bx * SIDE + site % SIDE, iz = bz * SIDE + site / SIDE;
                int seed = hash(ix, iz);
                float x = coordinate(ix, seed), z = coordinate(iz, seed >>> 8);
                double h = lake.grassPlane(x, z, plane);
                if (h < .34 || h >= 815) continue;
                double grade = Math.hypot(plane[0], plane[1]);
                double growth = Math.clamp((1.04 - grade) * 2.5, 0., 1.) * Math.clamp((815 - h) / 185, 0., 1.);
                double soil = lake.meadowSoil(x, z, h);
                double swath = swath(x, z);
                double light = 1;
                if (canopy != null) {
                    double east = x * MountainBasin.COS - z * MountainBasin.SIN, south = x * MountainBasin.SIN + z * MountainBasin.COS;
                    double extent = MountainBasin.SPACING * (MountainBasin.SAMPLES - 1);
                    int cx = Math.clamp((int) ((.5 + east / extent) * side), 0, side - 1);
                    int cz = Math.clamp((int) ((.5 + south / extent) * side), 0, side - 1);
                    double shade = (canopy[cz * side + cx] & 255) / 255.;
                    light -= .86 * shade * shade;
                }
                if (((seed >>> 24) + .5) / 256. >= growth * soil * light * (.48 + .52 * swath)) continue;
                double size = size(seed, swath);
                float angle = yaw(hash(iz + 41, ix - 17));
                int gx = (int) Math.round(plane[0] * 512), gz = (int) Math.round(plane[1] * 512);
                // Try one smaller stand beside a ridge crease or a solid.
                for (int attempt = 0; attempt < 2; attempt++, size *= .54) {
                    int quantized = (int) Math.clamp(Math.round(size * 128), 1, 255);
                    double scale = quantized / 128., radius = GrassBlades.RADIUS * scale + .04;
                    if (h < .18 + radius * grade || lake.blocksPlant(x, z, radius, h - radius * grade - .04)) continue;
                    if (local && (Landing.reserved(x, z, radius) || AlpineShore.inBuilding(x, z)
                            || lake.nearGrassRoot(x, z, radius))) continue;
                    if ((local || plane[2] < radius) && !lake.supportsGrassPatch(x, z, h, gx / 512., gz / 512., radius)) continue;
                    int at = count++ * 6;
                    mask[site / 4] |= (byte) ((attempt + 1) << (2 * (site % 4)));
                    poses[at] = x; poses[at + 1] = (float) h; poses[at + 2] = z;
                    poses[at + 3] = (float) scale; poses[at + 4] = angle;
                    poses[at + 5] = gx + 1024 + 2048 * (gz + 1024);
                    break;
                }
            }
        }

    }

    MeadowPatches(byte[] catalog, LakeTerrain lake) {
        this.catalog = catalog;
        this.lake = lake;
        var bytes = ByteBuffer.wrap(catalog).order(ByteOrder.BIG_ENDIAN);
        contacts = bytes;
        int version = bytes.remaining() >= 4 ? bytes.getInt() : 0;
        if (version != MAGIC && version != MASK_ONLY) throw new IllegalArgumentException("Unexpected grass placement catalogue");
        while (bytes.hasRemaining()) {
            int bx = bytes.getShort(), bz = bytes.getShort(), count = bytes.getShort() & 65535;
            int low = bytes.getShort(), high = bytes.getShort();
            if (count == 0 || count > SIDE * SIDE || Math.abs(bx + .5) >= LIMIT || Math.abs(bz + .5) >= LIMIT)
                throw new IllegalArgumentException("Invalid grass block");
            var block = new Block(bx, bz, count, bytes.position(), low, high);
            bytes.position(bytes.position() + MASK_BYTES);
            if (version == MAGIC) {
                block.planeCount = 1 + (bytes.get() & 255);
                if (block.planeCount > count) throw new IllegalArgumentException("Invalid grass contact palette");
                block.selections = bytes.position() + block.planeCount * 12;
                bytes.position(block.selections + (block.planeCount > 16 ? count : (count + 1) / 2));
            }
            add(block);
        }
    }

    void plantIslands() {
        plantIslands(OpeningBudget.UNLIMITED);
    }

    void plantIslands(OpeningBudget budget) {
        if (islandsPlanted) return;
        // These blocks contain the modelled islands, cabin and their hand-placed obstacles.
        // Sample only after the application has registered those meshes and every planted trunk.
        var planter = new Planter();
        for (int z = MIN_LOCAL_Z; z <= MAX_LOCAL_Z; z++) for (int x = MIN_LOCAL_X; x <= MAX_LOCAL_X; x++) {
            budget.checkpoint();
            planter.grow(lake, x, z);
            if (planter.count > 0) {
                float low = Float.POSITIVE_INFINITY, high = -low;
                for (int i = 0; i < planter.count; i++) {
                    float y = planter.poses[i * 6 + 1];
                    low = Math.min(low, y); high = Math.max(high, y);
                }
                var block = new Block(x, z, planter.count, -1, low, high);
                block.poses = Arrays.copyOf(planter.poses, planter.count * 6);
                add(block);
            }
        }
        islandsPlanted = true;
    }

    private void add(Block block) {
        blocks.add(block);
        visibility.add(block.x, block.z, block.bounds, 1, block.radius);
        grid[(block.z + LIMIT) * 2 * LIMIT + block.x + LIMIT] = block;
    }

    // A six-metre mask cell contains the whole jitter range of its planted root. Query the
    // compact catalog directly so protecting the ground never decodes or caches render poses.
    boolean supportsMeadow(double x, double z, double radius) {
        double reach = radius + 2 * GrassBlades.RADIUS + .04;
        int left = (int) Math.floor((x - reach) / STEP), right = (int) Math.floor((x + reach) / STEP);
        int near = (int) Math.floor((z - reach) / STEP), far = (int) Math.floor((z + reach) / STEP);
        for (int bz = Math.max(-LIMIT, Math.floorDiv(near, SIDE)); bz <= Math.min(LIMIT-1, Math.floorDiv(far, SIDE)); bz++) {
            for (int bx = Math.max(-LIMIT, Math.floorDiv(left, SIDE)); bx <= Math.min(LIMIT-1, Math.floorDiv(right, SIDE)); bx++) {
                Block block = grid[(bz + LIMIT) * 2 * LIMIT + bx + LIMIT];
                if (block == null || block.mask < 0) continue;
                int baseX = bx * SIDE, baseZ = bz * SIDE;
                for (int iz = Math.max(0, near-baseZ); iz <= Math.min(SIDE-1, far-baseZ); iz++) {
                    for (int ix = Math.max(0, left-baseX); ix <= Math.min(SIDE-1, right-baseX); ix++) {
                        int site = iz * SIDE + ix;
                        if (((catalog[block.mask + site/4] >>> (2*(site%4))) & 3) != 0) return true;
                    }
                }
            }
        }
        return false;
    }

    float[] poses(Block block) {
        if (block.mask < 0 || block == newest) return block.poses;
        if (block.poses != null) {
            unlink(block);
            visit(block);
            return block.poses;
        }
        float[] records = new float[block.count * 6];
        int offset = block.mask + MASK_BYTES + 1;
        for (int k = 0; k < block.planeCount; k++, offset += 12) {
            float gx = contacts.getFloat(offset), gz = contacts.getFloat(offset + 4);
            planes[k * 4] = gx;
            planes[k * 4 + 1] = gz;
            planes[k * 4 + 2] = contacts.getFloat(offset + 8);
            planes[k * 4 + 3] = Math.round(gx * 512) + 1024 + 2048 * (Math.round(gz * 512) + 1024);
        }
        int at = 0;
        for (int site = 0; site < SIDE * SIDE; site++) {
            int code = catalog[block.mask + site / 4] >>> (2 * (site % 4)) & 3;
            if (code == 0) continue;
            int ix = block.x * SIDE + site % SIDE, iz = block.z * SIDE + site / SIDE, seed = hash(ix, iz);
            float x = coordinate(ix, seed), z = coordinate(iz, seed >>> 8);
            int stand = at / 6;
            if (block.planeCount != 0) {
                int index = block.planeCount > 16 ? catalog[block.selections + stand] & 255
                        : catalog[block.selections + (stand >> 1)] >>> ((stand & 1) * 4) & 15;
                int k = 4 * index;
                records[at + 1] = (float) (planes[k + 2] + ((double)x - block.x * METRES) * planes[k]
                        + ((double)z - block.z * METRES) * planes[k + 1]);
                records[at + 5] = planes[k + 3];
            } else {
                records[at + 1] = (float) lake.grassPlane(x, z, plane);
                records[at + 5] = (int) Math.round(plane[0] * 512) + 1024 + 2048 * ((int) Math.round(plane[1] * 512) + 1024);
            }
            records[at] = x;
            records[at + 2] = z;
            records[at + 3] = Math.round(size(seed, swath(x, z)) * (code == 2 ? .54 : 1.) * 128) / 128f;
            records[at + 4] = yaw(hash(iz + 41, ix - 17));
            at += 6;
        }
        block.poses = records;
        visit(block);
        cached += block.count;
        return records;
    }

    void finishView(boolean reflected, int stands) {
        if (reflected) mirrorCount = stands;
        else mainCount = stands;
        int workingSet = mainCount + mirrorCount;
        capacity = Math.max(capacity, workingSet + workingSet / 4);
        while (cached > capacity) {
            Block expired = oldest;
            unlink(expired);
            cached -= expired.count;
            expired.poses = null;
        }
    }

    private void unlink(Block block) {
        if (block.older == null) oldest = block.newer;
        else block.older.newer = block.newer;
        if (block.newer == null) newest = block.older;
        else block.newer.older = block.older;
        block.older = null;
        block.newer = null;
    }

    private void visit(Block block) {
        block.older = newest;
        if (newest == null) oldest = block;
        else newest.newer = block;
        newest = block;
    }

    boolean overlapsStone(double x, double z, double radius) {
        double reach = radius + 2 * GrassBlades.RADIUS;
        for (int bz = Math.max(-LIMIT, (int) Math.floor((z - reach) / METRES));
                bz <= Math.min(LIMIT - 1, (int) Math.floor((z + reach) / METRES)); bz++) {
            for (int bx = Math.max(-LIMIT, (int) Math.floor((x - reach) / METRES));
                    bx <= Math.min(LIMIT - 1, (int) Math.floor((x + reach) / METRES)); bx++) {
                var block = grid[(bz + LIMIT) * 2 * LIMIT + bx + LIMIT];
                if (block == null) continue;
                float[] poses = poses(block);
                for (int i = 0; i < poses.length; i += 6) {
                    double dx = x - poses[i], dz = z - poses[i + 2], scale = poses[i + 3];
                    double bound = radius + scale * GrassBlades.RADIUS + .04;
                    if (dx * dx + dz * dz > bound * bound) continue;
                    double cs = scale * Math.cos(poses[i + 4]), sn = scale * Math.sin(poses[i + 4]);
                    double crown = radius + .87 * scale + .04;
                    for (int j = 0; j < GrassBlades.ROOTS.length; j += 2) {
                        double a = GrassBlades.ROOTS[j], b = GrassBlades.ROOTS[j + 1];
                        double rx = dx - cs * a + sn * b, rz = dz - sn * a - cs * b;
                        if (rx * rx + rz * rz <= crown * crown) return true;
                    }
                }
            }
        }
        return false;
    }

}
