package io.github.libfdx.samples.cedarinlet.boating;

import io.github.libfdx.samples.cedarinlet.world.LakeTerrain;

import io.github.libfdx.graphics.GraphicsDevice;
import io.github.libfdx.graphics.Texture;
import java.nio.ByteBuffer;
import java.util.Arrays;

/** A local damped wave equation driven by hull pressure. Samples stay fixed in lake coordinates. */
public final class CanoeWake {
    public static final int SIZE = 128;
    public static final float CELL = .32f;
    private static final float STEP = 1f / 30, CFL = STEP * STEP / (CELL * CELL);
    private static final int CELLS = SIZE * SIZE;
    private float[] height = new float[CELLS], previous = new float[CELLS];
    private final float[] foam = new float[CELLS];
    private final float[] depth = new float[CELLS], east = new float[CELLS], south = new float[CELLS];
    private final float[] damping = new float[CELLS], scratch = new float[CELLS];
    private final ByteBuffer pixels = ByteBuffer.allocateDirect(12 * CELLS);
    private final byte[] encoded = new byte[12 * CELLS];
    private float remainder, quiet;
    private int column, row;
    private int unpackedSteps = 2;
    private boolean active, dirty;

    CanoeWake() {
        for (int z = 0; z < SIZE; z++) {
            for (int x = 0; x < SIZE; x++) {
                int edge = Math.min(Math.min(x, SIZE - 1 - x), Math.min(z, SIZE - 1 - z));
                float sponge = Math.max(0, 1 - edge / 12f);
                damping[z * SIZE + x] = .989f - .33f * sponge * sponge;
            }
        }
    }

    public void reset() {
        active = false;
        remainder = quiet = 0;
    }

    public float originX() {
        return (column - .5f) * CELL;
    }

    public float originZ() {
        return (row - .5f) * CELL;
    }

    public boolean active() {
        return active;
    }

    public float interpolation() {
        return remainder / STEP;
    }

    void update(float dt, float x0, float z0, float yaw0, float x, float z, float yaw, LakeTerrain lake) {
        if (dt <= 0) return;
        float speed = (float) Math.hypot(x - x0, z - z0) / dt;
        float motion = speed + .45f * Math.abs(yaw - yaw0) / dt;
        if (motion < .06f) {
            if (!active) return;
            quiet += dt;
            if (quiet > 18) {
                reset();
                return;
            }
        } else {
            quiet = 0;
        }
        int left = (int) Math.floor(x / CELL) - SIZE / 2;
        int top = (int) Math.floor(z / CELL) - SIZE / 2;
        if (!active || Math.abs(left - column) >= 8 || Math.abs(top - row) >= 8) {
            recenter(left, top, lake);
        }
        remainder += dt;
        while (remainder >= STEP) {
            remainder -= STEP;
            float f = Math.clamp(1 - remainder / dt, 0, 1);
            propagate();
            if (motion >= .06f) pressHull(x0 + f * (x - x0), z0 + f * (z - z0),
                    yaw0 + f * (yaw - yaw0), motion);
            float[] old = height;
            height = previous;
            previous = old;
            unpackedSteps = Math.min(2, unpackedSteps + 1);
            dirty = true;
        }
    }

    private void recenter(int left, int top, LakeTerrain lake) {
        int dx = left - column, dz = top - row;
        boolean overlap = active && Math.abs(dx) < SIZE && Math.abs(dz) < SIZE;
        shift(height, dx, dz, overlap);
        shift(previous, dx, dz, overlap);
        shift(depth, dx, dz, overlap);
        shift(foam, dx, dz, overlap);
        column = left;
        row = top;
        for (int z = 0; z < SIZE; z++) {
            for (int x = 0; x < SIZE; x++) {
                if (overlap && x + dx >= 0 && x + dx < SIZE && z + dz >= 0 && z + dz < SIZE) continue;
                float bed = lake.height((column + x) * CELL, (row + z) * CELL);
                depth[z * SIZE + x] = CFL * Math.clamp(-9.81f * bed, 0, 3.20f);
            }
        }
        for (int z = 0; z < SIZE - 1; z++) {
            for (int x = 0; x < SIZE - 1; x++) {
                int i = z * SIZE + x;
                east[i] = Math.min(depth[i], depth[i + 1]);
                south[i] = Math.min(depth[i], depth[i + SIZE]);
            }
        }
        // Boundary values stay at rest behind the absorbing strip, including after scrolling.
        for (int i = 0; i < SIZE; i++) {
            height[i] = height[CELLS - 1 - i] = height[i * SIZE] = height[(i + 1) * SIZE - 1] = 0;
            previous[i] = previous[CELLS - 1 - i] = previous[i * SIZE] = previous[(i + 1) * SIZE - 1] = 0;
        }
        active = dirty = true;
        unpackedSteps = 2;
    }

    private void shift(float[] field, int dx, int dz, boolean overlap) {
        if (!overlap) {
            Arrays.fill(field, 0);
            return;
        }
        Arrays.fill(scratch, 0);
        int x = Math.max(0, -dx);
        for (int z = Math.max(0, -dz); z < Math.min(SIZE, SIZE - dz); z++)
            System.arraycopy(field, (z + dz) * SIZE + x + dx, scratch, z * SIZE + x, SIZE - Math.abs(dx));
        System.arraycopy(scratch, 0, field, 0, CELLS);
    }

