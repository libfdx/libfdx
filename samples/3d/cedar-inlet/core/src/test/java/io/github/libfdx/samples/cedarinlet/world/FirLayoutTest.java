package io.github.libfdx.samples.cedarinlet.world;

import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.p;
import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;

final class FirLayoutTest {
    @Test
    void landingNeighboursSeparateAtTheirRootsAndKeepTheirHeights() throws IOException {
        var layout = new FirLayout(ShoreAssets.read(FirLayout.FILE));
        // These neighbouring seeds were only 25 cm apart on the outer bank.
        var first = p(-49.840893, 1.975, -39.753304);
        var second = p(-49.700157, 1.9913079, -39.95955);
        int edit = layout.lookup(first);
        assertTrue(edit >= FirLayout.MOVED);
        var site = layout.root(edit);
        assertTrue(Math.hypot(site.x() - first.x(), site.z() - first.z()) < 2.);
        var forest = new ForestStands(new LakeTerrain(), layout);
        forest.plant(first, 19.49, .58);
        forest.plant(second, 20, .34);
        var trees = new ArrayList<ForestStands.Placement>();
        forest.visitFirSites(trees::add);
        assertEquals(2, trees.size());
        var fitted = trees.stream().filter(t -> t.root().equals(site)).findFirst().orElseThrow();
        assertEquals(layout.choice(edit) & 3, fitted.form());
        assertEquals(19.49, fitted.scale() * 16., .0001);
        var other = trees.stream().filter(t -> t.root().equals(second)).findFirst().orElseThrow();
        assertEquals(20., other.scale() * 16.);
        assertTrue(Math.hypot(site.x() - second.x(), site.z() - second.z()) > .9);
    }

    @Test
    void fullCrownsClearLakeWallSillsAndGuttersInTheStrongestReturnGust() throws IOException {
        var lake = new LakeTerrain();
        var forest = new ForestStands(lake, new FirLayout(ShoreAssets.read(FirLayout.FILE)));
        var stones = ShoreAssets.stones(forest);
        var island = new SceneryMesh();
        new AlpineShore(island, stones).groundSurface();
        island.survey(lake, 0, true);
        new AlpineShore(new SceneryMesh(), stones).forest(forest);
        var trees = new ArrayList<ForestStands.Placement>();
        forest.visitFirSites(t -> {
            var root = t.root();
            if (root.x() > -4 && root.x() < 7 && root.z() > 5 && root.z() < 54) trees.add(t);
        });
        var models = new CedarModels(ShoreAssets.read(CedarModels.FILE));
        boolean checkedFifthBay = false;
        for (var tree : trees) {
            var root = tree.root();
            if (Math.hypot(root.x() + .1124, root.z() - 32.0684) < .01) {
                assertEquals(FirCrown.BROAD.ordinal(), tree.form());
                assertEquals(14.292, 16. * tree.scale(), .001);
                checkedFifthBay = true;
            }
            var mesh = new SceneryMesh();
            FirCrown.FORMS[tree.form()].appendTo(mesh, models);
            float[] v = mesh.copyVertices();
            double c = tree.rotationX(), s = tree.rotationY(), a = tree.scale();
            double stand = FirCrown.stand(root), width = FirCrown.spread(stand, c);
            for (int j = 0; j < v.length; j += SceneryMesh.FLOATS) {
                double h = v[j + 1], y = root.y() + a * h;
                if (y > 14.5) continue;
                double x = root.x() + a * (width * (c * v[j] - s * v[j + 2]) + h * FirCrown.leanX(stand, c));
                double z = root.z() + a * (width * (s * v[j] + c * v[j + 2]) + h * FirCrown.leanZ(stand, s));
                if (z < Warehouse.FRONT - 1.4 || z > Warehouse.BACK + 1.4) continue;
                double sway = a * VegetationWind.bend(16, h, Math.hypot(v[j], v[j + 2]));
                // Return stroke of -.36, plus cross-wind flutter at a needle tip.
                double wall = y < 8.95 ? -3.995 : -3.368;
                assertTrue(x - .36 * VegetationWind.EAST * sway - .015 > wall + .06, root::toString);
            }
        }
        assertTrue(checkedFifthBay);
    }

    @Test
    void stripAddressesDistinguishNearbyPositionsAndAllowUneditedTrees() throws IOException {
        var layout = new FirLayout(ShoreAssets.read(FirLayout.FILE));
        var a = p(470.82513, 26.669561, 669.69006);
        var b = p(470.8324, 26.674631, 669.70245);
        assertEquals(FirLayout.strip(a), FirLayout.strip(b));
        assertNotEquals(FirLayout.key(a), FirLayout.key(b));
        assertTrue(layout.lookup(a) >= FirLayout.MOVED || layout.lookup(b) >= FirLayout.MOVED);
        assertTrue(layout.lookup(a) < FirLayout.MOVED || layout.lookup(b) < FirLayout.MOVED);
        assertEquals(-1, layout.lookup(p(24321, 100, 1010)));
        assertEquals(-1, layout.lookup(p(-40000, 100, 1010)));
    }

    @Test
    void rejectTruncatedOrReversedIndicesBeforePlanting() throws IOException {
        assertThrows(IllegalArgumentException.class, () -> new FirLayout(new byte[5]));
        byte[] file = ShoreAssets.read(FirLayout.FILE);
        assertThrows(IllegalArgumentException.class,
                () -> new FirLayout(java.util.Arrays.copyOf(file, file.length - 1)));
        ByteBuffer.wrap(file).putInt(8, -1);
        assertThrows(IllegalArgumentException.class, () -> new FirLayout(file));
    }

}
