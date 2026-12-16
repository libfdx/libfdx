package io.github.libfdx.samples.cedarinlet.world;

import io.github.libfdx.graphics.Buffer;
import io.github.libfdx.graphics.BufferDescriptor;
import io.github.libfdx.graphics.GraphicsDevice;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

/** Reduced index ranges over the original textured vertices. Each spatial cell can switch independently. */
final class SceneryLod {
    final float spacing;
    final int[] ends;
    final float[] errors;
    int[] offsets;
    Buffer indices;
    LakeTerrain terrain;

    SceneryLod(float spacing, int[] ends, float[] errors) {
        this.spacing = spacing;
        this.ends = ends;
        this.errors = errors;
    }

    ByteBuffer reduce(float[] data, int first, int[] ids, int unique, OpeningBudget budget) {
        offsets = new int[ids.length / 3 + 1];
        var out = ByteBuffer.allocateDirect(ids.length * 2).order(ByteOrder.nativeOrder());
        var work = new Reduction(data, ids, unique, first, spacing, terrain);
        int cell = Arrays.binarySearch(ends, first + 1);
        if (cell < 0) cell = -cell - 1;
        for (int begin = 0; begin < ids.length; cell++) {
            if ((cell & 15) == 0) budget.checkpoint();
            int end = Math.min(ids.length, ends[cell] - first);
            float error = work.reduce(begin, end, out, offsets);
            errors[cell] = Math.max(errors[cell], error);
            begin = end;
        }
        offsets[ids.length / 3] = out.position() / 2;
        return out.flip();
    }

    void upload(GraphicsDevice device, ByteBuffer out, SceneryMesh.IndexSink inspection) {
        if (out.hasRemaining()) {
            indices = device.createBuffer(BufferDescriptor.staticIndex("Distant scenery triangles", out.remaining()));
            try {
                device.writeBuffer(indices, out);
                if (inspection != null) inspection.register(indices, out, 1);
            } catch (RuntimeException | Error e) {
                indices.dispose();
                throw e;
            }
        }
    }

    private static boolean soil(int material) {
        return material == SceneryMesh.EARTH || material == SceneryMesh.FOREST_SOIL || material == MountainBasin.MATERIAL;
    }

    private static final class Reduction {
        final float[] v;
        final int[] ids, source, parent, edges;
        final boolean[] locked;
        final int[] binX, binY, binZ;
        final int first;
        final double spacing;
        int[] head, tail, next;
        double[] slopeX, slopeZ, winding;
        final LakeTerrain terrain;

        Reduction(float[] data, int[] ids, int unique, int first, float spacing, LakeTerrain terrain) {
            v = data; this.ids = ids; this.first = first; this.spacing = spacing;
            this.terrain = terrain;
            source = new int[unique]; parent = new int[unique]; locked = new boolean[unique];
            Arrays.fill(source, -1);
            binX = new int[unique]; binY = new int[unique]; binZ = new int[unique];
            edges = new int[ids.length];
        }

        int root(int i) {
            while (i != parent[i]) {
                parent[i] = parent[parent[i]];
                i = parent[i];
            }
            return i;
        }

        void join(int a, int b) {
            a = root(a); b = root(b);
            if (a == b || binX[a] != binX[b] || binZ[a] != binZ[b] || binY[a] != binY[b] || locked[a] && locked[b]) return;
            int pa = source[a], pb = source[b];
            int material = (int) v[pa + 8];
            int other = (int) v[pb + 8];
            // Corner bits describe the shading. The face is one material at every LOD.
            if (material != other && SceneryMesh.timberMaterial(material) != SceneryMesh.timberMaterial(other)) return;
            if (material >= 24 && material <= 26) {
                for (int weight = 9; weight < 12; weight++)
                    if (Math.abs(v[pa + weight] - v[pb + weight]) > .035) return;
            }
            if ((material >= 24 && material <= 26 || material == 44 || material == 45)
                    && (Math.abs(v[pa + 6] - v[pb + 6]) > .085 || Math.abs(v[pa + 7] - v[pb + 7]) > .085)) return;
            if (v[pa + 6] < -.5 && v[pa + 8] == SceneryMesh.GRASS
                    && Math.abs(v[pa + 6] - v[pb + 6]) > .045) return;
            int keep = locked[b] || !locked[a] && b < a ? b : a;
            int remove = keep == a ? b : a;
            if (soil(material)) {
                // One steep crease must not force a whole mountain tile to keep its dense mesh.
                // Try only connected collapses that keep the winding and measured height of
                // every incident face. Preserve the original rim where independent cells meet.
                double limit = material == MountainBasin.MATERIAL ? 4.5 : material == SceneryMesh.EARTH ? .015 : .10;
                if (!terrainCollapse(remove, keep, limit)) {
                    if (locked[keep] || !terrainCollapse(keep, remove, limit)) return;
                    int swap = keep; keep = remove; remove = swap;
                }
                next[tail[keep]] = head[remove];
                tail[keep] = tail[remove];
            }
            parent[remove] = keep;
        }