    private void propagate() {
        for (int z = 1; z < SIZE - 1; z++) {
            int end = (z + 1) * SIZE - 1;
            for (int i = z * SIZE + 1; i < end; i++) {
                foam[i] *= .985f;
                float h = height[i];
                // The flux across a dry face is zero, so the bank reflects an arriving wave.
                previous[i] = h + damping[i] * (h - previous[i])
                        + east[i] * (height[i + 1] - h) + east[i - 1] * (height[i - 1] - h)
                        + south[i] * (height[i + SIZE] - h) + south[i - SIZE] * (height[i - SIZE] - h);
            }
        }
    }

    private void pressHull(float cx, float cz, float yaw, float speed) {
        double s = Math.sin(yaw), c = Math.cos(yaw);
        // A light canoe draws about two decimetres. Limit the pressure head as speed builds.
        double pressure = .23 * speed * speed / (2.5 + speed * speed);
        int midX = Math.round(cx / CELL) - column, midZ = Math.round(cz / CELL) - row;
        int minX = Math.max(1, midX - 10), maxX = Math.min(SIZE - 2, midX + 10);
        int minZ = Math.max(1, midZ - 10), maxZ = Math.min(SIZE - 2, midZ + 10);
        for (int z = minZ; z <= maxZ; z++) {
            for (int x = minX; x <= maxX; x++) {
                double dx = (column + x) * CELL - cx, dz = (row + z) * CELL - cz;
                double across = c * dx - s * dz, along = s * dx + c * dz;
                // Laplacian of the hull's elongated pressure footprint. The trough displaces
                // water into flanking crests and radiates behind the moving pressure source.
                double cross = across * across / .24, fore = along * along / 2.25;
                if (cross + fore > 6) continue;
                int i = z * SIZE + x;
                double curvature = (4 * cross - 2) / .24 + (4 * fore - 2) / 2.25;
                previous[i] += (float) (depth[i] * CELL * CELL * pressure * Math.exp(-cross - fore) * curvature);
            }
        }
    }

    // Deposit entrained air at a water contact. The foam stays in lake coordinates as the canoe turns.
    void aerate(double x, double z, double radius, double amount) {
        if (!active) return;
        double gx = x / CELL - column, gz = z / CELL - row, extent = radius / CELL;
        for (int j = Math.max(1, (int) Math.ceil(gz - extent)); j <= Math.min(SIZE - 2, gz + extent); j++) {
            for (int i = Math.max(1, (int) Math.ceil(gx - extent)); i <= Math.min(SIZE - 2, gx + extent); i++) {
                int k = j * SIZE + i;
                double weight = 1 - ((i - gx) * (i - gx) + (j - gz) * (j - gz)) / (extent * extent);
                if (weight > 0 && depth[k] > 0) {
                    foam[k] += (1 - foam[k]) * (float) (amount * weight);
                    dirty = true;
                }
            }
        }
    }

    float height(double x, double z) {
        if (!active) return 0;
        double gx = x / CELL - column, gz = z / CELL - row;
        if (gx < 0 || gz < 0 || gx >= SIZE - 1 || gz >= SIZE - 1) return 0;
        int ix = (int) gx, iz = (int) gz, i = iz * SIZE + ix;
        float u = (float) (gx - ix), v = (float) (gz - iz);
        float a = sample(previous, i, u, v);
        return a + interpolation() * (sample(height, i, u, v) - a);
    }

    private static float sample(float[] field, int i, float u, float v) {
        float a = field[i] + u * (field[i + 1] - field[i]);
        float b = field[i + SIZE] + u * (field[i + SIZE + 1] - field[i + SIZE]);
        return a + v * (b - a);
    }

    public void upload(GraphicsDevice device, Texture map) {
        if (!active || !dirty) return;
        device.writeTexture(map, pack());
        dirty = false;
    }

    // Previous height, current height and entrained air occupy adjacent panels on each row.
    ByteBuffer pack() {
        for (int z = 0; z < SIZE; z++) {
            int row = z * SIZE * 12;
            if (unpackedSteps == 1) {
                System.arraycopy(encoded, row + SIZE * 4, encoded, row, SIZE * 4);
            } else if (unpackedSteps > 1) {
                packRow(previous, z, row);
            }
            if (unpackedSteps > 0) packRow(height, z, row + SIZE * 4);
            int offset = row + SIZE * 8;
            for (int x = 0; x < SIZE; x++) {
                encoded[offset] = (byte) Math.round(255 * foam[z * SIZE + x]);
                encoded[offset + 3] = (byte) 255;
                offset += 4;
            }
        }
        unpackedSteps = 0;
        return pixels.clear().put(encoded).flip();
    }

    private void packRow(float[] field, int z, int offset) {
        for (int x = 0; x < SIZE; x++) {
            int i = z * SIZE + x;
            int h = Math.clamp(Math.round(field[i] * 32768f) + 32768, 0, 65535);
            float sx = x == 0 || x == SIZE - 1 ? 0 : (field[i + 1] - field[i - 1]) / (2 * CELL);
            float sz = z == 0 || z == SIZE - 1 ? 0 : (field[i + SIZE] - field[i - SIZE]) / (2 * CELL);
            encoded[offset] = (byte) (h >>> 8);
            encoded[offset + 1] = (byte) h;
            encoded[offset + 2] = (byte) Math.clamp(Math.round(sx * 127) + 128, 0, 255);
            encoded[offset + 3] = (byte) Math.clamp(Math.round(sz * 127) + 128, 0, 255);
            offset += 4;
        }
    }

}
