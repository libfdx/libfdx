package io.github.libfdx.graphics.g3d.environment;

import io.github.libfdx.collections.array.Array;
import io.github.libfdx.collections.array.ArrayView;
import io.github.libfdx.core.FdxException;
import io.github.libfdx.graphics.g3d.lighting.ImageBasedLighting3D;
import io.github.libfdx.graphics.g3d.lighting.Light;
import io.github.libfdx.graphics.g3d.shadow.CascadedShadowMap3D;
import io.github.libfdx.graphics.g3d.shadow.DirectionalShadowMap3D;
import io.github.libfdx.math.Color;

/**
 * Defines scene lighting, fog, tone mapping, and borrowed environment resources.
 *
 * @author xpenatan
 */
public final class Environment {
    private Color ambientColor = new Color(0.03f, 0.03f, 0.03f, 1.0f);
    private Color fogColor = Color.CLEAR;
    private float fogStartDistance;
    private float fogEndDistance = 1.0f;
    private boolean fogEnabled;
    private boolean neutralToneMappingEnabled;
    private float exposure = 1.0f;
    private DirectionalShadowMap3D directionalShadowMap;
    private CascadedShadowMap3D cascadedShadowMap;
    private SkyEnvironment3D skyEnvironment;
    private ImageBasedLighting3D imageBasedLighting;
    private float iblIntensity = 1;
    private float iblRotationCos = 1, iblRotationSin;
    private final Array<Light> lights = new Array<Light>();
    private final ArrayView<Light> readOnlyLights = lights.view();

    /**
     * Sets the ambient color and returns this environment.
     *
     * @param ambientColor the ambient color
     * @return this environment for chaining
     */
    public Environment ambientColor(Color ambientColor) {
        this.ambientColor = ambientColor != null ? ambientColor : Color.BLACK;
        return this;
    }

    /**
     * Sets the add and returns this environment.
     *
     * @param light the light
     * @return this environment for chaining
     */
    public Environment add(Light light) {
        if (light != null) {
            lights.add(light);
        }
        return this;
    }

    /**
     * Returns the clear lights.
     *
     * @return this environment for chaining
     */
    public Environment clearLights() {
        lights.clear();
        return this;
    }

    /**
     * Enables distance fog and returns this environment.
     *
     * <p>The fog color is an sRGB display color, blended after scene exposure and
     * tone mapping. At full fog it matches a background cleared to the same color.</p>
     *
     * @param fogColor the fog color; alpha controls the maximum fog amount
     * @param startDistance the distance at which fog starts
     * @param endDistance the distance at which fog reaches full strength
     * @return this environment for chaining
     */
    public Environment fog(Color fogColor, float startDistance, float endDistance) {
        if (startDistance < 0.0f) {
            throw new FdxException("Fog start distance cannot be negative");
        }
        if (endDistance <= startDistance) {
            throw new FdxException("Fog end distance must be greater than start distance");
        }
        this.fogColor = fogColor != null ? fogColor : Color.BLACK;
        fogStartDistance = startDistance;
        fogEndDistance = endDistance;
        fogEnabled = true;
        return this;
    }

    /**
     * Enables distance fog and returns this environment.
     *
     * @param red the fog red component
     * @param green the fog green component
     * @param blue the fog blue component
     * @param alpha the maximum fog amount
     * @param startDistance the distance at which fog starts
     * @param endDistance the distance at which fog reaches full strength
     * @return this environment for chaining
     */
    public Environment fog(float red, float green, float blue, float alpha,
            float startDistance, float endDistance) {
        return fog(new Color(red, green, blue, alpha), startDistance, endDistance);
    }

    /**
     * Disables distance fog and returns this environment.
     *
     * @return this environment for chaining
     */
    public Environment clearFog() {
        fogColor = Color.CLEAR;
        fogStartDistance = 0.0f;
        fogEndDistance = 1.0f;
        fogEnabled = false;
        return this;
    }

    /**
     * Enables neutral display tonemapping and returns this environment.
     *
     * @param exposure the positive scene exposure multiplier
     * @return this environment for chaining
     */
    public Environment neutralToneMapping(float exposure) {
        if (exposure <= 0.0f) {
            throw new FdxException("Tone mapping exposure must be greater than zero");
        }
        neutralToneMappingEnabled = true;
        this.exposure = exposure;
        return this;
    }

    /**
     * Disables display tonemapping and restores unit exposure.
     *
     * @return this environment for chaining
     */
    public Environment clearToneMapping() {
        neutralToneMappingEnabled = false;
        exposure = 1.0f;
        return this;
    }

    /**
     * Sets the sky environment used by PBR image-based-lighting style shading.
     * <p>The environment does not own the sky environment; callers may share it with a
     * matching {@link SkyboxRenderer3D} configuration.</p>
     *
     * @param skyEnvironment the sky environment, or null to disable sky environment lighting
     * @return this environment for chaining
     */
    public Environment skyEnvironment(SkyEnvironment3D skyEnvironment) {
        this.skyEnvironment = skyEnvironment;
        return this;
    }

