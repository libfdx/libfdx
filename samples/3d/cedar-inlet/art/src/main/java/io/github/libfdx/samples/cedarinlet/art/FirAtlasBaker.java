package io.github.libfdx.samples.cedarinlet.art;

import io.github.libfdx.samples.cedarinlet.world.CedarModels;
import io.github.libfdx.samples.cedarinlet.world.FirCrown;
import io.github.libfdx.samples.cedarinlet.world.SceneryMesh;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Line2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Random;

import javax.imageio.ImageIO;

/**
 * Orthographic, supersampled albedo/coverage and object-normal views of the actual instanced mesh.
 */
public final class FirAtlasBaker {
    private static final int WIDTH = 144, HEIGHT = 216, SS = 3, W = WIDTH * SS, H = HEIGHT * SS;
    private final int[] color = new int[W * H], normal = new int[W * H];
    private final float[] depth = new float[W * H];
    private final BufferedImage needles, bark;

    private FirAtlasBaker(Path assets, BufferedImage bough) throws IOException {
        needles = bough;
        bark = ImageIO.read(assets.resolve("forest/pine-bark.jpg").toFile());
    }

    public static void main(String[] args) throws IOException {
        Path assets = Path.of(args[0]);
        Path art = Path.of(args[1]);
        BufferedImage bough = bough(ImageIO.read(art.resolve("materials/fir/fir-shoot.png").toFile()));
        BufferedImage foliage = new BufferedImage(1024, 2304, BufferedImage.TYPE_INT_ARGB);
        Graphics2D atlas = foliage.createGraphics();
        try {
            atlas.drawImage(bough, 0, 0, null);
            atlas.drawImage(ImageIO.read(art.resolve("materials/understory/understory.png").toFile()), 0, 768, null);
            atlas.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            BufferedImage sprays = ImageIO.read(art.resolve("models/sedge/shore-sedge.png").toFile());
            int[][] cutouts = {{78, 20, 547, 658}, {683, 121, 1218, 657},
                               {18, 745, 600, 1168}, {608, 839, 1239, 1150}};
            BufferedImage[] leaves = new BufferedImage[cutouts.length];
            for (int i = 0; i < cutouts.length; i++) {
                int[] crop = cutouts[i];
                leaves[i] = sprays.getSubimage(crop[0], crop[1], crop[2] - crop[0], crop[3] - crop[1]);
                int x = (i % 2) * 256, y = 1536 + (i / 2) * 256;
                atlas.drawImage(sprays, x + 3, y + 3, x + 253, y + 253,
                        crop[0], crop[1], crop[2], crop[3], null);
            }
            atlas.drawImage(ImageIO.read(art.resolve("models/sedge/shore-sedge-top.png").toFile()), 516, 1540, 504, 504, null);
            for (int i = 0; i < 4; i++) atlas.drawImage(sedgeFan(leaves, i), i * 256, 2048, null);
        } finally {
            atlas.dispose();
        }
        ImageIO.write(foliage, "png", assets.resolve("forest/fir-needles.png").toFile());
        FirAtlasBaker bake = new FirAtlasBaker(assets, bough);
        var models = new CedarModels(Files.readAllBytes(assets.resolve(CedarModels.FILE)));
        var profiles = FirCrown.values();
        int width = WIDTH * FirCrown.AZIMUTHS * FirCrown.ATLAS_COLUMNS;
        int height = HEIGHT * FirCrown.ELEVATIONS * ((profiles.length + FirCrown.ATLAS_COLUMNS - 1) / FirCrown.ATLAS_COLUMNS);
        BufferedImage color = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        BufferedImage normals = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (FirCrown profile : profiles) {
            SceneryMesh mesh = new SceneryMesh();
            models.append(mesh, profile.model);
            float[] vertices = mesh.copyVertices();
            for (int v = 0; v < FirCrown.AZIMUTHS * FirCrown.ELEVATIONS; v++) {
                bake.view(vertices, profile.ordinal(), v, color, normals);
            }
        }
        ImageIO.write(color, "png", assets.resolve("forest/fir-crowns.png").toFile());
        ImageIO.write(normals, "png", assets.resolve("forest/fir-crown-normals.png").toFile());
    }

