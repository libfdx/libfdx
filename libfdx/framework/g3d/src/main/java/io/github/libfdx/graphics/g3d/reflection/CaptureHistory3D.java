package io.github.libfdx.graphics.g3d.reflection;

import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.camera.CameraProjection;
import io.github.libfdx.graphics.texture.TextureOrigin;
import io.github.libfdx.math.ClipDepthRange;
import java.util.Objects;

/**
 * Caller-owned history of a successfully recorded offscreen view. Contains only camera,
 * projection, target and optional timing metadata. The caller owns the images, render commands and refresh policy.
 * Publish after the pass succeeds. Invalidate before overwriting a live target, on a cut or if
 * execution fails. Advance the revision on scene or lighting changes, origin rebases and target
 * recreation (including same-size replacements). Single-threaded. No per-frame allocations.
 */
public final class CaptureHistory3D {
    private final float[] projection = new float[16];
    private final float[] basis = new float[16];
    private final float[] current = new float[16];
    private CameraProjection type;
    private ClipDepthRange depthRange;
    private TextureOrigin origin;
    private float eyeX, eyeY, eyeZ;
    private float fov, aspect, near, far, zoom, viewportHeight;
    private long revision;
    private long captureFrame;
    private double captureTime;
    private int width, height;
    private boolean valid;

    /**
     * Prepare an independent guard-band view. The target dimensions include any border.
     * A scale of one retains the vertical field. Smaller values widen it. The caller supplies
     * reusable camera storage and may modify the output without changing the source.
     */
    public static Camera guarded(Camera source, Camera out, float width, float height, double verticalScale) {
        if (source == out) throw new IllegalArgumentException("Capture needs a separate camera");
        if (!(verticalScale > 0 && verticalScale <= 1 && width > 0 && height > 0)
                || !Float.isFinite(width) || !Float.isFinite(height)) {
            throw new IllegalArgumentException("Invalid capture dimensions or scale");
        }
        out.projection(source.projection()).clipDepthRange(source.clipDepthRange())
                .nearFar(source.near(), source.far()).viewport(width, height);
        // Copy the original floats. Normalizing a unit direction again can move a distant edge.
        out.position().set(source.position());
        out.direction().set(source.direction());
        out.up().set(source.up());
        if (source.projection() == CameraProjection.PERSPECTIVE) {
            double half = Math.tan(Math.toRadians(source.fieldOfView()) * .5) / verticalScale;
            out.fieldOfView((float) Math.toDegrees(2 * Math.atan(half)));
        } else {
            out.zoom((float) (source.zoom() * source.viewportHeight() / (height * verticalScale)));
        }
        return out.update();
    }

    /** Snapshot the requesting pose and the actual (possibly wider) capture projection. */
    public void publish(Camera source, Camera capture, int width, int height, TextureOrigin origin, long revision) {
        if (width <= 0 || height <= 0) throw new IllegalArgumentException("Invalid capture extent");
        valid = false;
        this.origin = Objects.requireNonNull(origin);
        source.inverseViewMatrix().copyValues(basis, 0);
        // Preserve the source scalars. Matrix inversion and, on JS, storing a scalar
        // in a Float32Array can both introduce drift even when the eye is stationary.
        eyeX = source.position().x();
        eyeY = source.position().y();
        eyeZ = source.position().z();
        capture.combined().copyValues(projection, 0);
        type = source.projection();
        depthRange = source.clipDepthRange();
        fov = source.fieldOfView();
        aspect = source.viewportWidth() / source.viewportHeight();
        viewportHeight = source.viewportHeight();
        zoom = source.zoom();
        near = source.near();
        far = source.far();
        this.width = width;
        this.height = height;
        this.revision = revision;
        captureTime = Double.NaN;
        valid = true;
    }

    /**
     * Publish with a nonnegative rendered frame number and a finite scene time in seconds.
     * Use the same clocks for {@link #withinLifetime}. A paused scene may keep the same time.
     */
    public void publish(Camera source, Camera capture, int width, int height, TextureOrigin origin, long revision,
            long frame, double seconds) {
        if (frame < 0 || !Double.isFinite(seconds)) throw new IllegalArgumentException("Invalid capture clock");
        publish(source, capture, width, height, origin, revision);
        captureFrame = frame;
        captureTime = seconds;
    }

    /**
     * Test age only. Also check projection, motion and visibility before reusing the image.
     * A refresh is due once both the normal time interval and the minimum frame interval have
     * elapsed. The maximum age always takes precedence, even after a stall. Use zero minimum
     * frames for time-only expiry. All intervals are nonnegative, times are in seconds.
     * Returns false for untimed or invalidated captures, invalid intervals or either clock rewinding
     * behind the capture.
     */
    public boolean withinLifetime(long frame, double seconds, double interval, int minimumFrames, double maximumAge) {
        if (!valid || frame < captureFrame || minimumFrames < 0 || !(interval >= 0)
                || !Double.isFinite(interval) || !Double.isFinite(maximumAge)) return false;
        double age = seconds - captureTime;
        return age >= 0 && age < maximumAge && (age < interval || frame - captureFrame < minimumFrames);
    }

