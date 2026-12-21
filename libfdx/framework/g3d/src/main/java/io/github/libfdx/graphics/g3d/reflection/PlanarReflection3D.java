package io.github.libfdx.graphics.g3d.reflection;

import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.math.Matrix4;
import io.github.libfdx.math.Vector3;

/**
 * Geometry of an arbitrary planar mirror, independent of render targets and scene traversal.
 * Call {@link #update} for a capture. Either draw world-space vertices with {@link #worldToClip}
 * or mirror the vertices and use {@link #camera}. Both reverse winding, so swap front faces or
 * use two-sided rendering. Retain points on the source eye's side of the plane by testing
 * {@link #clipDistance} in world space. Texture-origin conversion belongs at sampling time.
 *
 * <p>Caller-owned, single-threaded and allocation-free after setup. The returned camera, eye
 * and matrices are borrowed read-only views valid until the next update. The caller can use
 * {@link CaptureHistory3D} to track coverage of the guarded view between captures.</p>
 */
public final class PlanarReflection3D {
    private final Camera camera = new Camera();
    private final Matrix4 reflection = new Matrix4(), worldToClip = new Matrix4();
    private final Vector3 eye = Vector3.of(0, 0, 0);
    private final float nx, ny, nz, d;
    private int side;

    /** Plane equation nx*x + ny*y + nz*z + d = 0. Coefficients are normalized together. */
    public PlanarReflection3D(float nx, float ny, float nz, float d) {
        double length = Math.sqrt((double) nx * nx + (double) ny * ny + (double) nz * nz);
        if (!(length > 0) || !Double.isFinite(length) || !Float.isFinite((float) (2.0 * d / length))) {
            throw new IllegalArgumentException("Expected a finite plane with a nonzero normal");
        }
        this.nx = nx = (float) (nx / length);
        this.ny = ny = (float) (ny / length);
        this.nz = nz = (float) (nz / length);
        this.d = d = (float) (d / length);
        reflection.setColumn(0, 1 - 2 * nx * nx, -2 * nx * ny, -2 * nx * nz, 0)
                .setColumn(1, -2 * ny * nx, 1 - 2 * ny * ny, -2 * ny * nz, 0)
                .setColumn(2, -2 * nz * nx, -2 * nz * ny, 1 - 2 * nz * nz, 0)
                .setColumn(3, -2 * d * nx, -2 * d * ny, -2 * d * nz, 1);
    }

    /**
     * Prepare a wider view, preserving the source aspect and depth convention.
     * A scale of one includes no guard. For example, 0.8 leaves ten percent of the target
     * on each side as a guard band. The source camera is never mutated.
     */
    public void update(Camera source, double scale) {
        CaptureHistory3D.guarded(source, camera, source.viewportWidth(), source.viewportHeight(), scale);
        var position = source.position();
        side = distance(position.x(), position.y(), position.z()) < 0 ? -1 : 1;
        reflection.transformPosition(position, eye);
        worldToClip.setToMul(camera.combined(), reflection);
    }

    public float distance(float x, float y, float z) {
        return nx * x + ny * y + nz * z + d;
    }

    /** Positive on the half-space to retain. An eye on the plane selects the positive normal. */
    public float clipDistance(float x, float y, float z) {
        return clipSide() * distance(x, y, z);
    }

    /** Sign to multiply all four normalized plane coefficients by for clipping. */
    public int clipSide() {
        if (side == 0) throw new IllegalStateException("Update the reflection before using the capture");
        return side;
    }

    /** The original pose with a wider projection, for rendering mirrored geometry. */
    public Camera camera() {
        clipSide();
        return camera;
    }

    public Vector3 eye() {
        clipSide();
        return eye;
    }

    /** Reflection transform including the plane offset. Directions use only its upper 3x3. */
    public Matrix4 reflection() {
        return reflection;
    }

    public Matrix4 worldToClip() {
        clipSide();
        return worldToClip;
    }

}
