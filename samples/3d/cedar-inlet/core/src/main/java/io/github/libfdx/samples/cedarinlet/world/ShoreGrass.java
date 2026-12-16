package io.github.libfdx.samples.cedarinlet.world;

import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.*;

import java.util.Random;

/** Individual bowed blades around the low sedge fans. */
final class ShoreGrass {
    private final SceneryMesh mesh;
    private final LakeTerrain terrain;
    private final Random seedHeads = new Random(71381);
    private final Random seed = new Random(291388);

    ShoreGrass(SceneryMesh mesh, LakeTerrain terrain) {
        this.mesh = mesh;
        this.terrain = terrain;
    }

    void plant(AlpineShore shore) {
        for (int patch = 0; patch < 250; patch++) {
            mesh.budget.checkpoint();
            double z = -12 + seed.nextDouble() * 25;
            double x = AlpineShore.coast(z) - .27 - 9 * Math.pow(seed.nextDouble(), 1.47);
            if (patch < 65) {
                z = -7.3 + 11.4 * seed.nextDouble();
                x = Landing.trailX(z) + (seed.nextBoolean() ? 1 : -1) * (.86 + .66 * seed.nextDouble());
            }
            double stature = .128 + .145 * seed.nextDouble();
            for (int i = 0; i < 7; i++) {
                double a = x + seed.nextGaussian() * .31, b = z + seed.nextGaussian() * .42;
                double y = terrain.islandHeight(a, b);
                if (y < .18 || b < -15 || b > 14 || terrain.nearGrassRoot(a, b, .132)
                        || terrain.blocksPlant(a, b, .113, y - .052)) continue;
                double size = stature * (.54 + .66 * seed.nextDouble());
                if (b < 4.2 && b > -8.5 && Math.abs(a - Landing.trailX(b)) < 2.1) {
                    if (!Landing.onVerge(a, b, size + GroundCoverSite.WIND)) continue;
                } else if (!AlpineShore.canPlant(a, b)) continue;
                tuft(a, b, size, shore);
            }
        }
    }

    // Small colonies blossom in the gaps between sedges. Each stem and its
    // flower share a tip weight, so gusts cannot detach the flower from the stem.
    private void blossoms(double x, double z, double size, int petals) {
        double angle = seedHeads.nextDouble() * 2 * Math.PI;
        int count = 2 + seedHeads.nextInt(4);
        for (int i = 0; i < count; i++, angle += 2.4) {
            double c = Math.cos(angle), s = Math.sin(angle);
            double a = x + .041 * c, b = z + .041 * s;
            double y = terrain.islandHeight(a, b);
            double height = size * (.82 + .55 * seedHeads.nextDouble());
            double lean = .055 * seedHeads.nextDouble(), radius = .011 + .01 * seedHeads.nextDouble();
            double tx = a + c * lean, tz = b + s * lean;
            if (terrain.blocksPlant(a, b, lean + radius + .036, y - .014)
                    || terrain.islandHeight(tx, tz) > y + height - .075) continue;
            Point root = p(a, y - .007, b), bud = p(tx, y + height, tz);
            Point facing = p(c * .47, 1, s * .47).unit();
            Point side = p(-s, 0, c), up = facing.cross(side);
            for (int j = 0; j < 2; j++) {
                Point n = j == 0 ? side : p(c, 0, s);
                Point h = p(n.z(), 0, -n.x()).times(.00198);
                mesh.vertex(root.minus(h), n, 0, 1, GRASS, 0x24271b);
                mesh.vertex(root.add(h), n, 1, 1, GRASS, 0x24271b);
                mesh.vertex(bud.add(h), facing, 1, 0, GRASS, 0x495027);
                mesh.vertex(root.minus(h), n, 0, 1, GRASS, 0x24271b);
                mesh.vertex(bud.add(h), facing, 1, 0, GRASS, 0x495027);
                mesh.vertex(bud.minus(h), facing, 0, 0, GRASS, 0x495027);
            }
            Point centre = bud.add(facing.times(radius * .26));
            Point joint = bud.add(side.times(radius * .31));
            for (int j = 0; j < petals; j++) {
                double phi = 2 * Math.PI / petals;
                Point next = bud.add(side.times(radius * .31 * Math.cos(phi * (j + 1))))
                        .add(up.times(radius * .31 * Math.sin(phi * (j + 1))));
                double t = (j + .5) * phi;
                Point dir = side.times(Math.cos(t)).add(up.times(Math.sin(t)));
                Point half = dir.cross(facing).times(radius * (petals == 6 ? .225 : .147));
                Point tip = bud.add(dir.times(radius * (.8 + .23 * seedHeads.nextDouble())))
                        .add(facing.times(radius * .27));
                Point peak = tip.add(dir.times(radius * .162)).add(facing.times(radius * .154));
                Point n = facing.minus(dir.times(.29)).unit();
                int edge = petals == 6 ? 0xa06a14 : 0xa4a284;
                int glow = petals == 6 ? 0xb48221 : 0xc6c3ad;
                mesh.vertex(joint, facing, 0, 0, GRASS, 0x9e711e);
                mesh.vertex(next, facing, 0, 0, GRASS, 0x966214);
                mesh.vertex(centre, facing, 0, 0, GRASS, 0xc68925);
                mesh.vertex(joint, n, 0, 0, GRASS, 0x967233);
                mesh.vertex(next, n, 0, 0, GRASS, 0x967233);
                mesh.vertex(tip.minus(half), n, 0, 0, GRASS, edge);
                mesh.vertex(joint, n, 0, 0, GRASS, 0x967233);
                mesh.vertex(tip.minus(half), n, 0, 0, GRASS, edge);
                mesh.vertex(tip.add(half), n, 0, 0, GRASS, edge);
                mesh.vertex(tip.minus(half), n, 0, 0, GRASS, edge);
                mesh.vertex(peak, n.minus(dir.times(.34)).unit(), 0, 0, GRASS, glow);
                mesh.vertex(tip.add(half), n, 0, 0, GRASS, edge);
                joint = next;
            }
        }
    }

