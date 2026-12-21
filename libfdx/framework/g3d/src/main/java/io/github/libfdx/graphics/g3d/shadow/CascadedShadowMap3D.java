package io.github.libfdx.graphics.g3d.shadow;

import io.github.libfdx.collections.array.ArrayView;
import io.github.libfdx.collections.iteration.ObjectIterable;
import io.github.libfdx.collections.iteration.ObjectIterator;
import io.github.libfdx.core.Disposable;
import io.github.libfdx.core.FdxException;
import io.github.libfdx.graphics.GraphicsContext;
import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.camera.CameraProjection;
import io.github.libfdx.graphics.g3d.animation.Renderable3D;
import io.github.libfdx.graphics.g3d.lighting.DirectionalLight;
import io.github.libfdx.graphics.g3d.model.ModelInstance;
import io.github.libfdx.graphics.g3d.pipeline.ModelShaderGroup;
import io.github.libfdx.graphics.g3d.pipeline.ModelShaderPlan;
import io.github.libfdx.graphics.g3d.render.DefaultRenderQueue3D;
import io.github.libfdx.graphics.pipeline.RenderTargetLayout;
import io.github.libfdx.graphics.shader.runtime.ShaderPreparation;
import io.github.libfdx.math.Matrix4;
import io.github.libfdx.math.Vector3;
import io.github.libfdx.math.spatial.BoundingBox;

/**
 * Manages multiple directional shadow maps split along a view camera frustum.
 *
 * @author xpenatan
 */
public final class CascadedShadowMap3D implements Disposable {
    private static final int MAX_CASCADES = 4;
    private static final float EPSILON = 0.000001f;
    private static final float DEFAULT_MIN_TEXEL_BIAS = 2.5f;
    private final DirectionalShadowMap3D[] cascades;
    private final float[] splitDistances;
    private final float[] centerX;
    private final float[] centerY;
    private final float[] centerZ;
    private final float[] halfSizes;
    private final float[] depthHalfSizes;
    private final float[] cascadeBiases;
    private final float[] transformValues = new float[Matrix4.VALUE_COUNT];
    private final DefaultRenderQueue3D shadowRenderables = new DefaultRenderQueue3D();
    private final Vector3 viewCameraPosition = new Vector3();
    private final Vector3 viewCameraDirection = new Vector3(0.0f, 0.0f, -1.0f);
    private final Vector3 viewCameraUp = new Vector3(0.0f, 1.0f, 0.0f);
    private float lightDirectionX;
    private float lightDirectionY = -1.0f;
    private float lightDirectionZ;
    private float lightRightX = 1.0f;
    private float lightRightY;
    private float lightRightZ;
    private float lightUpX;
    private float lightUpY;
    private float lightUpZ = 1.0f;
    private float viewCameraNear = 0.1f;
    private float viewCameraFar = 1.0f;
    private float viewCameraCoverageFar = 1.0f;
    private float viewCameraTanHalfFov;
    private float viewCameraAspect = 1.0f;
    private float splitLambda = 0.55f;
    private float padding = 1.08f;
    private float maxDistance = Float.POSITIVE_INFINITY;
    private float baseBias = 0.30f;
    private float minTexelBias = DEFAULT_MIN_TEXEL_BIAS;
    private float shadowFadeFraction = 0.20f;
    private final int width;
    private final int height;
    private int lastRenderedCascadeCount;
    private boolean disposed;

    /**
     * Creates a cascaded shadow map set.
     *
     * @param graphics the graphics context
     * @param cascadeCount the cascade count from 1 to 4
     * @param width the width in pixels for each cascade
     * @param height the height in pixels for each cascade
     */
    public CascadedShadowMap3D(GraphicsContext graphics, int cascadeCount, int width, int height) {
        this(graphics, cascadeCount, width, height, null, null);
    }

