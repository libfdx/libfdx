package io.github.libfdx.samples.cedarinlet.art;

import io.github.libfdx.samples.cedarinlet.world.MountainBasin;
import io.github.libfdx.samples.cedarinlet.world.ForestStands;
import io.github.libfdx.samples.cedarinlet.world.LakeTerrain;
import io.github.libfdx.samples.cedarinlet.world.SceneryMesh;
import io.github.libfdx.samples.cedarinlet.world.ShoreStones;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/** Forest habitat in the orthoimage and sky obstruction from the resulting planted stands. */
public final class BasinCoverBaker {
    public static void main(String[] args) throws Exception {
        Path directory = Path.of(args[0]);
        BufferedImage image = ImageIO.read(directory.resolve("terrain/basin.jpg").toFile());
        int side = MountainBasin.COVER_SIDE, width = image.getWidth(), height = image.getHeight();
        byte[] cover = new byte[side * side];
        for (int z = 0; z < side; z++)
            for (int x = 0; x < side; x++) {
                int total = 0;
                double sum = 0;
                for (int j = z * height / side; j < (z + 1) * height / side; j++)
                    for (int i = x * width / side; i < (x + 1) * width / side; i++) {
                        int rgb = image.getRGB(i, j);
                        int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
                        // Red scree, blue water and neutral snow cannot seed conifer stands.
                        double green = Math.min((g - r) / (g + 12.), (g - b) / (g + 12.));
                        sum += Math.clamp((green - .006) * 10, 0., 1.);
                        total++;
                    }
                cover[z * side + x] = (byte) Math.round(255 * sum / total);
            }
        Files.write(directory.resolve("terrain/basin-cover.bin"), cover);
        bakeCanopy(directory.resolve("terrain"), cover);
    }

    private static void bakeCanopy(Path terrain, byte[] habitat) throws Exception {
        var lake = new LakeTerrain();
        var stands = new ForestStands(lake);
        var stones = new ShoreStones(Files.readAllBytes(terrain.resolve("shore-stones.glb")),
                Files.readAllBytes(terrain.resolve("driftwood.glb")), stands);
        MountainBasin.build(new SceneryMesh(), Files.readAllBytes(terrain.resolve("elevation.bin")),
                Files.readAllBytes(terrain.resolve("basin-ridges.bin")), habitat, stands, stones, lake);
        int side = ImageIO.read(terrain.resolve("basin-relief.jpg").toFile()).getWidth();
        double metres = (MountainBasin.SAMPLES - 1) * MountainBasin.SPACING / side;
        float[] depth = new float[side * side];
        stands.visitPlantedFirs((root, height) -> {
            double cx = (root.x() * MountainBasin.COS - root.z() * MountainBasin.SIN) / metres + (side - 1) * .5;
            double cy = (root.x() * MountainBasin.SIN + root.z() * MountainBasin.COS) / metres + (side - 1) * .5;
            // Low sky is obstructed beyond the drip line. Include the texel footprint for small trees.
            double radius = Math.hypot(.74 * height / metres, .60);
            for (int y = Math.max(0, (int) Math.ceil(cy - radius)); y <= Math.min(side - 1, cy + radius); y++) {
                for (int x = Math.max(0, (int) Math.ceil(cx - radius)); x <= Math.min(side - 1, cx + radius); x++) {
                    double r2 = ((x - cx) * (x - cx) + (y - cy) * (y - cy)) / (radius * radius);
                    double w = Math.max(0, 1. - r2);
                    depth[y * side + x] += (float) (1.28 * w * w);
                }
            }
        });
        var mask = new BufferedImage(side, side, BufferedImage.TYPE_BYTE_GRAY);
        byte[] samples = ((java.awt.image.DataBufferByte) mask.getRaster().getDataBuffer()).getData();
        for (int i = 0; i < depth.length; i++) samples[i] = (byte) Math.round(255 * (1 - Math.exp(-depth[i])));
        ImageIO.write(mask, "png", terrain.resolve("basin-canopy.png").toFile());
    }

}
