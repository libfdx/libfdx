package io.github.libfdx.samples.cedarinlet.world;

import java.nio.ByteBuffer;
import java.util.Arrays;

/**
 * Signed distance to the still water contour, positive offshore. The lower rows
 * of the existing height texture hold distance in RG and its gradient in BA.
 * Keep only the distance on the CPU for the boat and water contacts.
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
        return (z < -120 ? north : landing).sample(x, z);
    }

    private static final class Chart {
        final int left, top, width, height;
        final short[] field;

        Chart(ByteBuffer atlas, int left, int top, int width, int height, int column) {
            this.left = left;
            this.top = top;
            this.width = width;
            this.height = height;
            field = new short[width * height];
            float[] d = new float[field.length];
            Arrays.fill(d, LIMIT);
            for (int z = 0; z < height; ++z) {
                for (int x = 0; x < width; ++x) {
                    int i = x + z * width;
                    int address = ((z + top + 512) * LakeFootprint.SIZE + x + left + 512) * 4;
                    // Temporarily retain elevation in millimetres to seed fractional crossings.
                    field[i] = (short) (((atlas.get(address + 2) & 255) << 8 | (atlas.get(address + 3) & 255)) - 32768);
                    if (x > 0) seed(d, i, i - 1);
                    if (z > 0) seed(d, i, i - width);
                }
            }
            // Two chamfer sweeps. The chart borders lie in deep water.
            for (int pass = 0; pass < 2; ++pass) {
                int step = pass == 0 ? 1 : -1;
                for (int z = 1; z < height - 1; ++z) {
                    int row = (pass == 0 ? z : height - 1 - z) * width;
                    for (int x = 1; x < width - 1; ++x) {
                        int i = row + (pass == 0 ? x : width - 1 - x);
                        int j = i - step * width;
                        d[i] = Math.min(d[i], Math.min(1 + Math.min(d[i - step], d[j]),
                                1.414214f + Math.min(d[j - 1], d[j + 1])));
                    }
                }
            }
            for (int i = 0; i < d.length; ++i) {
                if (field[i] > 0) d[i] = -d[i];
            }
            for (int z = 0; z < height; ++z) {
                for (int x = 0; x < width; ++x) {
                    int i = x + z * width;
                    float value = LIMIT;
                    if (x > 0 && x < width - 1 && z > 0 && z < height - 1) {
                        // Round sharp turns at the metre scale without moving straight stretches.
                        value = .5f * d[i] + .125f * (d[i - 1] + d[i + 1] + d[i - width] + d[i + width]);
                    }
                    field[i] = (short) Math.round(value * 1024);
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

        private void seed(float[] d, int i, int j) {
            if ((field[i] > 0) == (field[j] > 0)) return;
            float fraction = (float) field[i] / (field[i] - field[j]);
            d[i] = Math.min(d[i], fraction);
            d[j] = Math.min(d[j], 1 - fraction);
        }

        private static byte gradient(int delta) {
            return (byte) Math.clamp(128 + Math.round(delta * (120f / 2048)), 0, 255);
        }

        double sample(double x, double z) {
            x -= left;
            z -= top;
            if (x < 0 || z < 0 || x >= width - 1 || z >= height - 1) return LIMIT;
            int i = (int) x + (int) z * width, j = i + width;
            double u = x - (int) x, v = z - (int) z;
            return ((field[i] + (field[i + 1] - field[i]) * u) * (1 - v)
                    + (field[j] + (field[j + 1] - field[j]) * u) * v) / 1024;
        }

    }

}
