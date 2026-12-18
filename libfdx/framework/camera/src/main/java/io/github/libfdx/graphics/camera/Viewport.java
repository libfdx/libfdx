package io.github.libfdx.graphics.camera;

import io.github.libfdx.core.FdxException;
import io.github.libfdx.display.Display;
import io.github.libfdx.graphics.RenderPass;
import io.github.libfdx.graphics.camera.controller.CameraPointerRegion;
import io.github.libfdx.math.Ray;
import io.github.libfdx.math.Vector3;

/**
 * Application-owned mapping between a camera, a render target and logical pointer coordinates.
 * Create once and update on the render thread when either size changes. No camera or pass is
 * retained. A single layout can serve several cameras. Use the same layout for drawing and picking.
 *
 * <pre>{@code
 * Viewport view = Viewport.fit(960, 540);
 * // On resize, including changes in pixel density
 * view.update(display);
 * camera.viewport(view, true).update();
 * // Once per pass, after clearing the target including any bars
 * view.apply(pass);
 * // In logical display coordinates
 * if (view.contains(x, y)) view.getPickRay(camera, x, y, ray);
 * }</pre>
 *
 * Screen coordinates start at the top left. Framebuffer rectangles start at the bottom left.
 * Both refer to the same rounded pixel edges. Sizes are zero until the first update.
 * The world size describes the visible area of
 * an orthographic camera at zoom one. Perspective cameras can use {@link #verticalFieldOfView}
 * to preserve framing across aspect ratios. Skip updates and drawing while minimized.
 */
public final class Viewport implements CameraPointerRegion {
    /** How a design area maps to the available target. */
    public enum Style { FIT, FILL, STRETCH, EXTEND, SCREEN }

    private final Style style;
    private final float designWidth, designHeight, maxWidth, maxHeight;
    private float worldWidth, worldHeight;
    private float screenX, screenY, screenWidth, screenHeight;
    private int framebufferX, framebufferY, framebufferWidth, framebufferHeight;

    private Viewport(Style style, float width, float height, float maxWidth, float maxHeight) {
        if (!(width > 0 && height > 0) || !Float.isFinite(width) || !Float.isFinite(height))
            throw new FdxException("Viewport dimensions must be positive and finite");
        if (!Float.isFinite(maxWidth) || !Float.isFinite(maxHeight)
                || (maxWidth != 0 && maxWidth < width) || (maxHeight != 0 && maxHeight < height))
            throw new FdxException("Viewport limits must be zero or at least the minimum size");
        this.style = style;
        designWidth = width;
        designHeight = height;
        this.maxWidth = maxWidth;
        this.maxHeight = maxHeight;
    }

    /** Shows the entire design at uniform scale, centering it between any unused bars. */
    public static Viewport fit(float width, float height) {
        return new Viewport(Style.FIT, width, height, 0, 0);
    }

    /** Uniformly covers the target by cropping the design about its center. */
    public static Viewport fill(float width, float height) {
        return new Viewport(Style.FILL, width, height, 0, 0);
    }

    /** Maps the entire design to the entire target with independent X and Y scaling. */
    public static Viewport stretch(float width, float height) {
        return new Viewport(Style.STRETCH, width, height, 0, 0);
    }

    /** Shows at least the design area and reveals additional world along the longer axis. */
    public static Viewport extend(float minWidth, float minHeight) {
        return extend(minWidth, minHeight, 0, 0);
    }

    /** Limits extension independently on each axis. Zero means unlimited. Excess space becomes bars. */
    public static Viewport extend(float minWidth, float minHeight, float maxWidth, float maxHeight) {
        return new Viewport(Style.EXTEND, minWidth, minHeight, maxWidth, maxHeight);
    }

    /** Maps one world unit to one logical display pixel. */
    public static Viewport screen() {
        return screen(1);
    }

    /** Uses the specified number of world units per logical display pixel, independent of density. */
    public static Viewport screen(float unitsPerPixel) {
        return new Viewport(Style.SCREEN, unitsPerPixel, unitsPerPixel, 0, 0);
    }

    /** Updates a target whose input and framebuffer dimensions coincide. */
    public Viewport update(int width, int height) {
        return update(width, height, width, height);
    }

    /** Reads logical and framebuffer dimensions for a window. The display is borrowed only for this call. */
    public Viewport update(Display display) {
        if (display == null) throw new FdxException("Expected a display");
        return update(display.width(), display.height(), display.framebufferWidth(), display.framebufferHeight());
    }