    /**
     * Borrows async preparation and an optional required-pass group. Cascades share one shadow
     * shader plan and prepared pipeline identities; light matrices/targets remain independent.
     * Register shaderPlan() for the group's SHADOW pass. Async maps clear/rebuild their targets
     * while readiness can change instead of retaining shadow data from omitted casters.
     */
    public CascadedShadowMap3D(GraphicsContext graphics, int cascadeCount, int width, int height,
            ShaderPreparation preparation, ModelShaderGroup group) {
        if (graphics == null) {
            throw new FdxException("GraphicsContext cannot be null");
        }
        if (cascadeCount <= 0 || cascadeCount > MAX_CASCADES) {
            throw new FdxException("Cascaded shadow map count must be between 1 and 4");
        }
        if (width <= 0 || height <= 0) throw new FdxException("Cascade dimensions must be positive");
        cascades = new DirectionalShadowMap3D[cascadeCount];
        splitDistances = new float[cascadeCount];
        centerX = new float[cascadeCount];
        centerY = new float[cascadeCount];
        centerZ = new float[cascadeCount];
        halfSizes = new float[cascadeCount];
        depthHalfSizes = new float[cascadeCount];
        cascadeBiases = new float[cascadeCount];
        this.width = width;
        this.height = height;
        try {
            for (int i = 0; i < cascades.length; i++) {
                cascades[i] = new DirectionalShadowMap3D(graphics, width, height, preparation, group,
                        i == 0 || preparation == null ? null : cascades[0].shaderPlan());
            }
        } catch (RuntimeException | Error failure) {
            for (DirectionalShadowMap3D cascade : cascades) if (cascade != null) {
                try { cascade.dispose(); } catch (RuntimeException | Error cleanup) { if (cleanup != failure) failure.addSuppressed(cleanup); }
            }
            throw failure;
        }
    }

    /**
     * Sets the blend between uniform and logarithmic split placement.
     *
     * @param splitLambda 0 uses uniform splits, 1 uses logarithmic splits
     * @return this cascaded shadow map for chaining
     */
    public CascadedShadowMap3D splitLambda(float splitLambda) {
        if (!Float.isFinite(splitLambda)) {
            throw new FdxException("Cascade split lambda must be finite");
        }
        this.splitLambda = Math.max(0.0f, Math.min(1.0f, splitLambda));
        return this;
    }

    /**
     * Sets the world-space padding applied to each cascade bounds.
     *
     * @param padding the padding multiplier
     * @return this cascaded shadow map for chaining
     */
    public CascadedShadowMap3D padding(float padding) {
        if (padding <= 0.0f || !Float.isFinite(padding)) {
            throw new FdxException("Cascade padding must be greater than zero");
        }
        this.padding = padding;
        return this;
    }

    /**
     * Limits the farthest camera distance covered by the cascades.
     *
     * @param maxDistance the maximum covered distance
     * @return this cascaded shadow map for chaining
     */
    public CascadedShadowMap3D maxDistance(float maxDistance) {
        if (maxDistance <= 0.0f || Float.isNaN(maxDistance) || Float.isInfinite(maxDistance)) {
            throw new FdxException("Cascade max distance must be finite and greater than zero");
        }
        this.maxDistance = maxDistance;
        return this;
    }

    /**
     * Clears the maximum distance limit and returns this cascaded shadow map.
     * The view camera must then provide a finite far plane when updating.
     *
     * @return this cascaded shadow map for chaining
     */
    public CascadedShadowMap3D clearMaxDistance() {
        maxDistance = Float.POSITIVE_INFINITY;
        return this;
    }

    /**
     * Sets the base world-space depth bias used to compute every cascade bias.
     *
     * @param bias the base world-space depth bias
     * @return this cascaded shadow map for chaining
     */
    public CascadedShadowMap3D bias(float bias) {
        if (!Float.isFinite(bias)) throw new FdxException("Cascade bias must be finite");
        baseBias = Math.max(0.0f, bias);
        for (int i = 0; i < cascades.length; i++) {
            cascades[i].bias(bias);
        }
        return this;
    }

    /**
     * Sets the minimum world-space bias floor in shadow-map texels.
     *
     * @param texels the minimum texel bias
     * @return this cascaded shadow map for chaining
     */
    public CascadedShadowMap3D minTexelBias(float texels) {
        if (!Float.isFinite(texels)) {
            throw new FdxException("Cascade minimum texel bias must be finite");
        }
        minTexelBias = Math.max(0.0f, texels);
        return this;
    }

    /**
     * Sets the shadow strength on every cascade.
     *
     * @param strength the shadow strength from 0 to 1
     * @return this cascaded shadow map for chaining
     */
    public CascadedShadowMap3D strength(float strength) {
        for (int i = 0; i < cascades.length; i++) {
            cascades[i].strength(strength);
        }
        return this;
    }

