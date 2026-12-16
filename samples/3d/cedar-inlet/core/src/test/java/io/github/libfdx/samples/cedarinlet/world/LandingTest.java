package io.github.libfdx.samples.cedarinlet.world;

import static io.github.libfdx.samples.cedarinlet.world.ModelFixtures.MODELS;

import io.github.libfdx.samples.cedarinlet.boating.Canoe;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.HashSet;
import java.util.Random;
import javax.imageio.ImageIO;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

final class LandingTest {
    @Test
    void lowerBoughsClearTheBankAndTheWarehousePathInWind() {
        var lake = new LakeTerrain();
        var trees = new SceneryMesh();
        new AlpineShore(trees, null).forest(new ForestStands(lake));
        assertFalse(lake.nearTrunk(-4.1, -12.7, .4), "A live tree was planted in the surf");
        float[] v = trees.copyVertices();
        int overPath = 0, onBank = 0;
        double[] gusts = {-.36, 1};
        for (int i = 0; i < v.length; i += SceneryMesh.FLOATS) {
            double y = v[i + 1];
            if (y > 6) continue;
            boolean needles = v[i + 8] == SceneryMesh.PINE;
            double bend = (Math.floor((v[i + 6] + 2) / 16) - 1) / 128;
            for (double load : gusts) {
                double x = v[i] + VegetationWind.EAST * load * bend;
                double z = v[i + 2] + VegetationWind.NORTH * load * bend;
                if (needles && y < 3) {
                    assertTrue(y > AlpineShore.surfaceHeight(x, z), "A live shoot entered the sloping shore");
                    onBank++;
                }
                if (Warehouse.approachDistance(x, z) < 1.32) {
                    assertTrue(y > AlpineShore.surfaceHeight(x, z) + 2.65, "Low branch over the freight path");
                    overPath++;
                }
            }
        }
        assertTrue(overPath > 0 && onBank > 0);
    }

    @Test
    void rootFlaresReachThroughTheSoilWithoutBreakingTheBarkCoordinates() {
        var stem = new SceneryMesh();
        var root = SceneryMesh.p(-7.2, AlpineShore.surfaceHeight(-7.2, 3.2), 3.2);
        FirStem.build(stem, root, 15.6, FirCrown.at(root), new LakeTerrain());
        float[] v = stem.copyVertices();
        double exposed = 0, buried = 0;
        for (int i = 0; i < v.length; i += SceneryMesh.FLOATS) {
            double x = v[i], y = v[i + 1], z = v[i + 2];
            double depth = AlpineShore.surfaceHeight(x, z) - y;
            double r = Math.hypot(x - root.x(), z - root.z());
            if (depth > .1) buried = Math.max(buried, r);
            if (depth < 0 && depth > -.1) exposed = Math.max(exposed, r);
            assertTrue(v[i + 6] >= -2 && v[i + 6] < 14, "Bark U overlaps a wind band");
            assertEquals(1., SceneryMesh.p(v[i + 3], v[i + 4], v[i + 5]).length(), .001);
        }
        assertTrue(buried > .4 && exposed > .4);
    }

