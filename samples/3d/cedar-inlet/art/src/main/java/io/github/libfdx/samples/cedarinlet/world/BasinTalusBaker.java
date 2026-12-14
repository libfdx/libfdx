package io.github.libfdx.samples.cedarinlet.world;

import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Random;

/** Boulder trains on exposed slopes, scattered erratics and their smaller downhill fragments. */
final class BasinTalusBaker {
    private record Stone(int shape, int x, int z, float y, int size, int angle, int gx, int gz) {}

    static void bake(LakeTerrain lake, Path file) throws IOException {
        var random = new Random();
        var stones = new ArrayList<Stone>();
        var plane = new double[3];
        int total = 0;
        try (var out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(file)))) {
            out.writeInt(BasinTalus.MAGIC);
            for (int bz = -BasinTalus.LIMIT; bz < BasinTalus.LIMIT; bz++) {
                for (int bx = -BasinTalus.LIMIT; bx < BasinTalus.LIMIT; bx++) {
                    stones.clear();
                    for (int iz = 0; iz < 3; iz++) for (int ix = 0; ix < 3; ix++) {
                        int cx = bx * 3 + ix, cz = bz * 3 + iz;
                        random.setSeed((cx * 0x4f9939f508L) ^ (cz * 0x1ef1565bd5L) ^ 0x6a7e42L);
                        double x = (cx + random.nextDouble()) * 64, z = (cz + random.nextDouble()) * 64;
                        double y = lake.grassPlane(x, z, plane), grade = Math.hypot(plane[0], plane[1]);
                        if (y < 3 || y > 1380 || grade > 1.95) continue;
                        double exposed = 1 - lake.meadowSoil(x, z, y) * Math.max(0., 1. - .70 * grade);
                        double belt = .5 + .29 * Math.sin(.011 * x + .015 * z + 1.9 * Math.sin(.005 * z))
                                + .20 * Math.cos(.024 * z - .008 * x);
                        if (random.nextDouble() > (.18 + .62 * exposed) * (.55 + .76 * belt)) continue;
                        double size = (.86 + 5.4 * Math.pow(random.nextDouble(), 1.65)) * (.88 + .73 * exposed);
                        double fall = Math.atan2(-plane[1], -plane[0]);
                        place(lake, bx, bz, stones, random, plane, x, z, size);
                        int pieces = 3 + random.nextInt(8);
                        for (int i = 0; i < pieces; i++) {
                            double angle = fall + (random.nextDouble() - .5) * (2.3 + 3.4 / (1 + 5 * grade));
                            double reach = size * (1.4 + 4.2 * random.nextDouble()) + 2.4 * i;
                            place(lake, bx, bz, stones, random, plane, x + reach * Math.cos(angle),
                                    z + reach * Math.sin(angle), size * (.075 + .48 * Math.pow(random.nextDouble(), 1.7)));
                        }
                    }
                    if (stones.isEmpty()) continue;
                    total += stones.size();
                    out.writeShort(bx); out.writeShort(bz);
                    for (int shape = 0; shape < BasinTalus.SHAPES; shape++) {
                        int count = 0;
                        for (var s : stones) if (s.shape == shape) count++;
                        out.writeShort(count);
                        for (var s : stones) if (s.shape == shape) {
                            out.writeShort(s.x); out.writeShort(s.z); out.writeFloat(s.y); out.writeShort(s.size);
                            out.writeByte(s.angle); out.writeShort(s.gx); out.writeShort(s.gz);
                        }
                    }
                }
            }
        }
        System.out.println(total + " persistent basin rocks");
        lake.talus = new BasinTalus(Files.readAllBytes(file));
    }

    private static void place(LakeTerrain lake, int bx, int bz, ArrayList<Stone> stones, Random random,
            double[] plane, double x, double z, double size) {
        int metres = BasinTalus.METRES;
        int packedSize = (int) Math.round(size * 256);
        double radius = BasinTalus.RADIUS * (packedSize / 256.) + .01;
        double localX = x - bx * metres, localZ = z - bz * metres;
        if (localX < radius || localZ < radius || localX + radius >= metres || localZ + radius >= metres) return;
        if (MeadowPatches.local((int) Math.floor(x / MeadowPatches.METRES), (int) Math.floor(z / MeadowPatches.METRES))) return;
        int u = (int) Math.round(localX * 65536 / metres), v = (int) Math.round(localZ * 65536 / metres);
        // Query the exact same quantized centre that the game loads.
        x = (bx + u / 65536f) * metres; z = (bz + v / 65536f) * metres;
        double height = lake.rockBase(x, z, radius, plane);
        // A smaller fragment can still settle on a narrow shelf at the original site.
        for (int retry = 0; !Double.isFinite(height) && retry < 2; retry++) {
            packedSize = (int) Math.round(packedSize * .65);
            radius = BasinTalus.RADIUS * (packedSize / 256.) + .01;
            height = lake.rockBase(x, z, radius, plane);
        }
        if (!Double.isFinite(height) || height < 1 + radius || height > 1380 || lake.blocksPlant(x, z, radius)) return;
        for (var other : stones) {
            double dx = (u - other.x) * (metres / 65536.), dz = (v - other.z) * (metres / 65536.);
            double gap = radius + BasinTalus.RADIUS * other.size / 256.;
            if (dx * dx + dz * dz < gap * gap) return;
        }
        stones.add(new Stone(random.nextInt(BasinTalus.SHAPES), u, v, (float) height,
                packedSize, random.nextInt(256),
                (int) Math.round(plane[0] * 512), (int) Math.round(plane[1] * 512)));
    }

}
