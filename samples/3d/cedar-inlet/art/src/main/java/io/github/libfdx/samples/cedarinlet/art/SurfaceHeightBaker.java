package io.github.libfdx.samples.cedarinlet.art;

import io.github.libfdx.samples.cedarinlet.art.BakeGeometry.Facet;
import io.github.libfdx.samples.cedarinlet.art.BakeGeometry.Node;
import io.github.libfdx.samples.cedarinlet.art.BakeGeometry.Ray;
import io.github.libfdx.samples.cedarinlet.art.BakeGeometry.V;
import io.github.libfdx.samples.cedarinlet.world.CedarModels;
import io.github.libfdx.samples.cedarinlet.world.Landing;
import io.github.libfdx.samples.cedarinlet.world.SceneryMesh;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.awt.image.Raster;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.stream.IntStream;
import java.util.zip.ZipFile;

/** Registered linear heights for the shore, bark and timber material charts. */
public final class SurfaceHeightBaker {
    private static final int TILE = 512, GUTTER = 2;
    private static final int LIGHT_TILE = 256;
    private static final int TIMBER_WIDTH = 1024, STRIP_HEIGHT = 64;
    // Same physical chart as the dry bank in surface-relief.wgsl.
    private static final double PEBBLE_DEPTH = .12, PEBBLE_PERIOD = 1.54;
    private static final int[][] DIRECTIONS = {{1, 0}, {1, 1}, {0, 1}, {-1, 1},
            {-1, 0}, {-1, -1}, {0, -1}, {1, -1}};
    private static final int[] HORIZON_RADII = {1, 2, 3, 4, 5, 6, 8, 10, 13, 16, 20, 25, 31, 38, 47, 58};
    private static final String[] SCANS = {"rock_face_03", "dry_river_pebbles", "forest_floor",
            "river_small_rocks", "aerial_grass_rock", "sandy_gravel_02", "pine_bark",
            "japanese_cedar_planks", "rough_wood"};
    private static final String[] HASHES = {
            "db8c173dd33a21d6eaa1c16f1f369bde045260a10c0576016d08a3f89f97bbd6",
            "c37ab0e073991795e56aac89bc9a54ef1109cfa9dedc10b9a54d1f88b2f83bdd",
            "12f57f4a76a7ddd89107e2ed0b3b4a8a3132066c9fcb5c70e4ab44fa29b6cc49",
            "a50ac47aea8f9c7cac4c55c3e66c41d6b2ed2fc3cd205d644e2eb7261ff9dab8",
            "f8600ff2054d11c57d32ec5634b3b6b6ba3f5f1bc68366a981f0be1fe4736908",
            "696da728c842718e3e2885ff26e1dcff7f82895831e59d9cd062e6450ef52eea",
            "7b8b947aa14d02078f1bed46f7bed43a137345193e55c5403ac834870a0a5879",
            "2379172e2ecbfdd08fbe642ab043a84ac6ae50f6e5f2e703bb4f52cb8972cb5e",
            "1baffcfcf71ea1975a6aefb21a144c49c035c5bf21946fb2bb6bf1036047efec"};
    private static final int[][] TIMBER_STRIPS = {{310, 940, 1775, 3420}, {400, 1290, 2320, 3480}};
    private static final String CUT = "TreeEnd004_1K-JPG";

    public static void main(String[] args) throws Exception {
        Path scans = Path.of(args[0]);
        // Each RGB channel stores a different 512-row strip of the GPU alpha atlas.
        BufferedImage atlas = new BufferedImage(4 * TILE + TIMBER_WIDTH, TILE, BufferedImage.TYPE_INT_RGB);
        for (int i = 0; i < SCANS.length; i++) {
            String name = SCANS[i];
            Path file = verifiedFile(scans.resolve(name + ".png"), HASHES[i]);
            Raster scan = ImageIO.read(file.toFile()).getRaster();
            if (i < 7) pack(atlas, scan, i);
            else packTimber(atlas, scan, i - 7);
        }
        new NeedleLitter(scans.getParent()).displacement(atlas, 2);
        packPebbleLighting(atlas);
        packPier(atlas, Files.readAllBytes(Path.of(args[2])));
        Path cut = verifiedFile(scans.resolve(CUT + ".zip"),
                "62d1be1d9335ba970e836f0e0d184d4a129ea08cf3e291a8b1a31cb617dbde41");
        packCutEnd(atlas, cut);
        ImageIO.write(atlas, "png", Path.of(args[1]).toFile());
    }

