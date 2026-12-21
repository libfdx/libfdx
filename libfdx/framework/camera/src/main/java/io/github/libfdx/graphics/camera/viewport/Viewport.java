package io.github.libfdx.graphics.camera.viewport;

import io.github.libfdx.core.FdxException;
import io.github.libfdx.display.Display;
import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.camera.controller.CameraPointerRegion;
import io.github.libfdx.graphics.pass.RenderPass;
import io.github.libfdx.math.Vector3;
import io.github.libfdx.math.spatial.Ray;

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
    /** Descriptive label only. Custom sizing does not require adding a new enum value. */
    public enum Style { FIT, FILL, STRETCH, EXTEND, SCREEN, CUSTOM }

    private final ViewportLayout pending = new ViewportLayout();
    private ViewportStrategy strategy;
    private int displayWidth, displayHeight, targetWidth, targetHeight;
    private float worldWidth, worldHeight, centerX, centerY, perspectiveWidth, referenceHeight;
    private float screenX, screenY, screenWidth, screenHeight;
    private int framebufferX, framebufferY, framebufferWidth, framebufferHeight;

    /** Retains the supplied strategy. Call update with the initial sizes before drawing. */
    public Viewport(ViewportStrategy strategy) {
        if (strategy == null) throw new FdxException("Expected a viewport strategy");
        this.strategy = strategy;
    }

    /** Returns the active strategy, including any application-defined implementation. */
    public ViewportStrategy strategy() {
        return strategy;
    }

    /**
     * Switches strategies on the render thread, reusing the last known dimensions if available.
     * A failed layout leaves the previous strategy and mapping intact. Passing the same instance
     * is a no-op. To refresh a mutable strategy, call update. Reapply the result to the camera.
     */
    public Viewport strategy(ViewportStrategy next) {
        if (next == null) throw new FdxException("Expected a viewport strategy");
        if (next == strategy) return this;
        if (displayWidth != 0) return update(next, displayWidth, displayHeight, targetWidth, targetHeight);
        strategy = next;
        return this;
    }

    /** Shows the entire design at uniform scale, centering it between any unused bars. */
    public static Viewport fit(float width, float height) {
        return new Viewport(new FitViewport(width, height));
    }

    /** Uniformly covers the target by cropping the design about its center. */
    public static Viewport fill(float width, float height) {
        return new Viewport(new FillViewport(width, height));
    }

    /** Maps the entire design to the entire target with independent X and Y scaling. */
    public static Viewport stretch(float width, float height) {
        return new Viewport(new StretchViewport(width, height));
    }

    /** Shows at least the design area and reveals additional world along the longer axis. */
    public static Viewport extend(float minWidth, float minHeight) {
        return extend(minWidth, minHeight, 0, 0);
    }

    /** Limits extension independently on each axis. Zero means unlimited. Excess space becomes bars. */
    public static Viewport extend(float minWidth, float minHeight, float maxWidth, float maxHeight) {
        return new Viewport(new ExtendViewport(minWidth, minHeight, maxWidth, maxHeight));
    }

    /** Maps one world unit to one logical display pixel. */
    public static Viewport screen() {
        return screen(1);
    }

    /** Uses the specified number of world units per logical display pixel, independent of density. */
    public static Viewport screen(float unitsPerPixel) {
        return new Viewport(new ScreenViewport(unitsPerPixel));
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
        return update(strategy, displayWidth, displayHeight, targetWidth, targetHeight);
    }

    /** Selects a strategy and resizes in a single update when input and target dimensions coincide. */
    public Viewport update(ViewportStrategy next, int width, int height) {
        return update(next, width, height, width, height);
    }

    /**
     * Selects a strategy and resizes in one call. The strategy receives only the new dimensions.
     * Neither the strategy nor the previous layout is replaced if the calculation fails.
     * The viewport and built-in strategies allocate no objects during a successful update.
     */
    public Viewport update(ViewportStrategy next, int displayWidth, int displayHeight, int targetWidth, int targetHeight) {
        if (next == null) throw new FdxException("Expected a viewport strategy");
        if (displayWidth < 1 || displayHeight < 1 || targetWidth < 1 || targetHeight < 1)
            throw new FdxException("Display and render target sizes must be positive");

        // A strategy that forgets to write a rectangle must not inherit the last result.
        pending.width = 0;
        next.update(pending, displayWidth, displayHeight, targetWidth, targetHeight);
        pending.validate(targetWidth, targetHeight);

        strategy = next;
        this.displayWidth = displayWidth;
        this.displayHeight = displayHeight;
        this.targetWidth = targetWidth;
        this.targetHeight = targetHeight;
        worldWidth = pending.worldWidth;
        worldHeight = pending.worldHeight;
        centerX = pending.centerX;
        centerY = pending.centerY;
        perspectiveWidth = pending.perspectiveWidth;
        referenceHeight = pending.referenceHeight;
        framebufferX = pending.x;
        framebufferY = pending.y;
        framebufferWidth = pending.width;
        framebufferHeight = pending.height;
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
     * Strategies can set a custom {@link ViewportLayout#referenceHeight} for this adjustment.
     */
    public float verticalFieldOfView(float designDegrees) {
        if (framebufferWidth == 0 || !(designDegrees > 0 && designDegrees < 180))
            throw new FdxException("Expected an updated viewport and a field of view between 0 and 180 degrees");
        if (worldHeight == referenceHeight) return designDegrees;
        double tangent = Math.tan(Math.toRadians(designDegrees) * .5) * worldHeight / referenceHeight;
        return (float) Math.toDegrees(2 * Math.atan(tangent));
    }

    /** Width paired with framebufferHeight() for perspective projection, including any strategy aspect override. */
    public float perspectiveWidth() {
        return perspectiveWidth;
    }

    /** Returns the strategy's descriptive label. */
    public Style style() { return strategy.style(); }

    public float worldWidth() { return worldWidth; }

    public float worldHeight() { return worldHeight; }

    /** Logical horizontal pixels per world unit at zoom one. */
    public float scaleX() { return worldWidth > 0 ? screenWidth / worldWidth : 0; }

    /** Logical vertical pixels per world unit at zoom one. */
    public float scaleY() { return worldHeight > 0 ? screenHeight / worldHeight : 0; }

    /** Horizontal world position used to center an orthographic camera. */
    public float centerX() { return centerX; }

    /** Vertical world position used to center an orthographic camera. */
    public float centerY() { return centerY; }

    public float screenX() { return screenX; }

    public float screenY() { return screenY; }

    public float screenWidth() { return screenWidth; }

    public float screenHeight() { return screenHeight; }

    public int framebufferX() { return framebufferX; }

    public int framebufferY() { return framebufferY; }

    public int framebufferWidth() { return framebufferWidth; }

    public int framebufferHeight() { return framebufferHeight; }

}
