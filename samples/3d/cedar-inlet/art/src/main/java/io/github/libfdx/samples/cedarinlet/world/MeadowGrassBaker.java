package io.github.libfdx.samples.cedarinlet.world;

import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/** Bake rooted grass stands on the same surveyed triangles, rocks and tree positions used during play. */
public final class MeadowGrassBaker {
    public static void main(String[] args) throws Exception {
        Path terrain = Path.of(args[0]);
        var lake = new LakeTerrain();
        var layout = new FirLayout(Files.readAllBytes(terrain.getParent().resolve(FirLayout.FILE)));
        var forest = new ForestStands(lake, layout);
        var mesh = new SceneryMesh();
        var stones = new ShoreStones(Files.readAllBytes(terrain.resolve("shore-stones.glb")),
                Files.readAllBytes(terrain.resolve("driftwood.glb")), forest);
        MountainBasin.build(mesh, Files.readAllBytes(terrain.resolve("elevation.bin")),
                Files.readAllBytes(terrain.resolve("basin-ridges.bin")), Files.readAllBytes(terrain.resolve("basin-cover.bin")),
                forest, stones, lake);
        BasinTalusBaker.bake(lake, terrain.resolve("basin-talus.bin"));
        var canopy = ImageIO.read(terrain.resolve("basin-canopy.png").toFile());
        int side = canopy.getWidth();
        byte[] shade = (byte[]) canopy.getRaster().getDataElements(0, 0, side, side, null);
        var planter = new MeadowPatches.Planter();
        var contacts = new Contacts();
        int blocks = 0, stands = 0;
        double half = (MountainBasin.SAMPLES - 1) * MountainBasin.SPACING * .5;
        int limit = (int) Math.ceil(half * (Math.abs(MountainBasin.COS) + Math.abs(MountainBasin.SIN)) / MeadowPatches.METRES);
        try (var out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(terrain.resolve("meadow-grass.bin"))))) {
            out.writeInt(MeadowPatches.MAGIC);
            for (int z = -limit; z < limit; z++) for (int x = -limit; x < limit; x++) {
                if (MeadowPatches.local(x, z)) continue;
                planter.grow(lake, x, z, shade, side);
                if (planter.count == 0) continue;
                out.writeShort(x); out.writeShort(z); out.writeShort(planter.count);
                float low = Float.POSITIVE_INFINITY, high = -low;
                for (int i = 0; i < planter.count; i++) {
                    float h = planter.poses[i * 6 + 1];
                    low = Math.min(low, h); high = Math.max(high, h);
                }
                out.writeShort((int) Math.floor(low)); out.writeShort((int) Math.ceil(high));
                out.write(planter.mask);
                contacts.write(out, lake, planter, x, z);
                stands += planter.count;
                blocks++;
            }
        }
        System.out.println(stands + " grass stands in " + blocks + " terrain blocks");
    }

    // Adjacent roots usually share a surveyed triangle. Store its plane once
    // and reconstruct height at the original jittered root, even on a cold camera turn.
    private static final class Contacts {
        private final float[] planes = new float[256 * 3];
        private final byte[] indices = new byte[256];
        private final double[] support = new double[3];

        void write(DataOutputStream out, LakeTerrain lake, MeadowPatches.Planter planter, int bx, int bz) throws IOException {
            int count = 0;
            for (int i = 0; i < planter.count; i++) {
                int at = i * 6;
                float x = planter.poses[at], z = planter.poses[at + 2];
                double y = lake.grassPlane(x, z, support);
                float gx = storedGrade(support[0]), gz = storedGrade(support[1]);
                double dx = (double)x - bx * MeadowPatches.METRES, dz = (double)z - bz * MeadowPatches.METRES;
                float base = (float)(y - dx * gx - dz * gz);
                int j = 0;
                while (j < count && (planes[3 * j] != gx || planes[3 * j + 1] != gz
                        || Math.abs(planes[3 * j + 2] - base) > .00003f)) j++;
                if (j == count) {
                    planes[3 * j] = gx;
                    planes[3 * j + 1] = gz;
                    planes[3 * j + 2] = base;
                    count++;
                }
                if (Math.abs(planes[3 * j + 2] + dx * gx + dz * gz - y) > .0001
                        || Math.round(gx * 512) + 1024 + 2048 * (Math.round(gz * 512) + 1024) != planter.poses[at + 5])
                    throw new IllegalStateException("Grass contact lost precision at " + x + ", " + z + " height "
                            + (planes[3 * j + 2] + dx * gx + dz * gz - y) + " grade " + gx + ", " + gz);
                indices[i] = (byte) j;
            }
            out.writeByte(count - 1);
            for (int i = 0; i < count * 3; i++) out.writeFloat(planes[i]);
            if (count > 16) out.write(indices, 0, planter.count);
            else for (int i = 0; i < planter.count; i += 2) {
                int next = i + 1 < planter.count ? indices[i + 1] : 0;
                out.writeByte(indices[i] | next << 4);
            }
        }

        private float storedGrade(double grade) {
            float stored = (float) grade;
            int rounded = Math.round(stored * 512);
            long planted = Math.round(grade * 512);
            if (rounded == planted) return stored;
            return rounded > planted ? Math.nextDown(stored) : Math.nextUp(stored);
        }

    }

}