    /**
     * Sets the fraction of the complete camera shadow range used to fade a
     * model's entire shadow before that model reaches the final limit.
     *
     * @param fraction the fade fraction from 0 to 0.5
     * @return this cascaded shadow map for chaining
     */
    public CascadedShadowMap3D shadowFadeFraction(float fraction) {
        if (!Float.isFinite(fraction)) {
            throw new FdxException("Cascade shadow fade fraction must be finite");
        }
        shadowFadeFraction = Math.max(0.0f, Math.min(0.5f, fraction));
        return this;
    }

    /**
     * Updates cascade split distances and light-space bounds from the view camera.
     * An infinite-far camera requires a finite {@link #maxDistance(float)};
     * that limit bounds the shadows without changing the camera's projection.
     *
     * @param viewCamera the scene view camera
     * @return this cascaded shadow map for chaining
     */
    public CascadedShadowMap3D update(Camera viewCamera) {
        ensureNotDisposed();
        if (viewCamera == null) {
            throw new FdxException("View camera cannot be null");
        }
        float near = viewCamera.near();
        // Infinite-far cameras encode infinity as a non-positive far value.
        // Resolve that sentinel once for both split and fade-coverage limits.
        float cameraFar = viewCamera.hasInfiniteFarPlane()
                ? Float.POSITIVE_INFINITY : viewCamera.far();
        float far = Math.min(cameraFar, maxDistance);
        if (!Float.isFinite(far)) {
            throw new FdxException("Cascaded shadows require a finite camera far plane or max distance");
        }
        if (far <= near) {
            throw new FdxException("Cascade max distance must be greater than the camera near plane");
        }
        viewCameraPosition.set(viewCamera.position());
        viewCameraDirection.set(viewCamera.direction());
        viewCameraUp.set(viewCamera.up());
        viewCameraNear = near;
        viewCameraFar = far;
        float fadeGuard = (far - near) * shadowFadeFraction;
        viewCameraCoverageFar = Math.min(cameraFar, far + fadeGuard);
        viewCameraAspect = Math.max(viewCamera.viewportWidth() / Math.max(viewCamera.viewportHeight(), EPSILON),
                EPSILON);
        viewCameraTanHalfFov = viewCamera.projection() == CameraProjection.PERSPECTIVE
                ? (float)Math.tan(Math.toRadians(viewCamera.fieldOfView()) * 0.5) : 0.0f;
        for (int i = 0; i < cascades.length; i++) {
            float start = i == 0 ? near : splitDistances[i - 1];
            float end = i == cascades.length - 1 ? far : splitDistance(near, far, i + 1);
            splitDistances[i] = end;
            float coverageEnd = i == cascades.length - 1
                    ? viewCameraCoverageFar : end;
            updateCascadeBounds(viewCamera, i, start, end, coverageEnd);
        }
        configureCasterFades();
        return this;
    }

    /**
     * Updates and stabilizes cascade bounds for a directional light.
     *
     * @param light the directional light
     * @param viewCamera the scene view camera
     * @return this cascaded shadow map for chaining
     */
    public CascadedShadowMap3D update(DirectionalLight light,
            Camera viewCamera) {
        update(viewCamera);
        updateLightSpaceBounds(light, null);
        return this;
    }

    /**
     * Renders model instances into every cascade.
     *
     * @param light the directional light
     * @param viewCamera the scene view camera
     * @param instances the model instances
     */
    public void render(DirectionalLight light, Camera viewCamera, ModelInstance[] instances) {
        ensureNotDisposed();
        lastRenderedCascadeCount = 0;
        invalidateCache();
        if (instances == null) {
            throw new FdxException("ModelInstance array cannot be null");
        }
        shadowRenderables.clear();
        try {
            for (int i = 0; i < instances.length; i++) {
                if (instances[i] != null) {
                    instances[i].collectRenderables(shadowRenderables);
                }
            }
            renderCollected(light, viewCamera);
        }
        finally {
            shadowRenderables.clear();
        }
    }