    @Test
    void landingPlantsStayOnClearSoilAcrossTheBank() throws IOException {
        var rest = new SceneryMesh();
        var edges = new SceneryMesh();
        var lake = new LakeTerrain();
        var forest = new ForestStands(lake);
        var stones = ShoreAssets.stones(forest);
        var soil = new SceneryMesh();
        new AlpineShore(soil, stones).groundSurface();
        soil.survey(lake, 0, true);
        new AlpineShore(new SceneryMesh(), stones).forest(forest);
        new AlpineShore(rest, stones).plantGround(edges);
        float[] grass = edges.copyVertices();
        int specimen = 0;
        var fernCells = new HashSet<Long>();
        float fernSouth = Float.POSITIVE_INFINITY, fernNorth = Float.NEGATIVE_INFINITY;
        float south = Float.POSITIVE_INFINITY, north = Float.NEGATIVE_INFINITY;
        for (int i = 0; i < grass.length; i += SceneryMesh.FLOATS) {
            assertEquals(SceneryMesh.GRASS, grass[i + 8]);
            double x = grass[i], y = grass[i + 1], z = grass[i + 2];
            assertFalse(lake.blocksPlant(x, z, .027, y), "A wind-blown leaf can reach a rock or trunk");
            assertTrue(y >= AlpineShore.surfaceHeight(x, z) - .0001, "A leaf vertex went underground");
            if (grass[i + 6] > -2) {
                if (grass[i + 7] > .955) {
                    fernCells.add((long) Math.floor(x * 2) << 32 | ((long) Math.floor(z * 2) & 0xffffffffL));
                    fernSouth = Math.min(fernSouth, grass[i + 2]);
                    fernNorth = Math.max(fernNorth, grass[i + 2]);
                }
            } else if (grass[i + 6] > -4.5f) specimen++;
            else {
                south = Math.min(south, grass[i + 2]);
                north = Math.max(north, grass[i + 2]);
            }
        }
        assertTrue(specimen > 0);
        assertTrue(fernCells.size() > 200 && fernSouth < -20 && fernNorth > 23);
        assertTrue(south < -23 && north > 22);
        int stride = SceneryMesh.FLOATS;
        for (int i = 0; i < grass.length; i += 3 * stride) {
            for (int edge = 0; edge < 3; edge++) {
                int a = i + edge * stride, b = i + (edge + 1) % 3 * stride;
                double stem = grass[a + 6] > -2 ? .955 : .98;
                if (grass[a + 7] < stem || grass[b + 7] < stem) continue;
                double x = (grass[a] + grass[b]) * .5, z = (grass[a + 2] + grass[b + 2]) * .5;
                double y = (grass[a + 1] + grass[b + 1]) * .5;
                assertTrue(y >= AlpineShore.surfaceHeight(x, z) - .001, "The grass base cut through a terrain crease");
            }
        }
        float[] vertices = rest.copyVertices();
        int roots = 0, petioles = 0;
        for (int i = 0; i < vertices.length; i += SceneryMesh.FLOATS) {
            // This layer follows the soil displacement pass. Keep the rocks
            // with the other opaque scenery that occludes the shore.
            if (vertices[i + 8] == SceneryMesh.BARK) continue;
            assertEquals(SceneryMesh.GRASS, vertices[i + 8]);
            assertTrue(vertices[i + 6] >= 0, "All photographed ferns belong to the leaf-edge pass");
            double x = vertices[i], y = vertices[i + 1], z = vertices[i + 2];
            double u = vertices[i + 6], v = vertices[i + 7];
            if (u < 2 && v == 1) {
                double groundHeight = lake.plantingHeight(x, z);
                assertTrue(y <= groundHeight && y >= groundHeight - .026, "Root should enter the soil");
                if (z >= -5.68 && z < Landing.WALK_Z) assertTrue(Math.abs(x - Landing.trailX(z)) > .51);
                assertFalse(Warehouse.onSlab(x, z));
                roots++;
                continue;
            }
            if (u == 2) petioles++;
            double flex = 1 - v;
            double limit = u >= 2 ? .014 * (u - 2) * (u - 2) : .028 * flex * (.28 + .72 * flex);
            for (int side = -1; side <= 1; side += 2) {
                double px = x + side * VegetationWind.EAST * limit, pz = z + side * VegetationWind.NORTH * limit;
                double py = y + (u >= 2 ? .58 * side * limit : 0);
                assertTrue(py >= lake.plantingHeight(px, pz), "Blade passes below soil in a gust");
                assertFalse(lake.blocksPlant(px, pz, .001, py), "Blade catches a rock or tree");
            }
        }
        assertTrue(roots > 0 && petioles > 0);
    }

