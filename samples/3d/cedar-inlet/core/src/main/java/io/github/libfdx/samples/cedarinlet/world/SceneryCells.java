package io.github.libfdx.samples.cedarinlet.world;

import io.github.libfdx.samples.cedarinlet.render.Backdrop;

import io.github.libfdx.core.Disposable;
import io.github.libfdx.graphics.Buffer;
import io.github.libfdx.graphics.BufferDescriptor;
import io.github.libfdx.graphics.GraphicsDevice;
import io.github.libfdx.graphics.RenderPass;
import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.g3d.FrustumCuller3D;
import io.github.libfdx.math.BoundingBox;
import io.github.libfdx.math.Vector3;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;

public final class SceneryCells implements Disposable {
    /** Optional camera-pass diagnostic for the same terrain cells before and after LOD selection. */
    public interface TerrainInspection {
        void terrainRange(int originalTriangles, int submittedTriangles);

        void directTriangles(int count, int first, int level);

    }

    // A whole number of triangles, addressable by unsigned 16-bit indices on every provider.
    private static final int PAGE_VERTICES = 65535;
    private SceneryMesh.Indexed[] pages;
    private Buffer[] direct;
    private int lastElements;
    private SceneryMesh.Packed[] pending;
    private int uploaded;
    private SceneryLod[] reduced;
    private float[] errors;
    private boolean[][] distantCells;
    private float nearRange;
    private int origin;
    public BasinVisibility basin;
    private boolean disposed;
    private record Cell(int start, int end, BoundingBox bounds, BoundingBox reflected) {
        Cell(int start, int end, BoundingBox bounds) {
            this(start, end, bounds, BoundingBox.of(
                    Vector3.of(bounds.min().x(), -bounds.max().y(), bounds.min().z()),
                    Vector3.of(bounds.max().x(), -bounds.min().y(), bounds.max().z())));
        }

    }

    private static final int STRIDE = SceneryMesh.FLOATS * 3;
    private final ArrayList<Cell> cells = new ArrayList<>();
    private final ArrayList<Cell> strips = new ArrayList<>();
    private final FrustumCuller3D view = new FrustumCuller3D();

    SceneryCells(float[] data, int begin, int end, int metres) {
        this(data, begin, end, metres, OpeningBudget.UNLIMITED);
    }

    SceneryCells(float[] data, int begin, int end, int metres, OpeningBudget budget) {
        this(data, begin, end, metres, budget, false);
    }