    /** Reuses unchanged cascade contents. The caller increments casterRevision whenever the array's
     * contents, transforms, meshes, skin poses, materials or shadow-writing behavior change. Automatic
     * checks cover fitted light matrices and caster fades, not arbitrary application mutations.
     * Uses identity of the supplied array plus its revision; it remains borrowed until invalidation.
     * Returns the number of passes recorded. Every changed cascade is updated together before return.
     * Call on the graphics thread before scene drawing; no frame handles are retained.
     * Invalidate after an abandoned frame: recorded work must be submitted before later frames reuse it. */
    public int renderIfNeeded(DirectionalLight light, Camera viewCamera, ModelInstance[] instances, long casterRevision) {
        ensureNotDisposed();
        if (instances == null) throw new FdxException("ModelInstance array cannot be null");
        shadowRenderables.clear();
        lastRenderedCascadeCount=0;
        try {
            for (ModelInstance instance : instances) if (instance != null) instance.collectRenderables(shadowRenderables);
            update(viewCamera);
            ArrayView<Renderable3D> renderables=shadowRenderables.renderables();
            updateLightSpaceBounds(light, renderables);
            for (DirectionalShadowMap3D cascade : cascades) {
                if (cascade.renderRenderablesIfNeeded(light, renderables, instances, casterRevision)) lastRenderedCascadeCount++;
            }
            return lastRenderedCascadeCount;
        } catch (RuntimeException | Error failure) {
            invalidateCache();
            throw failure;
        } finally { shadowRenderables.clear(); }
    }

    /** Forces the next optional cached render to refresh every cascade. */
    public void invalidateCache() { for (DirectionalShadowMap3D cascade : cascades) cascade.invalidateCache(); }
    /** Passes completed by the most recent render call; a failed call can report a partial count. */
    public int lastRenderedCascadeCount() { return lastRenderedCascadeCount; }
    /** Logical color plus depth texel estimate, excluding provider padding/retention and renderer storage. */
    public long estimatedBytes() { return (long) cascades.length * width * height * 8; }

    /**
     * Renders model instances into every cascade.
     *
     * @param light the directional light
     * @param viewCamera the scene view camera
     * @param instances the model instances
     */
    public void render(DirectionalLight light, Camera viewCamera,
            ObjectIterable<? extends ModelInstance> instances) {
        ensureNotDisposed();
        lastRenderedCascadeCount = 0;
        invalidateCache();
        if (instances == null) {
            throw new FdxException("ModelInstance iterable cannot be null");
        }
        shadowRenderables.clear();
        try {
            if (instances instanceof ArrayView<?>) {
                ArrayView<?> values = (ArrayView<?>)instances;
                for (int i = 0; i < values.size(); i++) {
                    ModelInstance instance = (ModelInstance)values.get(i);
                    if (instance != null) {
                        instance.collectRenderables(shadowRenderables);
                    }
                }
            }
            else {
                ObjectIterator<? extends ModelInstance> iterator = instances.iterator();
                while (iterator.hasNext()) {
                    ModelInstance instance = iterator.next();
                    if (instance != null) {
                        instance.collectRenderables(shadowRenderables);
                    }
                }
            }
            renderCollected(light, viewCamera);
        }
        finally {
            shadowRenderables.clear();
        }
    }

    /**
     * Returns the cascade count.
     *
     * @return the cascade count
     */
    public int cascadeCount() {
        return cascades.length;
    }

    /** Borrowed shared definitions; valid for the preparation constructor. */
    public ModelShaderPlan shaderPlan() { return cascades[0].shaderPlan(); }

    /** All cascades use this attachment layout for shader preparation. */
    public RenderTargetLayout preparationTarget() { return cascades[0].preparationTarget(); }

    /**
     * Returns a cascade shadow map.
     *
     * @param index the cascade index
     * @return the cascade shadow map
     */
    public DirectionalShadowMap3D cascade(int index) {
        return cascades[checkedIndex(index)];
    }

    /**
     * Returns the first cascade shadow map.
     *
     * @return the first shadow map
     */
    public DirectionalShadowMap3D activeShadowMap() {
        return cascades[0];
    }

    /**
     * Returns the camera-space split distance for a cascade.
     *
     * @param index the cascade index
     * @return the split distance
     */
    public float splitDistance(int index) {
        return splitDistances[checkedIndex(index)];
    }

    /**
     * Returns the world-space cascade center x coordinate.
     *
     * @param index the cascade index
     * @return the center x coordinate
     */
    public float cascadeCenterX(int index) {
        return centerX[checkedIndex(index)];
    }

    /**
     * Returns the world-space cascade center y coordinate.
     *
     * @param index the cascade index
     * @return the center y coordinate
     */
    public float cascadeCenterY(int index) {
        return centerY[checkedIndex(index)];
    }

