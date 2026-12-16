package io.github.libfdx.samples.cedarinlet.world;

import io.github.libfdx.graphics.g3d.GlbGeometry;

/** Shared iteration order for the offline lighting bake and the live mesh. Each paint has
 * its own glTF material. Two triangles may share a rectangular lightmap chart (ABC, BDC). */
public final class WarehouseCharts {
    private final Group[] groups;
    private final float[] bounds;
    private int count, corners;
    private int group, first;
    private Group current;

    private record Group(GlbGeometry.Primitive triangles, GlbGeometry.Attribute positions,
                         GlbGeometry.Attribute uv, GlbGeometry.Attribute print, int paint, int step) {}

    public WarehouseCharts(byte[] bytes) {
        var scene = new GlbGeometry(bytes);
        var root = scene.document();
        var obstacles = root.require("extras").require("obstacles").arrayValues();
        bounds = new float[obstacles.size() * 4];
        for (int i = 0; i < bounds.length; i++) bounds[i] = obstacles.get(i / 4).require(i % 4).floatValue();
        groups = new Group[scene.meshCount()];
        for (int i = 0; i < groups.length; i++) {
            var mesh = root.require("meshes").require(i);
            var extras = mesh.require("extras");
            int surface = extras.require("surface").intValue();
            boolean panel = extras.require("panel").booleanValue();
            int step = panel ? 6 : 3;
            var triangles = scene.triangles(i, 0);
            if (scene.primitiveCount(i) != 1 || surface < 0 || surface > 127 || triangles.cornerCount() % step != 0)
                throw new IllegalArgumentException("Invalid warehouse mesh " + i);
            int material = mesh.require("primitives").require(0).require("material").intValue();
            var color = root.require("materials").require(material)
                    .require("pbrMetallicRoughness").require("baseColorFactor");
            int paint = surface | (panel ? 128 : 0);
            for (int k = 0; k < 3; k++)
                paint = (paint << 8) | (int) Math.round(255 * Math.pow(color.require(k).floatValue(), 1 / 2.2));
            groups[i] = new Group(triangles, triangles.attribute("POSITION", 3),
                    triangles.attribute("TEXCOORD_0", 2),
                    Warehouse.hasPrint(50 + surface) ? triangles.attribute("TEXCOORD_1", 2) : null, paint, step);
            corners = Math.addExact(corners, triangles.cornerCount());
            count += triangles.cornerCount() / step;
        }
        if (count == 0) throw new IllegalArgumentException("Empty warehouse");
    }

    float[] bounds() {
        return bounds;
    }

    int corners() {
        return corners;
    }

    public int count() {
        return count;
    }

    public void next() {
        if (current != null) first += current.step;
        if (current == null || first == current.triangles.cornerCount()) {
            current = groups[group++];
            first = 0;
        }
    }

    public int paint() {
        return current.paint;
    }

    /** Coordinates in the lighting baker's Blender axes, in millimetres. */
    public int coordinate(int corner, int axis) {
        int vertex = current.triangles.index(first + corner);
        return switch (axis) {
            case 0 -> -(int) current.positions.get(vertex, 0);
            case 1 -> (int) current.positions.get(vertex, 2);
            case 2 -> (int) current.positions.get(vertex, 1);
            default -> throw new IndexOutOfBoundsException();
        };
    }

    /** UV on the shared print atlas, separate from the lighting chart. */
    float printCoordinate(int corner, int axis) {
        return current.print.get(current.triangles.index(first + corner), axis);
    }

    /** Recover the original 1/16 texel chart grid from normalized UVs. */
    public int texel(int corner, int axis) {
        int vertex = current.triangles.index(first + corner);
        return Math.round(current.uv.get(vertex, axis) * 32767.5f);
    }

}