    @Test
    void localClearanceFollowsTheBankFloorAndStairTreads() {
        var lake = new LakeTerrain();
        var ground = new SceneryMesh();
        new AlpineShore(ground, null).groundSurface();
        ground.survey(lake, 0, true);
        double x = -1.629, z = -7.49;
        assertEquals(.1025, lake.cameraClearance(x, .978, z), .0001);
        assertEquals(.063, lake.cameraClearance(-9.14, 1.703, -6.149), .0001);
        assertEquals(.10, lake.cameraClearance(Warehouse.X, Warehouse.FLOOR + .10, Warehouse.FRONT + 2), .0001);
        assertEquals(.10, lake.cameraClearance(Landing.PIER_X + .9, Landing.DECK + .10, 0), .0001);
        for (int i = 0; i < Landing.TREADS; i++) {
            double tread = Landing.PORCH_Y - (i + 1) * Landing.STAIR_RISE;
            var p = Boathouse.world(-7.11, tread + .085, Landing.PORCH_Z + (i + .5) * Landing.STAIR_RUN);
            assertEquals(.085, lake.cameraClearance(p.x(), p.y(), p.z()), .0001);
            assertFalse(Landing.onVerge(p.x(), p.z(), .05));
        }
        for (double a : new double[]{-7.82, -6.53}) {
            var p = Boathouse.world(a, .72, -1.22);
            assertTrue(Landing.visibility(p.x(), p.z()) < .2, "The support shades its footing");
            assertTrue(lake.plantingHeight(p.x(), p.z()) > p.y());
        }
        assertTrue(Landing.onVerge(-1.23, 0, .21));
        assertFalse(Landing.onVerge(Landing.trailX(0) + .63, 0, .21));
        assertEquals(1, Landing.visibility(Landing.trailX(0), 0));
    }

    @Test
    void bothBasinSedgeModelsUseTheGroupedLeafArtwork() {
        var close = new SceneryMesh();
        MODELS.append(close, "sedge");
        var distant = new SceneryMesh();
        MODELS.append(distant, "sedge", 1);
        assertTrue(distant.count() > 0 && distant.count() < close.count());
        for (var model : new SceneryMesh[]{close, distant}) {
            float[] vertices = model.copyVertices();
            for (int i = 0; i < vertices.length; i += SceneryMesh.FLOATS) {
                assertTrue(vertices[i + 6] >= -6 && vertices[i + 6] <= -5);
                assertEquals(model == close ? SceneryMesh.GRASS : 37, vertices[i + 8]);
                assertTrue(Math.hypot(vertices[i], vertices[i + 2]) + GroundCoverSite.WIND <= GroundCoverSite.reach(BasinFloor.SEDGE, 1));
                if (vertices[i + 1] <= .02)
                    assertTrue(Math.hypot(vertices[i], vertices[i + 2]) <= GroundCoverSite.roots(BasinFloor.SEDGE, 1));
            }
        }
    }

