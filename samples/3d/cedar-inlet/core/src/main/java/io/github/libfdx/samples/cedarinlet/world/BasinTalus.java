package io.github.libfdx.samples.cedarinlet.world;

import io.github.libfdx.math.BoundingBox;
import io.github.libfdx.math.Vector3;
import java.nio.ByteBuffer;
import java.util.ArrayList;

/** World-space groups of scanned rocks resting on the surveyed ground triangles. */
final class BasinTalus {
    static final int MAGIC = 0x544c5331, METRES = 192, SHAPES = BasinFloor.STONE_COUNT;
    static final int LIMIT = (int) Math.ceil(.5 * MountainBasin.SPACING * (MountainBasin.SAMPLES - 1)
            * (Math.abs(MountainBasin.COS) + Math.abs(MountainBasin.SIN)) / METRES);
    // Encloses all three scan meshes after any rotation about their centre.
    static final double RADIUS = 1.45;
    final ArrayList<Block> blocks = new ArrayList<>();
    private final Block[] grid = new Block[4 * LIMIT * LIMIT];
    final GroundBlockIndex visibility = new GroundBlockIndex(LIMIT);
    private float largest;

    static final class Block {
        final int index;
        final float[][] poses = new float[SHAPES][];
        BoundingBox bounds;
        float largest;

        Block(int index) {
            this.index = index;
        }

    }

    BasinTalus(byte[] asset) {
        var in = ByteBuffer.wrap(asset);
        if (in.getInt() != MAGIC) throw new IllegalArgumentException("Unknown basin talus format");
        while (in.hasRemaining()) {
            int bx = in.getShort(), bz = in.getShort();
            var block = new Block(blocks.size());
            float x0 = Float.POSITIVE_INFINITY, y0 = x0, z0 = x0, x1 = -x0, y1 = -x0, z1 = -x0;
            for (int shape = 0; shape < SHAPES; shape++) {
                int count = in.getShort() & 65535;
                if (count == 0) continue;
                float[] poses = block.poses[shape] = new float[count * 6];
                for (int i = 0; i < poses.length; i += 6) {
                    float x = (bx + (in.getShort() & 65535) / 65536f) * METRES;
                    float z = (bz + (in.getShort() & 65535) / 65536f) * METRES;
                    float y = in.getFloat(), scale = (in.getShort() & 65535) / 256f;
                    poses[i] = x; poses[i + 1] = y; poses[i + 2] = z; poses[i + 3] = scale;
                    poses[i + 4] = (float) ((in.get() & 255) * (2 * Math.PI / 256));
                    poses[i + 5] = in.getShort() + 1024 + 2048 * (in.getShort() + 1024);
                    float r = (float) (RADIUS * scale);
                    x0 = Math.min(x0, x - r); y0 = Math.min(y0, y - r); z0 = Math.min(z0, z - r);
                    x1 = Math.max(x1, x + r); y1 = Math.max(y1, y + r); z1 = Math.max(z1, z + r);
                    block.largest = Math.max(block.largest, scale);
                }
            }
            block.bounds = BoundingBox.of(Vector3.of(x0, y0, z0), Vector3.of(x1, y1, z1));
            grid[(bz + LIMIT) * 2 * LIMIT + bx + LIMIT] = block;
            blocks.add(block);
            visibility.add(bx, bz, block.bounds, block.largest, 3);
            largest = Math.max(largest, block.largest);
        }
    }

    Block at(int x, int z) {
        if (x < -LIMIT || x >= LIMIT || z < -LIMIT || z >= LIMIT) return null;
        return grid[(z + LIMIT) * 2 * LIMIT + x + LIMIT];
    }

    boolean overlaps(double x, double z, double radius) {
        double reach = radius + largest * RADIUS;
        int right = (int) Math.floor((x + reach) / METRES), back = (int) Math.floor((z + reach) / METRES);
        for (int bz = (int) Math.floor((z - reach) / METRES); bz <= back; bz++) {
            for (int bx = (int) Math.floor((x - reach) / METRES); bx <= right; bx++) {
                Block block = at(bx, bz);
                if (block == null) continue;
                for (var poses : block.poses) {
                    if (poses == null) continue;
                    for (int i = 0; i < poses.length; i += 6) {
                        double dx = poses[i] - x, dz = poses[i + 2] - z, gap = radius + RADIUS * poses[i + 3];
                        if (dx * dx + dz * dz < gap * gap) return true;
                    }
                }
            }
        }
        return false;
    }

}
