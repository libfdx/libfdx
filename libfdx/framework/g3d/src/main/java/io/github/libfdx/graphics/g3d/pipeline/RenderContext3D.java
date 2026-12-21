package io.github.libfdx.graphics.g3d.pipeline;

import io.github.libfdx.core.FdxException;
import io.github.libfdx.graphics.GraphicsContext;
import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.g3d.environment.Environment;
import io.github.libfdx.graphics.g3d.render.RenderTarget3D;
import io.github.libfdx.graphics.g3d.shader.Shader3D;
import io.github.libfdx.graphics.pass.RenderPass;
import io.github.libfdx.graphics.pipeline.RenderPassCompatibility;
import io.github.libfdx.graphics.shader.runtime.ResolvedShaderPass;
import io.github.libfdx.graphics.shader.runtime.ShaderPassId;

/**
 * Represents a render context3 d.
 *
 * @author xpenatan
 */
public final class RenderContext3D {
    private static final long CLOCK_ORIGIN = System.nanoTime();
    private float clockOverride = Float.NaN;
    private float shaderTimeSeconds;
    private final GraphicsContext graphics;
    private Camera camera;
    private Environment environment;
    private RenderTarget3D target;
    private RenderPass pass;
    private ShaderPassId shaderPassId;
    private ResolvedShaderPass preparedShaderPass;
    private RenderPassCompatibility compatibility;

    /** Borrowed pass for the current renderable on the async ModelBatch path, otherwise null.
     * Valid only during that renderable's Shader3D.render invocation. Never dispose it. */
    public ResolvedShaderPass preparedShaderPass() { return preparedShaderPass; }
    void preparedShaderPass(ResolvedShaderPass value) { preparedShaderPass = value; }

    /**
     * Creates a render context3 d.
     *
     * @param graphics the graphics context
     * @param camera the camera
     * @param environment the environment
     * @param target the target value
     * @param pass the pass
     */
    public RenderContext3D(GraphicsContext graphics, Camera camera, Environment environment,
            RenderTarget3D target, RenderPass pass) {
        this(graphics, camera, environment, target, pass,
                ShaderPassId.FORWARD);
    }

    /**
     * Creates a render context with an explicit technique pass.
     *
     * @param graphics the graphics context
     * @param camera the camera
     * @param environment the environment
     * @param target the target value
     * @param pass active render pass
     * @param shaderPassId requested shader technique pass
     */
    public RenderContext3D(GraphicsContext graphics, Camera camera,
            Environment environment, RenderTarget3D target,
            RenderPass pass, ShaderPassId shaderPassId) {
        this.graphics = graphics;
        sampleClock();
        this.camera = camera;
        this.environment = environment;
        this.target = target;
        this.pass = pass;
        this.shaderPassId = shaderPassId != null
                ? shaderPassId : ShaderPassId.FORWARD;
    }

    void reset(Camera camera, Environment environment, RenderTarget3D target, RenderPass pass) {
        reset(camera, environment, target, pass, ShaderPassId.FORWARD);
    }

    void reset(Camera camera, Environment environment,
            RenderTarget3D target, RenderPass pass,
            ShaderPassId shaderPassId) {
        this.camera = camera;
        if (pass != null) sampleClock();
        compatibility = null;
        this.environment = environment;
        this.target = target;
        this.pass = pass;
        this.shaderPassId = shaderPassId != null
                ? shaderPassId : ShaderPassId.FORWARD;
    }

    /** Shader time in seconds, sampled once at the start of the pass. */
    public float shaderTimeSeconds() {
        return shaderTimeSeconds;
    }

    void clockOverride(float seconds) {
        clockOverride = seconds;
    }

    private void sampleClock() {
        shaderTimeSeconds = Float.isNaN(clockOverride) ? (System.nanoTime() - CLOCK_ORIGIN) * 1.0e-9f : clockOverride;
    }

    void clear() {
        preparedShaderPass = null;
        reset(null, null, null, null);
    }

    /**
     * Returns the graphics.
     *
     * @return the graphics
     */
    public GraphicsContext graphics() {
        return graphics;
    }

    /**
     * Returns the camera.
     *
     * @return the camera
     */
    public Camera camera() {
        return camera;
    }

    /**
     * Returns the environment.
     *
     * @return the environment
     */
    public Environment environment() {
        return environment;
    }

    /**
     * Returns the target.
     *
     * @return the target
     */
    public RenderTarget3D target() {
        return target;
    }

    /**
     * Returns the pass.
     *
     * @return the pass
     */
    public RenderPass pass() {
        return pass;
    }

    /**
     * Returns the explicitly requested technique pass.
     *
     * @return shader pass ID
     */
    public ShaderPassId shaderPassId() {
        return shaderPassId;
    }

    /**
     * Returns exact compatibility metadata for the active render pass.
     *
     * @return render-pass compatibility
     */
    public RenderPassCompatibility renderPassCompatibility() {
        if (pass == null) {
            throw new FdxException(
                    "RenderContext3D has no active render pass");
        }
        if (compatibility == null) compatibility = pass.compatibility();
        return compatibility;
    }
}