    /** Borrows an uploaded distant probe, or null to disable. Adds to existing ambient/procedural lighting.
     * The resource must remain alive in the drawing context's resource domain until recorded draws finish. */
    public Environment imageBasedLighting(ImageBasedLighting3D lighting) {
        if (lighting != null && lighting.isDisposed()) throw new FdxException("Image-based lighting resource is disposed");
        imageBasedLighting = lighting;
        return this;
    }

    /** Sets the nonnegative linear radiance multiplier and world-space rotation about +Y, in radians.
     * Rotation uses the right-hand rule. Call during application update, outside batch recording. */
    public Environment imageBasedLightingTransform(float intensity, float rotationRadians) {
        if (!Float.isFinite(intensity) || intensity < 0 || !Float.isFinite(rotationRadians)) {
            throw new FdxException("IBL intensity and rotation must be finite; intensity cannot be negative");
        }
        iblIntensity = intensity;
        iblRotationCos = (float) Math.cos(rotationRadians);
        iblRotationSin = (float) Math.sin(rotationRadians);
        return this;
    }
    /** Borrowed optional probe, or null when disabled. */
    public ImageBasedLighting3D imageBasedLighting() { return imageBasedLighting; }
    public float imageBasedLightingIntensity() { return iblIntensity; }

    /** Cosine of the current image-based lighting rotation, cached for uniform uploads. */
    public float iblRotationCos() { return iblRotationCos; }

    /** Sine of the current image-based lighting rotation, cached for uniform uploads. */
    public float iblRotationSin() { return iblRotationSin; }

    /**
     * Clears sky environment lighting and returns this environment.
     *
     * @return this environment for chaining
     */
    public Environment clearSkyEnvironment() {
        skyEnvironment = null;
        return this;
    }

    /**
     * Sets the directional shadow map and returns this environment.
     * <p>The environment does not own the shadow map; callers remain responsible for disposing it.</p>
     *
     * @param shadowMap the directional shadow map, or null to disable shadows
     * @return this environment for chaining
     */
    public Environment directionalShadowMap(DirectionalShadowMap3D shadowMap) {
        directionalShadowMap = shadowMap;
        return this;
    }

    /**
     * Sets the cascaded shadow map and returns this environment.
     * <p>The environment does not own the shadow map; callers remain responsible for disposing it.</p>
     *
     * @param shadowMap the cascaded shadow map, or null to disable cascaded shadows
     * @return this environment for chaining
     */
    public Environment cascadedShadowMap(CascadedShadowMap3D shadowMap) {
        cascadedShadowMap = shadowMap;
        return this;
    }

    /**
     * Clears the directional shadow map and returns this environment.
     *
     * @return this environment for chaining
     */
    public Environment clearDirectionalShadowMap() {
        directionalShadowMap = null;
        return this;
    }

    /**
     * Clears the cascaded shadow map and returns this environment.
     *
     * @return this environment for chaining
     */
    public Environment clearCascadedShadowMap() {
        cascadedShadowMap = null;
        return this;
    }

    /**
     * Returns the ambient color.
     *
     * @return the ambient color
     */
    public Color ambientColor() {
        return ambientColor;
    }

    /**
     * Returns the sky environment.
     *
     * @return the sky environment, or null when disabled
     */
    public SkyEnvironment3D skyEnvironment() {
        return skyEnvironment;
    }

    /**
     * Returns the lights.
     *
     * @return the lights
     */
    public ArrayView<Light> lights() {
        return readOnlyLights;
    }

    /**
     * Returns whether distance fog is enabled.
     *
     * @return true when fog is enabled
     */
    public boolean fogEnabled() {
        return fogEnabled;
    }

    /**
     * Returns whether neutral display tonemapping is enabled.
     *
     * @return true when neutral tonemapping is enabled
     */
    public boolean neutralToneMappingEnabled() {
        return neutralToneMappingEnabled;
    }

    /**
     * Returns the scene exposure multiplier.
     *
     * @return the positive exposure multiplier
     */
    public float exposure() {
        return exposure;
    }

    /**
     * Returns the fog color.
     *
     * @return the fog color
     */
    public Color fogColor() {
        return fogColor;
    }

    /**
     * Returns the fog start distance.
     *
     * @return the fog start distance
     */
    public float fogStartDistance() {
        return fogStartDistance;
    }

    /**
     * Returns the fog end distance.
     *
     * @return the fog end distance
     */
    public float fogEndDistance() {
        return fogEndDistance;
    }

    /**
     * Returns the directional shadow map.
     *
     * @return the directional shadow map, or null when disabled
     */
    public DirectionalShadowMap3D directionalShadowMap() {
        return directionalShadowMap;
    }

    /**
     * Returns the cascaded shadow map.
     *
     * @return the cascaded shadow map, or null when disabled
     */
    public CascadedShadowMap3D cascadedShadowMap() {
        return cascadedShadowMap;
    }
}
