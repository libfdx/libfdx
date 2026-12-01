package io.github.libfdx.samples.cedarinlet.world;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class BasinSurfaceTest {
    @Test
    void shippedBasinIsWatertightAndMatchesGroundSampling() throws IOException {
        var mesh = new SceneryMesh();
        var forest = new ForestStands();
        var terrain = new LakeTerrain();
        MountainBasin.build(mesh, asset("terrain/elevation.bin"), asset("terrain/basin-ridges.bin"), asset("terrain/basin-cover.bin"),
                forest, new ShoreStones(asset("terrain/shore-stones.bin"), forest), terrain);

        float[] vertices = mesh.copyVertices();
        Set<Edge> open = new HashSet<>();
        int triangles = 0;
        int stride = SceneryMesh.FLOATS;
        for (int i = 0; i < vertices.length; i += 3 * stride) {
            if (vertices[i + 8] != MountainBasin.MATERIAL) continue;
            triangles++;
            Vertex a = Vertex.at(vertices, i);
            Vertex b = Vertex.at(vertices, i + stride);
            Vertex c = Vertex.at(vertices, i + 2 * stride);
            double x = (a.x + (double) b.x + c.x) / 3;
            double z = (a.z + (double) b.z + c.z) / 3;
            // Inside the landing, the authored shoreline also contributes to floorHeight.
            if (x * x + z * z > 540 * 540)
                assertEquals((a.y + (double) b.y + c.y) / 3, terrain.floorHeight(x, z), .01);
            match(open, a, b);
            match(open, b, c);
            match(open, c, a);
        }
        assertTrue(triangles >= 2 * (MountainBasin.SAMPLES - 1) * (MountainBasin.SAMPLES - 1));
        assertTrue(open.isEmpty(), () -> open.size() + " unmatched interior edges, including " + open.iterator().next());
    }

    private static void match(Set<Edge> open, Vertex a, Vertex b) {
        if (a.u == b.u && (a.u == 0 || a.u == 1) || a.v == b.v && (a.v == 0 || a.v == 1)) return;
        if (!open.remove(new Edge(b, a))) assertTrue(open.add(new Edge(a, b)), "Repeated triangle edge");
    }

    private static byte[] asset(String name) throws IOException {
        try (var stream = BasinSurfaceTest.class.getResourceAsStream("/" + name)) {
            assertNotNull(stream, name);
            return stream.readAllBytes();
        }
    }

    private record Vertex(float x, float y, float z, float u, float v) {
        static Vertex at(float[] vertices, int i) {
            return new Vertex(vertices[i], vertices[i + 1], vertices[i + 2], vertices[i + 6], vertices[i + 7]);
        }

    }

    private record Edge(Vertex from, Vertex to) {}

}