    SceneryCells(float[] data, int begin, int end, int metres, OpeningBudget budget, boolean trees) {
        if (end == begin) return;
        float minY = Float.POSITIVE_INFINITY, maxY = -minY;
        float minX = Float.POSITIVE_INFINITY, minZ = minX, maxX = -minX, maxZ = -minX;
        for (int i = begin * SceneryMesh.FLOATS;
                i < end * SceneryMesh.FLOATS;
                i += SceneryMesh.FLOATS) {
            if ((i & 131071) == 0) budget.checkpoint();
            if (trees) {
                minY = Math.min(minY, data[i + 1]);
                maxY = Math.max(maxY, data[i + 1]);
            }
            minX = Math.min(minX, data[i]);
            minZ = Math.min(minZ, data[i + 2]);
            maxX = Math.max(maxX, data[i]);
            maxZ = Math.max(maxZ, data[i + 2]);
        }
        int columns = 1 + (int) ((maxX - minX) / metres), rows = 1 + (int) ((maxZ - minZ) / metres);
        // A low camera can see the foot of a fir without seeing its entire crown.
        // Taller bands keep draw counts manageable. Keep rows contiguous within
        // each band so adjacent visible cells can share one indexed draw.
        int bandHeight = 2 * metres;
        int bands = trees ? 1 + (int) ((maxY - minY) / bandHeight) : 1;
        int[] stops = new int[columns * rows * bands],
                dest = new int[stops.length],
                keys = new int[(end - begin) / 3];
        for (int i = 0; i < keys.length; i++) {
            if ((i & 16383) == 0) budget.checkpoint();
            int a = begin * SceneryMesh.FLOATS + i * STRIDE,
                    b = a + SceneryMesh.FLOATS,
                    c = b + SceneryMesh.FLOATS;
            double x = (data[a] + (double) data[b] + data[c]) / 3.,
                    z = (data[a + 2] + (double) data[b + 2] + data[c + 2]) / 3.;
            keys[i] =
                    Math.clamp((int) ((x - minX) / metres), 0, columns - 1)
                            + columns * Math.clamp((int) ((z - minZ) / metres), 0, rows - 1);
            if (trees) {
                double y = (data[a + 1] + (double) data[b + 1] + data[c + 1]) / 3.;
                keys[i] += columns * rows * Math.clamp((int) ((y - minY) / bandHeight), 0, bands - 1);
            }
            stops[keys[i]]++;
        }
        for (int i = 0, sum = 0; i < stops.length; i++) {
            dest[i] = sum;
            sum += stops[i];
            stops[i] = sum;
        }
        // Keep adjacent source triangles adjacent in each cell so the GPU can reuse vertices.
        int[] source = new int[keys.length];
        for (int i = 0; i < keys.length; i++) source[dest[keys[i]]++] = i;
        float[] temp = new float[STRIDE];
        int moved = 0;
        // Follow inverse cycles. Move each triangle once, including a cycle that covers most
        // of the mesh. The browser must be able to yield in the middle of that cycle.
        for (int i = 0; i < source.length; i++) {
            if (source[i] == i) continue;
            int base = begin * SceneryMesh.FLOATS;
            System.arraycopy(data, base + i * STRIDE, temp, 0, STRIDE);
            int current = i;
            while (source[current] != i) {
                if ((moved++ & 4095) == 0) budget.checkpoint();
                int next = source[current];
                System.arraycopy(data, base + next * STRIDE, data, base + current * STRIDE, STRIDE);
                source[current] = current;
                current = next;
            }
            System.arraycopy(temp, 0, data, base + current * STRIDE, STRIDE);
            source[current] = current;
        }
        for (int cell = 0; cell < stops.length; cell++) {
            if ((cell & 127) == 0) budget.checkpoint();
            int cellBegin = cell == 0 ? 0 : stops[cell - 1];
            if (cellBegin == stops[cell]) continue;
            int first = begin + 3 * cellBegin, last = begin + 3 * stops[cell];
            float x0 = Float.POSITIVE_INFINITY, y0 = x0, z0 = x0, x1 = -x0, y1 = -x0, z1 = -x0;
            float padding = .12f;
            for (int i = first * SceneryMesh.FLOATS;
                    i < last * SceneryMesh.FLOATS;
                    i += SceneryMesh.FLOATS) {
                // rigTree stores the maximum horizontal wind displacement in the U band.
                if (trees) padding = Math.max(padding, (float) Math.floor((data[i + 6] + 2) / 16) / 128f);
                x0 = Math.min(x0, data[i]);
                x1 = Math.max(x1, data[i]);
                y0 = Math.min(y0, data[i + 1]);
                y1 = Math.max(y1, data[i + 1]);
                z0 = Math.min(z0, data[i + 2]);
                z1 = Math.max(z1, data[i + 2]);
            }
            cells.add(
                    new Cell(
                            first,
                            last,
                            BoundingBox.of(
                                    Vector3.of(x0 - padding, y0 - .12f, z0 - padding),
                                    Vector3.of(x1 + padding, y1 + .12f, z1 + padding))));
        }
        // Cells are in grid order. Reject a strip with one bounds test before
        // visiting its individual cells, preserving contiguous index ranges.
        for (int first = 0; first < cells.size(); first += 16) {
            int last = Math.min(cells.size(), first + 16);
            float x0 = Float.POSITIVE_INFINITY, y0 = x0, z0 = x0, x1 = -x0, y1 = -x0, z1 = -x0;
            for (int i = first; i < last; i++) {
                var box = cells.get(i).bounds;
                x0 = Math.min(x0, box.min().x()); x1 = Math.max(x1, box.max().x());
                y0 = Math.min(y0, box.min().y()); y1 = Math.max(y1, box.max().y());
                z0 = Math.min(z0, box.min().z()); z1 = Math.max(z1, box.max().z());
            }
            strips.add(new Cell(first, last, BoundingBox.of(Vector3.of(x0, y0, z0), Vector3.of(x1, y1, z1))));
        }
    }

