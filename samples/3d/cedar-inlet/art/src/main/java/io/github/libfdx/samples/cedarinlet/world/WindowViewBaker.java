package io.github.libfdx.samples.cedarinlet.world;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import javax.imageio.ImageIO;

import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.*;

/** Project the landing trees into depth layers facing the windows, using their actual leaf cutouts. */
public final class WindowViewBaker {
    private static final int WIDTH = 1024, HEIGHT = 448, SAMPLES = 2;
    private static final int SKY = 2 * HEIGHT, HORIZON = 256;
    private static final int W = WIDTH * SAMPLES, H = HEIGHT * SAMPLES;
    private static final double[] PLANES = {4.2, 9.2, 21.};

    private record Tree(Point root, int first) {}

    private record View(Point center, double nx, double nz, double span, double focus) {}

    // Same order and axes as the glass shader. Use a common plane across each facade.
    private static final View[] VIEWS = {
        new View(p(Warehouse.X + 8.75, 5.6, (Warehouse.FRONT + Warehouse.BACK) * .5), 1, 0, 36, 11),
        new View(p(Warehouse.X - 15, 4.85, Warehouse.FRONT), 0, -1, 15, 5),
        new View(Boathouse.world(-4, 3.14, -7.2), Math.cos(Boathouse.YAW), -Math.sin(Boathouse.YAW), 10, 2.5),
        new View(Boathouse.world(-10, 3.14, -7.2), -Math.cos(Boathouse.YAW), Math.sin(Boathouse.YAW), 10, 2.5)
    };

    private final byte[][] masks = new byte[VIEWS.length * PLANES.length][W * H];
    private final BufferedImage foliage;
    private final double[] x = new double[3], y = new double[3], u = new double[3], v = new double[3];

    private WindowViewBaker(Path assets) throws IOException {
        foliage = ImageIO.read(assets.resolve("forest/fir-needles.png").toFile());
    }

    public static void main(String[] args) throws IOException {
        var assets = Path.of(args[0]);
        var baker = new WindowViewBaker(assets);
        var atlas = baker.survey(assets);
        ImageIO.write(atlas, "png", Path.of(args[1]).toFile());
    }

    private BufferedImage survey(Path assets) throws IOException {
        var terrain = assets.resolve("terrain");
        var lake = new LakeTerrain();
        var forest = new ForestStands(lake, new FirLayout(Files.readAllBytes(assets.resolve(FirLayout.FILE))));
        var stones = new ShoreStones(Files.readAllBytes(terrain.resolve("shore-stones.glb")),
                Files.readAllBytes(terrain.resolve("driftwood.glb")), forest);
        var basin = new SceneryMesh();
        MountainBasin.build(basin, Files.readAllBytes(terrain.resolve("elevation.bin")),
                Files.readAllBytes(terrain.resolve("basin-ridges.bin")),
                Files.readAllBytes(terrain.resolve("basin-cover.bin")), forest, stones, lake);
        basin.extendBasin(lake, forest);
        var ground = new SceneryMesh();
        new AlpineShore(ground, stones).groundSurface();
        ground.survey(lake, 0, true);
        var trunks = new ArrayList<Tree>();
        var shore = new SceneryMesh();
        new AlpineShore(shore, stones).forest(forest, (root, first) -> trunks.add(new Tree(root, first * FLOATS)));
        OpeningScene.plantOuterBank(lake, forest, OpeningBudget.UNLIMITED);
        float[] data = shore.copyVertices();
        for (int i = 0; i < trunks.size(); i++) {
            var tree = trunks.get(i);
            int end = i + 1 < trunks.size() ? trunks.get(i + 1).first : data.length;
            draw(tree.root, data, tree.first, end);
        }
        var models = new CedarModels(Files.readAllBytes(assets.resolve(CedarModels.FILE)));
        var crowns = new float[FirCrown.FORMS.length][];
        int largest = 0;
        for (var form : FirCrown.FORMS) {
            var prototype = new SceneryMesh();
            form.appendTo(prototype, models);
            crowns[form.ordinal()] = prototype.copyVertices();
            largest = Math.max(largest, crowns[form.ordinal()].length);
        }
        float[] transformed = new float[largest];
        forest.visitFirSites(t -> {
            if (Math.hypot(t.root().x() + 14, t.root().z() - 8) < 69) instance(t, crowns[t.form()], transformed);
        });
        var atlas = pack();
        skyline(atlas, lake, forest);
        return atlas;
    }