    @Test
    void allBrushLevelsRetainRootedFrondsAndShootAttachmentsInsideThePlacementFootprint() throws IOException {
        BufferedImage atlas;
        try (var file = getClass().getResourceAsStream("/forest/fir-needles.png")) {
            assertNotNull(file);
            atlas = ImageIO.read(file);
        }
        var close = new SceneryMesh();
        int firstFern = MODELS.brush(close);
        var middle = new SceneryMesh();
        MODELS.append(middle, "brush", 1);
        var far = new SceneryMesh();
        MODELS.append(far, "brush", 2);
        var closeTips = new HashSet<SceneryMesh.Point>();
        var leafRoots = new HashSet<SceneryMesh.Point>();
        var leafTips = new HashSet<SceneryMesh.Point>();
        for (var model : new SceneryMesh[]{close, middle, far}) {
            float[] v = model.copyVertices();
            boolean left = false, right = false;
            int tips = 0;
            var roots = new HashSet<SceneryMesh.Point>();
            var ends = new HashSet<SceneryMesh.Point>();
            for (int i = 0; i < v.length; i += SceneryMesh.FLOATS) {
                if (model == close) assertEquals(i / SceneryMesh.FLOATS >= firstFern, v[i + 6] < 0);
                else assertEquals(model == middle ? 47 : 37, v[i + 8]);
                if (v[i + 1] <= .02)
                    assertTrue(Math.hypot(v[i], v[i + 2]) <= GroundCoverSite.roots(BasinFloor.BRUSH, 1));
                assertTrue(Math.hypot(v[i], v[i + 2]) + GroundCoverSite.WIND <= GroundCoverSite.reach(BasinFloor.BRUSH, 1));
                if (v[i + 6] >= 2) {
                    assertTrue(v[i + 6] <= 3);
                    if (model == close) assertEquals(SceneryMesh.GRASS, v[i + 8]);
                    var position = SceneryMesh.p(v[i], v[i + 1], v[i + 2]);
                    if (v[i + 6] == 2) roots.add(position);
                    if (v[i + 6] == 3) ends.add(position);
                }
                if (v[i + 6] >= 0) continue;
                assertTrue(v[i + 6] >= -2 && v[i + 6] <= -1.5);
                if (model == close) assertEquals(SceneryMesh.GRASS, v[i + 8]);
                assertTrue(v[i + 1] >= -.00001);
                if (v[i + 7] > .955) {
                    int texelX = (int) ((-1 - v[i + 6]) * atlas.getWidth());
                    int texelY = 768 + (int) (768 * v[i + 7]);
                    assertTrue((atlas.getRGB(texelX, texelY) >>> 24) >= 235, "The visible stem must reach the soil");
                    boolean nearLeft = Math.hypot(v[i] + .39, v[i + 2] - .43) < .016;
                    boolean nearRight = Math.hypot(v[i] - .56, v[i + 2] - .31) < .016;
                    assertEquals(0, v[i + 1], .00001);
                    assertTrue(nearLeft || nearRight);
                    left |= nearLeft;
                    right |= nearRight;
                }
                if (v[i + 7] < .021) {
                    var tip = SceneryMesh.p(v[i], v[i + 1], v[i + 2]);
                    if (model == close) closeTips.add(tip);
                    else assertTrue(closeTips.contains(tip), "A distant frond changed its silhouette");
                    tips++;
                }
            }
            assertTrue(left && right && tips > 0);
            assertFalse(roots.isEmpty());
            assertFalse(ends.isEmpty());
            if (model == close) {
                leafRoots.addAll(roots);
                leafTips.addAll(ends);
            } else if (model == middle) {
                assertEquals(leafRoots, roots);
                assertEquals(leafTips, ends);
            } else {
                assertTrue(leafRoots.containsAll(roots));
                assertTrue(leafTips.containsAll(ends));
            }
        }
    }

    @Test
    void leafContactFollowsTheRenderedBankTriangles() {
        var ground = new SceneryMesh();
        new AlpineShore(ground, null).groundSurface();
        float[] v = ground.copyVertices();
        int stride = SceneryMesh.FLOATS, checked = 0;
        for (int i = 0; i + 2 * stride < v.length; i += 3 * stride * 97) {
            double x = (v[i] + v[i + stride] + v[i + 2 * stride]) / 3.;
            double z = (v[i + 2] + v[i + stride + 2] + v[i + 2 * stride + 2]) / 3.;
            double bank = AlpineShore.coast(z) - x;
            if (Math.abs(z) > 27 || bank < 0 || bank > 16) continue;
            double y = (v[i + 1] + v[i + stride + 1] + v[i + 2 * stride + 1]) / 3.;
            assertEquals(y, AlpineShore.surfaceHeight(x, z), .00003);
            checked++;
        }
        assertTrue(checked > 100);
    }

    @Test
    void fernMidribsKeepTheirCurveAcrossAnUphillBank() {
        var mesh = new SceneryMesh();
        assertTrue(new ShoreFern(mesh, new LakeTerrain()).plant());
        assertSmoothFern(mesh, 28, 4, 12);
        var habits = new HashSet<Integer>();
        for (int i = 0; i < 12; i++) {
            var fern = new SceneryMesh();
            var crown = ShoreFern.varied(fern, new LakeTerrain(), .34, new Random(9846 + i * 131));
            assertTrue(crown.plantAt(ShoreFern.X, ShoreFern.Z, 7));
            assertSmoothFern(fern, 14, 2, 18);
            float[] v = fern.copyVertices();
            float high = 0;
            for (int j = 0; j < v.length; j += SceneryMesh.FLOATS) high = Math.max(high, v[j + 1] - v[1]);
            habits.add(Math.round(high * 100));
        }
        assertTrue(habits.size() >= 4, "Ferns of the same size should also vary in arch height");
    }

