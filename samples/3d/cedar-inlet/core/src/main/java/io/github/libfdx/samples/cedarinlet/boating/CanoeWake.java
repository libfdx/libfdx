package io.github.libfdx.samples.cedarinlet.boating;

import io.github.libfdx.graphics.GraphicsDevice;
import io.github.libfdx.graphics.Texture;
import io.github.libfdx.graphics.water.RippleGrid;
import io.github.libfdx.samples.cedarinlet.world.LakeTerrain;
import java.nio.ByteBuffer;

/** Canoe-specific pressure footprint and spray driving a world-space ripple grid. */
public final class CanoeWake {
    public static final int SIZE = 128;
    public static final float CELL = .32f;
    private final RippleGrid grid = new RippleGrid(new RippleGrid.Settings(
            SIZE, CELL, 1f / 30, 3.20f, .989f, .985f, 12, .33f));
    private final RippleGrid.Forcing hull = this::applyHull;
    private float quiet, motion, startX, startZ, startYaw, dx, dz, turn;

    CanoeWake() {
    }

    public void reset() {
        grid.reset();
        quiet = 0;
    }

    public float originX() {
        return grid.originX();
    }

    public float originZ() {
        return grid.originZ();
    }

    public boolean active() {
        return grid.active();
    }

    public float interpolation() {
        return grid.interpolation();
    }

    void update(float dt, float x0, float z0, float yaw0, float x, float z, float yaw, LakeTerrain lake) {
        if (dt <= 0) return;
        startX = x0;
        startZ = z0;
        startYaw = yaw0;
        dx = x - x0;
        dz = z - z0;
        turn = yaw - yaw0;
        motion = (float) Math.hypot(dx, dz) / dt + .45f * Math.abs(turn) / dt;
        if (motion < .06f) {
            if (!active()) return;
            quiet += dt;
            if (quiet > 18) {
                reset();
                return;
            }
        } else {
            quiet = 0;
        }
        grid.center(x, z, 8, lake, 0);
        grid.advance(dt, motion >= .06f ? hull : null);
    }

    private void applyHull(RippleGrid field, float f) {
        pressHull(startX + f * dx, startZ + f * dz, startYaw + f * turn, motion);
    }

    private void pressHull(float cx, float cz, float yaw, float speed) {
        int column = grid.firstColumn(), row = grid.firstRow();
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
                double curvature = (4 * cross - 2) / .24 + (4 * fore - 2) / 2.25;
                grid.pressure(x, z, pressure * Math.exp(-cross - fore) * curvature);
            }
        }
    }

    void aerate(double x, double z, double radius, double amount) {
        grid.aerate(x, z, radius, Math.clamp(amount, 0., 1.));
    }

    float height(double x, double z) {
        return grid.height(x, z);
    }

    public void upload(GraphicsDevice device, Texture map) {
        grid.upload(device, map);
    }

    ByteBuffer pack() {
        return grid.pack();
    }

}