    private void instance(ForestStands.Placement tree, float[] prototype, float[] data) {
        Point root = tree.root();
        double c = tree.rotationX(), s = tree.rotationY(), scale = tree.scale();
        double stand = FirCrown.stand(root), width = FirCrown.spread(stand, c);
        double lx = FirCrown.leanX(stand, c), lz = FirCrown.leanZ(stand, s);
        System.arraycopy(prototype, 0, data, 0, prototype.length);
        for (int j = 0; j < prototype.length; j += FLOATS) {
            double a = prototype[j], h = prototype[j + 1], b = prototype[j + 2];
            data[j] = (float) (root.x() + scale * (width * (c * a - s * b) + lx * h));
            data[j + 1] = (float) (root.y() + scale * h);
            data[j + 2] = (float) (root.z() + scale * (width * (s * a + c * b) + lz * h));
        }
        draw(root, data, 0, prototype.length);
    }

    // Keep each trunk and crown together so that the layers cannot shear a branch in two.
    private void draw(Point root, float[] data, int first, int end) {
        for (int row = 0; row < VIEWS.length; row++) {
            var wall = VIEWS[row];
            var eye = wall.center;
            double depth = (root.x() - eye.x()) * wall.nx + (root.z() - eye.z()) * wall.nz;
            if (depth <= 0 || depth > 45) continue;
            int layer = depth < 6.4 ? 0 : depth < 14.2 ? 1 : 2;
            // The hall faces a narrow strip of bank. The office looks past
            // the yard to trees concentrated 7.25 m east of its centre.
            if (row == 0) layer = Math.min(layer, 1);
            if (row == 1) layer = Math.max(layer, 1);
            double plane = PLANES[layer];
            double breadth = wall.span + 5 * plane;
            if (row == 0) breadth *= .5;
            if (row == 1) breadth *= .59;
            double offset = row == 1 ? 7.25 : 0;
            int width = row < 2 ? W / 2 : W;
            double factor = (wall.focus + plane) / (wall.focus + depth);
            double side = (root.x() - eye.x()) * wall.nz - (root.z() - eye.z()) * wall.nx;
            if (Math.abs(side * factor + offset) - 10 * factor > .5 * breadth) continue;
            byte[] mask = masks[row * PLANES.length + layer];
            for (int i = first; i < end; i += 3 * FLOATS) {
                for (int k = 0; k < 3; k++) {
                    int j = i + k * FLOATS;
                    double t = (data[j] - eye.x()) * wall.nz - (data[j + 2] - eye.z()) * wall.nx;
                    x[k] = width * (.5 + (t * factor + offset) / breadth);
                    y[k] = H * ((24 - eye.y() - (data[j + 1] - eye.y()) * factor) / 26.);
                    // Remove the per-vertex wind payload from the mature branches.
                    u[k] = data[j + 6] - 16. * Math.floor(data[j + 6] / 16.);
                    v[k] = data[j + 7];
                }
                rasterize(mask, width, data[i + 8] == PINE);
            }
        }
    }

    private void rasterize(byte[] mask, int width, boolean leaf) {
        int left = Math.max(0, (int) Math.min(x[0], Math.min(x[1], x[2])));
        int right = Math.min(width - 1, (int) Math.max(x[0], Math.max(x[1], x[2])));
        int top = Math.max(0, (int) Math.min(y[0], Math.min(y[1], y[2])));
        int bottom = Math.min(H - 1, (int) Math.max(y[0], Math.max(y[1], y[2])));
        double ax = x[1] - x[0], ay = y[1] - y[0], bx = x[2] - x[0], by = y[2] - y[0];
        double det = ax * by - bx * ay;
        if (Math.abs(det) < 1e-6 || left > right || top > bottom) return;
        for (int j = top; j <= bottom; j++) {
            for (int i = left; i <= right; i++) {
                int pixel = j * W + i;
                if (mask[pixel] != 0) continue;
                double dx = i + .5 - x[0], dy = j + .5 - y[0];
                double b = (dx * by - dy * bx) / det, c = (dy * ax - dx * ay) / det;
                double a = 1 - b - c;
                if (a < 0 || b < 0 || c < 0) continue;
                if (leaf) {
                    double s = a * u[0] + b * u[1] + c * u[2], t = a * v[0] + b * v[1] + c * v[2];
                    int sx = (int) ((s - Math.floor(s)) * foliage.getWidth());
                    int sy = (int) ((t - Math.floor(t)) * (foliage.getHeight() / 3));
                    if (foliage.getRGB(sx, sy) >>> 24 < 51) continue;
                }
                mask[pixel] = 1;
            }
        }
    }

