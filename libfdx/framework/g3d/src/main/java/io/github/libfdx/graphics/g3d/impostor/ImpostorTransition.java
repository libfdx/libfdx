package io.github.libfdx.graphics.g3d.impostor;

/**
 * Conservative overlap of a full model and a multi-view impostor. Thresholds are projected
 * heights in pixels. The upper model may be retained longer for steep views. Travel in world
 * units and a focal-length ratio bound camera changes between visibility updates. Set to
 * zero and one respectively when visibility is rebuilt every frame.
 */
public record ImpostorTransition(double impostorPixels, double meshPixels, double overheadStart,
        double overheadEnd, double travel, double zoom) {
    public ImpostorTransition {
        if (!(impostorPixels > 0 && meshPixels > impostorPixels && overheadStart >= 0
                && overheadEnd > overheadStart && overheadEnd <= 1 && travel >= 0 && zoom >= 1)
                || !Double.isFinite(meshPixels + travel + zoom)) {
            throw new IllegalArgumentException("Expected ordered pixel thresholds, elevation sines and camera bounds");
        }
    }

    /**
     * Effective height used by the shader before the cross-fade. Supply the current projected
     * height in pixels and the signed sine of the eye elevation above the model center.
     * Unlike the conservative visibility tests this excludes movement and zoom margins.
     */
    public double projectedHeight(double height, double elevation, double overheadGain) {
        double t = Math.clamp((elevation - overheadStart) / (overheadEnd - overheadStart), 0., 1.);
        return height * (1 + overheadGain * (t * t * (3 - 2 * t)));
    }

    /** Maximum mesh range at any angle. Overhead gain is a nonnegative fractional increase. */
    public double meshRange(double height, double focal, double overheadGain) {
        return height * focal * (1 + overheadGain) * zoom / impostorPixels + travel;
    }

    /** Conservative mesh inclusion. Pass the signed height of the eye above the model center. */
    public boolean needsMesh(double heightTimesFocal, double distance, double eyeAbove, double overheadGain) {
        double size = heightTimesFocal * zoom;
        double required = impostorPixels * (distance - travel);
        if (size >= required) return true;
        if (size * (1 + overheadGain) < required) return false;
        double slope = (eyeAbove + travel) / (distance - travel);
        double t = Math.clamp((slope - overheadStart) / (overheadEnd - overheadStart), 0., 1.);
        return size * (1 + overheadGain * t * t * (3 - 2 * t)) >= required;
    }

    /** Conservative impostor inclusion. The two representations overlap during the cross-fade. */
    public boolean needsImpostor(double heightTimesFocal, double distance) {
        return heightTimesFocal <= meshPixels * zoom * (distance + travel);
    }

    /** WGSL helpers for adjusted pixel height (signed elevation sine and gain), then impostor weight. */
    public String wgsl() {
        return "fn impostorProjectedHeight(height:f32,elevation:f32,gain:f32)->f32 {\n"
                + "    let overhead=smoothstep(" + overheadStart + "," + overheadEnd + ",elevation);\n"
                + "    return height*(1.+gain*overhead);\n}\nfn impostorWeight(pixels:f32)->f32 {\n"
                + "    return 1.-smoothstep(" + impostorPixels + "," + meshPixels + ",pixels);\n}\n";
    }

}
