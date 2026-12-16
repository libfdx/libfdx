package io.github.libfdx.samples.cedarinlet.world;

import io.github.libfdx.graphics.g3d.GlbGeometry;
import java.io.IOException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class CedarModelsTest {
    @Test
    void packagedWildlifeRetainsTheShaderSurfaceCodes() {
        checkSurface("trout", 40);
        checkSurface("butterfly", 42);
        checkSurface("mosquito", 43);
    }

    private static void checkSurface(String name, int code) {
        var mesh = new SceneryMesh();
        ModelFixtures.MODELS.append(mesh, name);
        assertTrue(mesh.count() > 0);
        assertEquals(0, mesh.count() % 3);
        float[] corners = mesh.copyVertices();
        for (int i = 8; i < corners.length; i += SceneryMesh.FLOATS) {
            assertEquals((float) code, corners[i], name);
        }
    }

    @Test
    void troutRetainsTheSwimAxisAndPaintedRegionsUsedByTheShader() {
        var mesh = new SceneryMesh();
        ModelFixtures.MODELS.append(mesh, "trout");
        float[] vertices = mesh.copyVertices();
        float tail = 0, nose = 0;
        int regions = 0;
        for (int i = 0; i < vertices.length; i += SceneryMesh.FLOATS) {
            float z = vertices[i + 2], u = vertices[i + 6];
            assertTrue(u >= 0 && u < 5);
            regions |= 1 << (int) u;
            if (u < 1) assertEquals(.276f - z, u, .0001f);
            if (u >= 2 && u < 3) tail = Math.min(z, tail);
            nose = Math.max(z, nose);
        }
        assertEquals(0b11111, regions, "body, paired and dorsal fins, tail, eyes, gills and mouth");
        assertEquals(.276f, nose, .001f);
        assertEquals(.6065f, nose - tail, .001f);
    }

    @Test
    void landingAndCanoeUseMaterialsFromTheirOwnShaderBatches() {
        var mesh = new SceneryMesh();
        ModelFixtures.MODELS.append(mesh, "cabin");
        ModelFixtures.MODELS.append(mesh, "dock");
        int boat = mesh.count();
        ModelFixtures.MODELS.canoe(mesh);
        float[] vertices = mesh.copyVertices();
        for (int i = 0; i < mesh.count(); i++) {
            int code = SceneryMesh.timberMaterial((int) vertices[i * SceneryMesh.FLOATS + 8]);
            boolean supported = i < boat ? switch (code) {
                case SceneryMesh.GRANITE, SceneryMesh.CEDAR, SceneryMesh.SHAKES, SceneryMesh.END_GRAIN,
                        SceneryMesh.WEATHERED_SHAKE, SceneryMesh.DOCK_WOOD, SceneryMesh.MOORING_LINE, SceneryMesh.METAL -> true;
                default -> false;
            } : code == SceneryMesh.HULL || code == SceneryMesh.CANOE_WOOD || code == SceneryMesh.PADDLE;
            if (!supported) fail("Unexpected " + (i < boat ? "shore" : "boat") + " material " + code);
        }
    }

    @Test
    void grainAndReliefFollowTheSameAxesOnBoardsAndShakes() {
        checkBoards("cabin", SceneryMesh.CEDAR_PLANK);
        checkBoards("dock", SceneryMesh.DOCK_PLANK);
        checkBoards("cabin", SceneryMesh.SHAKE_TOP);
    }

    private static void checkBoards(String name, int base) {
        var mesh = new SceneryMesh();
        ModelFixtures.MODELS.append(mesh, name);
        var vertices = mesh.copyVertices();
        int stride = SceneryMesh.FLOATS;
        int found = 0;
        for (int i = 0; i < vertices.length; i += 3 * stride) {
            int material = (int) vertices[i + 8];
            if (material < base || material >= base + 4) continue;
            found++;
            for (int edge = 0; edge < 3; edge++) {
                int a = i + edge * stride, b = i + (edge + 1) % 3 * stride;
                int corner = (int) vertices[a + 8] - base;
                assertTrue(corner >= 0 && corner < 4, name);
                if (base == SceneryMesh.SHAKE_TOP) {
                    assertEquals(SceneryMesh.WEATHERED_SHAKE, SceneryMesh.timberMaterial(base + corner));
                    assertTrue(vertices[a + 4] > .72f, "Both slopes face the sky");
                    assertEquals(Math.floor(vertices[a + 7]), Math.floor(vertices[b + 7]), "Same grain strip");
                }
                int changed = corner ^ ((int) vertices[b + 8] - base);
                assertEquals((changed & 1) != 0, Math.abs(vertices[a + 6] - vertices[b + 6]) > 1e-5f, name);
                assertEquals((changed & 2) != 0, Math.abs(vertices[a + 7] - vertices[b + 7]) > 1e-5f, name);
            }
        }
        assertTrue(found > 0, name);
    }

    @Test
    void roofGeometryMatchesTheSnowLayerPlanesAndCornerDirections() {
        var mesh = new SceneryMesh();
        ModelFixtures.MODELS.append(mesh, "cabin");
        float[] vertices = mesh.copyVertices();
        double c = Math.cos(Boathouse.YAW), s = Math.sin(Boathouse.YAW);
        int slopes = 0;
        for (int i = 0; i < vertices.length; i += SceneryMesh.FLOATS) {
            int corner = (int) vertices[i + 8] - SceneryMesh.SHAKE_TOP;
            if (corner < 0 || corner > 3) continue;
            double x = vertices[i] - Boathouse.X, z = vertices[i + 2] - Boathouse.Z;
            double across = x * c - z * s, front = x * s + z * c;
            double y = vertices[i + 1];
            boolean porch = vertices[i + 7] >= 4;
            if (porch) assertTrue(front > 3.04 && Math.abs(across) < 3.28, "Porch footprint");
            slopes |= porch ? 4 : across > 0 ? 2 : 1;
            // Check the Blender asset against the snow shader's two planes in metres.
            double deck = porch ? 4.43 - (front - 3.1) * .28796 : 6.75 - Math.abs(across) * .689855;
            double relief = y - deck;
            if ((corner & 1) == 0) assertTrue(relief > .006 && relief < .018, "Recessed head");
            else assertTrue(relief > .023 && relief < .056, "Exposed lip");
            int next = i + (i / SceneryMesh.FLOATS % 3 == 2 ? -2 : 1) * SceneryMesh.FLOATS;
            int other = (int) vertices[next + 8] - SceneryMesh.SHAKE_TOP;
            if ((corner ^ other) == 2) {
                double dx = vertices[next] - vertices[i], dz = vertices[next + 2] - vertices[i + 2];
                double span = porch ? dx * c - dz * s : dx * s + dz * c;
                assertEquals(corner < 2, span > 0, "Snow spreads outwards on both edges");
            }
        }
        assertEquals(7, slopes, "Both sides of the main roof and the porch");
    }

    @Test
    void everyExportedPrototypeHasAUniqueNameAndUsableTriangleIndices() throws IOException {
        var glb = new GlbGeometry(ShoreAssets.read(CedarModels.FILE));
        var output = new SceneryMesh();
        assertThrows(IllegalArgumentException.class, () -> ModelFixtures.MODELS.append(output, "missing"));
        assertEquals(0, output.count());
        for (int i = 0; i < glb.meshCount(); i++) {
            String name = glb.meshName(i);
            var triangles = glb.triangles(i, 0);
            assertEquals(1, glb.primitiveCount(i));
            ModelFixtures.MODELS.append(output, name);
            assertEquals(triangles.cornerCount(), output.count(), name);
            output.truncate(0);
            for (int j = 0; j < triangles.cornerCount(); j += 3) {
                int a = triangles.index(j), b = triangles.index(j + 1), c = triangles.index(j + 2);
                assertTrue(a != b && b != c && c != a, name);
            }
        }
    }

}
