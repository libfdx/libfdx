package io.github.libfdx.samples.cedarinlet.boating;

import io.github.libfdx.samples.cedarinlet.world.SceneryMesh;

import io.github.libfdx.graphics.g3d.GlbGeometry;
import io.github.libfdx.samples.cedarinlet.world.ModelGeometry;

/** Seated Rocketbox mesh. Vertex weights drive the upper arm, forearm and hand. */
public final class Paddler {
    public static void build(SceneryMesh mesh, byte[] bytes) {
        var model = new ModelGeometry(new GlbGeometry(bytes), "paddler");
        var arm = model.triangles.attribute("_ARM", 4);
        for (int i = 0; i < model.triangles.cornerCount(); i++) {
            int id = model.triangles.index(i);
            int weights = (int) arm.get(id, 0) << 16 | (int) arm.get(id, 1) << 8 | (int) arm.get(id, 2);
            mesh.vertex(model.position(id), model.normal(id), model.uv.get(id, 0), model.uv.get(id, 1),
                    (int) arm.get(id, 3), weights);
        }
    }

}