    private static Path verifiedFile(Path file, String expected) throws Exception {
        byte[] bytes = Files.readAllBytes(file);
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        if (!hash.equals(expected)) throw new IllegalArgumentException("Unexpected scan " + file.getFileName());
        return file;
    }

    // Five free tiles after the eleven pebble-lighting channels. The gutter
    // keeps the deck separate from its neighbours through the third mip.
    private static void packPier(BufferedImage atlas, byte[] prototypes) {
        SceneryMesh dock = new SceneryMesh();
        new CedarModels(prototypes).append(dock, "dock");
        float[] vertices = dock.copyVertices();
        int stride = SceneryMesh.FLOATS;
        var casters = new ArrayList<Facet>();
        float level = (float) Landing.DECK + .002f;
        for (int i = 0; i < vertices.length; i += 3 * stride) {
            V a = corner(vertices, i), b = corner(vertices, i + stride), c = corner(vertices, i + 2 * stride);
            if (Math.max(a.z, Math.max(b.z, c.z)) > level) casters.add(new Facet(a, b, c, false));
        }
        Node tree = new Node(casters.toArray(Facet[]::new), 0, casters.size());
        int width = 5 * LIGHT_TILE, height = LIGHT_TILE, margin = 8, samples = 72;
        float[] field = new float[width * height];
        IntStream.range(0, height).parallel().forEach(y -> {
            Ray ray = new Ray();
            float across = (y + .5f - margin) / (height - 2 * margin);
            for (int x = 0; x < width; x++) {
                float along = (x + .5f - margin) / (width - 2 * margin);
                ray.origin = new V((float) (Landing.PIER_X + across * Landing.PIER_WIDTH),
                        (float) (Landing.PIER_Z + along * Landing.PIER_LENGTH), level);
                int j = y * width + x;
                double phase = j * 2.399963229728653;
                float ambient = 0;
                for (int k = 0; k < samples; k++) {
                    ray.trace(tree, BakeGeometry.floorRay(phase, k, samples));
                    ambient += Math.min(1, ray.distance / .21f);
                }
                field[j] = ambient / samples;
            }
        });
        var raster = atlas.getRaster();
        for (int y = 0; y < height; ++y) {
            for (int x = 0; x < width; ++x) {
                // Preserve the small contact patch of a single turn of rope.
                float light = .49f * field[y * width + x] + .51f * BakeGeometry.filterFloor(field, width, height, x, y);
                raster.setSample(3 * LIGHT_TILE + x, LIGHT_TILE + y, 2, Math.round(255 * light));
            }
        }
    }

    private static V corner(float[] v, int i) {
        return new V(v[i], v[i + 2], v[i + 1]);
    }

    private static void packCutEnd(BufferedImage atlas, Path archive) throws Exception {
        try (var zip = new ZipFile(archive.toFile());
             var colorFile = zip.getInputStream(zip.getEntry(CUT + "_Color.jpg"));
             var heightFile = zip.getInputStream(zip.getEntry(CUT + "_Displacement.jpg"))) {
            var color = ImageIO.read(colorFile);
            var height = ImageIO.read(heightFile).getRaster();
            int tile = TILE / 2, inner = tile - 2 * GUTTER;
            for (int y = 0; y < tile; y++) {
                for (int x = 0; x < tile; x++) {
                    double u = (x - GUTTER + .5) / inner - .5, v = (y - GUTTER + .5) / inner - .5;
                    // Extend the photographed face over the gutter so lower mips never see the black backdrop.
                    double scale = .73 * Math.min(1., .515 / Math.max(.001, Math.hypot(u, v)));
                    int sx = (int)((.50 + scale * u) * color.getWidth()), sy = (int)((.48 + scale * v) * color.getHeight());
                    int red = 0, green = 0, blue = 0, near = 0, grade = 0;
                    for (int dy = -1; dy <= 1; dy++) {
                        for (int dx = -1; dx <= 1; dx++) {
                            int rgb = color.getRGB(sx + dx, sy + dy);
                            red += rgb >> 16 & 255;
                            green += rgb >> 8 & 255;
                            blue += rgb & 255;
                            near += height.getSample(sx + dx, sy + dy, 0);
                            grade += height.getSample(sx + dx * 12, sy + dy * 12, 0);
                        }
                    }
                    int left = 3 * TILE + x;
                    var out = atlas.getRaster();
                    out.setSample(left, y, 1, (red + 4) / 9);
                    out.setSample(left + tile, y, 1, (green + 4) / 9);
                    out.setSample(left, tile + y, 1, (blue + 4) / 9);
                    out.setSample(left + tile, tile + y, 1, Math.clamp(148 + Math.round((near - grade) * .8f), 0, 255));
                }
            }
        }
    }

