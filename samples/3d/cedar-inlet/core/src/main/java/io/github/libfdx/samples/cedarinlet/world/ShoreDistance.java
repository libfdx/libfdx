package io.github.libfdx.samples.cedarinlet.world;

import io.github.libfdx.graphics.water.ShorelineField;
import java.nio.ByteBuffer;

/**
 * Signed distance to the still water contour, positive offshore. The lower rows
 * of the existing height texture hold distance in RG and its gradient in BA.
 * Keep the metre-grid bed level too so hull and spray follow the same shoaling waves.
 */
final class ShoreDistance {
    private static final int ROW = 656;
    private static final float LIMIT = 12;
    private final Chart landing, north;

    ShoreDistance(ByteBuffer atlas) {
        // These rectangles and their offsets are used by bankContour in shore.wgsl.
        landing = new Chart(atlas, -128, -96, 241, 193, 624);
        north = new Chart(atlas, -148, -432, 593, 297, 0);
    }

    double metres(double x, double z) {
        var chart = z < -120 ? north : landing;
        return chart.sample(chart.field, x, z, LIMIT);
    }

    double depth(double x, double z) {
        var chart = z < -120 ? north : landing;
        return -chart.sample(chart.bed, x, z, -LIMIT);
    }

    private static final class Chart {
        final int left, top, width, height;
        final short[] field, bed;

        Chart(ByteBuffer atlas, int left, int top, int width, int height, int column) {
            this.left = left;
            this.top = top;
            this.width = width;
            this.height = height;
            field = new short[width * height];
            bed = new short[field.length];
            for (int z = 0; z < height; ++z) {
                for (int x = 0; x < width; ++x) {
                    int i = x + z * width;
                    int address = ((z + top + 512) * LakeFootprint.SIZE + x + left + 512) * 4;
                    // Elevation in units of 1/1024 m from the same texels used in bankSurface.
                    bed[i] = (short) (((atlas.get(address + 2) & 255) << 8 | (atlas.get(address + 3) & 255)) - 32768);
                }
            }
            var contour = new ShorelineField(width, height, 1, LIMIT, ShorelineField.Border.OPEN_WATER);
            contour.rebuild((x, z) -> bed[z * width + x] / 1024f, 0);
            // Quantize before deriving the gradient so CPU loads match decoded texels.
            for (int z = 0; z < height; z++) {
                for (int x = 0; x < width; x++) {
                    field[z * width + x] = (short) Math.round(contour.distance(x, z) * 1024);
                }
            }
            for (int z = 0; z < height; ++z) {
                for (int x = 0; x < width; ++x) {
                    int i = x + z * width;
                    int at = ((ROW + z) * LakeFootprint.SIZE + column + x) * 4;
                    int level = field[i] + 32768;
                    atlas.put(at, (byte) (level >> 8));
                    atlas.put(at + 1, (byte) level);
                    atlas.put(at + 2, gradient(x > 0 && x < width - 1 ? field[i + 1] - field[i - 1] : 0));
                    atlas.put(at + 3, gradient(z > 0 && z < height - 1 ? field[i + width] - field[i - width] : 0));
                }
            }
        }

        private static byte gradient(int delta) {
            return (byte) Math.clamp(128 + Math.round(delta * (120f / 2048)), 0, 255);
        }

        double sample(short[] levels, double x, double z, double outside) {
            x -= left;
            z -= top;
            if (x < 0 || z < 0 || x >= width - 1 || z >= height - 1) return outside;
            int i = (int) x + (int) z * width, j = i + width;
            double u = x - (int) x, v = z - (int) z;
            return ((levels[i] + (levels[i + 1] - levels[i]) * u) * (1 - v)
                    + (levels[j] + (levels[j + 1] - levels[j]) * u) * v) / 1024;
        }

    }

}
