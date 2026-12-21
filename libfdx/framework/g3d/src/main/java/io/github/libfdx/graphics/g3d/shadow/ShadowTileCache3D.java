package io.github.libfdx.graphics.g3d.shadow;

import io.github.libfdx.graphics.g3d.model.ModelInstance;

/**
 * Tracks a snapped static shadow tile and an optional copy with moving casters merged in.
 * Useful for custom passes that render an atlas directly. For ModelInstance cascades use
 * {@link CascadedShadowMap3D#renderIfNeeded} instead. This class owns no GPU state.
 *
 * <p>Use one instance per independent tile. Follow the focus in the two projection axes.
 * Invalidate on changes to the light direction, static casters, projection or backing texture.
 * Before drawing a new moving layer, seed it from the static tile. Explicitly invalidate
 * the merged result for discontinuous movement or a target resize. Publish each result only
 * after its pass succeeds. Single-threaded and allocation-free after creation.</p>
 */
public final class ShadowTileCache3D {
    private final float step;
    private float x, y;
    private boolean centered, ready;
    private double mergedAt = Double.NaN;

    /** Positive world-space increment, typically a multiple of the shadow texel size. */
    public ShadowTileCache3D(float step) {
        if (!(step > 0 && Float.isFinite(step))) throw new IllegalArgumentException("Invalid shadow grid step");
        this.step = step;
    }

    /**
     * Snap the centre when the focus exits an axis-aligned guard region. The half-width
     * must leave at least half a step for rounding. Returns true if a new centre was chosen.
     */
    public boolean follow(float focusX, float focusY, float halfWidth) {
        if (!Float.isFinite(focusX) || !Float.isFinite(focusY) || !Float.isFinite(halfWidth)
                || !(halfWidth >= .5f * step)) throw new IllegalArgumentException("Invalid shadow focus or guard");
        if (centered && Math.abs(focusX - x) <= halfWidth && Math.abs(focusY - y) <= halfWidth) return false;
        float nextX = snap(focusX), nextY = snap(focusY);
        centered = true;
        x = nextX;
        y = nextY;
        invalidate();
        return true;
    }

    private float snap(float focus) {
        double value = Math.floor((double) focus / step + .5) * step;
        if (!Float.isFinite((float) value)) throw new IllegalArgumentException("Shadow grid overflow");
        return (float) value;
    }

    public float centerX() {
        if (!centered) throw new IllegalStateException("Set a shadow focus first");
        return x;
    }

    public float centerY() {
        if (!centered) throw new IllegalStateException("Set a shadow focus first");
        return y;
    }

    /** Forget the centre as well as the recorded passes, for example on a camera cut. */
    public void reset() {
        centered = false;
        invalidate();
    }

    /** Drop both results while preserving the snapped centre. */
    public void invalidate() {
        ready = false;
        invalidateMerged();
    }

    public boolean staticReady() {
        return ready;
    }

    public void publishStatic() {
        if (!centered) throw new IllegalStateException("Set a shadow focus first");
        ready = true;
        invalidateMerged();
    }

    public void invalidateMerged() {
        mergedAt = Double.NaN;
    }

    /**
     * A clock rewind, an expired interval or a missing result requires a merge. Times are
     * in seconds. Pass zero for every frame. First ensure that the static tile is ready.
     */
    public boolean needsMerge(double seconds, double interval) {
        if (!Double.isFinite(seconds) || !(interval >= 0 && Double.isFinite(interval))) {
            throw new IllegalArgumentException("Invalid shadow time or interval");
        }
        double age = seconds - mergedAt;
        return !(age >= 0 && age < interval);
    }

    public void publishMerged(double seconds) {
        if (!ready) throw new IllegalStateException("Record the static tile first");
        if (!Double.isFinite(seconds)) throw new IllegalArgumentException("Invalid shadow time");
        mergedAt = seconds;
    }

}
