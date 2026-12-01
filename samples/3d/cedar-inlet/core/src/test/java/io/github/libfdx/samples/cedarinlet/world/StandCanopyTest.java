package io.github.libfdx.samples.cedarinlet.world;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Random;
import org.junit.jupiter.api.Test;

final class StandCanopyTest {
    @Test
    void onlyPlantedCrownsReduceSkyVisibilityAtTheirWorldCoordinates() {
        var forest = new ForestStands();
        var root = SceneryMesh.p(86, 7, -202);
        var random = new Random(42);
        forest.plant(root, 16, random);
        int trunk = texel(86, -202);
        var single = forest.inletCanopy().pixels();
        int below = single.get(trunk) & 255;
        int beside = single.get(texel(94, -202)) & 255;
        assertTrue(below < beside && beside < 255);
        assertEquals(255, single.get(texel(102, -202)) & 255);
        assertEquals(255, single.get(texel(86, 202)) & 255);
        assertEquals(7, (single.get(trunk + 1) & 255) * 128. / 255 - 16, .26);
        assertEquals(16, (single.get(trunk + 2) & 255) * 48. / 255, .10);

        forest.matureTrunk(SceneryMesh.p(90, 7, -202), 20);
        forest.place(ForestStands.Cover.SEDGE, SceneryMesh.p(86, 7, 202), 1, random);
        var grove = forest.inletCanopy().pixels();
        assertTrue((grove.get(trunk) & 255) < below);
        assertEquals(255, grove.get(texel(86, 202)) & 255);
    }

    private static int texel(int x, int z) {
        int col = Math.floorDiv(x, StandCanopy.METRES) + StandCanopy.SIDE / 2;
        int row = Math.floorDiv(z, StandCanopy.METRES) + StandCanopy.SIDE / 2;
        return 4 * (row * StandCanopy.SIDE + col);
    }

}
