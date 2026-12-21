package io.github.libfdx.graphics.water;

import io.github.libfdx.graphics.GraphicsDevice;
import io.github.libfdx.graphics.texture.Texture;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Objects;

/**
 * Bounded, fixed-step shallow water disturbances in world XZ metres. Scrolling keeps the two
 * height samples and foam in place, dry faces block flux, and a damping strip absorbs outward
 * waves. Caller-owned and single-threaded. CPU sampling needs no graphics device. Prepare once,
 * then center and advance without allocating. Invalidate when water level or bottom changes.
 */
public final class RippleGrid {
    @FunctionalInterface
    public interface Bed {
        float height(double x, double z);

    }

    @FunctionalInterface
    public interface Forcing {
        /** Called after each step with its fraction through the input interval. Add pressures or impulses here. */
        void apply(RippleGrid grid, float fraction);

    }

    /**
     * Retention values are per time step. The edge loses up to boundaryLoss more velocity.
     * The speed squared cap (m²/s²) must satisfy the damped 2D explicit solver stability bound.
     */
    public record Settings(int size, float spacing, float step, float speedSquared, float retention,
            float foamRetention, int spongeCells, float boundaryLoss) {
        public Settings {
            if (size < 3 || (long) size * size > Integer.MAX_VALUE / 12 || !(spacing > 0 && step > 0 && speedSquared > 0)
                    || !Float.isFinite(spacing + step + speedSquared) || !(retention >= 0 && retention <= 1)
                    || !(foamRetention >= 0 && foamRetention <= 1) || spongeCells < 1
                    || !(boundaryLoss >= 0 && boundaryLoss <= retention)
                    || !(step * step / (spacing * spacing) * speedSquared < .25f * (1 + retention - boundaryLoss))) {
                throw new IllegalArgumentException("Invalid or unstable ripple grid settings");
            }
        }

    }

    private final Settings settings;
    private final int size, cells;
    private final float spacing, coefficient;
    private float[] height, previous;
    private final float[] foam, depth, east, south, damping, scratch;
    private final ByteBuffer pixels;
    private final byte[] encoded;
    private float remainder;
    private int column, row, unpackedSteps;
    private boolean active, dirty;

    public RippleGrid(Settings settings) {
        this.settings = Objects.requireNonNull(settings);
        size = settings.size;
        cells = size * size;
        spacing = settings.spacing;
        coefficient = settings.step * settings.step / (spacing * spacing);
        height = new float[cells];
        previous = new float[cells];
        foam = new float[cells];
        depth = new float[cells];
        east = new float[cells];
        south = new float[cells];
        damping = new float[cells];
        scratch = new float[cells];
        encoded = new byte[12 * cells];
        pixels = ByteBuffer.allocateDirect(encoded.length);
        for (int z = 0; z < size; z++) {
            for (int x = 0; x < size; x++) {
                int edge = Math.min(Math.min(x, size - 1 - x), Math.min(z, size - 1 - z));
                float sponge = Math.max(0, 1 - edge / (float) settings.spongeCells);
                damping[z * size + x] = settings.retention - settings.boundaryLoss * sponge * sponge;
            }
        }
    }

    public void reset() {
        active = dirty = false;
        remainder = 0;
    }

    /** World position of the left texture edge (half a cell before column zero). */
    public float originX() {
        return (column - .5f) * spacing;
    }

    /** World position of the top texture edge (half a cell before row zero). */
    public float originZ() {
        return (row - .5f) * spacing;
    }

    public int firstColumn() {
        return column;
    }

    public int firstRow() {
        return row;
    }

    public boolean active() {
        return active;
    }

    public float interpolation() {
        return remainder / settings.step;
    }

