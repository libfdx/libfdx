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
    private static final int WIDTH = 96, HEIGHT = 144, SS = 3, W = WIDTH * SS, H = HEIGHT * SS;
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
        int width = WIDTH * (FirCrown.POLE_COLUMN + 1);
        int height = HEIGHT * FirCrown.ELEVATIONS * ((profiles.length + FirCrown.ATLAS_COLUMNS - 1) / FirCrown.ATLAS_COLUMNS);
        BufferedImage color = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        BufferedImage normals = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (FirCrown profile : profiles) {
            SceneryMesh mesh = new SceneryMesh();
            profile.appendTo(mesh, models);
            float[] vertices = mesh.copyVertices();
            int column = (profile.ordinal() % FirCrown.ATLAS_COLUMNS) * FirCrown.AZIMUTHS;
            int row = (profile.ordinal() / FirCrown.ATLAS_COLUMNS) * FirCrown.ELEVATIONS;
            for (int j = 0; j < FirCrown.ELEVATIONS; j++) {
                double elevation = FirCrown.elevation(j);
                for (int i = 0; i < FirCrown.AZIMUTHS; i++) {
                    bake.view(vertices, column + i, row + j, i * 2 * Math.PI / FirCrown.AZIMUTHS,
                            elevation, color, normals);
                }
            }
            bake.view(vertices, FirCrown.POLE_COLUMN, 2 * profile.ordinal(), 0, -Math.PI / 2, color, normals);
            bake.view(vertices, FirCrown.POLE_COLUMN, 2 * profile.ordinal() + 1, 0, Math.PI / 2, color, normals);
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
            // The ridge of the mesh goes through the centre of the chart. The
            // first pixel must touch the parent and later sprays attach along it.
            double x = 0, y = 384;
            for (int joint = 0; joint < 25; joint++) {
                double t = (joint + .65 + .58 * rng.nextDouble()) / 25.;
                double nextX = 18 + 836 * t, nextY = 384 + (rng.nextDouble() - .5) * 3;
                stem(g, x, y, nextX, nextY, 6.4 - 4.6 * t);
                x = nextX;
                y = nextY;
                double reach = (.68 + .32 * rng.nextDouble()) * (1 - .63 * t);
                double side = (joint & 1) == 0 ? -1 : 1;
                double width = 44 + 244 * Math.sin(Math.PI * t);
                branchlet(g, shoot, rng, x, y, 235 * reach, side * width * reach, reach);
                if (joint > 1 && rng.nextDouble() < .66) {
                    twig(g, shoot, x, y, -side * (.18 + .24 * rng.nextDouble()), 125 * reach);
                }
            }
            twig(g, shoot, x, y, -.03, 1019 - x);
            // One annual shoot in the unused corner above the bough chart.
            g.drawImage(shoot, 8, 8, 176, 109, null);
            // An opaque sample for the fully modeled needles. Leave a filtering
            // gutter around their exact UV even when the twig photograph changes.
            g.setColor(new Color(78, 88, 58));
            g.fillRect((int) (FirCrown.NEEDLE_U * out.getWidth()) - 4,
                    (int) (FirCrown.NEEDLE_V * out.getHeight()) - 4, 8, 8);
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

    // A branchlet curves towards the light. New shoots grow on alternate sides
    // of its local tangent with a smaller terminal bud in line with the tip.
    private static void branchlet(Graphics2D g, BufferedImage shoot, Random rng, double x, double y,
                                  double dx, double dy, double reach) {
        int shoots = 5 + rng.nextInt(3);
        double bow = (.12 + .24 * rng.nextDouble()) * dy;
        double angle = 0;
        for (int j = 1; j <= shoots; j++) {
            double u = j / (shoots + .74);
            double s = (j - 1.) / (shoots + .74);
            double endX = x + dx * (u - s);
            double endY = y + (dy + bow * (1 - u - s)) * (u - s);
            stem(g, x, y, endX, endY, (3.5 - 2.0 * u) * reach);
            angle = Math.atan2(endY - y, endX - x);
            x = endX;
            y = endY;
            double turn = ((j & 1) == 0 ? 1 : -1) * (.33 + .56 * rng.nextDouble());
            twig(g, shoot, x, y, angle + turn, (104 + 65 * rng.nextDouble()) * (1 - .39 * u) * reach);
        }
        twig(g, shoot, x, y, angle, 102 * reach);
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
        pose.translate(-.029 * shoot.getWidth(), -.554 * shoot.getHeight());
        g.drawImage(shoot, pose, null);
    }

    private void view(float[] data, int tileX, int tileY, double angle, double elevation,
                      BufferedImage colors, BufferedImage normals) {
        Arrays.fill(depth, Float.NEGATIVE_INFINITY);
        Arrays.fill(color, 0);
        double cs = Math.cos(angle), sn = Math.sin(angle);
        double up = Math.cos(elevation), tilt = Math.sin(elevation);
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
                // Weight both maps by the same coverage before filtering across texels,
                // mip levels and view directions. The shader divides once after blending.
                int samples = SS * SS, half = samples / 2;
                int alpha = ((255 * n + half) / samples) << 24;
                int x0 = tileX * WIDTH + col, y0 = tileY * HEIGHT + row;
                colors.setRGB(x0, y0, alpha | rgb((r + half) / samples, (g + half) / samples, (b + half) / samples));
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