        private void terrainFaces(int begin, int end) {
            if (head == null) {
                head = new int[parent.length]; tail = new int[parent.length]; next = new int[ids.length];
                slopeX = new double[ids.length / 3]; slopeZ = new double[slopeX.length]; winding = new double[slopeX.length];
            }
            for (int i = begin; i < end; i++) head[ids[i]] = -1;
            for (int i = begin; i < end; i++) {
                int id = ids[i];
                next[i] = head[id];
                if (head[id] < 0) tail[id] = i;
                head[id] = i;
            }
            for (int i = begin; i < end; i += 3) {
                int a = source[ids[i]], b = source[ids[i + 1]], c = source[ids[i + 2]], t = i / 3;
                double ux = v[b] - v[a], uy = v[b + 1] - v[a + 1], uz = v[b + 2] - v[a + 2];
                double vx = v[c] - v[a], vy = v[c + 1] - v[a + 1], vz = v[c + 2] - v[a + 2];
                double area = ux * vz - uz * vx;
                winding[t] = area;
                slopeX[t] = Math.abs(area) < 1e-9 ? 0 : (uy * vz - uz * vy) / area;
                slopeZ[t] = Math.abs(area) < 1e-9 ? 0 : (ux * vy - uy * vx) / area;
                if (terrain != null) {
                    double x = (v[a] + v[b] + v[c]) / 3., z = (v[a+2] + v[b+2] + v[c+2]) / 3.;
                    double radius = Math.max(Math.hypot(v[a]-x,v[a+2]-z),
                            Math.max(Math.hypot(v[b]-x,v[b+2]-z),Math.hypot(v[c]-x,v[c+2]-z)));
                    if (terrain.supportsScenery((int) v[a+8], x, z, radius,
                            Math.min(v[a+1], Math.min(v[b+1], v[c+1])), Math.max(v[a+1], Math.max(v[b+1], v[c+1])))) {
                        // A collapse along a face's own plane can still erase the face and let a
                        // neighbouring slope extend underneath its scenery. Keep the supporting triangle.
                        locked[ids[i]] = locked[ids[i+1]] = locked[ids[i+2]] = true;
                    }
                }
            }
        }

        private boolean terrainCollapse(int remove, int keep, double limit) {
            int dest = source[keep];
            for (int corner = head[remove]; corner >= 0; corner = next[corner]) {
                int p = source[ids[corner]], t = corner / 3;
                double height = v[p + 1] + slopeX[t] * (v[dest] - v[p]) + slopeZ[t] * (v[dest + 2] - v[p + 2]);
                // Grass roots use the full soil surface. A coarse face beneath a planted stand
                // must still meet it, even when a few metres of rock error would be subpixel.
                boolean grass = v[p + 8] == SceneryMesh.FOREST_SOIL || v[p + 8] == MountainBasin.MATERIAL
                        && v[p + 1] < 850 && v[p + 1] > -30 && (int) (v[p + 11] * 255 + .5) >= 8
                        && slopeX[t] * slopeX[t] + slopeZ[t] * slopeZ[t] < 1.10;
                if (Math.abs(v[dest + 1] - height) > (grass ? .008 : limit)) return false;
                int a = root(ids[3 * t]), b = root(ids[3 * t + 1]), c = root(ids[3 * t + 2]);
                a = source[a == remove ? keep : a]; b = source[b == remove ? keep : b]; c = source[c == remove ? keep : c];
                double area = (v[b] - v[a]) * (v[c + 2] - v[a + 2]) - (v[b + 2] - v[a + 2]) * (v[c] - v[a]);
                if (winding[t] * area < -1e-8) return false;
            }
            return true;
        }