    // One angular strip for the whole landing. Trace the surveyed ground in
    // increasing range. Store terrain (R) and trees (B) independently for
    // the scene controls. Green measures the haze on the way to the first hit.
    private static void skyline(BufferedImage image, LakeTerrain lake, ForestStands forest) {
        // Duplicate an edge gutter on either side of the +/-pi meridian.
        int columns = WIDTH - 64;
        int start = SKY;
        int bottom = image.getHeight() - 1;
        double step = Math.PI * 2 / columns;
        for (int x = 32; x < WIDTH - 32; x++) {
            double a = step * (x - 32 + .5) - Math.PI;
            double dx = Math.sin(a), dz = Math.cos(a);
            int row = bottom;
            for (double d = 69; d < 12500; d += Math.clamp(d * .005, 1., 17.)) {
                double elevation = lake.plantingHeight(d * dx - 14, d * dz + 8) - 4.5;
                if (elevation <= -999) continue;
                int line = skyRow(elevation, d);
                int haze = haze(d);
                while (row >= start && row >= line) image.setRGB(x, row--, 0xffff0000 | haze << 8);
            }
        }
        forest.visitPlantedFirs((root, height) -> {
            double x = root.x() + 14, z = root.z() - 8;
            double d = Math.hypot(x, z);
            if (d < 69 || d > 3250) return;
            double center = (Math.atan2(x, z) + Math.PI) / step;
            double radius = Math.atan(.25 * height / d) / step;
            double base = root.y() - 4.5;
            int low = Math.min(bottom, skyRow(base, d));
            int haze = haze(d);
            for (int k = (int) Math.floor(center - radius); k <= (int) (center + radius); k++) {
                double extent = Math.clamp(1. - Math.abs(k + .5 - center) / (radius + .5), 0., 1.);
                int top = Math.max(start, skyRow(base + height * (.17 + .83 * extent), d));
                int c = Math.floorMod(k, columns) + 32;
                for (int j = top; j <= low; j++) {
                    int rgb = image.getRGB(c, j);
                    if ((rgb & 0xff00ff) != 0 && (rgb >> 8 & 255) < haze - 2) continue;
                    image.setRGB(c, j, (rgb & 0xff0000) | haze << 8 | 0xff0000ff);
                }
            }
        });
        for (int y = start; y <= bottom; y++) {
            for (int col = 0; col < 32; col++) {
                image.setRGB(col, y, image.getRGB(col + columns, y));
                image.setRGB(col + 32 + columns, y, image.getRGB(col + 32, y));
            }
        }
    }

    private static int haze(double distance) {
        return (int) Math.round(255 * (1 - Math.exp(-distance / 3700.)));
    }

    private static int skyRow(double elevation, double distance) {
        return SKY + (int) Math.round(HORIZON * (.57 - elevation / Math.hypot(distance, elevation)) / .64);
    }

    private int coverage(int row, int layer, int i, int j) {
        byte[] mask = masks[row * PLANES.length + layer];
        int area = 0;
        for (int y = j * SAMPLES; y < (j + 1) * SAMPLES; y++) {
            for (int x = i * SAMPLES; x < (i + 1) * SAMPLES; x++) area += mask[y * W + x];
        }
        int samples = SAMPLES * SAMPLES;
        return (area * 255 + samples / 2) / samples;
    }

    // RGB are the cottage views. The freight house looks across a narrower
    // stand from each wall. Its two depths share alpha across the two halves.
    private BufferedImage pack() {
        var atlas = new BufferedImage(WIDTH, SKY + HORIZON, BufferedImage.TYPE_INT_ARGB);
        for (int row = 0; row < 2; row++) {
            for (int j = 0; j < HEIGHT; j++) {
                for (int i = 0; i < WIDTH; i++) {
                    int side = i / (WIDTH / 2);
                    int color = 255 - coverage(row, row + side, i % (WIDTH / 2), j);
                    for (int layer = 0; layer < PLANES.length; layer++)
                        color = color << 8 | coverage(2 + row, layer, i, j);
                    atlas.setRGB(i, row * HEIGHT + j, color);
                }
            }
        }
        for (int j = SKY; j < SKY + HORIZON; j++) {
            for (int i = 0; i < WIDTH; i++) atlas.setRGB(i, j, 0xff000000);
        }
        return atlas;
    }

}
