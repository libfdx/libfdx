package io.github.libfdx.samples.cedarinlet.world;

import io.github.libfdx.core.Disposable;
import io.github.libfdx.graphics.*;
import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.g3d.FrustumCuller3D;
import io.github.libfdx.math.BoundingBox;
import io.github.libfdx.math.Vector3;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Conservative ray bounds for the actual shore triangles beside the dock. */
public final class PebbleRidge implements Disposable {
    private static final float X = 3.5f, Z = 13.5f, RX = 3.5f, RZ = 4.5f;
    public static final int MAP_WIDTH = 1280, MAP_HEIGHT = 1600;
    static final float MAP_MARGIN = .24f;
    public static final String SHADER_BOUNDS = "const RIDGE_CENTER=vec2f(" + X + "," + Z
            + "); const RIDGE_RADII=vec2f(" + RX + "," + RZ + "); const RIDGE_MARGIN=" + MAP_MARGIN + ";\n";
    public static final VertexLayout CORNERS = VertexLayout.of(4, VertexAttribute.of(0, VertexFormat.FLOAT32, 0));
    // Three corners with position, packed tint, surface normal and the chart offset.
    private static final int STRIDE = 108;
    public static final VertexLayout FACES = VertexLayout.instance(STRIDE,
            VertexAttribute.of(1, VertexFormat.FLOAT32X4, 0), VertexAttribute.of(2, VertexFormat.FLOAT32X3, 16),
            VertexAttribute.of(7, VertexFormat.FLOAT32X2, 28),
            VertexAttribute.of(3, VertexFormat.FLOAT32X4, 36), VertexAttribute.of(4, VertexFormat.FLOAT32X3, 52),
            VertexAttribute.of(8, VertexFormat.FLOAT32X2, 64),
            VertexAttribute.of(5, VertexFormat.FLOAT32X4, 72), VertexAttribute.of(6, VertexFormat.FLOAT32X3, 88),
            VertexAttribute.of(9, VertexFormat.FLOAT32X2, 100));
    // Bottom, top, then the sides opposite the C, A and B barycentric coordinates.
    private static final int[][] SHELL = {{0,2,1}, {3,4,5}, {0,1,4,0,4,3}, {1,2,5,1,5,4}, {2,0,3,2,3,5}};
    private final FrustumCuller3D frustum = new FrustumCuller3D();
    private final BoundingBox bounds, reflected;
    private ByteBuffer prepared;
    private Buffer corners, faces;
    private final int count;

    PebbleRidge(float[] vertices, int firstVertex, int endVertex) {
        int stride = SceneryMesh.FLOATS, first = endVertex * stride, last = 0, selected = 0;
        for (int i = firstVertex * stride; i < endVertex * stride; i += 3 * stride) {
            if (touches(vertices, i)) {
                first = Math.min(first, i);
                last = i;
                selected++;
            }
        }
        if (selected == 0) throw new IllegalStateException("Pebble ridge has no shore triangles");
        count = selected;
        var data = ByteBuffer.allocateDirect(count * STRIDE).order(ByteOrder.nativeOrder());
        float low = Float.POSITIVE_INFINITY, high = Float.NEGATIVE_INFINITY;
        for (int i = first; i <= last; i += 3 * stride) {
            if (!touches(vertices, i)) continue;
            for (int corner = 0; corner < 3; corner++) {
                int p = i + corner * stride;
                low = Math.min(low, vertices[p + 1]);
                high = Math.max(high, vertices[p + 1]);
                int tint = Math.round(vertices[p + 9] * 255) << 16
                        | Math.round(vertices[p + 10] * 255) << 8 | Math.round(vertices[p + 11] * 255);
                data.putFloat(vertices[p]).putFloat(vertices[p + 1]).putFloat(vertices[p + 2]).putFloat(tint);
                data.putFloat(vertices[p + 3]).putFloat(vertices[p + 4]).putFloat(vertices[p + 5]);
                data.putFloat(vertices[p + 6]).putFloat(vertices[p + 7]);
            }
        }
        bounds = BoundingBox.of(Vector3.of(X - RX, low - .07f, Z - RZ), Vector3.of(X + RX, high + .07f, Z + RZ));
        reflected = BoundingBox.of(Vector3.of(X - RX, -high - .07f, Z - RZ), Vector3.of(X + RX, -low + .07f, Z + RZ));
        prepared = data.flip();
    }