    /**
     * Returns the world-space cascade center z coordinate.
     *
     * @param index the cascade index
     * @return the center z coordinate
     */
    public float cascadeCenterZ(int index) {
        return centerZ[checkedIndex(index)];
    }

    /**
     * Returns the orthographic half-size for a cascade.
     *
     * @param index the cascade index
     * @return the cascade half-size
     */
    public float cascadeHalfSize(int index) {
        return halfSizes[checkedIndex(index)];
    }

    /**
     * Returns the light-space depth half-size for a cascade caster volume.
     *
     * @param index the cascade index
     * @return the cascade depth half-size
     */
    public float cascadeDepthHalfSize(int index) {
        return depthHalfSizes[checkedIndex(index)];
    }

    /**
     * Returns the computed depth comparison bias for a cascade.
     *
     * @param index the cascade index
     * @return the normalized cascade bias
     */
    public float cascadeBias(int index) {
        return cascadeBiases[checkedIndex(index)];
    }

    /**
     * Returns the camera position used to split the cascades.
     *
     * @return the cascade view camera position
     */
    public Vector3 viewCameraPosition() {
        return viewCameraPosition;
    }

    /**
     * Returns the camera direction used to split the cascades.
     *
     * @return the cascade view camera direction
     */
    public Vector3 viewCameraDirection() {
        return viewCameraDirection;
    }

    /**
     * Returns the camera up vector used to split the cascades.
     *
     * @return the cascade view camera up vector
     */
    public Vector3 viewCameraUp() {
        return viewCameraUp;
    }

    /**
     * Returns the near plane used to split the cascades.
     *
     * @return the cascade view camera near plane
     */
    public float viewCameraNear() {
        return viewCameraNear;
    }

    /**
     * Returns the far distance used to split the cascades.
     *
     * @return the cascade view camera far distance
     */
    public float viewCameraFar() {
        return viewCameraFar;
    }

    /**
     * Returns the farthest receiver distance retained as an invisible guard
     * region while caster shadows fade to zero.
     *
     * @return the final cascade coverage distance
     */
    public float viewCameraCoverageFar() {
        return viewCameraCoverageFar;
    }

    /**
     * Returns tan(fieldOfView / 2) for the camera used to split the cascades.
     *
     * @return the cascade view camera half-FOV tangent
     */
    public float viewCameraTanHalfFov() {
        return viewCameraTanHalfFov;
    }

    /**
     * Returns the aspect ratio used to split the cascades.
     *
     * @return the cascade view camera aspect ratio
     */
    public float viewCameraAspect() {
        return viewCameraAspect;
    }

    /**
     * Returns the split lambda.
     *
     * @return the split lambda
     */
    public float splitLambda() {
        return splitLambda;
    }

    /**
     * Returns the cascade padding multiplier.
     *
     * @return the padding multiplier
     */
    public float padding() {
        return padding;
    }

    /**
     * Returns the maximum covered camera distance.
     *
     * @return the maximum covered camera distance
     */
    public float maxDistance() {
        return maxDistance;
    }

    /**
     * Returns the minimum bias floor in shadow-map texels.
     *
     * @return the minimum texel bias
     */
    public float minTexelBias() {
        return minTexelBias;
    }

    /**
     * Returns the fraction of the complete camera shadow range used for
     * whole-caster fading.
     *
     * @return the shadow fade fraction
     */
    public float shadowFadeFraction() {
        return shadowFadeFraction;
    }

    private float splitDistance(float near, float far, int splitIndex) {
        float ratio = (float)splitIndex / cascades.length;
        float uniform = near + (far - near) * ratio;
        float logarithmic = near * (float)Math.pow(far / near, ratio);
        return logarithmic * splitLambda + uniform * (1.0f - splitLambda);
    }