    private static void assertSmoothFern(SceneryMesh mesh, int rows, int columns, double maxTurn) {
        float[] vertices = mesh.copyVertices();
        int stride = SceneryMesh.FLOATS, row = columns * 6 * stride, midrib = row / 2;
        for (int start = 0; start < vertices.length; start += rows * row) {
            int previous = start + midrib, middle = previous + stride;
            for (int step = 1; step < rows; step++) {
                int next = start + step * row + midrib + stride;
                var a = SceneryMesh.p(vertices[middle] - vertices[previous], vertices[middle + 1] - vertices[previous + 1],
                        vertices[middle + 2] - vertices[previous + 2]).unit();
                var b = SceneryMesh.p(vertices[next] - vertices[middle], vertices[next + 1] - vertices[middle + 1],
                        vertices[next + 2] - vertices[middle + 2]).unit();
                assertTrue(a.x() * b.x() + a.y() * b.y() + a.z() * b.z() > Math.cos(Math.toRadians(maxTurn)),
                        "A change of terrain grade introduced an elbow in the frond");
                previous = middle;
                middle = next;
            }
        }
    }

    @Test
    void leafClearanceUsesTheRotatedRockOutlineAcrossCellEdges() {
        var lake = new LakeTerrain();
        var mesh = new SceneryMesh();
        mesh.box(-1, 0, -.13, 2, .4, .26, SceneryMesh.MOSS_STONE, SceneryMesh.WHITE);
        var shape = ForestStands.Cover.STONE_0;
        mesh.surveyObstacle(lake, shape, 0);
        lake.obstacle(shape, SceneryMesh.p(3.99, 1, 8.01), 1, 0, 1);
        assertTrue(lake.blocksPlant(4.13, 8.85, .031, 1.2));
        assertFalse(lake.blocksPlant(4.31, 8.85, .031, 1.2));
        assertFalse(lake.blocksPlant(3.99, 8.85, .031, 1.43));
        lake.trunk(SceneryMesh.p(15.92, 1, 8), 20);
        assertTrue(lake.blocksPlant(16.39, 8, .16, 1.3));
    }

    @Test
    void boulderSedgeReplacesOneRootInBothLandingLayouts() {
        // Seeded roots recorded from the JVM and TeaVM landing meshes.
        assertTrue(SedgeTuft.atBoulder(-1.410081, 10.085424));
        assertTrue(SedgeTuft.atBoulder(-1.378749, 10.229235));
        // The next closest tuft in each layout grows outside the planting site.
        assertFalse(SedgeTuft.atBoulder(-.97073, 9.69645));
        assertFalse(SedgeTuft.atBoulder(-1.369577, 9.836027));
    }

    @Test
    void bankClearsTheUndersideOfDeckAndGangway() {
        for (double z = Landing.PIER_Z; z <= Landing.PIER_Z + Landing.PIER_LENGTH; z += .05)
            for (double x = Landing.PIER_X; x <= Landing.PIER_X + Landing.PIER_WIDTH; x += .05)
                assertTrue(
                        AlpineShore.height(x, z) < 0,
                        "Pier must be over open water at " + x + ", " + z);
        for (double z = Landing.WALK_Z - Landing.WALK_WIDTH * .5;
                z <= Landing.WALK_Z + Landing.WALK_WIDTH * .5;
                z += .04)
            for (double x = Landing.SILL_X; x <= Landing.PIER_X; x += .04)
                assertTrue(
                        AlpineShore.height(x, z) < Landing.gangwayY(x) - .23,
                        "Bank crosses a gangway stringer");
    }

    @Test
    void foundationShadeFollowsBothStoneFacesAndReleasesOutsideTheWall() {
        double last = 0;
        for (double gap : new double[] {0, .06, .15, .36, .65, .93}) {
            var left = Boathouse.world(-7 - 3.127 - gap, 0, -7.2);
            var right = Boathouse.world(-7 + 3.127 + gap, 0, -7.2);
            var back = Boathouse.world(-7, 0, -7.2 - 3.31 - gap);
            double light = Landing.visibility(left.x(), left.z());
            assertEquals(light, Landing.visibility(right.x(), right.z()), 5e-6);
            assertEquals(light, Landing.visibility(back.x(), back.z()), 5e-6);
            assertTrue(light > last);
            if (gap == 0) assertTrue(light < .25);
            last = light;
        }
        assertEquals(1, last, 1e-9);
        var pad = Boathouse.world(-7.82, 0, -1.22);
        assertTrue(Landing.visibility(pad.x(), pad.z()) < .1);
    }

