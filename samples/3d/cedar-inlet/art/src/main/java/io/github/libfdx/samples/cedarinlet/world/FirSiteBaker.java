package io.github.libfdx.samples.cedarinlet.world;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.function.ObjDoubleConsumer;

import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.*;

/** Fit the instanced trees against the soil, freight house and each other once when baking the forest. */
public final class FirSiteBaker {
    private static final double CLEARANCE = .123;
    private record Branch(Point point, double sway) {}

    private record Stem(Point root, float scale, Stem next) {}

    private final HashMap<Integer, Stem> stems = new HashMap<>();
    private final ArrayList<ForestStands.Placement> basin = new ArrayList<>();
    private final LakeTerrain lake = new LakeTerrain();
    private final ForestStands forest = new ForestStands(lake);
    private final double[] plane = new double[3];
    private final float[][] crowns = new float[FirCrown.FORMS.length][];
    private final Branch[][] tips = new Branch[FirCrown.FORMS.length][];
    private final ArrayList<Edit> corrections = new ArrayList<>();
    private SoilSurface horizon;

    private FirSiteBaker() {}

    // Report only the primary basin to the registered canopy image. The
    // landing and horizon extension are outside that survey.
    public static void bake(Path assets, ObjDoubleConsumer<Point> canopy) throws IOException {
        var baker = new FirSiteBaker();
        var models = new CedarModels(Files.readAllBytes(assets.resolve(CedarModels.FILE)));
        for (var form : FirCrown.FORMS) baker.contactPoints(form, models);
        baker.survey(assets);
        var trees = new ArrayList<ForestStands.Placement>();
        baker.forest.visitFirSites(trees::add);
        trees.sort(Comparator.comparingDouble(ForestStands.Placement::scale).reversed()
                .thenComparingDouble(t -> t.root().x()).thenComparingDouble(t -> t.root().z()));
        trees.forEach(baker::place);
        byte[] data = baker.pack();
        var layout = new FirLayout(data);
        long placed = trees.stream().filter(tree -> layout.lookup(tree.root()) >= 0).count();
        if (placed != baker.corrections.size()) throw new IllegalStateException("Ambiguous fir indices");
        for (var tree : baker.basin) {
            int code = layout.lookup(tree.root());
            canopy.accept(code < FirLayout.MOVED ? tree.root() : layout.root(code), 16. * tree.scale());
        }
        Files.write(assets.resolve(FirLayout.FILE), data);
    }

    private void survey(Path assets) throws IOException {
        var source = assets.resolve("terrain");
        var stones = new ShoreStones(Files.readAllBytes(source.resolve("shore-stones.glb")),
                Files.readAllBytes(source.resolve("driftwood.glb")), forest);
        var mesh = new SceneryMesh();
        MountainBasin.build(mesh, Files.readAllBytes(source.resolve("elevation.bin")),
                Files.readAllBytes(source.resolve("basin-ridges.bin")),
                Files.readAllBytes(source.resolve("basin-cover.bin")), forest, stones, lake);
        forest.visitFirSites(basin::add);
        int first = mesh.count();
        mesh.extendBasin(lake, forest);
        horizon = SoilSurface.from(mesh.copyVertices(), first, mesh.count(), MountainBasin.MATERIAL, 55);
        var landing = new SceneryMesh();
        new AlpineShore(landing, stones).groundSurface();
        landing.survey(lake, 0, true);
        new AlpineShore(new SceneryMesh(), stones).forest(forest);
        OpeningScene.plantOuterBank(lake, forest, OpeningBudget.UNLIMITED);
    }

    private void contactPoints(FirCrown form, CedarModels models) {
        var mesh = new SceneryMesh();
        form.appendTo(mesh, models);
        float[] v = mesh.copyVertices();
        crowns[form.ordinal()] = v;
        var low = new HashSet<Point>();
        for (int i = 0; i < v.length; i += FLOATS) {
            double radius = Math.hypot(v[i], v[i + 2]);
            // Above this cone the widest, leaning crown clears a 1.6 grade,
            // allowing for wind. The trunk itself must enter the ground.
            if (v[i + 1] > 2.38 * radius + .75 || (v[i + 8] != PINE && radius <= .50)) continue;
            low.add(p(v[i], v[i + 1], v[i + 2]));
        }
        tips[form.ordinal()] = low.stream().sorted(Comparator.comparingDouble(
                p -> p.y() / Math.hypot(p.x(), p.z()))).map(pt -> new Branch(pt,
                VegetationWind.bend(16, pt.y(), Math.hypot(pt.x(), pt.z())))).toArray(Branch[]::new);
    }