    /** Lower bound on distance to the mesh, capped at limit. Independent of camera orientation. */
    public float clearance(Camera camera, float limit) {
        double closest = (double) limit * limit;
        for (int i = 0; i < strips.size() && closest > 0; i++) {
            Cell strip = strips.get(i);
            if (distanceSquared(strip.bounds, camera, false) >= closest) continue;
            for (int j = strip.start; j < strip.end; j++) {
                closest = Math.min(closest, distanceSquared(cells.get(j).bounds, camera, false));
            }
        }
        return (float) Math.sqrt(closest);
    }

    public void extract(GraphicsDevice device, SceneryMesh mesh, int begin) {
        extract(device, mesh, begin, 0);
    }

    public void extract(GraphicsDevice device, SceneryMesh mesh, int begin, float spacing) {
        extract(device, mesh, begin, spacing, 18);
    }

    public void extract(GraphicsDevice device, SceneryMesh mesh, int begin, float spacing, float minDistance) {
        extract(device, mesh, begin, spacing, minDistance, null);
    }

    public void extract(GraphicsDevice device, SceneryMesh mesh, int begin, float spacing, float minDistance, LakeTerrain terrain) {
        pack(mesh, begin, spacing, minDistance, terrain);
        while (!uploadPage(device)) {
            // Synchronous callers need the entire mesh before returning.
        }
    }

    void pack(SceneryMesh mesh, int begin, float spacing, float minDistance, LakeTerrain terrain) {
        origin = begin;
        int length = mesh.count() - begin;
        pages = new SceneryMesh.Indexed[(length + PAGE_VERTICES - 1) / PAGE_VERTICES];
        pending = new SceneryMesh.Packed[pages.length];
        int[] ends = new int[cells.size()];
        if (spacing > 0) {
            for (int i = 0; i < ends.length; i++) ends[i] = cells.get(i).end;
            errors = new float[ends.length];
            distantCells = new boolean[2][ends.length];
            reduced = new SceneryLod[pages.length];
            nearRange = minDistance;
        }
        // Extracting a suffix releases its slots in the builder for the next part of the scene.
        for (int i = pages.length - 1; i >= 0; i--) {
            SceneryLod lod = reduced == null ? null : new SceneryLod(spacing, ends, errors);
            if (lod != null) lod.terrain = terrain;
            pending[i] = mesh.pack(begin + i * PAGE_VERTICES, lod, 0);
            if (reduced != null) reduced[i] = lod;
        }
    }

    /** Upload one 16-bit page on the rendering thread. Publish only after the final page. */
    public boolean uploadPage(GraphicsDevice device) {
        return uploadPage(device, false, null);
    }

    /** Keep the first layer's source until its pixels have been checked. Never publish trial indices to wireframe. */
    public boolean uploadPage(GraphicsDevice device, boolean trial, ByteBuffer scratch) {
        if (uploaded < pages.length) {
            var source = pending[uploaded];
            if (scratch != null) {
                if (direct == null) direct = new Buffer[2 * pages.length];
                direct[2 * uploaded] = expand(device, source.vertices(), source.triangles(), scratch);
                if (source.distant() != null && source.distant().hasRemaining())
                    direct[2 * uploaded + 1] = expand(device, source.vertices(), source.distant(), scratch);
            } else {
                pages[uploaded] = trial ? source.upload(device, null) : source.upload(device);
            }
            if (!trial) pending[uploaded] = null;
            uploaded++;
        }
        if (uploaded < pages.length) return false;
        if (!trial) pending = null;
        return true;
    }

    /** A failed probe discards only its private GPU buffers. Retry from the original packed bytes. */
    public void finishTrial(boolean accepted) {
        if (pending == null || uploaded != pages.length || direct != null)
            throw new IllegalStateException("No complete indexed scenery trial");
        for (int i = 0; i < pages.length; i++) {
            var source = pending[i];
            var lod = source.lod();
            if (!accepted) {
                pages[i].dispose();
                pages[i] = null;
                if (lod != null && lod.indices != null) {
                    lod.indices.dispose();
                    lod.indices = null;
                }
            } else if (source.inspection() != null) {
                source.inspection().register(pages[i].indices(), source.triangles(), source.level());
                if (lod != null && lod.indices != null)
                    source.inspection().register(lod.indices, source.distant(), 1);
            }
        }
        if (accepted) pending = null;
        else uploaded = 0;
    }

    public static ByteBuffer expansionScratch() {
        return ByteBuffer.allocateDirect(PAGE_VERTICES * SceneryMesh.VERTEX_BYTES).order(ByteOrder.nativeOrder());
    }

