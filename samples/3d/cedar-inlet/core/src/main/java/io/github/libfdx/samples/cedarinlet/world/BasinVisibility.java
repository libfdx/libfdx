package io.github.libfdx.samples.cedarinlet.world;

import io.github.libfdx.graphics.g3d.terrain.TerrainHorizon3D;
import io.github.libfdx.math.BoundingBox;
import java.util.Arrays;

/** Conservative terrain horizon for a camera above the lake. */
public final class BasinVisibility {
    private static final int GROUP = 4, SIDE = (MountainBasin.SAMPLES - 1) / GROUP;
    private static final double STEP = GROUP * MountainBasin.SPACING;
    private final float[] floor = new float[SIDE * SIDE];
    private final TerrainHorizon3D horizon;
    public boolean enabled = true;
    private double eyeX = Double.NaN, eyeY, eyeZ;

    BasinVisibility() {
        Arrays.fill(floor, Float.POSITIVE_INFINITY);
        double[] ranges = new double[18];
        for (int i = 0; i < ranges.length; i++) ranges[i] = 70 * Math.pow(1.42, i);
        horizon = new TerrainHorizon3D(256, ranges, 6, 1, 8);
    }

    void cell(int row, int col, double min) {
        int i = row / GROUP * SIDE + col / GROUP;
        if (min < floor[i]) {
            floor[i] = (float) min;
            eyeX = Double.NaN;
            horizon.invalidate();
        }
    }

    public void update(double x, double y, double z) {
        if (Math.abs(x - eyeX) + Math.abs(z - eyeZ) < 5 && Math.abs(y - eyeY) < 1) return;
        horizon.begin(x, y, z, -y, 1, 240);
        // The cylinder is inscribed in the surveyed square. Leave an extra metre below the
        // lowest terrain triangle to allow for the refined ridge mesh.
        for (int i = 0; i < floor.length; i++) {
            if (!Float.isFinite(floor[i]) || floor[i] < 4) continue;
            double east = (i % SIDE + .5 - SIDE * .5) * STEP;
            double south = (i / SIDE + .5 - SIDE * .5) * STEP;
            horizon.add(east * MountainBasin.COS + south * MountainBasin.SIN,
                    -east * MountainBasin.SIN + south * MountainBasin.COS, STEP * .5, floor[i] - 1);
        }
        horizon.finish();
        eyeX = x;
        eyeY = y;
        eyeZ = z;
    }

    int revision() {
        return horizon.revision();
    }

    boolean hidden(BoundingBox bounds, boolean reflected) {
        return enabled && horizon.hidden(bounds, reflected);
    }

}