    private void tuft(double x, double z, double size, AlpineShore shore) {
        int start = mesh.count();
        int count = 17 + seed.nextInt(13);
        double phase = 2 * Math.PI * seed.nextDouble();
        double sun = .5 + .5 * Math.sin(x * 1.55 - z * .72 + Math.sin(z * .73));
        boolean dry = seed.nextDouble() < .13 + .44 * sun;
        int green = dry ? 0x4d401e : 0x343f1e;
        for (int i = 0; i < count; i++) {
            double t = (i + seed.nextDouble()) / count;
            double angle = phase + i * 2.39996 + .4 * seed.nextDouble();
            double dx = Math.cos(angle), dz = Math.sin(angle);
            double a = x + t * dx * .30 * size, b = z + t * dz * .30 * size;
            double y = terrain.islandHeight(a, b);
            double reach = size * (.18 + .72 * t) * (.68 + .49 * seed.nextDouble());
            double height = size * (1.06 - .75 * t * t) * (.72 + .53 * seed.nextDouble());
            double width = (.00178 + .00312 * seed.nextDouble()) * (.59 + 1.4 * size);
            Point mid = p(a + .31 * reach * dx, y + height * .73, b + .31 * reach * dz);
            Point tip = p(a + reach * dx, y + height * (1.02 - .69 * t * t), b + reach * dz);
            if (terrain.islandHeight(mid.x(), mid.z()) > mid.y() - .018
                    || terrain.islandHeight(tip.x(), tip.z()) > tip.y() - .025
                    || terrain.blocksPlant((a + tip.x()) * .5, (b + tip.z()) * .5,
                            reach * .5 + .038, y - .01)) continue;
            double clearance = terrain.windwardGround(tip.x(), tip.z(), 1) + .004;
            if (tip.y() < clearance) tip = p(tip.x(), clearance, tip.z());
            double twist = angle + 2.14 * (seed.nextDouble() - .5);
            Point side = p(-Math.sin(twist), 0, Math.cos(twist)).times(width);
            double left = terrain.islandHeight(a - side.x(), b - side.z());
            double right = terrain.islandHeight(a + side.x(), b + side.z());
            Point root = p(a, Math.min(y, Math.min(left, right)) - .004, b);
            Point normal = p(Math.cos(twist), .77, Math.sin(twist)).unit();
            Point lift = p(dx * .5, .92, dz * .5).unit();
            int fresh = green + seed.nextInt(15) * 0x010101;
            mesh.vertex(root.minus(side), normal, 0, 1, GRASS, 0x18170e);
            mesh.vertex(root.add(side), normal, 1, 1, GRASS, 0x18170e);
            mesh.vertex(mid.add(side), lift, 1, .46, GRASS, fresh);
            mesh.vertex(root.minus(side), normal, 0, 1, GRASS, 0x18170e);
            mesh.vertex(mid.add(side), lift, 1, .46, GRASS, fresh);
            mesh.vertex(mid.minus(side), lift, 0, .46, GRASS, fresh);
            mesh.vertex(mid.minus(side), lift, 0, .46, GRASS, fresh);
            mesh.vertex(mid.add(side), lift, 1, .46, GRASS, fresh);
            mesh.vertex(tip, lift, .5, 0, GRASS, fresh + 0x171611);
        }
        if (mesh.count() != start) {
            if (size >= .126 && terrain.islandHeight(x, z) > .42 && seedHeads.nextDouble() < 0.102)
                blossoms(x, z, size, seedHeads.nextBoolean() ? 6 : 9);
            terrain.reserveGrass(x, z, size);
            shore.shadeRoot(x, z, .133 + .59 * size, .109 + .61 * size);
        }
    }

}