    // Copy packed bytes verbatim, including normalized bytes that would be NaNs interpreted as floats.
    private static Buffer expand(GraphicsDevice device, ByteBuffer vertices, ByteBuffer indices, ByteBuffer scratch) {
        scratch.clear();
        for (int i = 0; i < indices.limit(); i += 2) {
            int offset = Short.toUnsignedInt(indices.getShort(i)) * SceneryMesh.VERTEX_BYTES;
            for (int j = 0; j < SceneryMesh.VERTEX_BYTES; j += 4) scratch.putInt(vertices.getInt(offset + j));
        }
        scratch.flip();
        Buffer buffer = device.createBuffer(BufferDescriptor.staticVertex("Direct scenery triangles", scratch.remaining()));
        try {
            device.writeBuffer(buffer, scratch);
            return buffer;
        } catch (RuntimeException | Error failure) {
            buffer.dispose();
            throw failure;
        }
    }

    /** Number of triangle vertices sent by the most recent camera or survey draw. */
    public int lastElements() {
        return lastElements;
    }

    private int drawRange(RenderPass pass, int begin, int end, boolean distant, int boundPageAndLod) {
        if (pages == null) {
            pass.draw(end - begin, 1, begin, 0);
            return boundPageAndLod;
        }
        while (begin < end) {
            int index = (begin - origin) / PAGE_VERTICES;
            int offset = (begin - origin) % PAGE_VERTICES;
            var page = pages[index];
            int count = Math.min(end - begin, (direct == null ? page.count() : PAGE_VERTICES) - offset);
            int start = offset, elements = count;
            Buffer indices = direct == null ? page.indices() : null;
            if (distant) {
                var lod = reduced[index];
                start = lod.offsets[offset / 3];
                elements = lod.offsets[(offset + count) / 3] - start;
                indices = lod.indices;
            }
            if (pass instanceof TerrainInspection inspection && reduced != null && reduced[index].terrain != null)
                inspection.terrainRange(count / 3, elements / 3);
            if (elements > 0) {
                int binding = 2 * index + (distant ? 1 : 0);
                if (direct != null) {
                    if (binding != boundPageAndLod) pass.setVertexBuffer(direct[binding]);
                    if (pass instanceof TerrainInspection inspection) inspection.directTriangles(elements, start, distant ? 1 : 0);
                    else pass.draw(elements, 1, start, 0);
                } else {
                    if ((boundPageAndLod >> 1) != index) pass.setVertexBuffer(page.vertices());
                    if (binding != boundPageAndLod) pass.setIndexBuffer(indices);
                    pass.drawIndexed(elements, 1, start, 0, 0);
                }
                lastElements += elements;
                boundPageAndLod = binding;
            }
            begin += count;
        }
        return boundPageAndLod;
    }

    @Override
    public boolean isDisposed() {
        return disposed;
    }

    @Override
    public void dispose() {
        if (disposed) return;
        if (direct != null) for (var buffer : direct) if (buffer != null) buffer.dispose();
        if (reduced != null) for (var lod : reduced) if (lod != null && lod.indices != null) lod.indices.dispose();
        if (pages != null)
            for (var page : pages)
                if (page != null) page.dispose();
        pending = null;
        disposed = true;
    }

    public void draw(
            RenderPass pass,
            Camera camera,
            boolean reflection,
            boolean shadow,
            float x,
            float z,
            float range) {
        draw(pass, camera, reflection, shadow, x, z, range, 0, 0, 0, null);
    }

    /** Intersect both strip and cell bounds with the actual light volume when available. */
    public void drawSurvey(RenderPass pass, Camera camera, float x, float z, float range,
                           ForestStands.LocalProjection volume) {
        draw(pass, camera, false, true, x, z, range, 0, 0, 0, volume);
    }

    public void drawLayer(RenderPass pass, Camera camera, boolean reflection, float x, float z,
            int layer, float liveRadius) {
        drawLayer(pass, camera, reflection, x, z, layer, liveRadius, 0);
    }

    /** Select LOD in the pixels of the actual view, including reduced reflection and cached targets. */
    public void drawLayer(RenderPass pass, Camera camera, boolean reflection, float x, float z,
            int layer, float liveRadius, float focalPixels) {
        draw(pass, camera, reflection, false, x, z, 0, layer, liveRadius, focalPixels, null);
    }