        private static int edge(int a, int b) {
            return Math.min(a, b) << 16 | Math.max(a, b);
        }

        float reduce(int begin, int end, ByteBuffer out, int[] offsets) {
            int n = 0;
            int cellStart = (first + begin) * SceneryMesh.FLOATS;
            for (int i = begin; i < end; i++) {
                int id = ids[i], p = (first + i) * SceneryMesh.FLOATS, mat = (int) v[p + 8];
                // Adjacent triangles share vertices. Initialize each once for this cell.
                if (source[id] < cellStart) {
                    parent[id] = id;
                    source[id] = p;
                    double step = mat == SceneryMesh.FOREST_SOIL ? Math.min(spacing, 3.) : spacing;
                    int wood = SceneryMesh.timberMaterial(mat);
                    // Below half a tread width and the smallest pile radius. Coarser
                    // bins can join opposite faces and open gaps along the gangway.
                    if (wood == SceneryMesh.DOCK_WOOD) step = Math.min(step, .086);
                    binX[id] = (int) Math.floor(v[p] / step);
                    binZ[id] = (int) Math.floor(v[p + 2] / step);
                    binY[id] = soil(mat) ? 0 : (int) Math.floor(v[p + 1] / step);
                    // A single bin can swallow the entire exposed face of a board or split shake.
                    boolean deck = v[p + 4] > .95 && (wood == SceneryMesh.CEDAR || wood == SceneryMesh.DOCK_WOOD);
                    boolean shake = wood == SceneryMesh.WEATHERED_SHAKE && mat != wood;
                    locked[id] = deck || shake || mat == SceneryMesh.GRASS && v[p + 6] < -.5
                            && (v[p + 7] >= .955 || v[p + 7] <= .021);
                }
                if (soil(mat)) edges[n++] = edge(id, ids[i % 3 == 2 ? i - 2 : i + 1]);
            }
            // The original open edges include the border with both the next cell and the next
            // 16-bit page. Keep both ends so independently selected terrain levels always meet.
            Arrays.sort(edges, 0, n);
            if (n > 0) terrainFaces(begin, end);
            for (int i = 0; i < n;) {
                int k = i + 1;
                while (k < n && edges[k] == edges[i]) k++;
                if (k == i + 1) { locked[edges[i] >>> 16] = true; locked[edges[i] & 65535] = true; }
                i = k;
            }
            for (int i = begin; i < end; i += 3) {
                join(ids[i], ids[i + 1]); join(ids[i + 1], ids[i + 2]); join(ids[i + 2], ids[i]);
            }
            double error = 0;
            boolean valid = true;
            for (int i = begin; i < end; i += 3) {
                int a = source[ids[i]], b = source[ids[i + 1]], c = source[ids[i + 2]];
                double ux = v[b] - v[a], uy = v[b + 1] - v[a + 1], uz = v[b + 2] - v[a + 2];
                double vx = v[c] - v[a], vy = v[c + 1] - v[a + 1], vz = v[c + 2] - v[a + 2];
                double nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
                boolean ground = soil((int) v[a + 8]) && Math.abs(ny) > 1e-8;
                if (ground) {
                    int p = source[root(ids[i])], q = source[root(ids[i + 1])], s = source[root(ids[i + 2])];
                    double area = (v[q + 2] - v[p + 2]) * (v[s] - v[p]) - (v[q] - v[p]) * (v[s + 2] - v[p + 2]);
                    if (ny * area < -1e-7) { valid = false; break; }
                }
                for (int j = i; j < i + 3; j++) {
                    int p = source[ids[j]], q = source[root(ids[j])];
                    double dx = v[q] - v[p], dy = v[q + 1] - v[p + 1], dz = v[q + 2] - v[p + 2];
                    double movement = ground ? Math.abs((nx * dx + ny * dy + nz * dz) / ny)
                            : Math.sqrt(dx * dx + dy * dy + dz * dz);
                    error = Math.max(error, movement);
                }
            }
            for (int i = begin; i < end; i += 3) {
                offsets[i / 3] = out.position() / 2;
                int a = ids[i], b = ids[i + 1], c = ids[i + 2];
                if (valid) { a = root(a); b = root(b); c = root(c); }
                if (a != b && b != c && a != c) out.putShort((short) a).putShort((short) b).putShort((short) c);
            }
            return valid ? (float) error : 0;
        }
    }

}
