package io.github.libfdx.samples.cedarinlet.art;

import io.github.libfdx.samples.cedarinlet.sky.CloudSky;

import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.Random;
import javax.imageio.ImageIO;

/** Periodic cloud water content and the optical paths to each of the inlet's two suns. */
public final class CloudVolumeBaker {
    private static final int WIDTH = 256, HEIGHT = 48, TILE = WIDTH + 2;
    private static final double PERIOD = 6144, CEILING = 1150;
    private final float[] density = new float[WIDTH * WIDTH * HEIGHT];
    private final Random random = new Random(583112);

    public static void main(String[] args) throws Exception {
        new CloudVolumeBaker().bake(Path.of(args[0]));
    }

    private void bake(Path file) throws Exception {
        // A common lifting condensation level flattens the bases. Individual thermals rise
        // different distances and form a succession of smaller lobes around their tops.
        for (int z = 0; z < 5; z++) {
            for (int x = 0; x < 5; x++) {
                if (random.nextDouble() < .32) continue;
                double cx = (x + random.nextDouble()) * PERIOD / 5;
                double cz = (z + random.nextDouble()) * PERIOD / 5;
                double radius = 310 + 490 * random.nextDouble();
                double base = 35 + 145 * random.nextDouble();
                puff(cx, base + 100, cz, radius * 1.42, 180, radius * .92);
                for (int i = 0; i < 12; i++) {
                    double angle = random.nextDouble() * Math.PI * 2;
                    double reach = Math.sqrt(random.nextDouble()) * radius;
                    double tx = cx + 1.17 * Math.cos(angle) * reach, tz = cz + Math.sin(angle) * reach;
                    double width = 155 + radius * (.10 + .35 * random.nextDouble());
                    double rise = 210 + radius * (.27 + .94 * random.nextDouble()) * (1 - .43 * reach / radius);
                    puff(tx, base + rise * .44, tz, width, rise * .61, width * .89);
                    for (int k = 0; k < 9; k++) {
                        double az = random.nextDouble() * 2 * Math.PI, up = random.nextDouble();
                        double side = Math.sqrt(1 - up * up);
                        double r = width * (.17 + .30 * random.nextDouble());
                        puff(tx + width * .87 * side * Math.cos(az), base + rise * (.44 + .58 * up),
                                tz + width * .79 * side * Math.sin(az), r, r * .93, r);
                    }
                }
            }
        }
        float[] thermals = density.clone();
        for (int y = 0; y < HEIGHT; y++) {
            for (int z = 0; z < WIDTH; z++) {
                for (int x = 0; x < WIDTH; x++) {
                    int i = index(x, y, z);
                    // Shear the rising thermals and curl their edges in all three axes.
                    double dx = 8.4 * (noise(x / 16., y / 14., z / 16., 16) - .5)
                            + 2.7 * (noise(x / 4., y / 4., z / 4., 64) - .5) - .13 * y;
                    double dz = 8.2 * (noise(x / 16., y / 14. + 12, z / 16., 16) - .5)
                            + 2.8 * (noise(x / 4., y / 4. + 17, z / 4., 64) - .5);
                    double dy = 7.1 * (noise(x / 16., y / 14. - 15, z / 16., 16) - .5)
                            + 2.5 * (noise(x / 4., y / 4. - 19, z / 4., 64) - .5);
                    double mass = sample(thermals, x + dx, y + dy, z + dz);
                    if (mass <= 0) {
                        density[i] = 0;
                        continue;
                    }
                    // Adjacent cauliflower lobes share a dense core. Carve the
                    // gaps between them before integrating the sun through the bank.
                    double cell = cellular((x + .5 * dx) / 8., (y + .5 * dy) / 7., (z + .5 * dz) / 8., 32);
                    double erosion = .42 * cell + .22 * noise(x / 8., y / 7., z / 8., 32)
                            + .25 * noise(x / 4., y / 4., z / 4., 64)
                            + .11 * noise(x / 2., y / 2., z / 2., 128);
                    double base = 1 + 4 * noise(x / 32., 0, z / 32., 8) + 2.4 * noise(x / 8., 0, z / 8., 32);
                    double profile = Math.clamp((y - base) / 3.4, 0., 1.)
                            * Math.clamp((HEIGHT - 1 - y) / 4., 0., 1.);
                    density[i] = (float) (profile * Math.clamp((mass - erosion + .14) * 2.23, 0., 1.));
                }
            }
        }
        // Rays skimming the layer can follow a single altitude slice for kilometres.
        // Filter before tracing sunlight and computing clearance so all three fields
        // describe the same water. Leave the first and last levels completely clear.
        int plane = WIDTH * WIDTH;
        for (int i = plane; i < density.length - plane; i++) {
            thermals[i] = .60f * density[i] + .20f * (density[i - plane] + density[i + plane]);
        }
        System.arraycopy(thermals, plane, density, plane, density.length - 2 * plane);
        // Same world-to-volume transform as cloud-volume.wgsl. The evening layer is
        // shallow and stretched downwind; integrate its actual path to the sun.
        byte[] warm = transmission(CloudSky.AFTERNOON, .29, CloudSky.AFTERNOON_HEIGHT, .72);
        byte[] cool = transmission(CloudSky.MORNING, 0, 1, 1);
        var image = new BufferedImage(TILE * 8, TILE * (HEIGHT / 8) + 198, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < HEIGHT; y++)
            for (int z = -1; z <= WIDTH; z++)
                for (int x = -1; x <= WIDTH; x++) {
                    int i = index(x, y, z);
                    image.setRGB(y % 8 * TILE + x + 1, y / 8 * TILE + z + 1,
                            Math.round(255 * density[i]) << 16 | (warm[i] & 255) << 8 | (cool[i] & 255));
                }
        bakeErosion(image);
        bakeClearance(image);
        ImageIO.write(image, "png", file.toFile());
    }

