package io.github.libfdx.samples.cedarinlet.world;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.util.BitSet;
import java.util.Objects;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class WarehouseTest {
    @Test
    void glassCoversTheFiveCabinSashesAndTheWarehouseArchesEndWallsAndLantern() {
        SceneryMesh mesh = new SceneryMesh();
        Warehouse.glazing(mesh);
        float[] points = mesh.copyVertices();
        var cabin = new BitSet();
        var windows = new BitSet();
        var arches = new BitSet();
        for (int i = 0; i < points.length; i += SceneryMesh.FLOATS) {
            int id = Math.round(points[i + 9] * 255);
            if (points[i + 2] < 5) {
                assertEquals(94, points[i + 8]);
                cabin.set(id);
            } else {
                assertEquals(93, points[i + 8]);
                if (points[i + 10] == 1) {
                    assertTrue(points[i + 1] >= Warehouse.FLOOR + 5.34);
                    arches.set(id);
                } else {
                    windows.set(id);
                }
            }
        }
        assertEquals(5, cabin.cardinality());
        assertEquals(7, arches.cardinality());
        assertEquals(15, windows.cardinality());
    }

    @Test
    void paneMappingFollowsTheSurvivingBarsAndLeavesCabinGlassIntact() {
        var mesh = new SceneryMesh();
        Warehouse.glazing(mesh);
        var points = mesh.copyVertices();
        int stride = SceneryMesh.FLOATS;
        int[] panes = new int[8];
        int cabin = 0, cracked = 0, broken = 0;
        for (int i = 0; i < points.length;) {
            int id = Math.round(points[i + 9] * 255);
            int pattern = Math.round(points[i + 10] * 255);
            if (pattern == 255) {
                i += 3 * stride; // Triangular arch segments
                continue;
            }
            assertTrue(pattern <= 16);
            for (int j = i; j < i + 6 * stride; j += stride) {
                assertEquals(points[i + 10], points[j + 10]);
                assertEquals(points[i + 11], points[j + 11]);
            }
            if (points[i + 2] < 5) {
                cabin++;
                assertEquals(0, pattern);
            } else {
                if (id <= 7) panes[id]++;
                if (pattern > 0 && pattern <= 4) cracked++;
                if (pattern > 4) broken++;
            }
            i += 6 * stride;
        }
        assertEquals(5 * 3 * 2, cabin);
        // Two 5 × 4 bays and one 6 × 4 bay have missing bars in warehouse.blend.
        assertArrayEquals(new int[]{0, 36, 20, 36, 24, 20, 36, 36}, panes);
        assertTrue(cracked > 0 && broken > 0);
    }

    @Test
    void brokenGlassAtlasKeepsOpenHolesDarkAndContainsBothCutFaces() throws IOException {
        try (var data = getClass().getResourceAsStream("/" + Warehouse.GLASS)) {
            var atlas = ImageIO.read(Objects.requireNonNull(data));
            assertEquals(1024, atlas.getWidth());
            assertEquals(1024, atlas.getHeight());
            for (int tile = 0; tile < 16; tile++) {
                int missing = 0, highlights = 0, edges = 0;
                for (int y = 0; y < 256; y++) {
                    for (int x = 0; x < 256; x++) {
                        int rgb = atlas.getRGB(x + 256 * (tile % 4), y + 256 * (tile / 4));
                        int retained = rgb >> 16 & 255, bright = rgb >> 8 & 255, dark = rgb & 255;
                        // The shader uses retained - bright - dark for the ordinary glass area.
                        assertTrue(bright + dark <= retained);
                        if (retained == 0) missing++;
                        if (bright > 0) highlights++;
                        if (dark > 0) edges++;
                    }
                }
                assertEquals(tile >= 4, missing > 0);
                assertTrue(edges > 0 && highlights > 0);
            }
        }
    }

    @Test
    void openingsAndTheUncoveredCornerStayOutsideTheInterior() {
        assertFalse(Warehouse.inside(-13, 14.4f));
        assertTrue(Warehouse.inside(-13, 24));
        assertTrue(Warehouse.inside(-38, 18));
        assertFalse(Warehouse.inside(-38, 31));
        assertFalse(Warehouse.inside(-3, 20));
    }

    @Test
    void finishPreservesSignedSurfaceSlopesPatinaAndChippedCoating() throws IOException {
        try (var data = getClass().getResourceAsStream("/" + Warehouse.FINISH)) {
            var tile = ImageIO.read(Objects.requireNonNull(data));
            assertEquals(512, tile.getWidth());
            assertEquals(512, tile.getHeight());
            int pixels = tile.getWidth() * tile.getHeight();
            int exposed = 0, clean = 0, stained = 0, worn = 0;
            long slopeU = 0, slopeV = 0;
            for (int y = 0; y < tile.getHeight(); y++) {
                for (int x = 0; x < tile.getWidth(); x++) {
                    int argb = tile.getRGB(x, y);
                    int u = (argb >> 16 & 255) - 128;
                    int v = (argb >> 8 & 255) - 128;
                    slopeU += u;
                    slopeV += v;
                    if (Math.abs(u) + Math.abs(v) > 32) worn++;
                    if ((argb & 255) < 96) stained++;
                    if ((argb >>> 24) < 192) exposed++;
                    if ((argb >>> 24) == 255) clean++;
                }
            }
            // Wrapped height gradients must not tilt the whole wall in one direction.
            assertEquals(0., (double) slopeU / pixels, 1.);
            assertEquals(0., (double) slopeV / pixels, 1.);
            assertTrue(worn > pixels / 100 && stained > pixels / 100);
            assertTrue(clean > pixels / 2 && exposed > pixels / 100);
        }
    }

    @Test
    void eachRoomHasDistinctTimeDependentReflectionCaptures() throws IOException {
        try (var data = getClass().getResourceAsStream("/" + Warehouse.PROBES)) {
            var probes = ImageIO.read(Objects.requireNonNull(data));
            assertEquals(5 * 512, probes.getWidth());
            assertEquals(3 * 512, probes.getHeight());
            for (int room = 0; room < 5; room++) {
                int[] energy = new int[3];
                for (int time = 0; time < 3; time++) {
                    for (int y = 4; y < 512; y += 8) for (int x = 4; x < 512; x += 8) {
                        energy[time] += probes.getRGB(room * 512 + x, time * 512 + y) >> 8 & 255;
                    }
                }
                assertNotEquals(energy[0], energy[1]);
                assertTrue(energy[0] > energy[2] && energy[1] > energy[2] && energy[2] > 0);
            }
        }
    }

    @Test
    void smallFittingsInBothBuildingsUseTheirOwnMeshAndContinuousLighting() throws IOException {
        try (var in = getClass().getResourceAsStream("/structures/warehouse.glb");
                var visibility = getClass().getResourceAsStream("/" + Warehouse.FITTING_LIGHT)) {
            var mesh = new SceneryMesh();
            var buildings = new Warehouse(Objects.requireNonNull(in).readAllBytes(),
                    Objects.requireNonNull(visibility).readAllBytes(), mesh);
            float[] vertices = mesh.copyVertices();
            int start = buildings.fittingsStart() * SceneryMesh.FLOATS;
            assertTrue(start > 0 && start % (3 * SceneryMesh.FLOATS) == 0);
            boolean cabin = false, warehouse = false;
            float minLight = 1, maxLight = 0;
            for (int i = 0; i < vertices.length; i += SceneryMesh.FLOATS) {
                float material = vertices[i + 8];
                assertEquals(i >= start, material >= 78 && material <= 89);
                if (i < start || material == 89) continue;
                assertTrue(vertices[i + 6] >= 0 && vertices[i + 6] <= 1);
                minLight = Math.min(minLight, vertices[i + 7]);
                maxLight = Math.max(maxLight, vertices[i + 7]);
                double x = vertices[i + 3], y = vertices[i + 4], z = vertices[i + 5];
                assertEquals(1, x * x + y * y + z * z, .00001);
                if (vertices[i + 2] < 5) cabin = true;
                else warehouse = true;
            }
            assertTrue(cabin && warehouse);
            assertTrue(minLight < .1f && maxLight > .9f);
        }
    }

    @Test
    void gatePullsBridgeTheGapToAllFourDoorsAndApronCargoRestsOnTheGround() throws IOException {
        var mesh = new SceneryMesh();
        try (var in = getClass().getResourceAsStream("/structures/warehouse.glb")) {
            new Warehouse(Objects.requireNonNull(in).readAllBytes(), mesh);
        }
        float[] vertices = mesh.copyVertices();
        for (int side : new int[]{-1, 1}) {
            double x = Warehouse.X + side * 3.638;
            for (double height : new double[]{1.299, 1.757}) {
                assertPullMount(vertices, x, Warehouse.FLOOR + height, Warehouse.FRONT, -1);
                assertPullMount(vertices, x, Warehouse.FLOOR + height, Warehouse.BACK, 1);
            }
        }
        // The exterior packing case and both drums stand on the graded island, outside the slab.
        assertOnApron(vertices, Warehouse.X + 6.06, Warehouse.FRONT - 2.34, .86);
        assertOnApron(vertices, Warehouse.X - 5.34, Warehouse.FRONT - 1.47, .42);
        assertOnApron(vertices, Warehouse.X - 6.48, Warehouse.FRONT - 1.56, .42);
    }

    private static void assertPullMount(float[] vertices, double x, double y, double wall, int outward) {
        // Project the triangles of each mounting boss onto the outward axis in millimetres.
        // There must be continuous metal from the timber face (436) to the grip (546).
        var covered = new BitSet();
        int stride = SceneryMesh.FLOATS;
        for (int i = 0; i < vertices.length; i += 3 * stride) {
            if (Math.abs(vertices[i] - x) > .08 || Math.abs(vertices[i + 1] - y) > .08) continue;
            int start = 1000, end = 0;
            for (int j = i; j < i + 3 * stride; j += stride) {
                int depth = (int) Math.round(outward * (vertices[j + 2] - wall) * 1000);
                start = Math.min(start, depth);
                end = Math.max(end, depth);
            }
            if (start >= 430 && end <= 625) covered.set(start, end + 1);
        }
        assertTrue(covered.nextClearBit(436) > 546, "Unsupported gate pull at " + x + ", " + y + ", " + wall);
    }

    private static void assertOnApron(float[] vertices, double x, double z, double radius) {
        double bottom = Double.POSITIVE_INFINITY;
        for (int i = 0; i < vertices.length; i += SceneryMesh.FLOATS) {
            if (Math.abs(vertices[i] - x) > radius || Math.abs(vertices[i + 2] - z) > radius) continue;
            bottom = Math.min(bottom, vertices[i + 1]);
        }
        assertEquals(AlpineShore.surfaceHeight(x, z), bottom, .005, "Apron at " + x + ", " + z);
    }

    @Test
    void curvedDrumSkinsUseContinuousRadialCoordinatesAndUnitNormals() throws IOException {
        try (var data = getClass().getResourceAsStream("/structures/warehouse.glb")) {
            var mesh = new SceneryMesh();
            new Warehouse(Objects.requireNonNull(data).readAllBytes(), mesh);
            float[] points = mesh.copyVertices();
            int curved = 0;
            for (int i = 0; i < points.length; i += SceneryMesh.FLOATS) {
                if (points[i + 8] != 73 && points[i + 8] != 74) continue;
                double nx = points[i + 3], ny = points[i + 4], nz = points[i + 5];
                double x = points[i + 6], z = points[i + 7];
                assertEquals(1, nx * nx + ny * ny + nz * nz, .00001);
                if (Math.abs(ny) > .99) continue;
                assertTrue(Math.hypot(x, z) > .25 && Math.hypot(x, z) < .45);
                assertEquals(0, x * nz - z * nx, .00001);
                curved++;
            }
            assertTrue(curved > 0);
        }
    }

    @Test
    void pumpHallReceiversHaveRoundShellsConcentricHoopsAndCentredDials() throws IOException {
        var mesh = new SceneryMesh();
        try (var data = getClass().getResourceAsStream("/structures/warehouse.glb")) {
            new Warehouse(Objects.requireNonNull(data).readAllBytes(), mesh);
        }
        float[] points = mesh.copyVertices();
        for (double centre : new double[]{12.045, 15.334, 18.557}) {
            var shell = new BitSet();
            BitSet[] hoops = {new BitSet(), new BitSet(), new BitSet(), new BitSet()};
            var bezel = new BitSet();
            for (int i = 0; i < points.length; i += SceneryMesh.FLOATS) {
                double x = points[i] - Warehouse.X + 18.525;
                double y = points[i + 1] - Warehouse.FLOOR;
                double z = points[i + 2] - Warehouse.FRONT - centre;
                if (Math.abs(z) > 1.2) continue;
                // Blender export rounds each coordinate to the nearest millimetre.
                if (points[i + 8] == 89 && y > .58 && y < 3.86 && Math.abs(points[i + 4]) < .001) {
                    assertEquals(x, points[i + 6], .00001);
                    assertEquals(z, points[i + 7], .00001);
                    double radius = Math.hypot(x, z);
                    assertEquals(x / radius, points[i + 3], .00001);
                    assertEquals(z / radius, points[i + 5], .00001);
                    boolean band = radius > 1.12;
                    assertEquals(band ? 1.136 : 1.10, radius, .00072);
                    if (band) {
                        int level = y < 1 ? 0 : y < 2 ? 1 : y < 3.5 ? 2 : 3;
                        hoops[level].set(sector(x, z));
                    } else {
                        shell.set(sector(x, z));
                    }
                }
                if (points[i + 8] == 79 && Math.abs(x - 1.322) < .0001 && Math.abs(z) < .30) {
                    double dy = y - 1.876;
                    assertEquals(.281, Math.hypot(dy, z), .00072);
                    bezel.set(sector(z, dy));
                }
            }
            assertEquals(72, shell.cardinality());
            for (var hoop : hoops) assertEquals(72, hoop.cardinality());
            assertEquals(72, bezel.cardinality());
        }
    }

    private static int sector(double x, double y) {
        return Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(y, x)) / 5), 72);
    }

    @Test
    void volumeCoversAllHeightsAndSkiesWithDistinctIndoorAndOutdoorLighting() throws IOException {
        try (var data = getClass().getResourceAsStream("/" + Warehouse.VOLUME)) {
            var atlas = ImageIO.read(Objects.requireNonNull(data));
            assertEquals(12 * 40, atlas.getWidth());
            assertEquals(3 * 48, atlas.getHeight());
            int[] energy = new int[3];
            for (int time = 0; time < 3; time++) {
                for (int layer = 0; layer < 12; layer++) {
                    int low = 255, high = 0;
                    for (int y = 0; y < 32; y++) for (int x = 0; x < 40; x++) {
                        int green = atlas.getRGB(40 * layer + x, 48 * time + y) >> 8 & 255;
                        low = Math.min(low, green);
                        high = Math.max(high, green);
                        energy[time] += green;
                    }
                    assertTrue(high > low);
                }
            }
            assertNotEquals(energy[0], energy[1]);
            assertTrue(energy[0] > energy[2] && energy[1] > energy[2] && energy[2] > 0);
        }
    }

    @Test
    void bothInteriorsHaveOneAndTwoBounceTransport() throws IOException {
        try (var data = getClass().getResourceAsStream("/" + Warehouse.TRANSFER)) {
            var atlas = ImageIO.read(Objects.requireNonNull(data));
            int width = atlas.getWidth();
            assertEquals(12 * 3 * Warehouse.PATHS, width);
            int start = 0;
            for (var grid : new io.github.libfdx.graphics.g3d.DiffuseProbeGrid[]{Warehouse.HALL_GRID, Warehouse.CABIN_GRID}) {
                int first = 0, second = 0;
                for (int i = start; i < start + grid.count(); i++) {
                    for (int j = 0; j < Warehouse.PATHS; j++) {
                        int pixel = 3 * (i * Warehouse.PATHS + j) + 2;
                        int energy = atlas.getRGB(pixel % width, pixel / width) & 4095;
                        if (energy == 0) continue;
                        if (j % 4 == 3) second++;
                        else first++;
                    }
                }
                assertTrue(first > grid.count() && second > grid.count());
                start += grid.count();
            }
            assertEquals((start + 11) / 12, atlas.getHeight());
        }
    }

    @Test
    void sharedLightmapChartsDoNotOverwriteTheirNeighbours() throws IOException {
        var occupied = new BitSet(2048 * 2048);
        int walls = 0;
        try (var source = Objects.requireNonNull(getClass().getResourceAsStream("/structures/warehouse.glb"))) {
            var in = new WarehouseCharts(source.readAllBytes());
            for (int i = 0; i < in.count(); i++) {
                in.next();
                boolean panel = in.paint() < 0;
                int x = in.texel(0, 0) / 16, y = in.texel(0, 1) / 16;
                int right = in.texel(1, 0) / 16;
                assertEquals(y, in.texel(1, 1) / 16);
                int skew = in.texel(2, 0) / 16, bottom = in.texel(2, 1) / 16;
                assertTrue(x <= skew && skew <= right && right < 2048 && y <= bottom && bottom < 2048);
                if (panel) {
                    assertEquals(x, skew);
                    if (right - x > 20 && bottom - y > 20) walls++;
                }
                for (int row = y; row <= bottom; row++) {
                    int begin = row * 2048 + x, end = row * 2048 + right + 1;
                    int next = occupied.nextSetBit(begin);
                    assertTrue(next < 0 || next >= end, "Lightmap charts overlap");
                    occupied.set(begin, end);
                }
            }
            assertTrue(in.count() > 0);
        }
        assertTrue(walls > 0, "Large panels must use continuous charts across their diagonals");
        for (var path : new String[]{Warehouse.LIGHT, Warehouse.MORNING, Warehouse.NIGHT}) {
            try (var stream = getClass().getResourceAsStream("/" + path)) {
                var map = ImageIO.read(Objects.requireNonNull(stream));
                assertTrue(map.getColorModel().hasAlpha(), "Missing near-field visibility");
                assertEquals(2048, map.getWidth());
                assertEquals(2048, map.getHeight());
            }
        }
    }

}
