package io.github.libfdx.samples.cedarinlet.world;

import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.*;

import java.util.Random;

/** Willow and low broadleaf shoots on the raised banks of the landing. */
final class ShoreShrub {
    private final LakeTerrain terrain;
    private final SceneryMesh mesh;
    private final Random growth = new Random(471829);

    ShoreShrub(SceneryMesh mesh, LakeTerrain terrain) {
        this.mesh = mesh;
        this.terrain = terrain;
    }

    Point plant(double x, double z, double size, Random scatter) {
        Point root = root(x, z);
        boolean willow = growth.nextDouble() < Math.clamp(.7 - .31 * height(x, z), .22, .77);
        double summer = growth.nextDouble();
        double turn = 2 * Math.PI * growth.nextDouble();
        int first = mesh.count();
        for (int shoot = 0; shoot < 7; shoot++) {
            double azimuth = turn + shoot * 2.4 + .88 * scatter.nextDouble();
            double scale = size * (.58 + .53 * scatter.nextDouble());
            if (root == null) continue;
            Point dir = p(Math.cos(azimuth), 0, Math.sin(azimuth));
            double reach = scale * (.26 + .56 * growth.nextDouble());
            double climb = scale * (.59 + .55 * growth.nextDouble()) * (willow ? 1.13 : .88);
            double dx = dir.x() * reach, dz = dir.z() * reach;
            double lateral = scale * (growth.nextDouble() - .5) * .38;
            double rise = Math.max(climb, .09 + height(root.x() + dx, root.z() + dz) - root.y());
            Point node = root.add(p(dx * .58 + dir.z() * lateral, rise * .43, dz * .58 - dir.x() * lateral));
            Point end = root.add(p(dx, rise, dz));
            if (node.y() <= height(node.x(), node.z()) + .02 || blocked(root, node) || blocked(node, end)) continue;
            double radius = .011 * scale + .001;
            int bark = willow ? 0x76644c : 0x765541;
            mesh.taperedTimber(root, node, radius, .61 * radius, 3, BARK, bark);
            mesh.taperedTimber(node, end, .65 * radius, .001, 3, BARK, bark);
            int leaves = 7 + growth.nextInt(5);
            for (int leaf = 0; leaf < leaves; leaf++) {
                double t = .12 + .88 * (leaf + growth.nextDouble() * .64) / leaves;
                Point base = t < .43 ? root.add(node.minus(root).times(t / .43))
                        : node.add(end.minus(node).times((t - .43) / .57));
                double angle = azimuth + leaf * 2.44 + growth.nextDouble() * .93;
                double length = scale * (.12 + .15 * Math.sin(Math.PI * t)) * (.76 + .51 * growth.nextDouble());
                leaf(base, t, angle, length, willow, summer);
            }
        }
        return first == mesh.count() ? null : root;
    }

    private Point root(double x, double z) {
        double angle = 2 * Math.PI * growth.nextDouble();
        for (int i = 0; i < 9; i++, angle += 2.39996) {
            double a = x + i * .082 * Math.cos(angle), b = z + i * .082 * Math.sin(angle);
            if (!AlpineShore.canPlant(a, b) || terrain.blocksPlant(a, b, .068)
                    || terrain.nearGrassRoot(a, b, .11)) continue;
            double y = height(a, b);
            if (y > .14) return p(a, y - .021, b);
        }
        return null;
    }

    private double height(double x, double z) {
        return terrain.islandHeight(x, z);
    }

    private boolean blocked(Point a, Point b) {
        return terrain.blocksPlant((a.x() + b.x()) * .5, (a.z() + b.z()) * .5,
                .016 + .5 * Math.hypot(a.x() - b.x(), a.z() - b.z()), Math.min(a.y(), b.y()));
    }