    private void updateCascadeBounds(Camera viewCamera, int index, float start,
            float end, float coverageEnd) {
        Vector3 position = viewCamera.position();
        Vector3 direction = viewCamera.direction();
        float centerDistance = (start + end) * 0.5f;
        centerX[index] = position.x() + direction.x() * centerDistance;
        centerY[index] = position.y() + direction.y() * centerDistance;
        centerZ[index] = position.z() + direction.z() * centerDistance;

        float halfDepth = Math.max(centerDistance - start,
                coverageEnd - centerDistance);
        float radius;
        if (viewCamera.projection() == CameraProjection.PERSPECTIVE) {
            float aspect = Math.max(viewCamera.viewportWidth() / Math.max(viewCamera.viewportHeight(), EPSILON),
                    EPSILON);
            float tangent = (float)Math.tan(Math.toRadians(viewCamera.fieldOfView()) * 0.5);
            float farHalfHeight = tangent * coverageEnd;
            float farHalfWidth = farHalfHeight * aspect;
            radius = (float)Math.sqrt(farHalfWidth * farHalfWidth
                    + farHalfHeight * farHalfHeight
                    + halfDepth * halfDepth);
        }
        else {
            float halfWidth = viewCamera.viewportWidth() * viewCamera.zoom() * 0.5f;
            float halfHeight = viewCamera.viewportHeight() * viewCamera.zoom() * 0.5f;
            radius = (float)Math.sqrt(halfWidth * halfWidth + halfHeight * halfHeight + halfDepth * halfDepth);
        }
        float paddedRadius = Math.max(EPSILON, radius * padding);
        // Center stabilization can shift a cascade by half a texel. Keep one
        // texel of guard space so that shift cannot clip a receiver corner.
        float stabilizationGuard = paddedRadius * 2.0f
                / Math.max(1, Math.min(width, height));
        halfSizes[index] = paddedRadius + stabilizationGuard;
        depthHalfSizes[index] = halfSizes[index];
        applyCascadeBounds(index);
    }

    private void renderCollected(DirectionalLight light, Camera viewCamera) {
        lastRenderedCascadeCount=0;
        update(viewCamera);
        ArrayView<Renderable3D> renderables = shadowRenderables.renderables();
        updateLightSpaceBounds(light, renderables);
        for (int i = 0; i < cascades.length; i++) {
            cascades[i].renderRenderables(light, renderables);
            lastRenderedCascadeCount++;
        }
    }

    private void configureCasterFades() {
        int lastCascade = cascades.length - 1;
        float fadeWidth = (viewCameraFar - viewCameraNear)
                * shadowFadeFraction;
        for (int i = 0; i < cascades.length; i++) {
            if (i != lastCascade || fadeWidth <= EPSILON) {
                cascades[i].disableCasterFade();
                continue;
            }
            cascades[i].casterDistanceFade(viewCameraPosition,
                    viewCameraDirection, viewCameraFar - fadeWidth,
                    viewCameraFar);
        }
    }

    private void updateLightSpaceBounds(DirectionalLight light,
            ArrayView<Renderable3D> renderables) {
        updateLightBasis(light);
        for (int index = 0; index < cascades.length; index++) {
            float halfSize = halfSizes[index];
            float texelSizeX = halfSize * 2.0f / Math.max(width, 1);
            float texelSizeY = halfSize * 2.0f / Math.max(height, 1);

            float sourceCenterX = centerX[index];
            float sourceCenterY = centerY[index];
            float sourceCenterZ = centerZ[index];
            float centerRight = dot(sourceCenterX, sourceCenterY,
                    sourceCenterZ, lightRightX, lightRightY, lightRightZ);
            float centerUp = dot(sourceCenterX, sourceCenterY,
                    sourceCenterZ, lightUpX, lightUpY, lightUpZ);
            float snappedRight = snap(centerRight, texelSizeX);
            float snappedUp = snap(centerUp, texelSizeY);
            float rightOffset = snappedRight - centerRight;
            float upOffset = snappedUp - centerUp;
            float snappedCenterX = sourceCenterX
                    + lightRightX * rightOffset + lightUpX * upOffset;
            float snappedCenterY = sourceCenterY
                    + lightRightY * rightOffset + lightUpY * upOffset;
            float snappedCenterZ = sourceCenterZ
                    + lightRightZ * rightOffset + lightUpZ * upOffset;

            float receiverDepthCenter = dot(sourceCenterX, sourceCenterY,
                    sourceCenterZ, lightDirectionX, lightDirectionY,
                    lightDirectionZ);
            float receiverDepthMax = receiverDepthCenter + halfSize;
            float depthMin = receiverDepthCenter - halfSize;
            if (renderables != null) {
                float areaMinRight = snappedRight - halfSize;
                float areaMaxRight = snappedRight + halfSize;
                float areaMinUp = snappedUp - halfSize;
                float areaMaxUp = snappedUp + halfSize;
                for (int i = 0; i < renderables.size(); i++) {
                    float casterMin = casterDepthMin(renderables.get(i),
                            areaMinRight, areaMaxRight, areaMinUp, areaMaxUp,
                            receiverDepthMax);
                    if (casterMin < depthMin) {
                        depthMin = casterMin;
                    }
                }
            }

            float depthGuard = Math.max(texelSizeX, texelSizeY);
            depthMin -= depthGuard;
            float depthMax = receiverDepthMax + depthGuard;
            float depthCenter = (depthMin + depthMax) * 0.5f;
            depthHalfSizes[index] = Math.max(EPSILON,
                    (depthMax - depthMin) * 0.5f);
            float depthOffset = depthCenter - receiverDepthCenter;
            centerX[index] = snappedCenterX + lightDirectionX * depthOffset;
            centerY[index] = snappedCenterY + lightDirectionY * depthOffset;
            centerZ[index] = snappedCenterZ + lightDirectionZ * depthOffset;
            applyCascadeBounds(index);
        }
    }

