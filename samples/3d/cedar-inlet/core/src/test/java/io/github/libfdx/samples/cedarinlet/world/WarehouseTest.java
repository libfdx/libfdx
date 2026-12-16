package io.github.libfdx.samples.cedarinlet.world;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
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
    void rainMarksLeaveVerticalWashedTracksAndMineralEdgesAcrossTheGlass() throws IOException {
        try (var data = getClass().getResourceAsStream("/" + Warehouse.GLASS)) {
            var atlas = ImageIO.read(Objects.requireNonNull(data));
            long across = 0, down = 0;
            int washed = 0, residues = 0;
            for (int y = 0; y < atlas.getHeight(); y++) {
                for (int x = 0; x < atlas.getWidth(); x++) {
                    int film = atlas.getRGB(x, y) >>> 24;
                    if (film < 152) washed++;
                    if (film > 190) residues++;
                    across += Math.abs(film - (atlas.getRGB((x + 1) % atlas.getWidth(), y) >>> 24));
                    down += Math.abs(film - (atlas.getRGB(x, (y + 1) % atlas.getHeight()) >>> 24));
                }
            }
            assertTrue(across > 1.5 * down);
            int area = atlas.getWidth() * atlas.getHeight();
            assertTrue(washed > area / 100 && washed < area / 4);
            assertTrue(residues > area / 200 && residues < area / 10);
        }
    }

    @Test
    void windowViewsRetainEveryDepthAndWrapAcrossTheSkyline() throws IOException {
        try (var data = getClass().getResourceAsStream("/" + Warehouse.WINDOW_VIEWS)) {
            var atlas = ImageIO.read(Objects.requireNonNull(data));
            assertEquals(1024, atlas.getWidth());
            assertEquals(1152, atlas.getHeight());
            for (int row = 0; row < 2; row++) {
                int[] coverage = new int[5];
                for (int y = 0; y < 448; y++) {
                    for (int x = 0; x < 1024; x++) {
                        int pixel = atlas.getRGB(x, row * 448 + y);
                        for (int k = 0; k < 3; k++) coverage[k] += pixel >> (k * 8) & 255;
                        coverage[3 + x / 512] += 255 - (pixel >>> 24);
                    }
                }
                for (int covered : coverage) {
                    assertTrue(covered > 255 * 1000 && covered < 255 * 190000);
                }
            }
            int canopy = 0, bare = 0;
            for (int y = 896; y < 1152; y++) {
                for (int x = 0; x < 1024; x++) {
                    int pixel = atlas.getRGB(x, y);
                    if ((pixel & 255) > 0) canopy++;
                    else if ((pixel >> 16 & 255) > 0) bare++;
                    if (x < 64) assertEquals(pixel, atlas.getRGB(x + 960, y));
                }
            }
            assertTrue(canopy > 1000 && bare > 1000);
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
    void printedFittingsCarryFoilCoverageSeparatelyFromPigment() throws IOException {
        try (var data = getClass().getResourceAsStream("/" + Warehouse.PRINT)) {
            var print = ImageIO.read(Objects.requireNonNull(data));
            assertEquals(1536, print.getWidth());
            assertEquals(768, print.getHeight());
            int leather = 0, stamped = 0;
            for (int y = 8; y < 540; y++) {
                for (int x = 8; x < 520; x++) {
                    int pixel = print.getRGB(x, y);
                    int foil = pixel >>> 24;
                    if (foil <= 32 && (pixel >> 16 & 255) > 60) leather++;
                    if (foil >= 160 && (pixel >> 8 & 255) > 96) stamped++;
                }
            }
            assertTrue(leather > 160_000);
            assertTrue(stamped > 6_000);
            // The hands pivot on the centre of the outer ring. Check the
            // four long cardinal ticks against the paper between ticks.
            for (int i = 0; i < 4; i++) {
                double angle = i * Math.PI / 2;
                assertTrue(dialGreen(print, angle) < 64);
                assertTrue(dialGreen(print, angle + Math.PI / 60) > 140);
            }
        }
    }

    private static int dialGreen(BufferedImage print, double angle) {
        int x = 1280 + (int) Math.round(213 * Math.sin(angle));
        int y = 256 - (int) Math.round(213 * Math.cos(angle));
        return print.getRGB(x, y) >> 8 & 255;
    }

    @Test
    void clockHandsAndWovenBordersFollowTheirOwnPrintIslands() throws IOException {
        try (var source = Objects.requireNonNull(getClass().getResourceAsStream("/structures/warehouse.glb"))) {
            var in = new WarehouseCharts(source.readAllBytes());
            int dial = 0, rug = 0;
            for (int i = 0; i < in.count(); i++) {
                in.next();
                if ((in.paint() >>> 24 & 127) != 59) continue;
                for (int corner = 0; corner < (in.paint() < 0 ? 4 : 3); corner++) {
                    int c = corner == 3 ? 4 : corner;
                    double x = in.printCoordinate(c, 0) * 1536, y = in.printCoordinate(c, 1) * 768;
                    if (x <= 1024) continue;
                    if (y < 512) {
                        // One pixel per millimetre on the plane under the hands.
                        assertEquals(1280 + in.coordinate(c, 0) + 1862, x, .1);
                        assertEquals(256 - (in.coordinate(c, 2) - 1570), y, .1);
                        assertEquals(-13768, in.coordinate(c, 1));
                        dial++;
                    } else {
                        // Four mirrored quarters. The edges wander by up to
                        // six millimetres along the weave.
                        assertEquals(1382 - Math.abs(in.coordinate(c, 1) + 16220) / 3.5, x, 2);
                        assertEquals(760 - Math.abs(in.coordinate(c, 0) + 150) / 3.5, y, 2);
                        assertTrue(in.coordinate(c, 2) >= 9 && in.coordinate(c, 2) <= 15);
                        rug++;
                    }
                }
            }
            assertTrue(dial > 0 && rug > 0);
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
            boolean cabin = false, warehouse = false, cover = false, label = false;
            float smallest = 1, largest = 0;
            float minLight = 1, maxLight = 0;
            for (int i = 0; i < vertices.length; i += SceneryMesh.FLOATS) {
                float material = vertices[i + 8];
                boolean printed = material == 108 || material == 109;
                assertEquals(i >= start, material >= 78 && material <= 89 || printed);
                if (i < start || material == 89) continue;
                int exposure = i + (printed ? 9 : 6);
                assertTrue(vertices[exposure] >= 0 && vertices[exposure] <= 1);
                minLight = Math.min(minLight, vertices[exposure + 1]);
                maxLight = Math.max(maxLight, vertices[exposure + 1]);
                if (printed) {
                    assertTrue(vertices[i + 6] > 0 && vertices[i + 6] < 1);
                    assertTrue(vertices[i + 7] > 0 && vertices[i + 7] < 1);
                    // The printed side of a packet is almost square. A texture
                    // on the 3 mm edge can have valid UVs but extreme stretch.
                    if (i % (3 * SceneryMesh.FLOATS) == 0) assertPrintScale(vertices, i);
                    smallest = Math.min(smallest, vertices[exposure + 1]);
                    largest = Math.max(largest, vertices[exposure + 1]);
                    cover |= material == 108;
                    label |= material == 109;
                }
                double x = vertices[i + 3], y = vertices[i + 4], z = vertices[i + 5];
                assertEquals(1, x * x + y * y + z * z, .00001);
                if (vertices[i + 2] < 5) cabin = true;
                else warehouse = true;
            }
            assertTrue(cabin && warehouse);
            assertTrue(cover && label);
            assertTrue(smallest < .5f && largest > .5f);
            assertTrue(minLight < .1f && maxLight > .9f);
        }
    }

    private static void assertPrintScale(float[] points, int first) {
        double min = Double.POSITIVE_INFINITY, max = 0;
        for (int edge = 0; edge < 3; edge++) {
            int a = first + edge * SceneryMesh.FLOATS;
            int b = first + (edge + 1) % 3 * SceneryMesh.FLOATS;
            double x = points[a] - points[b], y = points[a + 1] - points[b + 1], z = points[a + 2] - points[b + 2];
            double u = 1536 * (points[a + 6] - points[b + 6]);
            double v = 768 * (points[a + 7] - points[b + 7]);
            double density = Math.sqrt((u * u + v * v) / (x * x + y * y + z * z));
            min = Math.min(min, density);
            max = Math.max(max, density);
        }
        assertTrue(min > 0 && max < min * 2, "Stretched print UV at vertex " + first / SceneryMesh.FLOATS);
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
    void embeddedRailFeetAndClipsReachTheFloorAndLeaveTheTreadClear() throws IOException {
        var feet = new BitSet();
        var rolling = new BitSet();
        var clips = new BitSet();
        var bolts = new BitSet();
        try (var data = Objects.requireNonNull(getClass().getResourceAsStream("/structures/warehouse.glb"))) {
            var charts = new WarehouseCharts(data.readAllBytes());
            for (int i = 0; i < charts.count(); i++) {
                charts.next();
                int paint = charts.paint();
                if (50 + (paint >>> 24 & 127) != 104) continue;
                for (int k = 0; k < (paint < 0 ? 6 : 3); k++) {
                    int x = charts.coordinate(k, 0);
                    int z = charts.coordinate(k, 1);
                    int h = charts.coordinate(k, 2);
                    int gauge = Math.abs(x) - 1562;
                    int side = (x < 0 ? 0 : 2) + (gauge < 0 ? 0 : 1);
                    // Sub-millimetre offsets collapse during export. Check both
                    // sides of each rail on the delivered millimetre grid.
                    int row = (int) Math.round((z - 65) / 906.4);
                    assertTrue(Math.abs(gauge) <= 128 && h <= 19);
                    if (Math.abs(gauge) == 59 && h <= 0) feet.set(side);
                    if (Math.abs(gauge) > 110 && h <= 0) clips.set(4 * row + side);
                    if (Math.abs(gauge) > 76 && h == 19) bolts.set(4 * row + side);
                    if (Math.abs(gauge) <= 23) {
                        assertEquals(19, h);
                        rolling.set(side);
                    }
                }
            }
        }
        assertEquals(4, feet.cardinality());
        assertEquals(feet, rolling);
        assertEquals(140, clips.nextClearBit(0));
        assertEquals(clips, bolts);
    }

    @Test
    void salvagedPlanksBearOnBothJambsWithTwoSeatedNailsPerEnd() throws IOException {
        var outerStops = new BitSet();
        var innerStops = new BitSet();
        var bearing = new BitSet();
        var nailHeads = new BitSet();
        var shanks = new BitSet();
        try (var data = Objects.requireNonNull(getClass().getResourceAsStream("/structures/warehouse.glb"))) {
            var charts = new WarehouseCharts(data.readAllBytes());
            for (int i = 0; i < charts.count(); i++) {
                charts.next();
                int paint = charts.paint();
                int material = 50 + (paint >>> 24 & 127);
                if (material != 51 && material != 105 && material != 107) continue;
                for (int k = 0; k < (paint < 0 ? 6 : 3); k++) {
                    int outward = -charts.coordinate(k, 0);
                    int z = charts.coordinate(k, 1);
                    int h = charts.coordinate(k, 2);
                    if (z < 0 || z >= 30800) continue;
                    int across = z % 4400;
                    int edge = Math.min(across, 4400 - across);
                    if (material == 107) {
                        // A 7 mm groove encloses the glazing plane at 8750 mm.
                        int jamb = 2 * (z / 4400) + (across < 2200 ? 0 : 1);
                        if (edge == 649 && outward == 8754) outerStops.set(jamb);
                        if (edge == 649 && outward == 8747) innerStops.set(jamb);
                        continue;
                    }
                    if (outward < 8890 || outward > 9010 || h < 1430 || h > 2380) continue;
                    if (edge < 475 || edge > 626) continue;
                    int course = (int) Math.round((h - 1591) / 318.6);
                    int side = 6 * (z / 4400) + 2 * course + (across < 2200 ? 0 : 1);
                    // Outer jamb face at 8918 mm, outside of planking at about 8972.
                    if (material == 105 && outward <= 8918) bearing.set(side);
                    if (material != 51) continue;
                    int nail = 2 * side + (h < 1591 + 318.6 * course ? 0 : 1);
                    if (outward >= 8975) nailHeads.set(nail);
                    if (outward <= 8968) shanks.set(nail);
                }
            }
        }
        assertEquals(14, outerStops.cardinality());
        assertEquals(outerStops, innerStops);
        assertEquals(18, bearing.cardinality());
        assertEquals(36, nailHeads.cardinality());
        assertEquals(nailHeads, shanks);
        nailHeads.stream().forEach(pin -> assertTrue(bearing.get(pin / 2)));
    }

    @Test
    void trussesClearTheSheetsAndTheSnowSurfacesMeetOnTheFoldGrid() throws IOException {
        var roofs = new BitSet();
        int hall = 0, workshop = 0, trusses = 0;
        try (var data = Objects.requireNonNull(getClass().getResourceAsStream("/structures/warehouse.glb"))) {
            var charts = new WarehouseCharts(data.readAllBytes());
            for (int i = 0; i < charts.count(); i++) {
                charts.next();
                int paint = charts.paint();
                int material = 50 + (paint >>> 24 & 127);
                if (material >= 100 && material <= 103) {
                    roofs.set(material);
                    assertEquals(material, SceneryMesh.timberMaterial(material));
                }
                if (material != 50 && material != 100 && material != 102) continue;
                int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE;
                for (int corner = 0; corner < 3; corner++) {
                    int span = Math.abs(charts.coordinate(corner, 0));
                    int z = charts.coordinate(corner, 1);
                    int h = charts.coordinate(corner, 2);
                    min = Math.min(z, min);
                    max = Math.max(z, max);
                    if (material == 50 && span <= 9550 && h > 7000 && z >= -748) {
                        assertTrue(h + .4248 * span < 11457, "Timber protrudes through the zinc");
                        trusses++;
                    }
                }
                if (material == 50 || max - min < 400) continue;
                // One missing millimetre per row produces a dashed line of sky.
                if (material == 100) {
                    assertEquals(649, max - min);
                    assertEquals(0, (min + 748) % 649);
                    hall++;
                } else {
                    assertEquals(748, max - min);
                    assertEquals(0, (min + 220) % 748);
                    workshop++;
                }
            }
        }
        assertEquals(4, roofs.cardinality());
        assertTrue(trusses > 0);
        assertTrue(hall > 0 && workshop > 0);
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
            var paths = Warehouse.SUN_PATHS;
            assertEquals(paths.width(), width);
            int start = 0;
            for (var grid : new io.github.libfdx.graphics.g3d.DiffuseProbeGrid[]{Warehouse.HALL_GRID, Warehouse.CABIN_GRID}) {
                int first = 0, second = 0;
                for (int i = start; i < start + grid.count(); i++) {
                    for (int j = 0; j < paths.pathsPerProbe(); j++) {
                        int pixel = paths.offset(i, j) + 2;
                        int energy = atlas.getRGB(pixel % width, pixel / width) & 4095;
                        if (energy == 0) continue;
                        if (j % 4 == 3) second++;
                        else first++;
                    }
                }
                assertTrue(first > grid.count() && second > grid.count());
                start += grid.count();
            }
            assertEquals(paths.probes(), start);
            assertEquals(paths.height(), atlas.getHeight());
        }
    }

    @Test
    void freightFloorKeepsTaskLightShadowsAndBlendsBothPendants() throws IOException {
        try (var source = Objects.requireNonNull(getClass().getResourceAsStream("/" + Warehouse.CONTACT))) {
            var map = ImageIO.read(source);
            // A shaded sheet below each desk and the concrete below the
            // gauge bench receive reflected light but no direct beam.
            int first = floorLamp(map, -26.59, 17.33);
            int second = floorLamp(map, -31.30, 22.14);
            int bench = floorLamp(map, -31.37, 43.34);
            assertTrue(first > 4 && first < 64);
            assertTrue(second > 4 && second < 80);
            assertTrue(bench > 4 && bench < 64);
            assertTrue(floorLamp(map, -29.66, 19.33) > 230, "Exposed sheet between the desks");

            // One pendant is obscured here. Crossing the midpoint between
            // fixtures used to switch the floor from black to fully lit.
            int low = 255, high = 0;
            for (int row = -2; row <= 2; row++) {
                int value = floorLamp(map, -17, 29.4 + row / 32.);
                low = Math.min(low, value);
                high = Math.max(high, value);
            }
            assertTrue(low > 120 && high < 225 && high - low < 20, "Discontinuous light in the aisle");
        }
    }

    private static int floorLamp(BufferedImage map, double x, double z) {
        int u = (int) ((-3 - x) * 1024 / 40);
        int v = (int) ((z - 13.4) * 32);
        return (map.getRGB(u, v) >>> 8) & 255;
    }

    @Test
    void floorsAndFurnishingsRetainSeparateContactAndLampVisibility() throws IOException {
        try (var source = Objects.requireNonNull(getClass().getResourceAsStream("/" + Warehouse.CONTACT))) {
            var map = ImageIO.read(source);
            assertTrue(map.getColorModel().hasAlpha(), "Cabin lamp visibility needs alpha");
            assertEquals(1024, map.getWidth());
            assertEquals(1280, map.getHeight());
            // Neither part of the atlas may hide empty channels in the other.
            for (int part = 0; part < 2; part++) {
                int[] low = {255, 255, 255, 255}, high = new int[4];
                int first = part == 0 ? 0 : 1024;
                int end = part == 0 ? 1024 : 1280;
                for (int y = first + 1; y < end - 1; y += 3) {
                    for (int x = 1; x < map.getWidth() - 1; x += 3) {
                        int pixel = map.getRGB(x, y);
                        for (int channel = 0; channel < 4; channel++, pixel >>>= 8) {
                            low[channel] = Math.min(low[channel], pixel & 255);
                            high[channel] = Math.max(high[channel], pixel & 255);
                        }
                    }
                }
                for (int channel = 0; channel < 4; channel++) {
                    assertTrue(low[channel] < 96 && high[channel] > 192,
                            "Missing visibility channel " + channel + " in part " + part);
                }
            }
            // Close to the floor the loose warp threads cast shadows. The
            // floor receiver has to rise over the rug to avoid self-shadow.
            int warp = 0, wool = 0;
            for (int x = 370; x < 610; x++) {
                warp += map.getRGB(x, 406) & 255;
                wool += map.getRGB(x, 423) & 255;
            }
            assertTrue(warp < 240 * 160 && wool > 240 * 220);
            // The book covers bare wood beside the cloth. Nearby wood at the
            // edge of the same table remains exposed to the hanging light.
            int book = map.getRGB(70, 1164), edge = map.getRGB(16, 1046);
            assertTrue((book & 255) < 48 && (edge & 255) > 192);
            assertTrue((book >>> 24) < 64 && (edge >>> 24) > 160);
        }
    }

    @Test
    void sharedLightmapChartsDoNotOverwriteTheirNeighbours() throws IOException {
        var occupied = new BitSet(2048 * 2048);
        int walls = 0, loftEdges = 0;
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
                    // Filtering a single wall chart across the loft transfers
                    // daylight from the attic to the shaded rim of the room.
                    if (in.coordinate(0, 1) < -10000 && (in.paint() >>> 24 & 127) == 10
                            && Math.max(right - x, bottom - y) > 60) {
                        int a = in.coordinate(0, 2), b = in.coordinate(1, 2), c = in.coordinate(2, 2);
                        if (Math.min(a, Math.min(b, c)) == 2720) {
                            assertEquals(2817, Math.max(a, Math.max(b, c)));
                            loftEdges++;
                        }
                    }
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
        assertEquals(4, loftEdges);
        assertTrue(walls > 0, "Large panels must use continuous charts across their diagonals");
        for (var path : new String[]{Warehouse.LIGHT, Warehouse.MORNING}) {
            try (var stream = getClass().getResourceAsStream("/" + path)) {
                var map = ImageIO.read(Objects.requireNonNull(stream));
                assertTrue(map.getColorModel().hasAlpha(), "Missing near-field visibility");
                assertEquals(2048, map.getWidth());
                boolean paired = path.equals(Warehouse.LIGHT);
                assertEquals(paired ? 4096 : 2048, map.getHeight());
                if (paired) {
                    long day = 0, night = 0;
                    for (int y = 0; y < 2048; y += 13) {
                        for (int x = 0; x < 2048; x += 17) {
                            int upper = map.getRGB(x, y);
                            int lower = map.getRGB(x, y + 2048);
                            assertEquals(upper >>> 24, lower >>> 24, "Contact visibility changed at dusk");
                            day += (upper >> 8) & 255;
                            night += (lower >> 8) & 255;
                        }
                    }
                    assertTrue(day > night && night > 0, "Missing or reversed twilight charts");
                }
            }
        }
    }

}
