package io.github.libfdx.graphics.camera.viewport;

/** Fits the entire design at uniform scale with centered bars. */
public final class FitViewport implements ViewportStrategy {
    private final float width, height;

    public FitViewport(float width, float height) {
        ViewportLayout.checkSize(width, height);
        this.width = width;
        this.height = height;
    }

    @Override
    public void update(ViewportLayout layout, int displayWidth, int displayHeight, int targetWidth, int targetHeight) {
        layout.fit(width, height, targetWidth, targetHeight);
    }

    @Override
    public Viewport.Style style() {
        return Viewport.Style.FIT;
    }

}