    private float casterDepthMin(Renderable3D renderable,
            float areaMinRight, float areaMaxRight,
            float areaMinUp, float areaMaxUp, float receiverDepthMax) {
        BoundingBox bounds = renderable.cullingBounds() != null ? renderable.cullingBounds() : renderable.bounds();
        Matrix4 transform = renderable.worldTransform();
        transform.copyValues(transformValues, 0);
        Vector3 min = bounds.min();
        Vector3 max = bounds.max();
        float casterMinRight = Float.POSITIVE_INFINITY;
        float casterMaxRight = Float.NEGATIVE_INFINITY;
        float casterMinUp = Float.POSITIVE_INFINITY;
        float casterMaxUp = Float.NEGATIVE_INFINITY;
        float casterMinDepth = Float.POSITIVE_INFINITY;

        for (int corner = 0; corner < 8; corner++) {
            float x = (corner & 1) == 0 ? min.x() : max.x();
            float y = (corner & 2) == 0 ? min.y() : max.y();
            float z = (corner & 4) == 0 ? min.z() : max.z();
            float worldX = transformValues[0] * x + transformValues[4] * y
                    + transformValues[8] * z + transformValues[12];
            float worldY = transformValues[1] * x + transformValues[5] * y
                    + transformValues[9] * z + transformValues[13];
            float worldZ = transformValues[2] * x + transformValues[6] * y
                    + transformValues[10] * z + transformValues[14];
            float right = dot(worldX, worldY, worldZ,
                    lightRightX, lightRightY, lightRightZ);
            float up = dot(worldX, worldY, worldZ,
                    lightUpX, lightUpY, lightUpZ);
            float depth = dot(worldX, worldY, worldZ,
                    lightDirectionX, lightDirectionY, lightDirectionZ);
            casterMinRight = Math.min(casterMinRight, right);
            casterMaxRight = Math.max(casterMaxRight, right);
            casterMinUp = Math.min(casterMinUp, up);
            casterMaxUp = Math.max(casterMaxUp, up);
            casterMinDepth = Math.min(casterMinDepth, depth);
        }

        if (casterMaxRight < areaMinRight || casterMinRight > areaMaxRight
                || casterMaxUp < areaMinUp || casterMinUp > areaMaxUp
                || casterMinDepth > receiverDepthMax) {
            return Float.POSITIVE_INFINITY;
        }
        return casterMinDepth;
    }

