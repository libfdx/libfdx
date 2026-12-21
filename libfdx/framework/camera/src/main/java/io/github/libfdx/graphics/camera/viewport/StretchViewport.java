package io.github.libfdx.graphics.camera.viewport;

/** Scales each axis independently so the entire design fills the target. */
public final class StretchViewport implements ViewportStrategy {
    private final float width, height;

    public StretchViewport(float width, float height) {
        ViewportLayout.checkSize(width, height);
        this.width = width;
        this.height = height;
    }

    @Override
    public void update(ViewportLayout layout, int displayWidth, int displayHeight, int targetWidth, int targetHeight) {
        layout.set(width, height, 0, 0, targetWidth, targetHeight).perspectiveAspect(width / height);
    }

    @Override
    public Viewport.Style style() {
        return Viewport.Style.STRETCH;
    }

}
