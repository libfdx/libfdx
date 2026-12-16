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
import io.github.libfdx.tools.impostor.ImpostorBaker;
import java.util.Random;

import javax.imageio.ImageIO;

/**
 * Orthographic, supersampled albedo/coverage and object-normal views of the actual instanced mesh.
 */
public final class FirAtlasBaker {
    private static final int WIDTH = 96, HEIGHT = 144;
    private final BufferedImage needles, bark;

    private FirAtlasBaker(Path assets, BufferedImage bough) throws IOException {
        needles = bough;
        bark = ImageIO.read(assets.resolve("forest/pine-bark.jpg").toFile());
    }

    public static void main(String[] args) throws IOException {
        Path assets = Path.of(args[0]);
        Path art = Path.of(args[1]);
        boolean verify = args.length > 2 && args[2].equals("verify");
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
        output(foliage, assets.resolve("forest/fir-needles.png"), verify);
        FirAtlasBaker bake = new FirAtlasBaker(assets, bough);
        var models = new CedarModels(Files.readAllBytes(assets.resolve(CedarModels.FILE)));
        var atlasLayout = FirCrown.ATLAS;
        int width = WIDTH * atlasLayout.columns(), height = HEIGHT * atlasLayout.rows();
        BufferedImage color = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        BufferedImage normals = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        var renderer = new ImpostorBaker(WIDTH, HEIGHT, 3);
        var frame = new ImpostorBaker.Frame(0, 8, 0, FirCrown.CAPTURE_WIDTH, FirCrown.CAPTURE_HEIGHT, 20);
        for (FirCrown profile : FirCrown.values()) {
            SceneryMesh mesh = new SceneryMesh();
            profile.appendTo(mesh, models);
            var geometry = new ImpostorBaker.Mesh(mesh.copyVertices(), null, SceneryMesh.FLOATS, 0, 3);
            renderer.bake(atlasLayout, profile.ordinal(), frame, geometry, bake::shade, color, normals);
        }
        output(color, assets.resolve("forest/fir-crowns.png"), verify);
        output(normals, assets.resolve("forest/fir-crown-normals.png"), verify);
    }

    private static void output(BufferedImage image, Path path, boolean verify) throws IOException {
        if (!verify) {
            ImageIO.write(image, "png", path.toFile());
            return;
        }
        BufferedImage reference = ImageIO.read(path.toFile());
        if (image.getWidth() != reference.getWidth() || image.getHeight() != reference.getHeight()) {
            throw new IOException("Atlas dimensions differ for " + path);
        }
        int differences = 0;
        for (int row = 0; row < image.getHeight(); row++) {
            for (int col = 0; col < image.getWidth(); col++) {
                if (image.getRGB(col, row) != reference.getRGB(col, row)) differences++;
            }
        }
        if (differences != 0) throw new IOException(differences + " differing texels in " + path);
        System.out.println("Identical pixels in " + path.getFileName());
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

    private int shade(float[] data, int i, int j, int k, double a, double b, double c) {
        boolean leaf = data[i + 8] == SceneryMesh.PINE;
        BufferedImage map = leaf ? needles : bark;
        double u = a * data[i + 6] + b * data[j + 6] + c * data[k + 6];
        double v = a * data[i + 7] + b * data[j + 7] + c * data[k + 7];
        int shade = map.getRGB((int) ((u - Math.floor(u)) * map.getWidth()),
                (int) ((v - Math.floor(v)) * map.getHeight()));
        if ((shade >>> 24) < 51) return 0;
        return 0xff000000 | rgb(((shade >> 16) & 255) * data[i + 9] * (leaf ? .9 : 1.12),
                ((shade >> 8) & 255) * data[i + 10] * (leaf ? .96 : 1.12),
                (shade & 255) * data[i + 11] * (leaf ? .9 : 1.12));
    }

    private static int rgb(double r, double g, double b) {
        return ((int) Math.clamp(r, 0, 255) << 16)
                | ((int) Math.clamp(g, 0, 255) << 8)
                | (int) Math.clamp(b, 0, 255);
    }

}