    // Pack several separately rooted sprays into each fan. The bank mesh bends and
    // interleaves these fans, so fewer triangles are needed for the same leaf density.
    private static BufferedImage sedgeFan(BufferedImage[] leaves, int variant) {
        var fan = new BufferedImage(256, 256, BufferedImage.TYPE_INT_ARGB);
        var g = fan.createGraphics();
        double[] roots = {.50, .05, .46, .46};
        var variation = new Random(4781 + 137 * variant);
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            int count = variant == 1 || variant == 2 ? 6 : 8;
            for (int i = 0; i < count; i++) {
                int chart = variant == 3 && i % 2 == 0 ? 3 : (i + variant) % 3;
                var leaf = leaves[chart];
                double x = 128 + 38 * (variation.nextDouble() - .5), y = 242 + 6 * variation.nextDouble();
                double height = (i < 3 ? 184 : 108) + (i < 3 ? 42 : 78) * variation.nextDouble();
                double width = (chart == 1 ? 95 : 166) * (.73 + .32 * variation.nextDouble());
                double lean = (variant - 1.5) * .042 + .29 * (variation.nextDouble() - .5);
                var pose = AffineTransform.getTranslateInstance(x, y);
                pose.rotate(lean);
                pose.scale(((i & 1) == 0 ? width : -width) / leaf.getWidth(), height / leaf.getHeight());
                pose.translate(-roots[chart] * leaf.getWidth(), -leaf.getHeight());
                g.drawImage(leaf, pose, null);
            }
        } finally {
            g.dispose();
        }
        return fan;
    }

    // The mesh carries curved boughs. The photograph is one year's shoot, so branchlets
    // need several overlapping generations of it before projecting onto that mesh.
    private static BufferedImage bough(BufferedImage source) {
        BufferedImage out = new BufferedImage(1024, 768, BufferedImage.TYPE_INT_ARGB);
        BufferedImage shoot = source.getSubimage(0, 0, source.getWidth(), (int) (source.getHeight() * .93));
        Graphics2D g = out.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            Random rng = new Random(78233);
            stem(g, 8, 382, 900, 379, 5);
            for (int i = 0; i < 12; i++) {
                for (int side = -1; side <= 1; side += 2) {
                    double t = (i + .3 + .42 * rng.nextDouble()) / 12.;
                    double x = 26 + 837 * t, y = 382 - 4 * t;
                    double reach = (.73 + .22 * rng.nextDouble()) * (1 - .66 * t);
                    double dx = 235 * reach, dy = side * (70 + 202 * Math.sin(Math.PI * t)) * reach;
                    stem(g, x, y, x + dx, y + dy, 2.6 * reach);
                    double angle = Math.atan2(dy, dx);
                    for (int j = 1; j <= 6; j++) {
                        double u = j / 7.;
                        double turn = ((j & 1) == 0 ? 1 : -1) * (.49 + .28 * rng.nextDouble());
                        twig(g, shoot, x + dx*u, y + dy*u, angle + turn,
                                (110 + 43 * rng.nextDouble()) * (1 - .38 * u) * reach);
                    }
                    twig(g, shoot, x + dx*.80, y + dy*.80, angle, 103 * reach);
                }
            }
            twig(g, shoot, 851, 379, -.03, 167);
        } finally {
            g.dispose();
        }
        // Glaucous older needles and warmer new growth at each spray tip.
        for (int y = 0; y < out.getHeight(); y++) for (int x = 0; x < out.getWidth(); x++) {
            int argb = out.getRGB(x, y), alpha = argb >>> 24;
            if (alpha == 0) continue;
            int r = (argb >> 16) & 255, green = (argb >> 8) & 255, b = argb & 255;
            if (green <= r) continue;
            double tip = x / (double) out.getWidth(), value = .27 * r + .58 * green + .15 * b;
            out.setRGB(x, y, alpha << 24 | rgb(.70 * r + (.28 + .06 * tip) * value,
                    .70 * green + (.24 + .035 * tip) * value, .61 * b + (.46 - .08 * tip) * value));
        }
        return out;
    }

    private static void stem(Graphics2D g, double x, double y, double endX, double endY, double width) {
        g.setColor(new Color(81, 67, 45));
        g.setStroke(new BasicStroke((float) width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(x, y, endX, endY));
    }

    private static void twig(Graphics2D g, BufferedImage shoot, double x, double y, double angle, double length) {
        var pose = AffineTransform.getTranslateInstance(x, y);
        pose.rotate(angle);
        pose.scale(length / shoot.getWidth(), length / shoot.getWidth());
        pose.translate(-.018 * shoot.getWidth(), -.53 * shoot.getHeight());
        g.drawImage(shoot, pose, null);
    }

    private void view(float[] data, int profile, int view, BufferedImage colors, BufferedImage normals) {
        Arrays.fill(depth, Float.NEGATIVE_INFINITY);
        Arrays.fill(color, 0);
        int azimuth = view % FirCrown.AZIMUTHS, elevationRow = view / FirCrown.AZIMUTHS;
        double angle = azimuth * 2 * Math.PI / FirCrown.AZIMUTHS, cs = Math.cos(angle), sn = Math.sin(angle);
        double elevation = Math.toRadians((elevationRow - 2) * 37.5),
                up = Math.cos(elevation),
                tilt = Math.sin(elevation);
        double[] x = new double[3], y = new double[3], z = new double[3];
        for (int i = 0; i < data.length; i += 36) {
            for (int k = 0; k < 3; k++) {
                int p = i + 12 * k;
                x[k] = W * (.5 + (cs * data[p] - sn * data[p + 2]) / FirCrown.CAPTURE_WIDTH);
                double toward = sn * data[p] + cs * data[p + 2];
                y[k] = H * (.5 - (up * (data[p + 1] - 8) - tilt * toward) / FirCrown.CAPTURE_HEIGHT);
                z[k] = up * toward + tilt * (data[p + 1] - 8);
            }
            double det = (x[1] - x[0]) * (y[2] - y[0]) - (y[1] - y[0]) * (x[2] - x[0]);
            if (Math.abs(det) < 1e-6) continue;
            int left = (int) Math.max(0, Math.min(x[0], Math.min(x[1], x[2]))),
                    top = (int) Math.max(0, Math.min(y[0], Math.min(y[1], y[2])));
            int right = (int) Math.min(W - 1, Math.max(x[0], Math.max(x[1], x[2]))),
                    bottom = (int) Math.min(H - 1, Math.max(y[0], Math.max(y[1], y[2])));
            boolean leaf = data[i + 8] == SceneryMesh.PINE;
            BufferedImage map = leaf ? needles : bark;
            for (int row = top; row <= bottom; row++)
                for (int col = left; col <= right; col++) {
                    double sx = col + .5 - x[0], sy = row + .5 - y[0];
                    double b = (sx * (y[2] - y[0]) - sy * (x[2] - x[0])) / det,
                            c = ((x[1] - x[0]) * sy - (y[1] - y[0]) * sx) / det,
                            a = 1 - b - c;
                    if (a < 0 || b < 0 || c < 0) continue;
                    int pixel = row * W + col;
                    float distance = (float) (a * z[0] + b * z[1] + c * z[2]);
                    if (distance <= depth[pixel]) continue;
                    double u = channel(data, i + 6, a, b, c), v = channel(data, i + 7, a, b, c);
                    int shade =
                            map.getRGB(
                                    (int) ((u - Math.floor(u)) * map.getWidth()),
                                    (int) ((v - Math.floor(v)) * map.getHeight()));
                    if ((shade >>> 24) < 51) continue;
                    depth[pixel] = distance;
                    double nx = channel(data, i + 3, a, b, c),
                            ny = channel(data, i + 4, a, b, c),
                            nz = channel(data, i + 5, a, b, c),
                            len = Math.sqrt(nx * nx + ny * ny + nz * nz);
                    normal[pixel] =
                            rgb(
                                    127.5 + 127.5 * nx / len,
                                    127.5 + 127.5 * ny / len,
                                    127.5 + 127.5 * nz / len);
                    color[pixel] =
                            0xff000000
                                    | rgb(
                                            ((shade >> 16) & 255)
                                                    * data[i + 9]
                                                    * (leaf ? .9 : 1.12),
                                            ((shade >> 8) & 255)
                                                    * data[i + 10]
                                                    * (leaf ? .96 : 1.12),
                                            (shade & 255) * data[i + 11] * (leaf ? .9 : 1.12));
                }
        }
        for (int row = 0; row < HEIGHT; row++)
            for (int col = 0; col < WIDTH; col++) {
                int n = 0, r = 0, g = 0, b = 0, nx = 0, ny = 0, nz = 0;
                double surfaceDepth = 0;
                for (int dy = 0; dy < SS; dy++)
                    for (int dx = 0; dx < SS; dx++) {
                        int i = (row * SS + dy) * W + col * SS + dx, v = color[i], m = normal[i];
                        if (v == 0) continue;
                        n++;
                        r += (v >> 16) & 255;
                        g += (v >> 8) & 255;
                        b += v & 255;
                        nx += (m >> 16) & 255;
                        ny += (m >> 8) & 255;
                        nz += m & 255;
                        surfaceDepth += .5 + depth[i] / 20.;
                    }
                if (n == 0) continue;
                int alpha = (255 * n / (SS * SS)) << 24,
                        x0 = ((profile % FirCrown.ATLAS_COLUMNS) * FirCrown.AZIMUTHS + azimuth) * WIDTH + col,
                        y0 = ((profile / FirCrown.ATLAS_COLUMNS) * FirCrown.ELEVATIONS + elevationRow) * HEIGHT + row;
                colors.setRGB(x0, y0, alpha | rgb(r / n, g / n, b / n));
                // All four channels are coverage weighted so the complete surface record
                // can be linearly filtered across texels, mip levels and view angles.
                int samples = SS * SS;
                int depthByte = (int) Math.round(255 * surfaceDepth / samples);
                normals.setRGB(x0, y0, (depthByte << 24) | rgb(nx / samples, ny / samples, nz / samples));
            }
    }

    private static double channel(float[] d, int i, double a, double b, double c) {
        return a * d[i] + b * d[i + 12] + c * d[i + 24];
    }

    private static int rgb(double r, double g, double b) {
        return ((int) Math.clamp(r, 0, 255) << 16)
                | ((int) Math.clamp(g, 0, 255) << 8)
                | (int) Math.clamp(b, 0, 255);
    }

}