    public void upload(GraphicsDevice device) {
        var topology = ByteBuffer.allocateDirect(24 * 4).order(ByteOrder.nativeOrder());
        for (int side = 0; side < SHELL.length; side++) {
            for (int corner : SHELL[side]) topology.putFloat(6 * side + corner);
        }
        corners = upload(device, "Pebble displacement prism", topology.flip());
        try {
            faces = upload(device, "Pebble ridge faces", prepared);
            prepared = null;
        } catch (RuntimeException | Error failure) {
            corners.dispose();
            throw failure;
        }
    }

    private static Buffer upload(GraphicsDevice device, String label, ByteBuffer data) {
        Buffer buffer = device.createBuffer(BufferDescriptor.staticVertex(label, data.remaining()));
        try {
            device.writeBuffer(buffer, data);
            return buffer;
        } catch (RuntimeException | Error failure) {
            buffer.dispose();
            throw failure;
        }
    }

    static boolean touches(float[] v, int a) {
        if (v[a + 8] != SceneryMesh.EARTH) return false;
        int b = a + SceneryMesh.FLOATS, c = b + SceneryMesh.FLOATS;
        float z0 = Math.min(v[a + 2], Math.min(v[b + 2], v[c + 2]));
        float z1 = Math.max(v[a + 2], Math.max(v[b + 2], v[c + 2]));
        if (z0 > Z + RZ || z1 < Z - RZ) return false;
        float x0 = Math.min(v[a], Math.min(v[b], v[c]));
        float x1 = Math.max(v[a], Math.max(v[b], v[c]));
        if (x0 > X + RX || x1 < X - RX) return false;
        // The ellipse has unit radius in these coordinates. Its centre can lie in
        // a triangle whose three vertices and edges are all outside the ellipse.
        double ax = (v[a] - X) / RX, az = (v[a + 2] - Z) / RZ;
        double bx = (v[b] - X) / RX, bz = (v[b + 2] - Z) / RZ;
        double cx = (v[c] - X) / RX, cz = (v[c + 2] - Z) / RZ;
        return touchesUnitDisk(ax, az, bx, bz, cx, cz);
    }

    static boolean touchesUnitDisk(double ax, double az, double bx, double bz, double cx, double cz) {
        double ab = ax*bz - az*bx, bc = bx*cz - bz*cx, ca = cx*az - cz*ax;
        if (Math.min(ab, Math.min(bc, ca)) >= 0 || Math.max(ab, Math.max(bc, ca)) <= 0) return true;
        return edgeTouchesBank(ax, az, bx, bz) || edgeTouchesBank(bx, bz, cx, cz) || edgeTouchesBank(cx, cz, ax, az);
    }

    private static boolean edgeTouchesBank(double ax, double az, double bx, double bz) {
        double dx = bx - ax, dz = bz - az;
        double t = Math.clamp(-(ax*dx + az*dz) / Math.max(1e-12, dx*dx + dz*dz), 0., 1.);
        double x = ax + t*dx, z = az + t*dz;
        return x*x + z*z <= 1.0001;
    }

    public boolean nearby(Camera camera) {
        float x = camera.position().x() - X, y = camera.position().y(), z = camera.position().z() - Z;
        return x * x + y * y + z * z < 38 * 38;
    }

    public boolean visible(Camera camera, boolean mirror) {
        return frustum.update(camera).isVisible(mirror ? reflected : bounds, null);
    }

    public void draw(RenderPass pass) {
        pass.setVertexBuffer(0, corners);
        pass.setVertexBuffer(1, faces);
        pass.draw(24, count, 0, 0);
    }

    @Override
    public boolean isDisposed() {
        return faces.isDisposed();
    }

    @Override
    public void dispose() {
        faces.dispose();
        corners.dispose();
    }

}