    // The last atlas row has room for twelve 64-square slices. A Chebyshev distance in
    // 96 m bricks underestimates Euclidean clearance and permits long steps through clear air.
    private void bakeClearance(BufferedImage image) {
        int side = 64, levels = HEIGHT / 4;
        byte[] morning = clearance(.003f);
        // A filtered texel can round up by half a byte. Leave that margin below the
        // afternoon extinction threshold, including at the periodic volume edges.
        byte[] afternoon = clearance(.30f - 1f / 255);
        for (int y = 0; y < levels; y++)
            for (int z = -1; z <= side; z++)
                for (int x = -1; x <= side; x++) {
                    int i = (y * side + (z & 63)) * side + (x & 63);
                    image.setRGB((4 + y) * 66 + 1 + x, TILE * 6 + 132 + 1 + z,
                            (morning[i] << 20) | (afternoon[i] << 12));
                }
    }

    private byte[] clearance(float threshold) {
        int side = 64, levels = HEIGHT / 4;
        byte[] distance = new byte[side * side * levels];
        java.util.Arrays.fill(distance, (byte) 12);
        for (int y = 0; y < HEIGHT; y++)
            for (int z = 0; z < WIDTH; z++)
                for (int x = 0; x < WIDTH; x++)
                    if (density[index(x, y, z)] > threshold)
                        distance[((y / 4) * side + z / 4) * side + x / 4] = 0;
        for (int ring = 1; ring < 12; ring++) {
            boolean changed = false;
            for (int y = 0; y < levels; y++)
                for (int z = 0; z < side; z++)
                    for (int x = 0; x < side; x++) {
                        int i = (y * side + z) * side + x;
                        if (distance[i] < 12) continue;
                        search:
                        for (int dy = Math.max(-1, -y); dy <= Math.min(1, levels - 1 - y); dy++)
                            for (int dz = -1; dz <= 1; dz++)
                                for (int dx = -1; dx <= 1; dx++)
                                    if (distance[((y + dy) * side + ((z + dz) & 63)) * side + ((x + dx) & 63)] == ring - 1) {
                                        distance[i] = (byte) ring;
                                        changed = true;
                                        break search;
                                    }
                    }
            if (!changed) break;
        }
        return distance;
    }

    // A second, shorter-period field gives the cloud surface metre-scale turbulent detail.
    private static void bakeErosion(BufferedImage image) {
        final int side = 64;
        float[] field = new float[side * side * side];
        for (int y = 0; y < side; y++)
            for (int z = 0; z < side; z++)
                for (int x = 0; x < side; x++) {
                    double u = x / 8., v = y / 8., w = z / 8.;
                    double warp = 1.35 * (noise(u, v, w, 8) - .5);
                    double d = .68 * cellular(u + warp, v, w - warp, 8)
                            + .23 * cellular(u * 2, v * 2 + warp, w * 2, 16)
                            + .09 * cellular(u * 4, v * 4, w * 4, 32);
                    field[(y * side + z) * side + x] = (float) Math.clamp(1.32 - d * 1.48, 0., 1.);
                }
        int top = TILE * (HEIGHT / 8);
        for (int y = 0; y < side; y++)
            for (int z = -1; z <= side; z++)
                for (int x = -1; x <= side; x++) {
                    float d = detail(field, x, y, z);
                    int warm = relief(field, x, y, z, d, CloudSky.AFTERNOON);
                    int cool = relief(field, x, y, z, d, CloudSky.MORNING);
                    image.setRGB(y % 30 * 66 + 1 + x, top + y / 30 * 66 + 1 + z,
                            (Math.round(255 * d) << 16) | (warm << 8) | cool);
                }
    }