    @Test
    void stairTreadsClearTheGradedApproach() {
        for (int i = 0; i < Landing.TREADS; i++) {
            double top = Landing.PORCH_Y - (i + 1) * Landing.STAIR_RISE;
            for (double x = -7.90; x <= -6.32; x += .05)
                for (double run = .01; run < Landing.STAIR_RUN; run += .04) {
                    var p = Boathouse.world(x, 0, Landing.PORCH_Z + i * Landing.STAIR_RUN + run);
                    assertTrue(
                            AlpineShore.height(p.x(), p.z()) < top - .054, "Bank crosses a tread");
                }
        }
        var foot = Boathouse.world(-7.11, 0, Landing.PORCH_Z + Landing.TREADS * Landing.STAIR_RUN);
        assertEquals(Landing.FOOT, AlpineShore.height(foot.x(), foot.z()), .01);
    }

    @Test
    void porchDepthKeepsOpenSkySeparateFromTheRoofAndLanding() throws IOException {
        BufferedImage depth;
        try (var file = getClass().getResourceAsStream("/" + Boathouse.PORCH_DEPTH)) {
            assertNotNull(file);
            depth = ImageIO.read(file);
        }
        assertEquals(480, depth.getWidth());
        assertEquals(64, depth.getHeight());
        double drop = Boathouse.LANTERN.y() - Landing.PORCH_Y;
        // The middle of the chart faces outward. Swing down around the
        // cabin's right axis until these rays meet the level porch boards.
        for (int x : new int[]{145, 162}) {
            double pitch = Math.TAU * ((x + .5) / depth.getWidth() - .5);
            for (int row = 108; row < 148; row++) {
                double side = Math.PI * ((row + .5) / (4 * depth.getHeight()) - .5);
                double fall = -Math.sin(pitch) * Math.cos(side);
                assertEquals(drop, porchRange(depth, x, row) * fall, .021, "Elevation row " + row);
            }
        }
        assertEquals(.20, porchRange(depth, 0, 128), .026, "Siding behind the lamp");
        assertEquals(6.4, porchRange(depth, 240, 127), 1e-6);
        assertTrue(porchRange(depth, 360, 128) < 1.6);
    }

    private static double porchRange(BufferedImage depth, int x, int row) {
        int rgba = Integer.rotateLeft(depth.getRGB(x, row / 4), 8);
        return (rgba >>> (24 - 8 * (row % 4)) & 255) * (6.4 / 255);
    }

    @Test
    void dockBoardsAndStairTreadsMeetTheirSupports() {
        var mesh = new SceneryMesh();
        MODELS.append(mesh, "dock");
        MODELS.append(mesh, "cabin");
        float[] v = mesh.copyVertices();
        for (int i = 0; i < 40; i++) {
            double z = Landing.PIER_Z + (i + .5) * Landing.PIER_LENGTH / 40;
            for (double dx : new double[]{.15, Landing.PIER_WIDTH - .15})
                assertSeated(v, Landing.PIER_X + dx, Landing.DECK, z);
        }
        for (int i = 0; i < 25; i++) {
            double x = Landing.SILL_X + (i + .5) * (Landing.PIER_X - Landing.SILL_X) / 25;
            for (int side : new int[]{-1, 1})
                assertSeated(v, x, Landing.gangwayY(x), Landing.WALK_Z + side * (Landing.WALK_WIDTH / 2 - .12));
        }
        for (int i = 0; i < Landing.TREADS; i++) {
            for (double x : new double[]{-7.82, -6.53}) {
                var p = Boathouse.world(x, Landing.PORCH_Y - (i + 1) * Landing.STAIR_RISE,
                        Landing.PORCH_Z + i * Landing.STAIR_RUN + .21);
                assertSeated(v, p.x(), p.y(), p.z());
            }
        }
    }

