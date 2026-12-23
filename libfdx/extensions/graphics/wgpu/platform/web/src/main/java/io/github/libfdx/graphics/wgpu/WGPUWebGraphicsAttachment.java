package io.github.libfdx.graphics.wgpu;

import static io.github.libfdx.graphics.wgpu.WGPUScratch.API;

import com.github.xpenatan.webgpu.WGPUInstance;
import io.github.libfdx.core.FdxException;
import io.github.libfdx.core.ProviderId;
import io.github.libfdx.graphics.GraphicsDevice;
import io.github.libfdx.graphics.GraphicsFrame;
import io.github.libfdx.graphics.attachment.GraphicsAttachment;
import io.github.libfdx.graphics.attachment.GraphicsAttachmentReadiness;
import io.github.libfdx.graphics.attachment.NativeWindow;
import io.github.libfdx.graphics.texture.TextureFormat;
import io.github.libfdx.graphics.wgpu.internal.WebModuleInitialization;
import org.teavm.jso.JSBody;
import org.teavm.jso.browser.Window;

/**
 * Represents a WGPU web graphics attachment.
 *
 * @author xpenatan
 */
final class WGPUWebGraphicsAttachment implements GraphicsAttachment, GraphicsAttachmentReadiness {
    private static final long LOAD_TIMEOUT_MILLIS = 10_000L;

    private final NativeWindow nativeWindow;
    private final WGPUConfiguration configuration;
    private final LoadState loadState = new LoadState();
    private final long loadStartMillis;
    private WGPUContext context;
    private WGPUWebFrameLimiter limiter;
    private int width;
    private int height;
    private boolean disposed;

    WGPUWebGraphicsAttachment(NativeWindow nativeWindow, WGPUConfiguration configuration, int width, int height) {
        if (nativeWindow == null) {
            throw new FdxException("WGPU web attachment requires a native window");
        }
        this.nativeWindow = nativeWindow;
        this.configuration = configuration != null ? configuration : new WGPUConfiguration();
        this.width = width;
        this.height = height;
        this.loadStartMillis = System.currentTimeMillis();
        publishDebugStatus("loader-start", null);
        WebModuleInitialization.initialize((success, error) -> {
            if (disposed) return;
            if (!success) {
                loadState.error = error != null ? error : new FdxException("jWebGPU web backend failed to load");
                publishDebugStatus("loader-error", loadState.error.getMessage());
            } else {
                publishDebugStatus("loader-complete", null);
            }
            loadState.complete = true;
        });
    }

    /**
     * Handles a size change.
     *
     * @param framebufferWidth the framebuffer width
     * @param framebufferHeight the framebuffer height
     */
    @Override
    public void resize(int framebufferWidth, int framebufferHeight) {
        width = framebufferWidth;
        height = framebufferHeight;
        if (context != null) {
            context.resize(framebufferWidth, framebufferHeight);
        }
    }

    /**
     * Runs the process events step.
     */
    @Override
    public void processEvents() {
        if (disposed) {
            return;
        }
        if (context == null) {
            createContextWhenLoaded();
        }
        if (context != null) {
            context.processEvents();
            if (context.isReady() && context.preparation() == null) {
                context.initializePreparation(new WGPUWebPreparation(), 0);
                if (configuration.webMaxFramesInFlight() > 0) {
                    limiter = new WGPUWebFrameLimiter(context, configuration.webMaxFramesInFlight(),
                            configuration.webFrameBacklogMillis());
                }
            }
        }
    }

    private void createContextWhenLoaded() {
        if (loadState.error != null) {
            throw new FdxException("Failed to load jWebGPU web backend: " + loadState.error, loadState.error);
        }
        if (!loadState.complete) {
            if (System.currentTimeMillis() - loadStartMillis > LOAD_TIMEOUT_MILLIS) {
                String error = "Timed out while loading jWebGPU web backend";
                loadState.error = new FdxException(error);
                publishDebugStatus("loader-timeout", error);
                throw new FdxException("Failed to load jWebGPU web backend", loadState.error);
            }
            return;
        }
        publishDebugStatus("context-create", null);
        WGPUInstance instance = API.createWGPUInstance();
        if (instance == null || !instance.isValid()) {
            if (instance != null) instance.dispose();
            publishDebugStatus("instance-error", "Could not create a valid WGPU web instance");
            throw new FdxException("Could not create a valid WGPU web instance");
        }
        // The context owns the instance and binds the canvas only after device selection.
        context = new WGPUContext(configuration, instance, nativeWindow, true);
        context.scratch.transfers = WGPUWebUploads.available();
        context.deferCallbackRetirement(work -> Window.setTimeout(work::run, 0));
        context.initializeAsync();
        context.resize(width, height);
    }