    private static int cell(Point p) {
        return (int) Math.floor(p.x() / 4) * 32768 + (int) Math.floor(p.z() / 4);
    }

    private boolean room(Point p, float size) {
        int bin = cell(p);
        for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) {
            for (Stem t = stems.get(bin + i * 32768 + j); t != null; t = t.next) {
                double dx = p.x() - t.root.x(), dz = p.z() - t.root.z();
                double gap = .38 * (size + t.scale);
                if (dx * dx + dz * dz < gap * gap) return false;
            }
        }
        return true;
    }

    // Larger trees have first claim on their original sites. A correction
    // cannot move the random sequence in any subsequent part of the basin.
    private void place(ForestStands.Placement tree) {
        Point origin = tree.root();
        Point root = origin;
        double angle = Math.atan2(tree.rotationY(), tree.rotationX());
        int choice = -1;
        for (int step = 0; step < 1600; step++) {
            if (step != 0) {
                // Fan out from a fused trunk. Only trees on a sheer face
                // should need to look further than a few metres for a ledge.
                angle += 2.39996322972865;
                double radius = step <= 36 ? .45 * Math.sqrt(step) : 2.7 + (step - 36) * .09;
                float x = (float) (origin.x() + radius * Math.cos(angle));
                float z = (float) (origin.z() + radius * Math.sin(angle));
                double y = lake.plantingHeight(x, z);
                if (y < -999) y = horizon.height(x, z);
                if (y < .55 || y > 735 || Landing.reserved(x, z, .8) || AlpineShore.inBuilding(x, z)) continue;
                root = p(x, y, z);
            }
            if (!room(root, tree.scale())) continue;
            if (lake.grassPlane(root.x(), root.z(), plane) < -999) horizon.height(root.x(), root.z(), plane);
            double grade = plane[0] * plane[0] + plane[1] * plane[1];
            if (grade > (step == 0 ? 1.60 * 1.60 : step < 100 ? 1.05 * 1.05 : 1.50 * 1.50)) continue;
            choice = fit(tree, root);
            if (choice >= 0) break;
        }
        if (choice < 0) throw new IllegalStateException("No suitable ground near fir " + origin);
        int cell = cell(root);
        stems.put(cell, new Stem(root, tree.scale(), stems.get(cell)));
        if (root != origin) {
            corrections.add(new Edit(origin, choice, root));
        } else if (choice != FirCrown.at(origin).ordinal()) {
            corrections.add(new Edit(origin, choice, null));
        }
    }

    // Reflect the yaw about either axis to retain c*c, hence the surveyed
    // width. A tree that can have an occupied perch keeps its yaw.
    private int fit(ForestStands.Placement tree, Point root) {
        float c = tree.rotationX(), s = tree.rotationY();
        double stand = FirCrown.stand(root);
        double width = FirCrown.spread(stand, c);
        var original = FirCrown.at(root);
        int choice = original.ordinal();
        double best = -Double.MAX_VALUE;
        boolean nearHall = Warehouse.reserved(root.x(), root.z(), 10 * tree.scale());
        int turns = root.y() < 16 && Math.abs(c) > .85 ? 1 : 4;
        outer:
        for (int k = -1; k < FirCrown.FORMS.length; k++) {
            var form = k < 0 ? original : FirCrown.FORMS[k];
            if (k >= 0 && form == original) continue;
            for (int turn = 0; turn < turns; turn++) {
                float cs = (turn & 1) == 0 ? c : -c;
                float sn = (turn & 2) == 0 ? s : -s;
                double dy = clearance(root, tips[form.ordinal()], tree.scale(), cs, sn, stand, width, best);
                if (dy <= best) continue;
                if (nearHall && hitsHall(root, crowns[form.ordinal()], tree.scale(), cs, sn, stand, width)) continue;
                best = dy;
                choice = form.ordinal() | (turn << 2);
                if (dy >= CLEARANCE) break outer;
            }
        }
        // Allow the last centimetre for a site where none of the shapes has the full margin.
        return best >= CLEARANCE - .01 ? choice : -1;
    }

    // Test whole triangles here. The low shoots used for soil contact miss
    // longer, high branches reaching the windows or the projecting gutters.
    private static boolean hitsHall(Point root, float[] v, double scale, double c, double s, double stand, double width) {
        double dx = FirCrown.leanX(stand, c), dz = FirCrown.leanZ(stand, s);
        for (int i = 0; i < v.length; i += 3 * FLOATS) {
            double left = Double.MAX_VALUE, right = -Double.MAX_VALUE, bottom = Double.MAX_VALUE;
            double front = Double.MAX_VALUE, back = -Double.MAX_VALUE, top = -Double.MAX_VALUE;
            for (int j = i; j < i + 3 * FLOATS; j += FLOATS) {
                double u = v[j], h = v[j + 1], r = v[j + 2];
                double x = root.x() + scale * (width * (c * u - s * r) + dx * h);
                double z = root.z() + scale * (width * (s * u + c * r) + dz * h);
                double y = root.y() + scale * h;
                // VegetationWind.pressure ranges from -.36 to 1. Keep the
                // independent 43 mm needle flutter within the margin below.
                double sway = scale * VegetationWind.bend(16, h, Math.hypot(u, r));
                left = Math.min(left, x - .36 * VegetationWind.EAST * sway);
                right = Math.max(right, x + VegetationWind.EAST * sway);
                front = Math.min(front, z - .36 * VegetationWind.NORTH * sway);
                back = Math.max(back, z + VegetationWind.NORTH * sway);
                bottom = Math.min(bottom, y);
                top = Math.max(top, y);
            }
            if (bottom > 14.6) continue;
            // Slab to sill 13 cm, slab to eave 76 cm. Leave another 12 cm.
            double pad = top > 8.9 ? .88 : .25;
            if (Warehouse.onSlab(left - pad, front - pad) || Warehouse.onSlab(left - pad, back + pad)
                    || Warehouse.onSlab(right + pad, front - pad) || Warehouse.onSlab(right + pad, back + pad))
                return true;
        }
        return false;
    }

    private double clearance(Point origin, Branch[] points, double scale, double c, double s, double stand,
                             double width, double best) {
        double dx = FirCrown.leanX(stand, c), dz = FirCrown.leanZ(stand, s);
        double disk = plane[2] * plane[2];
        double gap = Double.MAX_VALUE;
        for (Branch branch : points) {
            Point pt = branch.point;
            double x = scale * (width * (c * pt.x() - s * pt.z()) + dx * pt.y());
            double z = scale * (width * (s * pt.x() + c * pt.z()) + dz * pt.y());
            double rise = plane[0] * x + plane[1] * z;
            if (x * x + z * z >= disk) {
                double soil = lake.plantingHeight(origin.x() + x, origin.z() + z);
                if (soil < -999) soil = horizon.height(origin.x() + x, origin.z() + z);
                rise = soil - origin.y();
            }
            // Bound uphill displacement in a gust. CLEARANCE includes the
            // independently fluttering ends of the shoots.
            gap = Math.min(gap, scale * (pt.y() - 1.62 * branch.sway) - rise);
            if (gap <= best) return gap;
        }
        return gap;
    }

    private record Edit(Point origin, int choice, Point root) {
        long address() {
            int strip = FirLayout.strip(origin);
            if (strip < 0 || strip >= FirLayout.STRIPS || Math.abs(origin.z()) >= 32768)
                throw new IllegalStateException("Fir outside the basin " + origin);
            return ((long) strip << 32) | Integer.toUnsignedLong(FirLayout.key(origin));
        }

    }

    private byte[] pack() {
        corrections.sort(Comparator.comparingLong(Edit::address));
        int moved = (int) corrections.stream().filter(edit -> edit.root != null).count();
        if (moved + FirLayout.MOVED > 65536) throw new IllegalStateException("Too many transplanted firs");
        var data = ByteBuffer.allocate(FirLayout.HEADER + corrections.size() * FirLayout.ENTRY + moved * FirLayout.RECORD);
        data.putInt(FirLayout.MAGIC);
        data.position(FirLayout.HEADER);
        int next = 0, transplant = FirLayout.MOVED;
        long previous = -1;
        for (int strip = 0; strip <= FirLayout.STRIPS; strip++) {
            data.putInt((strip + 1) * 4, next);
            while (next < corrections.size() && FirLayout.strip(corrections.get(next).origin) == strip) {
                var edit = corrections.get(next++);
                long address = edit.address();
                if (address == previous) throw new IllegalStateException("Overlapping sites " + edit.origin);
                data.putInt((int) address).putShort((short) (edit.root == null ? edit.choice : transplant++));
                previous = address;
            }
        }
        for (var edit : corrections) {
            var p = edit.root;
            if (p != null) data.putFloat(p.x()).putFloat(p.y()).putFloat(p.z()).putInt(edit.choice);
        }
        var layout = new FirLayout(data.array());
        for (var edit : corrections) {
            int code = layout.lookup(edit.origin);
            if (layout.choice(code) != edit.choice || (edit.root != null && !layout.root(code).equals(edit.root)))
                throw new IllegalStateException("Inconsistent fir at " + edit.origin);
        }
        System.out.println("Fitted " + corrections.size() + " firs to slopes including " + moved + " transplants");
        return data.array();
    }

}