    private void updateLightBasis(DirectionalLight light) {
        if (light == null) {
            throw new FdxException("DirectionalLight cannot be null");
        }
        Vector3 direction = light.direction();
        lightDirectionX = direction.x();
        lightDirectionY = direction.y();
        lightDirectionZ = direction.z();
        float directionLength = length(lightDirectionX, lightDirectionY,
                lightDirectionZ);
        if (directionLength <= EPSILON) {
            lightDirectionX = 0.0f;
            lightDirectionY = -1.0f;
            lightDirectionZ = 0.0f;
        }
        else {
            float inverseDirectionLength = 1.0f / directionLength;
            lightDirectionX *= inverseDirectionLength;
            lightDirectionY *= inverseDirectionLength;
            lightDirectionZ *= inverseDirectionLength;
        }

        float sourceUpX = -lightDirectionX * lightDirectionY;
        float sourceUpY = 1.0f - lightDirectionY * lightDirectionY;
        float sourceUpZ = -lightDirectionZ * lightDirectionY;
        float sourceUpLength = length(sourceUpX, sourceUpY, sourceUpZ);
        if (sourceUpLength <= 0.0001f) {
            sourceUpX = -lightDirectionX * lightDirectionZ;
            sourceUpY = -lightDirectionY * lightDirectionZ;
            sourceUpZ = 1.0f - lightDirectionZ * lightDirectionZ;
            sourceUpLength = length(sourceUpX, sourceUpY, sourceUpZ);
        }
        if (sourceUpLength <= 0.0001f) {
            sourceUpX = 1.0f;
            sourceUpY = 0.0f;
            sourceUpZ = 0.0f;
        }
        else {
            float inverseUpLength = 1.0f / sourceUpLength;
            sourceUpX *= inverseUpLength;
            sourceUpY *= inverseUpLength;
            sourceUpZ *= inverseUpLength;
        }

        lightRightX = lightDirectionY * sourceUpZ
                - lightDirectionZ * sourceUpY;
        lightRightY = lightDirectionZ * sourceUpX
                - lightDirectionX * sourceUpZ;
        lightRightZ = lightDirectionX * sourceUpY
                - lightDirectionY * sourceUpX;
        float rightLength = length(lightRightX, lightRightY, lightRightZ);
        if (rightLength <= EPSILON) {
            lightRightX = 1.0f;
            lightRightY = 0.0f;
            lightRightZ = 0.0f;
        }
        else {
            float inverseRightLength = 1.0f / rightLength;
            lightRightX *= inverseRightLength;
            lightRightY *= inverseRightLength;
            lightRightZ *= inverseRightLength;
        }
        lightUpX = lightRightY * lightDirectionZ
                - lightRightZ * lightDirectionY;
        lightUpY = lightRightZ * lightDirectionX
                - lightRightX * lightDirectionZ;
        lightUpZ = lightRightX * lightDirectionY
                - lightRightY * lightDirectionX;
    }

    private void applyCascadeBounds(int index) {
        float cascadeNear = 0.1f;
        float cascadeFar = cascadeNear + depthHalfSizes[index] * 2.0f;
        float depthRange = Math.max(cascadeFar - cascadeNear, EPSILON);
        float texelSizeWorld = Math.max(
                halfSizes[index] * 2.0f / Math.max(width, 1),
                halfSizes[index] * 2.0f / Math.max(height, 1));
        cascadeBiases[index] = Math.max(baseBias, minTexelBias * texelSizeWorld) / depthRange;
        cascades[index]
                .bounds(centerX[index], centerY[index], centerZ[index], halfSizes[index], cascadeNear, cascadeFar)
                .bias(cascadeBiases[index]);
    }

    private static float snap(float value, float step) {
        if (step <= EPSILON) {
            return value;
        }
        return (float)(Math.floor(value / step + 0.5) * step);
    }

    private static float dot(float x, float y, float z,
            float axisX, float axisY, float axisZ) {
        return x * axisX + y * axisY + z * axisZ;
    }

    private static float length(float x, float y, float z) {
        return (float)Math.sqrt(x * x + y * y + z * z);
    }

    private int checkedIndex(int index) {
        if (index < 0 || index >= cascades.length) {
            throw new FdxException("Cascade index out of range: " + index);
        }
        return index;
    }

    private void ensureNotDisposed() {
        if (disposed) {
            throw new FdxException("CascadedShadowMap3D has been disposed");
        }
    }

    /**
     * Releases resources held by this instance.
     */
    @Override
    public void dispose() {
        if (disposed) {
            return;
        }
        disposed = true;
        invalidateCache();
        shadowRenderables.clear();
        Throwable failure = null;
        for (int i = 0; i < cascades.length; i++) {
            try { cascades[i].dispose(); } catch (RuntimeException | Error ex) {
                if (failure == null) failure = ex; else if (ex != failure) failure.addSuppressed(ex);
            }
        }
        if (failure instanceof RuntimeException ex) throw ex;
        if (failure instanceof Error ex) throw ex;
    }

    /**
     * Returns whether this instance has already been disposed.
     *
     * @return true when disposed
     */
    @Override
    public boolean isDisposed() {
        return disposed;
    }
}