    public boolean hasSurfaceWithin(Camera camera, boolean reflected, float range) {
        view.update(camera);
        for (int i = 0; i < strips.size(); i++) {
            Cell strip = strips.get(i);
            if (distant(strip.bounds, camera, reflected, range) || !visible(strip, reflected, false, 0, 0, 0)) continue;
            for (int j = strip.start; j < strip.end; j++) {
                Cell cell = cells.get(j);
                if (!distant(cell.bounds, camera, reflected, range) && visible(cell, reflected, false, 0, 0, 0)) return true;
            }
        }
        return false;
    }

    private void draw(RenderPass pass, Camera camera, boolean reflection, boolean shadow,
            float x, float z, float range, int layer, float liveRadius, float focalPixels, ForestStands.LocalProjection volume) {
        lastElements = 0;
        if (cells.isEmpty() || layer < 0 && liveRadius == 0) return;
        if (!shadow) view.update(camera);
        boolean useLod = !shadow && reduced != null;
        double focal = focalPixels;
        if (useLod && focal <= 0) focal = camera.viewportHeight() * .5 / Math.tan(Math.toRadians(camera.fieldOfView()) * .5);
        boolean distant = false;
        int first = 0, last = 0;
        int boundPageAndLod = -1;
        // The basin is stored in increasing world Z. Visit the nearer rows first so
        // the depth test can reject terrain behind them. Merge the same index spans
        // in either direction, keeping the triangle order inside each span intact.
        boolean backward = basin != null && !shadow && camera.direction().z() < 0;
        int step = backward ? -1 : 1;
        for (int j = backward ? strips.size() - 1 : 0; j >= 0 && j < strips.size(); j += step) {
            Cell strip = strips.get(j);
            if (layer < 0 && Backdrop.distant(strip.bounds, x, z, liveRadius)) continue;
            if (!visible(strip, reflection, shadow, x, z, range) || volume != null && !volume.intersects(strip.bounds, x, z)) continue;
            for (int i = backward ? strip.end - 1 : strip.start; i >= strip.start && i < strip.end; i += step) {
                Cell cell = cells.get(i);
                if (layer != 0 && (liveRadius == 0 || Backdrop.distant(cell.bounds, x, z, liveRadius)) != (layer > 0)) continue;
                if (!visible(cell, reflection, shadow, x, z, range) || volume != null && !volume.intersects(cell.bounds, x, z)) continue;
                boolean low = volume != null && reduced != null && volume.withinHalfTexel(errors[i]);
                if (useLod) {
                    var levels = distantCells[reflection ? 1 : 0];
                    double pixels = levels[i] ? 1.65 : 1.35;
                    low = distant(cell.bounds, camera, reflection, Math.max(nearRange, errors[i] * focal / pixels));
                    levels[i] = low;
                }
                if ((backward ? cell.end != first : cell.start != last) || low != distant) {
                    if (last > first) boundPageAndLod = drawRange(pass, first, last, distant, boundPageAndLod);
                    first = cell.start;
                    last = cell.end;
                } else if (backward) first = cell.start;
                else last = cell.end;
                distant = low;
            }
        }
        if (last > first) drawRange(pass, first, last, distant, boundPageAndLod);
    }

    private static boolean distant(BoundingBox bounds, Camera camera, boolean reflected, double range) {
        return distanceSquared(bounds, camera, reflected) > range * range;
    }

    private static double distanceSquared(BoundingBox bounds, Camera camera, boolean reflected) {
        var p = camera.position();
        double y = reflected ? -p.y() : p.y();
        var lo = bounds.min(); var hi = bounds.max();
        double dx = Math.max(0, Math.max(lo.x() - p.x(), p.x() - hi.x()));
        double dy = Math.max(0, Math.max(lo.y() - y, y - hi.y()));
        double dz = Math.max(0, Math.max(lo.z() - p.z(), p.z() - hi.z()));
        return dx * dx + dy * dy + dz * dz;
    }

    private boolean visible(Cell cell, boolean reflection, boolean shadow, float x, float z, float range) {
        var bounds = cell.bounds;
        if (shadow) return bounds.min().x() < x + range && bounds.max().x() > x - range
                && bounds.min().z() < z + range && bounds.max().z() > z - range;
        return (!reflection || bounds.max().y() >= -.015f)
                && view.isVisible(reflection ? cell.reflected : bounds, null)
                && (basin == null || !basin.hidden(bounds, reflection));
    }

}
