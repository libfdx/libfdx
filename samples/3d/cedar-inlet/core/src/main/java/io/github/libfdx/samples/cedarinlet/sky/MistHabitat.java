package io.github.libfdx.samples.cedarinlet.sky;

import io.github.libfdx.samples.cedarinlet.world.LakeTerrain;

import io.github.libfdx.graphics.GraphicsDevice;
import io.github.libfdx.graphics.Texture;
import io.github.libfdx.graphics.TextureDescriptor;
import io.github.libfdx.graphics.TextureFilter;
import java.nio.ByteBuffer;

/** Two world-space charts of open water and its shelter from the prevailing wind. */
public final class MistHabitat {
    public static final int SIDE = 256;
    private static final int[] REACH = {24, 80, 220, 610};

    public static Texture upload(GraphicsDevice device, LakeTerrain lake) {
        ByteBuffer data = columns(lake);
        Texture map = device.createTexture(TextureDescriptor.rgba8("Inlet open water and wind shelter", SIDE, SIDE)
                .filter(TextureFilter.LINEAR));
        try {
            device.writeTexture(map, data);
            return map;
        } catch (RuntimeException ex) {
            map.dispose();
            throw ex;
        }
    }

    public static ByteBuffer columns(LakeTerrain lake) {
        ByteBuffer columns = ByteBuffer.allocateDirect(SIDE * SIDE * 4);
        chart(lake, 1024, columns, 0);
        chart(lake, 12000, columns, 1);
        return columns;
    }

    private static void chart(LakeTerrain lake, int span, ByteBuffer columns, int channel) {
        float[] bed = new float[SIDE * SIDE];
        double step = (double) span / SIDE;
        for (int row = 0; row < SIDE; row++) {
            double z = (row + .5 - SIDE * .5) * step;
            for (int col = 0; col < SIDE; col++) {
                double x = (col + .5 - SIDE * .5) * step;
                int cell = row * SIDE + col;
                bed[cell] = lake.ground(x, z);
                // Include the cell corner so a narrow shoal between texel centres is surveyed.
                bed[cell] = Math.max(bed[cell], lake.ground(x - .5 * step, z - .5 * step));
            }
        }
        for (int row = 1; row < SIDE - 1; row++) {
            for (int col = 1; col < SIDE - 1; col++) {
                int cell = row * SIDE + col;
                float highest = bed[cell];
                // Leave the entire linear filter footprint clear along shores and islands.
                for (int dz = -1; dz <= 1; dz++)
                    for (int dx = -1; dx <= 1; dx++)
                        highest = Math.max(highest, bed[cell + dz * SIDE + dx]);
                if (highest >= 0) continue;
                double x = (col + .5 - SIDE * .5) * step, z = (row + .5 - SIDE * .5) * step;
                double water = Math.min(1., -highest / .8);
                int offset = cell * 4 + channel;
                columns.put(offset, (byte) Math.round(255 * water * retention(lake, x, z)));
                columns.put(offset + 2, (byte) Math.round(255 * water));
            }
        }
    }

    private static double retention(LakeTerrain lake, double x, double z) {
        double shelter = 0, bank = 0;
        for (int reach : REACH) {
            // Wind crosses the lake towards +X,+Z. Upwind bluffs shelter a longer plume;
            // the two crosswind banks pick out enclosed coves and drainage channels.
            double up = lake.ground(x - .93 * reach, z - .37 * reach);
            double left = lake.ground(x - .37 * reach, z + .93 * reach);
            double right = lake.ground(x + .37 * reach, z - .93 * reach);
            shelter = Math.max(shelter, up / (reach + 12));
            bank = Math.max(bank, Math.max(left, right) / (reach + 22));
        }
        return Math.clamp(3.8 * shelter + 1.55 * bank, 0., 1.);
    }

}