    // Intersect a vertical line with the rendered triangles. The underside of the
    // board and the supporting face below it should coincide within a millimetre.
    private static void assertSeated(float[] v, double x, double y, double z) {
        double bottom = Double.NEGATIVE_INFINITY, support = Double.NEGATIVE_INFINITY;
        int stride = SceneryMesh.FLOATS;
        for (int i = 0; i < v.length; i += 3 * stride) {
            int j = i + stride, k = j + stride;
            double ax = v[j] - v[i], az = v[j+2] - v[i+2], bx = v[k] - v[i], bz = v[k+2] - v[i+2];
            double det = ax * bz - az * bx;
            if (Math.abs(det) < 1e-8) continue;
            double dx = x - v[i], dz = z - v[i+2];
            double a = (dx * bz - dz * bx) / det, b = (ax * dz - az * dx) / det;
            if (a < 0 || b < 0 || a + b > 1) continue;
            double h = v[i+1] + a * (v[j+1] - v[i+1]) + b * (v[k+1] - v[i+1]);
            if (h > y - .001) continue;
            if (v[i+4] < 0) bottom = Math.max(bottom, h);
            else support = Math.max(support, h);
        }
        assertTrue(Double.isFinite(bottom));
        assertEquals(bottom, support, .001, "Board at " + x + ", " + z);
    }

    @Test
    void mooringHardwareStaysOnTheDeckAndShadesItsContactPoints() throws IOException {
        BufferedImage atlas;
        try (var file = getClass().getResourceAsStream("/terrain/surface-heights.png")) {
            assertNotNull(file);
            atlas = ImageIO.read(file);
        }
        var mesh = new SceneryMesh();
        MODELS.append(mesh, "dock");
        float[] v = mesh.copyVertices();
        for (int material : new int[]{SceneryMesh.MOORING_LINE, SceneryMesh.METAL}) {
            int contacts = 0;
            long visibility = 0;
            for (int i = 0; i < v.length; i += SceneryMesh.FLOATS) {
                if (v[i + 8] != material) continue;
                double x = v[i], y = v[i + 1], z = v[i + 2];
                double across = (x - Landing.PIER_X) / Landing.PIER_WIDTH;
                double along = (z - Landing.PIER_Z) / Landing.PIER_LENGTH;
                assertTrue(across >= 0 && across <= 1 && along >= 0 && along <= 1);
                assertTrue(y >= Landing.DECK - .002);
                // Only the posts and their lashings can exceed the walker's step clearance.
                if (y > Landing.DECK + .10) assertTrue(y <= Landing.timberTop(x, z, .05));
                if (y <= Landing.DECK + .002) {
                    visibility += atlas.getRGB((int) (776 + 1264 * along), (int) (264 + 240 * across)) & 255;
                    contacts++;
                }
            }
            assertTrue(contacts > 0);
            assertTrue(visibility < 175L * contacts, "Missing contact shadow for material " + material);
        }
        assertTrue((atlas.getRGB(1408, 384) & 255) > 240, "Open deck should receive skylight");
    }

    @Test
    void launchClearsTheActualDockGeometry() {
        LakeTerrain lake = new LakeTerrain();
        for (int i = 0; i < MountainBasin.SAMPLES * MountainBasin.SAMPLES; i++)
            lake.surveyPoint(i, -8);
        SceneryMesh mesh = new SceneryMesh();
        MODELS.append(mesh, "dock");
        mesh.survey(lake, 0, true);
        Canoe boat = new Canoe();
        boat.reset();
        assertTrue(
                Canoe.clear(
                        lake,
                        boat.x,
                        boat.z,
                        (float) Math.sin(boat.yaw),
                        (float) Math.cos(boat.yaw)));
        assertFalse(Canoe.clear(lake, (float) (Landing.PIER_X + .5), boat.z, 0, 1));
        for (int i = 0; i < 210; i++) boat.update(1f / 60, 1, 0, true, lake);
        assertTrue(boat.z < Landing.PIER_Z);
    }

}