    /**
     * Recomputes the layout using positive logical input dimensions and the actual render target
     * dimensions. This supports fractional density and offscreen rendering. Update the camera
     * with {@link Camera#viewport(Viewport)} before rendering again.
     */
    public Viewport update(int displayWidth, int displayHeight, int targetWidth, int targetHeight) {
        if (displayWidth < 1 || displayHeight < 1 || targetWidth < 1 || targetHeight < 1)
            throw new FdxException("Display and render target sizes must be positive");

        double w = designWidth, h = designHeight;
        double aspect = (double) targetWidth / targetHeight;
        if (style == Style.SCREEN) {
            w *= displayWidth;
            h *= displayHeight;
        } else if (style == Style.EXTEND) {
            if (aspect > w / h) {
                w = h * aspect;
                if (maxWidth > 0) w = Math.min(w, maxWidth);
            } else {
                h = w / aspect;
                if (maxHeight > 0) h = Math.min(h, maxHeight);
            }
        } else if (style == Style.FILL) {
            // Keep the GPU rectangle inside the attachment, even on providers that reject
            // negative offsets. The camera sees the centered portion of the design.
            if (aspect > w / h) h = w / aspect;
            else w = h * aspect;
        }
        if (!Float.isFinite((float) w) || !Float.isFinite((float) h) || (float) w <= 0 || (float) h <= 0)
            throw new FdxException("Viewport world size is out of range");
        worldWidth = (float) w;
        worldHeight = (float) h;
        framebufferWidth = targetWidth;
        framebufferHeight = targetHeight;
        if (style == Style.FIT || style == Style.EXTEND) {
            double scale = Math.min(targetWidth / w, targetHeight / h);
            framebufferWidth = Math.max(1, (int) Math.round(w * scale));
            framebufferHeight = Math.max(1, (int) Math.round(h * scale));
        }
        framebufferX = (targetWidth - framebufferWidth) / 2;
        framebufferY = (targetHeight - framebufferHeight) / 2;
        double dx = (double) displayWidth / targetWidth;
        double dy = (double) displayHeight / targetHeight;
        screenX = (float) (framebufferX * dx);
        screenY = (float) ((targetHeight - framebufferY - framebufferHeight) * dy);
        screenWidth = (float) (framebufferWidth * dx);
        screenHeight = (float) (framebufferHeight * dy);
        return this;
    }

    /**
     * Sets the viewport and scissor of a borrowed pass. The caller owns clearing the bars,
     * restoring both rectangles for subsequent views and ending the pass.
     */
    public void apply(RenderPass pass) {
        if (pass == null || framebufferWidth == 0) throw new FdxException("Expected a pass and an updated viewport");
        pass.setViewport(framebufferX, framebufferY, framebufferWidth, framebufferHeight);
        pass.setScissor(framebufferX, framebufferY, framebufferWidth, framebufferHeight);
    }

    /** Accepts top-left logical input inside the visible area, excluding letterbox bars. */
    @Override
    public boolean contains(int x, int y) {
        return contains((float) x, (float) y);
    }

    /** Includes the left and top edges and excludes the right and bottom edges. */
    public boolean contains(float x, float y) {
        return x >= screenX && y >= screenY && x < screenX + screenWidth && y < screenY + screenHeight;
    }

    /** Projects with the configured camera into logical screen coordinates. Input and output may alias. */
    public Vector3 project(Camera camera, Vector3 world, Vector3 out) {
        return camera.project(world, screenX, screenY, screenWidth, screenHeight, out);
    }

    /** Unprojects logical input and window depth with the configured camera. Input and output may alias. */
    public Vector3 unproject(Camera camera, Vector3 screen, Vector3 out) {
        return camera.unproject(screen, screenX, screenY, screenWidth, screenHeight, out);
    }

    /** Writes a picking ray for logical input. Use {@link #contains(int, int)} first to ignore bars. */
    public Ray getPickRay(Camera camera, float x, float y, Ray out) {
        return camera.getPickRay(x, y, screenX, screenY, screenWidth, screenHeight, out);
    }

    /**
     * Vertical angle in degrees for a perspective camera. Pass the original design angle on each
     * update. Extend widens the vertical view on tall displays and fill crops it on wide displays.
     * Other styles keep the supplied angle.
     */
    public float verticalFieldOfView(float designDegrees) {
        if (framebufferWidth == 0 || !(designDegrees > 0 && designDegrees < 180))
            throw new FdxException("Expected an updated viewport and a field of view between 0 and 180 degrees");
        if (style == Style.SCREEN || worldHeight == designHeight) return designDegrees;
        double tangent = Math.tan(Math.toRadians(designDegrees) * .5) * worldHeight / designHeight;
        return (float) Math.toDegrees(2 * Math.atan(tangent));
    }

    public Style style() { return style; }

    public float worldWidth() { return worldWidth; }

    public float worldHeight() { return worldHeight; }

    /** Logical horizontal pixels per world unit at zoom one. */
    public float scaleX() { return worldWidth > 0 ? screenWidth / worldWidth : 0; }

    /** Logical vertical pixels per world unit at zoom one. */
    public float scaleY() { return worldHeight > 0 ? screenHeight / worldHeight : 0; }

    /** Horizontal center of the original design for fill, or of the visible world otherwise. */
    public float centerX() { return (style == Style.FILL ? designWidth : worldWidth) * .5f; }

    /** Vertical center of the original design for fill, or of the visible world otherwise. */
    public float centerY() { return (style == Style.FILL ? designHeight : worldHeight) * .5f; }

    public float screenX() { return screenX; }

    public float screenY() { return screenY; }

    public float screenWidth() { return screenWidth; }

    public float screenHeight() { return screenHeight; }

    public int framebufferX() { return framebufferX; }

    public int framebufferY() { return framebufferY; }

    public int framebufferWidth() { return framebufferWidth; }

    public int framebufferHeight() { return framebufferHeight; }

}