    boolean mayHaveBoundCanvas() {
        return context != null && context.nativeDevice() != null;
    }

    /**
     * Returns the begin frame.
     *
     * @return true if begin frame succeeds or is active; false otherwise
     */
    @Override
    public boolean beginFrame() {
        return context != null && (limiter == null || limiter.available()) && context.beginFrame();
    }

    /**
     * Returns whether ready is enabled or true.
     *
     * @return true if ready is enabled or true; false otherwise
     */
    @Override
    public boolean isReady() {
        return context != null && context.isReady();
    }

    /**
     * Ends frame.
     */
    @Override
    public void endFrame() {
        if (limiter != null) limiter.endFrame();
        else if (context != null) context.endFrame();
    }

    /**
     * Returns the device.
     *
     * @return the device
     */
    @Override
    public GraphicsDevice device() {
        return readyContext().device();
    }

    /**
     * Returns the surface format.
     *
     * @return the surface format
     */
    @Override
    public TextureFormat surfaceFormat() {
        return readyContext().surfaceFormat();
    }

    /**
     * Returns the current frame.
     *
     * @return the current frame
     */
    @Override
    public GraphicsFrame currentFrame() {
        return readyContext().currentFrame();
    }

    /**
     * Runs the clear step.
     *
     * @param red the red
     * @param green the green
     * @param blue the blue
     * @param alpha the alpha
     */
    @Override
    public void clear(float red, float green, float blue, float alpha) {
        readyContext().clear(red, green, blue, alpha);
    }

    /**
     * Returns the identifier of the provider backing this object.
     *
     * @return the provider ID
     */
    @Override
    public ProviderId providerId() {
        return WGPUProvider.ID;
    }

    /**
     * Returns the provider-specific representation requested by the caller.
     *
     * @param <T> the value type
     * @return the as
     */
    @Override
    @SuppressWarnings("unchecked")
    public <T> T as() {
        return (T) readyContext();
    }

    /**
     * Releases resources held by this instance.
     */
    @Override
    public void dispose() {
        if (disposed) return;
        disposed = true;
        var cleanup = new WGPUCleanup();
        if (limiter != null) {
            cleanup.run(limiter::dispose);
            limiter = null;
        }
        if (context != null) {
            cleanup.run(context::disposeAfterWebRequests);
            context = null;
        }
        cleanup.throwIfFailed();
    }

    /**
     * Returns whether this instance has already been disposed.
     *
     * @return true if disposed is enabled or true; false otherwise
     */
    @Override
    public boolean isDisposed() {
        return disposed;
    }

    private WGPUContext readyContext() {
        if (context == null || !context.isReady()) {
            throw new FdxException("WGPU web attachment is not ready");
        }
        return context;
    }

    private static void publishDebugStatus(String status, String error) {
        if (Boolean.getBoolean("libfdx.wgpu.debugInit")) {
            setDebugStatus(status, error);
            System.out.println("[libfdx-wgpu-web] " + status + (error != null ? ": " + error : ""));
        }
    }

    @JSBody(params = { "status", "error" }, script =
            "var doc = typeof document !== 'undefined' ? document : null;\n" +
            "if (!doc || !doc.documentElement) return;\n" +
            "doc.documentElement.setAttribute('data-libfdx-wgpu-init-status', status || '');\n" +
            "if (error) doc.documentElement.setAttribute('data-libfdx-wgpu-init-error', error);\n" +
            "else doc.documentElement.removeAttribute('data-libfdx-wgpu-init-error');")
    private static native void setDebugStatus(String status, String error);

    /**
     * Represents a load state.
     *
     * @author xpenatan
     */
    private static final class LoadState {
        boolean complete;
        Throwable error;
    }
}