    private static double cellular(double x, double y, double z, int period) {
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y), iz = (int) Math.floor(z);
        double closest = 4;
        for (int cy = iy - 1; cy <= iy + 1; cy++)
            for (int cz = iz - 1; cz <= iz + 1; cz++)
                for (int cx = ix - 1; cx <= ix + 1; cx++) {
                    int row = Math.floorMod(cy, period);
                    double dx = cx + hash(cx, row, cz, period) - x;
                    double dy = cy + hash(cx, row + 113, cz, period) - y;
                    double dz = cz + hash(cx, row + 247, cz, period) - z;
                    closest = Math.min(closest, dx*dx + dy*dy + dz*dz);
                }
        return Math.sqrt(closest);
    }

    private static float detail(float[] field, int x, int y, int z) {
        return field[((y & 63) * 64 + (z & 63)) * 64 + (x & 63)];
    }

    private static int relief(float[] field, int x, int y, int z, float d, float[] sun) {
        float occlusion = 0;
        for (int step = 1; step <= 4; step++) {
            float ahead = detail(field, x + Math.round(step * sun[0]), y + Math.round(step * sun[1]),
                    z + Math.round(step * sun[2]));
            occlusion += (ahead - d) * (5 - step);
        }
        return Math.round(255 * Math.clamp(.5f - .15f * occlusion, 0, 1));
    }

    private void puff(double cx, double cy, double cz, double rx, double ry, double rz) {
        double dx = PERIOD / WIDTH, dy = CEILING / (HEIGHT - 1);
        for (int y = Math.max(0, (int) ((cy - ry) / dy)); y <= Math.min(HEIGHT - 1, (cy + ry) / dy); y++)
            for (int z = (int) Math.floor((cz - rz) / dx); z <= (cz + rz) / dx; z++)
                for (int x = (int) Math.floor((cx - rx) / dx); x <= (cx + rx) / dx; x++) {
                    double u = (x * dx - cx) / rx, v = (y * dy - cy) / ry, w = (z * dx - cz) / rz;
                    int i = index(x, y, z);
                    density[i] = Math.max(density[i], (float) (1 - u*u - v*v - w*w));
                }
    }

    private static double sample(float[] field, double x, double y, double z) {
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y), iz = (int) Math.floor(z);
        double u = x - ix, v = y - iy, w = z - iz, value = 0;
        for (int k = 0; k < 8; k++) {
            int a = k & 1, b = k >> 1 & 1, c = k >> 2;
            if (iy + b >= 0 && iy + b < HEIGHT) {
                value += field[index(ix + a, iy + b, iz + c)]
                        * (a == 1 ? u : 1 - u) * (b == 1 ? v : 1 - v) * (c == 1 ? w : 1 - w);
            }
        }
        return value;
    }

    private static int index(int x, int y, int z) {
        return (y * WIDTH + (z & 255)) * WIDTH + (x & 255);
    }

    private static double hash(int x, int y, int z, int period) {
        int v = (Math.floorMod(x, period) * 374761393 + Math.floorMod(z, period) * 668265263 + y * 1274126177);
        v = (v ^ (v >>> 13)) * 1274126177;
        return ((v ^ (v >>> 16)) >>> 8) / 16777216.;
    }

    private static double noise(double x, double y, double z, int period) {
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y), iz = (int) Math.floor(z);
        double u = x - ix, v = y - iy, w = z - iz;
        u *= u * (3 - 2*u); v *= v * (3 - 2*v); w *= w * (3 - 2*w);
        double sum = 0;
        for (int k = 0; k < 8; k++) {
            int a = k & 1, b = k >> 1 & 1, c = k >> 2;
            sum += (a == 1 ? u : 1-u) * (b == 1 ? v : 1-v) * (c == 1 ? w : 1-w) * hash(ix+a, iy+b, iz+c, period);
        }
        return sum;
    }

    private byte[] transmission(float[] sun, double erosion, double heightScale, double windScale) {
        byte[] result = new byte[density.length];
        double path = CEILING * heightScale / (HEIGHT - 1) / sun[1];
        double dx = windScale * sun[0] * path * WIDTH / PERIOD, dz = sun[2] * path * WIDTH / PERIOD;
        int ix = (int) Math.floor(dx), iz = (int) Math.floor(dz);
        double u = dx - ix, v = dz - iz;
        float[] above = new float[WIDTH * WIDTH], layer = above.clone();
        for (int y = HEIGHT - 1; y >= 0; y--) {
            for (int z = 0; z < WIDTH; z++)
                for (int x = 0; x < WIDTH; x++) {
                    int i = index(x,y,z), px = x + ix, pz = z + iz;
                    double depth = (1-v)*((1-u)*above[index(px,0,pz)] + u*above[index(px+1,0,pz)])
                            + v*((1-u)*above[index(px,0,pz+1)] + u*above[index(px+1,0,pz+1)]);
                    double local = Math.max(0, density[i] - erosion) / (1 - erosion) * path;
                    layer[z*WIDTH+x] = (float) (depth + local);
                    result[i] = (byte) Math.round(255 * Math.exp(-.0028*(depth + .5*local)));
                }
            float[] swap = above; above = layer; layer = swap;
        }
        // Filter the transmitted light as well. The low afternoon sun travels
        // several horizontal voxels between neighbouring altitude samples.
        int plane = WIDTH * WIDTH;
        for (int i = 0; i < plane; i++) {
            int previous = result[i] & 255;
            for (int j = i + plane; j < result.length - plane; j += plane) {
                int center = result[j] & 255;
                result[j] = (byte) ((previous + 3 * center + (result[j + plane] & 255) + 2) / 5);
                previous = center;
            }
        }
        return result;
    }

}