    public void invalidate() {
        valid = false;
    }

    /** Check only the target and revision. Ray caches can then test coverage across FOV changes. */
    public boolean matchesTarget(int width, int height, TextureOrigin origin, long revision) {
        return valid && width == this.width && height == this.height && origin == this.origin && revision == this.revision;
    }

    /** Test extent, target convention, revision and source projection before checking motion. */
    public boolean matches(Camera source, int width, int height, TextureOrigin origin, long revision) {
        return near == source.near() && far == source.far()
                && matchesRays(source, width, height, origin, revision);
    }

    /**
     * Like matches, but ignores near and far. Only for radial distance or radiance captures
     * with independent clipping where changing the source depth interval cannot reveal geometry.
     * Conventional depth-buffer reuse must call matches instead.
     */
    public boolean matchesRays(Camera source, int width, int height, TextureOrigin origin, long revision) {
        return matchesTarget(width, height, origin, revision)
                && source.projection() == type && source.clipDepthRange() == depthRange
                && aspect == source.viewportWidth() / source.viewportHeight()
                && (type == CameraProjection.PERSPECTIVE ? fov == source.fieldOfView()
                        : zoom == source.zoom() && viewportHeight == source.viewportHeight());
    }

    /** Includes roll. Translation is in world units, angle in radians. */
    public boolean withinMotion(Camera source, double travel, double angle) {
        if (!valid || !(travel >= 0) || !(angle >= 0 && angle <= Math.PI)) return false;
        var eye = source.position();
        double dx = (double) eye.x() - eyeX, dy = (double) eye.y() - eyeY, dz = (double) eye.z() - eyeZ;
        if (!(dx * dx + dy * dy + dz * dz <= travel * travel)) return false;
        var axes = source.inverseViewMatrix();
        // Squared basis distance is 8 sin²(angle/2). Subtracting nearly equal axes avoids
        // the loss of precision in the trace formula when the tolerance is close to zero.
        double difference = 0;
        for (int col = 0; col < 3; col++) {
            for (int row = 0; row < 3; row++) {
                double delta = (double) axes.get(row, col) - basis[4 * col + row];
                difference += delta * delta;
            }
        }
        double half = Math.sin(.5 * angle);
        return angle == Math.PI || difference <= 8 * half * half;
    }

    /**
     * Tests angular coverage for a perspective view. Reproject all four corner rays into the
     * wider image, leaving a border in texels. Translation, parallax and disocclusion must be
     * bounded separately. Orthographic views have no perspective angular coverage.
     */
    public boolean coversViewport(Camera source, double borderPixels) {
        return coversViewport(source, borderPixels, borderPixels);
    }

    /** Like {@link #coversViewport(Camera, double)}, with independent horizontal and vertical borders in texels. */
    public boolean coversViewport(Camera source, double borderX, double borderY) {
        if (!valid || type != CameraProjection.PERSPECTIVE || source.projection() != type
                || !(borderX >= 0 && borderY >= 0) || 2 * borderX >= width || 2 * borderY >= height) return false;
        source.inverseViewMatrix().copyValues(current, 0);
        double sy = Math.tan(Math.toRadians(source.fieldOfView()) * .5);
        double sx = sy * source.viewportWidth() / source.viewportHeight();
        double limitX = 1 - 2 * borderX / width, limitY = 1 - 2 * borderY / height;
        for (int v = -1; v <= 1; v += 2) {
            for (int u = -1; u <= 1; u += 2) {
                double x = u * sx * current[0] + v * sy * current[4] - current[8];
                double y = u * sx * current[1] + v * sy * current[5] - current[9];
                double z = u * sx * current[2] + v * sy * current[6] - current[10];
                double w = projection[3] * x + projection[7] * y + projection[11] * z;
                if (!(w > 0) || Math.abs(projection[0] * x + projection[4] * y + projection[8] * z) > limitX * w
                        || Math.abs(projection[1] * x + projection[5] * y + projection[9] * z) > limitY * w) return false;
            }
        }
        return true;
    }

    /** Copy the captured column-major world-to-clip matrix. */
    public void copyProjection(float[] out, int offset) {
        if (!valid) throw new IllegalStateException("No valid capture");
        System.arraycopy(projection, 0, out, offset, 16);
    }

    public float eyeX() {
        if (!valid) throw new IllegalStateException("No valid capture");
        return eyeX;
    }

    public float eyeY() {
        if (!valid) throw new IllegalStateException("No valid capture");
        return eyeY;
    }

    public float eyeZ() {
        if (!valid) throw new IllegalStateException("No valid capture");
        return eyeZ;
    }

}