    private static void pack(BufferedImage atlas, Raster scan, int index) {
        int extent = TILE - 2 * GUTTER;
        for (int y = 0; y < TILE; y++) {
            double v = (Math.floorMod(y - GUTTER, extent) + .5) / extent;
            for (int x = 0; x < TILE; x++) {
                double u = (Math.floorMod(x - GUTTER, extent) + .5) / extent;
                double s = u, t = v;
                if (index == 6) {
                    s = v;
                    t = 1 - u;
                }
                atlas.getRaster().setSample(index % 4 * TILE + x, y, index / 4, heightAt(scan, s, t));
            }
        }
    }

    // Integrate a two-by-two footprint about the exact chart centre.
    // The inset makes the source centres fractional even for a 2:1 reduction.
    private static int heightAt(Raster scan, double u, double v) {
        double x = u * scan.getWidth() - 1, y = v * scan.getHeight() - 1;
        int sx = (int) Math.floor(x), sy = (int) Math.floor(y);
        double du = x - sx, dv = y - sy;
        double sum = 0;
        for (int j = 0; j < 3; j++) {
            int row = Math.floorMod(sy + j, scan.getHeight());
            double wy = j == 1 ? 1 : j == 2 ? dv : 1 - dv;
            for (int i = 0; i < 3; i++) {
                int col = Math.floorMod(sx + i, scan.getWidth());
                double wx = i == 1 ? 1 : i == 2 ? du : 1 - du;
                sum += wx * wy * scan.getSample(col, row, 0);
            }
        }
        int max = (1 << scan.getSampleModel().getSampleSize(0)) - 1;
        return (int) Math.round(sum * (255. / (4 * max)));
    }