    /**
     * Move when the desired center changes by at least threshold cells in X or Z. The bed
     * is read synchronously for newly exposed cells only. After edits call reset and center.
     */
    public void center(float centerX, float centerZ, int threshold, Bed bottom, float waterLevel) {
        if (threshold < 1 || threshold > size || !Float.isFinite(waterLevel)
                || !(Math.abs(centerX / spacing) < Integer.MAX_VALUE - size)
                || !(Math.abs(centerZ / spacing) < Integer.MAX_VALUE - size)) {
            throw new IllegalArgumentException("Invalid ripple center or threshold");
        }
        int left = (int) Math.floor(centerX / spacing) - size / 2;
        int top = (int) Math.floor(centerZ / spacing) - size / 2;
        long deltaX = (long) left - column, deltaZ = (long) top - row;
        if (active && Math.abs(deltaX) < threshold && Math.abs(deltaZ) < threshold) return;
        boolean overlap = active && Math.abs(deltaX) < size && Math.abs(deltaZ) < size;
        active = false;
        int dx = (int) deltaX, dz = (int) deltaZ;
        shift(height, dx, dz, overlap);
        shift(previous, dx, dz, overlap);
        shift(depth, dx, dz, overlap);
        shift(foam, dx, dz, overlap);
        column = left;
        row = top;
        for (int z = 0; z < size; z++) {
            for (int x = 0; x < size; x++) {
                if (overlap && x + dx >= 0 && x + dx < size && z + dz >= 0 && z + dz < size) continue;
                float bed = bottom.height((column + x) * spacing, (row + z) * spacing);
                if (!Float.isFinite(bed)) throw new IllegalArgumentException("Bed height must be finite");
                depth[z * size + x] = coefficient * Math.clamp(9.81f * (waterLevel - bed), 0, settings.speedSquared);
            }
        }
        for (int z = 0; z < size - 1; z++) {
            for (int x = 0; x < size - 1; x++) {
                int i = z * size + x;
                east[i] = Math.min(depth[i], depth[i + 1]);
                south[i] = Math.min(depth[i], depth[i + size]);
            }
        }
        // Boundary values stay at rest behind the absorbing strip, including after scrolling.
        for (int i = 0; i < size; i++) {
            height[i] = height[cells - 1 - i] = height[i * size] = height[(i + 1) * size - 1] = 0;
            previous[i] = previous[cells - 1 - i] = previous[i * size] = previous[(i + 1) * size - 1] = 0;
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
        for (int z = Math.max(0, -dz); z < Math.min(size, size - dz); z++)
            System.arraycopy(field, (z + dz) * size + x + dx, scratch, z * size + x, size - Math.abs(dx));
        System.arraycopy(scratch, 0, field, 0, cells);
    }

    private void propagate() {
        for (int z = 1; z < size - 1; z++) {
            int end = (z + 1) * size - 1;
            for (int i = z * size + 1; i < end; i++) {
                foam[i] *= settings.foamRetention;
                float h = height[i];
                // The flux across a dry face is zero, so the bank reflects an arriving wave.
                previous[i] = h + damping[i] * (h - previous[i])
                        + east[i] * (height[i + 1] - h) + east[i - 1] * (height[i - 1] - h)
                        + south[i] * (height[i + size] - h) + south[i - size] * (height[i - size] - h);
            }
        }
    }

    /** Consume seconds in fixed steps. A null forcing callback permits free propagation. */
    public void advance(float seconds, Forcing forcing) {
        if (!active) throw new IllegalStateException("Center the grid before advancing");
        if (!(seconds >= 0 && seconds / settings.step < 0x1p23f)) throw new IllegalArgumentException("Invalid time span");
        remainder += seconds;
        while (remainder >= settings.step) {
            remainder -= settings.step;
            propagate();
            float[] old = height;
            height = previous;
            previous = old;
            unpackedSteps = Math.min(2, unpackedSteps + 1);
            dirty = true;
            if (forcing != null) forcing.apply(this, Math.clamp(1 - remainder / seconds, 0, 1));
        }
    }

    /** Apply a pressure Laplacian to one interior grid sample. Dry cells are unaffected. */
    public void pressure(int x, int z, double curvature) {
        if (!active || x < 1 || x >= size - 1 || z < 1 || z >= size - 1) return;
        int i = z * size + x;
        if (!Double.isFinite(curvature)) throw new IllegalArgumentException("Invalid pressure");
        height[i] += (float) (depth[i] * spacing * spacing * curvature);
        if (unpackedSteps == 0) unpackedSteps = 2;
        dirty = true;
    }

    /** Add a vertical displacement in metres within a world-space radius. The next step propagates it. */
    public void impulse(double x, double z, double radius, double metres) {
        applyDisc(x, z, radius, metres, false);
    }

    /** Add a disc of entrained air at a world position. Amount in [0,1] fills remaining coverage. */
    public void aerate(double x, double z, double radius, double amount) {
        if (!(amount >= 0 && amount <= 1)) throw new IllegalArgumentException("Expected fractional coverage");
        applyDisc(x, z, radius, amount, true);
    }

    private void applyDisc(double x, double z, double radius, double amount, boolean air) {
        if (!Double.isFinite(x) || !Double.isFinite(z) || !(radius > 0 && Double.isFinite(radius))
                || !Float.isFinite((float) amount)) throw new IllegalArgumentException("Invalid ripple footprint");
        if (!active || amount == 0) return;
        double gx = x / spacing - column, gz = z / spacing - row, extent = radius / spacing;
        for (int j = Math.max(1, (int) Math.ceil(gz - extent)); j <= Math.min(size - 2, gz + extent); j++) {
            for (int i = Math.max(1, (int) Math.ceil(gx - extent)); i <= Math.min(size - 2, gx + extent); i++) {
                int k = j * size + i;
                double weight = 1 - ((i - gx) * (i - gx) + (j - gz) * (j - gz)) / (extent * extent);
                if (weight <= 0 || depth[k] <= 0) continue;
                if (air) {
                    foam[k] += (1 - foam[k]) * (float) (amount * weight);
                } else {
                    height[k] += (float) (amount * weight);
                    unpackedSteps = 2;
                }
                dirty = true;
            }
        }
    }

    /** Interpolated surface displacement in metres, zero outside the active grid. */
    public float height(double x, double z) {
        if (!active) return 0;
        double gx = x / spacing - column, gz = z / spacing - row;
        if (gx < 0 || gz < 0 || gx >= size - 1 || gz >= size - 1) return 0;
        int ix = (int) gx, iz = (int) gz, i = iz * size + ix;
        float u = (float) (gx - ix), v = (float) (gz - iz);
        float a = sample(previous, i, u, v);
        return a + interpolation() * (sample(height, i, u, v) - a);
    }

    private float sample(float[] field, int i, float u, float v) {
        float a = field[i] + u * (field[i + 1] - field[i]);
        float b = field[i + size] + u * (field[i + size + 1] - field[i + size]);
        return a + v * (b - a);
    }

    /** Write dirty data to a caller-owned RGBA8 texture, width 3*size and height size. */
    public void upload(GraphicsDevice device, Texture map) {
        if (!active || !dirty) return;
        device.writeTexture(map, pack());
        dirty = false;
    }

    /**
     * Borrowed until the next pack or upload. Each RGBA8 row contains previous and current
     * height panels (biased 16-bit big-endian height at 32768 units/metre and two signed
     * gradient bytes at 127 units per slope), followed by foam coverage in the red channel.
     */
    public ByteBuffer pack() {
        if (!active) throw new IllegalStateException("Center the grid before packing");
        for (int z = 0; z < size; z++) {
            int row = z * size * 12;
            if (unpackedSteps == 1) {
                System.arraycopy(encoded, row + size * 4, encoded, row, size * 4);
            } else if (unpackedSteps > 1) {
                packRow(previous, z, row);
            }
            if (unpackedSteps > 0) packRow(height, z, row + size * 4);
            int offset = row + size * 8;
            for (int x = 0; x < size; x++) {
                encoded[offset] = (byte) Math.round(255 * foam[z * size + x]);
                encoded[offset + 3] = (byte) 255;
                offset += 4;
            }
        }
        unpackedSteps = 0;
        return pixels.clear().put(encoded).flip();
    }

    private void packRow(float[] field, int z, int offset) {
        for (int x = 0; x < size; x++) {
            int i = z * size + x;
            int h = Math.clamp(Math.round(field[i] * 32768f), -32768, 32767) + 32768;
            float sx = x == 0 || x == size - 1 ? 0 : (field[i + 1] - field[i - 1]) / (2 * spacing);
            float sz = z == 0 || z == size - 1 ? 0 : (field[i + size] - field[i - size]) / (2 * spacing);
            encoded[offset] = (byte) (h >>> 8);
            encoded[offset + 1] = (byte) h;
            encoded[offset + 2] = (byte) (Math.clamp(Math.round(sx * 127), -128, 127) + 128);
            encoded[offset + 3] = (byte) (Math.clamp(Math.round(sz * 127), -128, 127) + 128);
            offset += 4;
        }
    }

}
