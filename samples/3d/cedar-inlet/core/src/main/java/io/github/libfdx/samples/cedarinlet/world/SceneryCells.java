package io.github.libfdx.samples.cedarinlet.world;

import io.github.libfdx.samples.cedarinlet.render.Backdrop;

import io.github.libfdx.core.Disposable;
import io.github.libfdx.graphics.GraphicsDevice;
import io.github.libfdx.graphics.RenderPass;
import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.g3d.FrustumCuller3D;
import io.github.libfdx.math.BoundingBox;
import io.github.libfdx.math.Vector3;

import java.util.ArrayList;

public final class SceneryCells implements Disposable {
    // A whole number of triangles, addressable by unsigned 16-bit indices on every provider.
    private static final int PAGE_VERTICES = 65535;
    private SceneryMesh.Indexed[] pages;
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

    /** Upper bound on the elevation of sight lines to ground or scenery entering the cloud layer. */
    public float cloudSilhouette(float x, float y, float z) {
        if (y > 700) return 1;
        double maxSlope = 0;
        for (int i = 0; i < cells.size(); i++) {
            var box = cells.get(i).bounds;
            // Includes crowns, perched or flying birds, rock envelopes and chart reprojection.
            double top = box.max().y() + 140;
            if (top < 940) continue;
            double dx = Math.max(0, Math.max(box.min().x() - x, x - box.max().x()) - 140);
            double dz = Math.max(0, Math.max(box.min().z() - z, z - box.max().z()) - 140);
            double run = dx * dx + dz * dz;
            if (run < 1) return 1;
            double rise = top - y;
            maxSlope = Math.max(maxSlope, rise * rise / run);
        }
        // Extra angular space for filtering the small partial-depth charts.
        return (float) Math.min(1, .08 + Math.sqrt(maxSlope / (1 + maxSlope)));
    }