    private static void packTimber(BufferedImage atlas, Raster scan, int wood) {
        int width = TIMBER_WIDTH - 2 * GUTTER, height = STRIP_HEIGHT - 2 * GUTTER;
        double max = (1 << scan.getSampleModel().getSampleSize(0)) - 1;
        double depth = wood == 0 ? .014 : .024;
        double gain = wood == 0 ? 14 : 3.8;
        double[] source = new double[width * height], relief = new double[source.length];
        for (int strip = 0; strip < 4; strip++) {
            double mean = 0;
            for (int y = 0; y < height; y++) {
                double across = (TIMBER_STRIPS[wood][strip] + (y + .5) * 256 / height) / 4096.;
                for (int x = 0; x < width; x++) {
                    double along = 1 - (x + .5) / width;
                    double s = across * scan.getWidth() - .5, t = along * scan.getHeight() - .5;
                    int sx = (int)Math.floor(s), sy = (int)Math.floor(t);
                    int next = Math.floorMod(sy + 1, scan.getHeight());
                    sy = Math.floorMod(sy, scan.getHeight());
                    double frac = s - sx, fy = t - Math.floor(t);
                    double h = ((1 - fy) * ((1 - frac) * scan.getSample(sx, sy, 0) + frac * scan.getSample(sx + 1, sy, 0))
                            + fy * ((1 - frac) * scan.getSample(sx, next, 0) + frac * scan.getSample(sx + 1, next, 0))) / max;
                    source[y * width + x] = h;
                    mean += h;
                }
            }
            mean /= source.length;
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    // Remove the scan's broad tilt without erasing a split or a raised growth band.
                    double grade = 0;
                    for (int dy = -12; dy <= 12; dy += 6) {
                        int row = Math.clamp(y + dy, 0, height - 1) * width;
                        for (int dx = -20; dx <= 20; dx += 10) grade += source[row + Math.floorMod(x + dx, width)];
                    }
                    grade /= 25;
                    int p = y * width + x;
                    relief[p] = Math.clamp(.63 + gain * (source[p] - grade)
                            + Math.clamp(.22 * gain * (grade - mean), -.17, .14), .035, .97);
                }
            }
            for (int y = 0; y < STRIP_HEIGHT; y++) {
                int cy = Math.clamp(y - GUTTER, 0, height - 1);
                for (int x = 0; x < TIMBER_WIDTH; x++) {
                    int cx = Math.floorMod(x - GUTTER, width);
                    double h = relief[cy * width + cx];
                    int outX = 4 * TILE + x, outY = (wood * 4 + strip) * STRIP_HEIGHT + y;
                    atlas.getRaster().setSample(outX, outY, 0, (int)Math.round(255 * h));
                    for (int side = 0; side < 2; side++) {
                        int sign = side == 0 ? 1 : -1;
                        double slope = 0;
                        for (int step = 1; step <= 18; step++) {
                            int ny = cy + sign * step;
                            if (ny < 0 || ny >= height) break;
                            slope = Math.max(slope, (relief[ny * width + cx] - h) * depth * height / (.25 * step));
                        }
                        atlas.getRaster().setSample(outX, outY, side + 1, (int)Math.round(255 * sineOfSlope(slope)));
                    }
                }
            }
        }
    }

    private static void packPebbleLighting(BufferedImage atlas) {
        int extent = TILE - 2 * GUTTER, inner = LIGHT_TILE - 2 * GUTTER;
        double[] heights = new double[extent * extent];
        double metresPerTexel = PEBBLE_PERIOD / extent;
        for (int y = 0; y < extent; y++) {
            for (int x = 0; x < extent; x++) {
                double scan = atlas.getRaster().getSample(TILE + GUTTER + x, GUTTER + y, 0) / 255.;
                heights[y * extent + x] = PEBBLE_DEPTH * Math.clamp(.5 + (scan - .60) * 1.9, 0., 1.);
            }
        }
        for (int y = 0; y < LIGHT_TILE; y++) {
            int cy = (int)((Math.floorMod(y - GUTTER, inner) + .5) * extent / inner);
            for (int x = 0; x < LIGHT_TILE; x++) {
                int cx = (int)((Math.floorMod(x - GUTTER, inner) + .5) * extent / inner);
                double center = heights[cy * extent + cx], sky = 0;
                for (int direction = 0; direction < DIRECTIONS.length; direction++) {
                    int dx = DIRECTIONS[direction][0], dy = DIRECTIONS[direction][1];
                    double step = metresPerTexel * Math.hypot(dx, dy), slope = 0;
                    for (int r : HORIZON_RADII) {
                        double neighbor = heightAt(heights, extent, cx + dx * r, cy + dy * r);
                        slope = Math.max(slope, (neighbor - center) / (r * step));
                    }
                    double elevation = sineOfSlope(slope);
                    sky += (1 - elevation * elevation) / 8;
                    writeLight(atlas, direction, x, y, elevation);
                }
                // A centimetre-wide footprint keeps the large pebble faces stable.
                // The full-resolution scan normal supplies the fine grain.
                double gx = (heightAt(heights, extent, cx + 2, cy) - heightAt(heights, extent, cx - 2, cy)) / (4 * metresPerTexel);
                double gy = (heightAt(heights, extent, cx, cy + 2) - heightAt(heights, extent, cx, cy - 2)) / (4 * metresPerTexel);
                writeLight(atlas, 8, x, y, .5 + .5 * sineOfSlope(gx));
                writeLight(atlas, 9, x, y, .5 + .5 * sineOfSlope(gy));
                writeLight(atlas, 10, x, y, sky);
            }
        }
    }

    private static double heightAt(double[] heights, int extent, int x, int y) {
        return heights[Math.floorMod(y, extent) * extent + Math.floorMod(x, extent)];
    }

    private static double sineOfSlope(double slope) {
        return slope / Math.sqrt(1 + slope * slope);
    }

    private static void writeLight(BufferedImage atlas, int index, int x, int y, double value) {
        atlas.getRaster().setSample(index % 8 * LIGHT_TILE + x, index / 8 * LIGHT_TILE + y,
                2, (int)Math.round(255 * value));
    }

}
