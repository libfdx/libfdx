package io.github.libfdx.samples.cedarinlet.world;

import io.github.libfdx.graphics.g3d.GlbGeometry;

import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.*;

/** A named, unparented glTF prototype. Node translation arranges the catalogue preview.
 * Only the authored scale, including position dequantization, affects local instances. */
public final class ModelGeometry {
    public final GlbGeometry.Primitive triangles;
    public final GlbGeometry.Attribute uv;
    private final GlbGeometry.Attribute position, normal;
    private final double size;

    public ModelGeometry(GlbGeometry scene, String name) {
        var nodes = scene.document().require("nodes").arrayValues();
        int index = 0;
        while (index < nodes.size() && !nodes.get(index).stringValue("name", "").equals(name)) index++;
        if (index == nodes.size()) throw new IllegalArgumentException("Missing model " + name);
        var node = nodes.get(index);
        var scale = node.get("scale");
        size = scale == null ? 1 : scale.require(0).doubleValue();
        double sy = scale == null ? 1 : scale.require(1).doubleValue();
        double sz = scale == null ? 1 : scale.require(2).doubleValue();
        int mesh = node.require("mesh").intValue();
        if (scene.primitiveCount(mesh) != 1 || node.get("matrix") != null || node.get("rotation") != null
                || !Double.isFinite(size) || size <= 0 || size != sy || size != sz)
            throw new IllegalArgumentException("Apply transforms before exporting " + name);
        triangles = scene.triangles(mesh, 0);
        position = triangles.attribute("POSITION", 3);
        normal = triangles.attribute("NORMAL", 3);
        uv = triangles.attribute("TEXCOORD_0", 2);
    }

    public Point position(int id) {
        return p(position.get(id, 0) * size, position.get(id, 1) * size, position.get(id, 2) * size);
    }

    public Point normal(int id) {
        return p(normal.get(id, 0), normal.get(id, 1), normal.get(id, 2));
    }

}
