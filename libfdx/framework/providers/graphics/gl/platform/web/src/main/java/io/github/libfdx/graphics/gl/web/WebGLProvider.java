package io.github.libfdx.graphics.gl.web;

import io.github.libfdx.core.FdxException;
import io.github.libfdx.core.ProviderId;
import io.github.libfdx.graphics.GraphicsContextProfile;
import io.github.libfdx.graphics.GraphicsEnvironment;
import io.github.libfdx.graphics.attachment.GraphicsAttachment;
import io.github.libfdx.graphics.attachment.GraphicsAttachmentProvider;
import io.github.libfdx.graphics.attachment.GraphicsAttachmentRequirements;
import io.github.libfdx.graphics.attachment.GraphicsProviderSupport;
import io.github.libfdx.graphics.attachment.NativeWindow;
import io.github.libfdx.graphics.attachment.NativeWindowPlatform;
import io.github.libfdx.graphics.gl.GLGraphicsAttachment;
import io.github.libfdx.graphics.shader.runtime.ShaderArtifactCache;
import io.github.libfdx.graphics.texture.TextureFormat;
import org.teavm.jso.JSBody;
import org.teavm.jso.dom.html.HTMLCanvasElement;
import org.teavm.jso.webgl.WebGLRenderingContext;

/**
 * Provides web GL services.
 *
 * @author xpenatan
 */
public final class WebGLProvider implements GraphicsAttachmentProvider, GraphicsProviderSupport {
    public static final ProviderId ID = ProviderId.of("webgl");
    private ShaderArtifactCache shaderCache;
    private int frameFenceInterval;

    /** Borrowed WGSL/reflection and GLSL artifact cache for explicit loading preparation.
     * Configure before attachment; the application keeps its store alive until preparation drains
     * and owns storage disposal. Null disables caching. Browser compilation/linking still runs. */
    public ShaderArtifactCache shaderCache() { return shaderCache; }

    /** Sets the optional borrowed artifact cache for newly created attachments. */
    public WebGLProvider shaderCache(ShaderArtifactCache value) { shaderCache = value; return this; }

    /** Returns the number of presented frames between WebGL 2 fences. Zero disables them by default. */
    public int frameFenceInterval() {
        return frameFenceInterval;
    }

    /**
     * Inserts a GPU fence after every {@code frames} presentations on newly created WebGL 2
     * attachments. Zero disables this option. WebGL 1 ignores it.
     * <p>
     * Some mobile browsers batch commands across frames and present them unevenly. A fence
     * can reduce those stalls. Each marker creates a native sync object and releases it
     * immediately, so measure frame intervals on the target device before enabling it.
     * This option never waits for completion and does not bound the number of frames in flight.
     *
     * @throws IllegalArgumentException if {@code frames} is negative
     */
    public WebGLProvider frameFenceInterval(int frames) {
        if (frames < 0) throw new IllegalArgumentException("Frame fence interval must be non-negative");
        frameFenceInterval = frames;
        return this;
    }

    /**
     * Returns the identifier of the provider backing this object.
     *
     * @return the provider ID
     */
    @Override
    public ProviderId providerId() {
        return ID;
    }

    /**
     * Returns the requirements.
     *
     * @return the requirements
     */
    @Override
    public GraphicsAttachmentRequirements requirements() {
        return GraphicsAttachmentRequirements.openGL(3, 0, GraphicsContextProfile.ANY, false);
    }

    /**
     * Returns whether supported is enabled or true.
     *
     * @return true if supported is enabled or true; false otherwise
     */
    @Override
    public boolean isSupported() {
        return hasWebGL();
    }

    /**
     * Returns the support failure reason.
     *
     * @return the support failure reason
     */
    @Override
    public String supportFailureReason() {
        return isSupported() ? null : "WebGL is not available in this browser";
    }

    /**
     * Creates a value.
     *
     * @param environment the environment
     * @return the created value
     */
    @Override
    public GraphicsAttachment create(GraphicsEnvironment environment) {
        if (environment == null) {
            throw new FdxException("GraphicsEnvironment cannot be null");
        }
        NativeWindow nativeWindow = environment.nativeWindow();
        if (nativeWindow == null || nativeWindow.platform() != NativeWindowPlatform.WEB
                || !(nativeWindow.objectHandle() instanceof HTMLCanvasElement)) {
            throw new FdxException("WebGL requires a web canvas NativeWindow");
        }
        HTMLCanvasElement canvas = (HTMLCanvasElement) nativeWindow.objectHandle();
        WebGLRenderingContext context = createContext(canvas);
        if (context == null) {
            throw new FdxException("Could not create WebGL context");
        }
        return new GLGraphicsAttachment(ID, new WebGLApi(context), new WebGLSurface(context, frameFenceInterval),
                environment.display().framebufferWidth(), environment.display().framebufferHeight(),
                TextureFormat.RGBA8_UNORM, null, shaderCache);
    }

    @JSBody(script =
            "var canvas = document.createElement('canvas');\n" +
            "return !!(canvas.getContext('webgl2') || canvas.getContext('webgl') || canvas.getContext('experimental-webgl'));")
    private static native boolean hasWebGL();

    @JSBody(params = { "canvas" }, script =
            "var options = { alpha: true, antialias: false, depth: true, stencil: false, " +
            "premultipliedAlpha: false, preserveDrawingBuffer: false };\n" +
            "return canvas.getContext('webgl2', options) || canvas.getContext('webgl', options) || " +
            "canvas.getContext('experimental-webgl', options);")
    private static native WebGLRenderingContext createContext(HTMLCanvasElement canvas);
}
