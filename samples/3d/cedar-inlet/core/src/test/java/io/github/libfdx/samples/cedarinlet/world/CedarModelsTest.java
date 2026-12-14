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