    private void leaf(Point base, double t, double angle, double length, boolean narrow, double summer) {
        double width = narrow ? .122 : .212;
        double lift = .58 * growth.nextDouble() + .54 * t - .45;
        double arch = (.12 + .15 * growth.nextDouble()) * length;
        double roll = .43 - .86 * growth.nextDouble();
        Point axis = p(Math.cos(angle), lift, Math.sin(angle)).unit();
        Point side = p(-axis.z(), roll, axis.x()).unit();
        Point up = side.cross(axis).unit();
        Point tip = base.add(axis.times(length));
        double bend = .15 * length * (growth.nextDouble() - .5);
        Point ridge = base.add(axis.times(.5 * length)).add(up.times(arch)).add(side.times(bend));
        double half = length * width * (.77 + .52 * growth.nextDouble());
        Point a = base.add(axis.times(.26 * length)).add(up.times(.55 * arch)).add(side.times(.68 * bend));
        Point b = base.add(axis.times(.73 * length)).add(up.times(.54 * arch)).add(side.times(.72 * bend));
        Point acrossA = side.times(half), acrossB = side.times(.79 * half);
        Point edgeMid = ridge.minus(up.times(.34 * arch));
        Point shoulder = side.times(1.164 * half);
        double reach = Math.hypot(tip.x() - base.x(), tip.z() - base.z()) * .5 + 1.24 * half + .018;
        double low = Math.min(tip.y(), base.y()) - .41 * half;
        if (terrain.blocksPlant((base.x() + tip.x()) * .5, (base.z() + tip.z()) * .5, reach, low)
                || !clear(tip) || !clear(base) || !clear(ridge)
                || !clear(edgeMid.add(shoulder)) || !clear(edgeMid.minus(shoulder))
                || !clear(a.add(acrossA)) || !clear(a.minus(acrossA))
                || !clear(b.add(acrossB)) || !clear(b.minus(acrossB))) return;
        // The free tip travels furthest. Curl it up just enough to clear both
        // ends of the flutter in vegetationPose, even across a bank crease.
        double y = tip.y();
        for (int sign = -1; sign <= 1; sign += 2) {
            double travel = .014 * sign;
            double bank = height(tip.x() + travel * VegetationWind.EAST, tip.z() + travel * VegetationWind.NORTH);
            y = Math.max(y, bank - .58 * travel + .001);
        }
        if (y > tip.y()) tip = p(tip.x(), y, tip.z());
        double age = .56 * growth.nextDouble() + .44 * summer;
        double gain = (.66 + .31 * t) * (.689 + .324 * growth.nextDouble());
        int pigment = ((int) ((46 + 47 * age) * gain) << 16) | ((int) ((76 + 23 * age) * gain) << 8)
                | (int) ((narrow ? 48 : 26 + 14 * age) * gain);
        int vein = pigment + 0x12100a;
        // U runs from 2 at the fixed petiole to 3 at the free tip. V spans the blade.
        Point startNormal = up.minus(axis.times(.56)).unit();
        Point tipNormal = up.add(axis.times(.54)).unit();
        for (int edge = -1; edge <= 1; edge += 2) {
            Point mid = a.add(acrossA.times(edge)), end = b.add(acrossB.times(edge));
            Point arc = edgeMid.add(shoulder.times(edge));
            Point n = up.add(side.times(edge * .37));
            Point lowN = n.minus(axis.times(.31)).unit(), highN = n.add(axis.times(.35)).unit();
            double v = .5 + edge * .5;
            mesh.vertex(base, startNormal, 2, .5, GRASS, pigment);
            mesh.vertex(mid, lowN, 2.26, v, GRASS, pigment);
            mesh.vertex(ridge, up, 2.5, .5, GRASS, vein);
            mesh.vertex(mid, lowN, 2.26, v, GRASS, pigment);
            mesh.vertex(arc, n.unit(), 2.5, v, GRASS, pigment);
            mesh.vertex(ridge, up, 2.5, .5, GRASS, vein);
            mesh.vertex(arc, n.unit(), 2.5, v, GRASS, pigment);
            mesh.vertex(end, highN, 2.73, v, GRASS, pigment);
            mesh.vertex(ridge, up, 2.5, .5, GRASS, vein);
            mesh.vertex(ridge, up, 2.5, .5, GRASS, vein);
            mesh.vertex(end, highN, 2.73, v, GRASS, pigment);
            mesh.vertex(tip, tipNormal, 3, .5, GRASS, pigment);
        }
    }

    private boolean clear(Point p) {
        return p.y() >= height(p.x(), p.z()) + .018;
    }

}