    SceneryCells(float[] data, int begin, int end, int metres) {
        if (end == begin) return;
        float minX = Float.POSITIVE_INFINITY, minZ = minX, maxX = -minX, maxZ = -minX;
        for (int i = begin * SceneryMesh.FLOATS;
                i < end * SceneryMesh.FLOATS;
                i += SceneryMesh.FLOATS) {
            minX = Math.min(minX, data[i]);
            minZ = Math.min(minZ, data[i + 2]);
            maxX = Math.max(maxX, data[i]);
            maxZ = Math.max(maxZ, data[i + 2]);
        }
        int columns = 1 + (int) ((maxX - minX) / metres), rows = 1 + (int) ((maxZ - minZ) / metres);
        int[] stops = new int[columns * rows],
                dest = new int[stops.length],
                keys = new int[(end - begin) / 3];
        for (int i = 0; i < keys.length; i++) {
            int a = begin * SceneryMesh.FLOATS + i * STRIDE,
                    b = a + SceneryMesh.FLOATS,
                    c = b + SceneryMesh.FLOATS;
            double x = (data[a] + (double) data[b] + data[c]) / 3.,
                    z = (data[a + 2] + (double) data[b + 2] + data[c + 2]) / 3.;
            keys[i] =
                    Math.clamp((int) ((x - minX) / metres), 0, columns - 1)
                            + columns * Math.clamp((int) ((z - minZ) / metres), 0, rows - 1);
            stops[keys[i]]++;
        }
        for (int i = 0, sum = 0; i < stops.length; i++) {
            dest[i] = sum;
            sum += stops[i];
            stops[i] = sum;
        }
        // Keep adjacent source triangles adjacent in each cell so the GPU can reuse vertices.
        for (int i = 0; i < keys.length; i++) keys[i] = dest[keys[i]]++;
        float[] temp = new float[STRIDE];
        for (int i = 0; i < keys.length; i++) {
            while (keys[i] != i) {
                int other = keys[i];
                int a = begin * SceneryMesh.FLOATS + i * STRIDE;
                int b = begin * SceneryMesh.FLOATS + other * STRIDE;
                System.arraycopy(data, a, temp, 0, STRIDE);
                System.arraycopy(data, b, data, a, STRIDE);
                System.arraycopy(temp, 0, data, b, STRIDE);
                keys[i] = keys[other];
                keys[other] = other;
            }
        }
        for (int cell = 0; cell < stops.length; cell++) {
            int cellBegin = cell == 0 ? 0 : stops[cell - 1];
            if (cellBegin == stops[cell]) continue;
            int first = begin + 3 * cellBegin, last = begin + 3 * stops[cell];
            float x0 = Float.POSITIVE_INFINITY, y0 = x0, z0 = x0, x1 = -x0, y1 = -x0, z1 = -x0;
            for (int i = first * SceneryMesh.FLOATS;
                    i < last * SceneryMesh.FLOATS;
                    i += SceneryMesh.FLOATS) {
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
                                    Vector3.of(x0 - .12f, y0 - .12f, z0 - .12f),
                                    Vector3.of(x1 + .12f, y1 + .12f, z1 + .12f))));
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
        origin = begin;
        int length = mesh.count() - begin;
        pages = new SceneryMesh.Indexed[(length + PAGE_VERTICES - 1) / PAGE_VERTICES];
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
            pages[i] = mesh.extract(device, begin + i * PAGE_VERTICES, lod);
            if (reduced != null) reduced[i] = lod;
        }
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
            int count = Math.min(end - begin, page.count() - offset);
            int start = offset, elements = count;
            var indices = page.indices();
            if (distant) {
                var lod = reduced[index];
                start = lod.offsets[offset / 3];
                elements = lod.offsets[(offset + count) / 3] - start;
                indices = lod.indices;
            }
            if (elements > 0) {
                int binding = 2 * index + (distant ? 1 : 0);
                if ((boundPageAndLod >> 1) != index) pass.setVertexBuffer(page.vertices());
                if (binding != boundPageAndLod) pass.setIndexBuffer(indices);
                boundPageAndLod = binding;
                pass.drawIndexed(elements, 1, start, 0, 0);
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
        if (reduced != null) for (var lod : reduced) if (lod != null && lod.indices != null) lod.indices.dispose();
        if (pages != null)
            for (var page : pages)
                if (page != null) page.dispose();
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
        draw(pass, camera, reflection, shadow, x, z, range, 0, 0);
    }

    public void drawLayer(RenderPass pass, Camera camera, boolean reflection, float x, float z, int layer, float liveRadius) {
        draw(pass, camera, reflection, false, x, z, 0, layer, liveRadius);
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
            float x, float z, float range, int layer, float liveRadius) {
        if (cells.isEmpty() || layer < 0 && liveRadius == 0) return;
        if (!shadow) view.update(camera);
        boolean useLod = !shadow && reduced != null;
        double focal = useLod ? camera.viewportHeight() * .5 / Math.tan(Math.toRadians(camera.fieldOfView()) * .5) : 0;
        boolean distant = false;
        int first = 0, last = 0;
        int boundPageAndLod = -1;
        for (Cell strip : strips) {
            if (layer < 0 && Backdrop.distant(strip.bounds, x, z, liveRadius)) continue;
            if (!visible(strip, reflection, shadow, x, z, range)) continue;
            for (int i = strip.start; i < strip.end; i++) {
                Cell cell = cells.get(i);
                if (layer != 0 && (liveRadius == 0 || Backdrop.distant(cell.bounds, x, z, liveRadius)) != (layer > 0)) continue;
                if (!visible(cell, reflection, shadow, x, z, range)) continue;
                boolean low = false;
                if (useLod) {
                    var levels = distantCells[reflection ? 1 : 0];
                    double pixels = levels[i] ? 1.65 : 1.35;
                    low = distant(cell.bounds, camera, reflection, Math.max(nearRange, errors[i] * focal / pixels));
                    levels[i] = low;
                }
                if (cell.start != last || low != distant) {
                    if (last > first) boundPageAndLod = drawRange(pass, first, last, distant, boundPageAndLod);
                    first = cell.start;
                }
                distant = low;
                last = cell.end;
            }
        }
        if (last > first) drawRange(pass, first, last, distant, boundPageAndLod);
    }

    private static boolean distant(BoundingBox bounds, Camera camera, boolean reflected, double range) {
        var p = camera.position();
        double y = reflected ? -p.y() : p.y();
        var lo = bounds.min(); var hi = bounds.max();
        double dx = Math.max(0, Math.max(lo.x() - p.x(), p.x() - hi.x()));
        double dy = Math.max(0, Math.max(lo.y() - y, y - hi.y()));
        double dz = Math.max(0, Math.max(lo.z() - p.z(), p.z() - hi.z()));
        return dx * dx + dy * dy + dz * dz > range * range;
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
