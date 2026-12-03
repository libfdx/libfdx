package io.github.libfdx.samples.cedarinlet.render;

import io.github.libfdx.core.Disposable;
import io.github.libfdx.graphics.Buffer;
import io.github.libfdx.graphics.GraphicsDevice;
import io.github.libfdx.graphics.RenderPass;
import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.g3d.FrustumCuller3D;
import io.github.libfdx.math.BoundingBox;
import io.github.libfdx.math.Matrix4;
import io.github.libfdx.math.Vector3;
import io.github.libfdx.samples.cedarinlet.boating.LakeWaves;
import io.github.libfdx.samples.cedarinlet.world.SceneryMesh;
import io.github.libfdx.samples.cedarinlet.world.SceneryMesh.Point;
import java.util.ArrayList;

import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.*;

/** The lake's camera-centred polar mesh, in independently visible wedges. */
public final class LakeSurface implements Disposable {
    private static final int SECTORS = 192, SECTORS_PER_TILE = 8, RINGS_PER_TILE = 24;
    private record Tile(int first, int end, BoundingBox bounds) {}
    private final ArrayList<Tile> tiles = new ArrayList<>();
    private final SceneryMesh.Indexed mesh;
    private final FrustumCuller3D frustum = new FrustumCuller3D();
    private final Matrix4 translation = new Matrix4();
    private final float[] basis = new float[16];

    public LakeSurface(GraphicsDevice device, SceneryMesh builder) {
        int start = builder.count();
        var radii = new ArrayList<Double>();
        double radius = 0;
        radii.add(radius);
        while (radius < 31500) {
            radius = radius > 520 ? radius * 1.48 : radius + Math.max(.30, radius * .029);
            radii.add(radius);
        }
        // Pitch of the longest radial or circumferential edge touching this ring.
        // The shader uses it both to filter displacement and to guard clipping at tile edges.
        var pitch = new float[radii.size()];
        double sectorWidth = 2 * Math.sin(Math.PI / SECTORS);
        for (int i = 0; i < pitch.length; i++) {
            double inner = radii.get(Math.max(0, i - 1)), outer = radii.get(Math.min(i + 1, pitch.length - 1));
            double r = radii.get(i);
            pitch[i] = (float) Math.max(outer * sectorWidth, Math.max(r - inner, outer - r));
        }
        var rings = new Point[radii.size()][SECTORS];
        for (int sector = 0; sector < SECTORS; sector++) {
            double angle = 2 * Math.PI * sector / SECTORS;
            for (int ring = 0; ring < radii.size(); ring++) {
                rings[ring][sector] = p(radii.get(ring) * Math.cos(angle), 0, radii.get(ring) * Math.sin(angle));
            }
        }
        Point up = p(0, 1, 0);
        for (int sector = 0; sector < SECTORS; sector += SECTORS_PER_TILE) {
            for (int row = 0; row < rings.length - 1; row += RINGS_PER_TILE) {
                int first = builder.count() - start;
                int last = Math.min(row + RINGS_PER_TILE, rings.length - 1);
                float x0 = Float.POSITIVE_INFINITY, x1 = -x0, z0 = x0, z1 = -x0;
                for (int ring = row; ring <= last; ring++) {
                    for (int i = sector; i <= sector + SECTORS_PER_TILE; i++) {
                        Point l = rings[ring][i % SECTORS];
                        x0 = Math.min(x0, l.x()); x1 = Math.max(x1, l.x());
                        z0 = Math.min(z0, l.z()); z1 = Math.max(z1, l.z());
                        if (ring == last || i == sector + SECTORS_PER_TILE) continue;
                        Point r = rings[ring][(i + 1) % SECTORS];
                        Point u = rings[ring + 1][i % SECTORS], v = rings[ring + 1][(i + 1) % SECTORS];
                        builder.vertex(l, up, pitch[ring], 0, WATER, WHITE);
                        builder.vertex(v, up, pitch[ring + 1], 0, WATER, WHITE);
                        builder.vertex(u, up, pitch[ring + 1], 0, WATER, WHITE);
                        if (ring > 0) {
                            builder.vertex(l, up, pitch[ring], 0, WATER, WHITE);
                            builder.vertex(r, up, pitch[ring], 0, WATER, WHITE);
                            builder.vertex(v, up, pitch[ring + 1], 0, WATER, WHITE);
                        }
                    }
                }
                float height = LakeWaves.SURFACE_BOUND;
                tiles.add(new Tile(first, builder.count() - start,
                        BoundingBox.of(Vector3.of(x0, -height, z0), Vector3.of(x1, height, z1))));
            }
        }
        mesh = builder.extract(device, start);
    }

    /** Conservatively test the wave envelope against the vertical extent of the camera frustum. */
    public boolean inView(Camera camera) {
        float eye = camera.position().y();
        if (Math.abs(eye) <= LakeWaves.SURFACE_BOUND) return true;
        camera.inverseViewMatrix().copyValues(basis, 0);
        double half = Math.tan(Math.toRadians(camera.fieldOfView()) * .5);
        double spread = half * (Math.abs(basis[5]) + Math.abs(basis[1]) * camera.viewportWidth() / camera.viewportHeight());
        double toward = (eye > 0 ? basis[9] : -basis[9]) + spread;
        return toward * camera.far() >= Math.abs(eye) - LakeWaves.SURFACE_BOUND;
    }

    public void draw(RenderPass pass, Buffer capture, Camera camera) {
        translation.setToTranslation(camera.position().x(), 0, camera.position().z());
        frustum.update(camera);
        pass.setVertexBuffer(mesh.vertices());
        pass.setVertexBuffer(1, capture);
        pass.setIndexBuffer(mesh.indices());
        int first = 0, end = 0;
        for (Tile tile : tiles) {
            if (!frustum.isVisible(tile.bounds, translation)) continue;
            if (tile.first != end) {
                if (end > first) pass.drawIndexed(end - first, 1, first, 0, 0);
                first = tile.first;
            }
            end = tile.end;
        }
        if (end > first) pass.drawIndexed(end - first, 1, first, 0, 0);
    }

    @Override
    public boolean isDisposed() {
        return mesh.isDisposed();
    }

    @Override
    public void dispose() {
        mesh.dispose();
    }

}
