package io.github.libfdx.graphics.camera.viewport;

import io.github.libfdx.core.FdxException;

/** Reveals more world along the longer axis, adding centered bars if a limit is reached. */
public final class ExtendViewport implements ViewportStrategy {
    private final float minWidth, minHeight, maxWidth, maxHeight;

    public ExtendViewport(float minWidth, float minHeight) {
        this(minWidth, minHeight, 0, 0);
    }

    /** A zero maximum leaves that axis unrestricted. */
    public ExtendViewport(float minWidth, float minHeight, float maxWidth, float maxHeight) {
        ViewportLayout.checkSize(minWidth, minHeight);
        if (!Float.isFinite(maxWidth) || !Float.isFinite(maxHeight)
                || (maxWidth != 0 && maxWidth < minWidth) || (maxHeight != 0 && maxHeight < minHeight))
            throw new FdxException("Viewport limits must be zero or at least the minimum size");
        this.minWidth = minWidth;
        this.minHeight = minHeight;
        this.maxWidth = maxWidth;
        this.maxHeight = maxHeight;
    }

    @Override
    public void update(ViewportLayout layout, int displayWidth, int displayHeight, int targetWidth, int targetHeight) {
        double w = minWidth, h = minHeight;
        double aspect = (double) targetWidth / targetHeight;
        if (aspect > w / h) {
            w = h * aspect;
            if (maxWidth > 0) w = Math.min(w, maxWidth);
        } else {
            h = w / aspect;
            if (maxHeight > 0) h = Math.min(h, maxHeight);
        }
        layout.fit(w, h, targetWidth, targetHeight).referenceHeight(minHeight);
    }

    @Override
    public Viewport.Style style() {
        return Viewport.Style.EXTEND;
    }

}
