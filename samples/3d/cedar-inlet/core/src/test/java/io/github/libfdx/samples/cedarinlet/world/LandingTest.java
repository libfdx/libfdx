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
    void photographedSedgesAndFernsGrowOnClearSoilAcrossTheLanding() throws IOException {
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
        for (int i = 0; i < vertices.length; i += SceneryMesh.FLOATS) {
            if (vertices[i + 8] != SceneryMesh.GRASS) continue;
            assertTrue(vertices[i + 6] >= 0, "All photographed ferns belong to the leaf-edge pass");
        }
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
            }
        }
    }

    @Test
    void nearAndDistantBasinFernsShareRootedSpinesInsideThePlacementFootprint() throws IOException {
        BufferedImage atlas;
        try (var file = getClass().getResourceAsStream("/forest/fir-needles.png")) {
            assertNotNull(file);
            atlas = ImageIO.read(file);
        }
        var close = new SceneryMesh();
        int firstFern = MODELS.brush(close);
        var far = new SceneryMesh();
        MODELS.append(far, "brush", 1);
        var closeTips = new HashSet<SceneryMesh.Point>();
        for (var model : new SceneryMesh[]{close, far}) {
            float[] v = model.copyVertices();
            boolean left = false, right = false;
            int tips = 0;
            for (int i = 0; i < v.length; i += SceneryMesh.FLOATS) {
                if (model == close) assertEquals(i / SceneryMesh.FLOATS >= firstFern, v[i + 6] < 0);
                if (v[i + 6] >= 0) continue;
                assertTrue(v[i + 6] >= -2 && v[i + 6] <= -1.5);
                assertEquals(model == close ? SceneryMesh.GRASS : 37, v[i + 8]);
                assertTrue(v[i + 1] >= -.00001);
                assertTrue(Math.hypot(v[i], v[i + 2]) + GroundCoverSite.WIND <= GroundCoverSite.reach(BasinFloor.BRUSH, 1));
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
