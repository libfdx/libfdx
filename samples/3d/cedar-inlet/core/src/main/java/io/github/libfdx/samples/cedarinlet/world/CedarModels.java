package io.github.libfdx.samples.cedarinlet.world;

import io.github.libfdx.graphics.g3d.GlbGeometry;
import java.util.HashMap;
import java.util.Map;

/**
 * Indexed Blender prototypes used only while the opening scene is built.
 * The caller owns the bytes. Decode one mesh at a time into the same scratch storage
 * used by terrain generation, before the usual GPU packing, surveys and LOD passes.
 */
public final class CedarModels {
    public static final String FILE = "prototypes.glb";
    private final Map<String, GlbGeometry.Primitive> models = new HashMap<>();

    public CedarModels(byte[] bytes) {
        var scene = new GlbGeometry(bytes);
        for (int i = 0; i < scene.meshCount(); i++) {
            String name = scene.meshName(i);
            if (name.isEmpty() || scene.primitiveCount(i) != 1 || models.put(name, scene.triangles(i, 0)) != null)
                throw new IllegalArgumentException("Expected a unique single-primitive mesh for " + name);
        }
    }

    public void append(SceneryMesh mesh, String key, int level) {
        append(mesh, level == 0 ? key : key + "-" + level);
    }

    public void append(SceneryMesh mesh, String key) {
        var model = models.get(key);
        if (model == null) throw new IllegalArgumentException("Missing prototype " + key);
        mesh.appendIndexed(model);
    }

    public void canoe(SceneryMesh mesh) {
        append(mesh, "hull");
        append(mesh, "canoe");
        append(mesh, "paddle");
    }

    int brush(SceneryMesh mesh) {
        int first = mesh.count();
        append(mesh, "shrub");
        int shrubVertices = mesh.count() - first;
        append(mesh, "fern");
        return shrubVertices;
    }

}
