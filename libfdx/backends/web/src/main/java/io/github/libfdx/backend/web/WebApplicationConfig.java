package io.github.libfdx.backend.web;

import io.github.libfdx.application.ApplicationConfig;
import io.github.libfdx.application.ApplicationListener;
import io.github.libfdx.display.DisplayConfig;
import io.github.libfdx.graphics.attachment.GraphicsAttachmentProvider;

/**
 * Stores configuration values for a web application.
 *
 * @author xpenatan
 */
public final class WebApplicationConfig extends ApplicationConfig {
    private DisplayConfig displayConfig = new DisplayConfig().size(640, 480);
    private GraphicsAttachmentProvider graphics;
    private io.github.libfdx.audio.AudioProvider audio;

    /** Optional audio setup; null disables audio. */
    public io.github.libfdx.audio.AudioProvider audio() { return audio; }
    /** Configures backend-owned audio. Applications explicitly request gesture activation. */
    public WebApplicationConfig audio(io.github.libfdx.audio.AudioProvider audio) {
        this.audio = audio;
        audioProvider(audio != null ? audio.providerId() : null);
        return this;
    }
    private WebPreloadApplicationListener preloadApplicationListener;
    private ApplicationListener applicationPreloadListener;
    private String canvasId = "libfdx-canvas";
    private float maxPixelRatio = Float.MAX_VALUE;
    private boolean fitVisualViewport;
    private boolean fullscreenOnFirstInteraction;
    private String[] deferredAssets = new String[0];
    private PipelineFailureAction pipelineFailureAction;

    /** Optional browser recovery control shown on a fatal pipeline error. */
    public record PipelineFailureAction(String label, Runnable action) {
        public PipelineFailureAction {
            if (label == null || label.isBlank() || action == null)
                throw new IllegalArgumentException("Pipeline recovery requires a label and action");
        }

    }

    /**
     * Offers an explicit restart action for a failed shader pipeline on the requested provider.
     * The browser invokes it only on user input after backend disposal. Use page-owned state
     * such as a navigation URL. A provider already selected via startup fallback omits this action.
     */
    public WebApplicationConfig pipelineFailureAction(String label, Runnable action) {
        pipelineFailureAction = new PipelineFailureAction(label, action);
        return this;
    }

    /** Returns the configured action, or null when no restart control was requested. */
    public PipelineFailureAction pipelineFailureAction() {
        return pipelineFailureAction;
    }

    /**
     * Excludes exact asset paths, or directory prefixes ending in '/', from startup
     * downloads. They stay packaged and listed in the manifest. Load them explicitly
     * through asynchronous file/asset APIs; synchronous font/skin helpers require
     * already-preloaded inputs. Replaces the previous selection and copies the array.
     */
    public WebApplicationConfig deferAssets(String... paths) {
        if (paths == null) { throw new IllegalArgumentException("Deferred asset paths cannot be null"); }
        String[] normalized = paths.clone();
        for (int i = 0; i < normalized.length; i++) {
            String path = normalized[i];
            if (path == null) { throw new IllegalArgumentException("Deferred asset path cannot be null"); }
            path = path.replace('\\', '/').trim();
            while (path.startsWith("./")) { path = path.substring(2); }
            if (path.startsWith("assets/")) { path = path.substring(7); }
            if (path.isEmpty() || path.startsWith("/") || path.contains("..") || path.contains(":")) {
                throw new IllegalArgumentException("Deferred assets require relative paths: " + path);
            }
            normalized[i] = path;
        }
        deferredAssets = normalized; return this;
    }
    /** Returns a copy of the startup exclusion selection. */
    public String[] deferredAssets() { return deferredAssets.clone(); }

    /**
     * Returns the display config.
     *
     * @return the display config
     */
    public DisplayConfig displayConfig() {
        return displayConfig;
    }

    /**
     * Sets the display config and returns this web application config.
     *
     * @param displayConfig the display config
     * @return this web application config for chaining
     */
    public WebApplicationConfig displayConfig(DisplayConfig displayConfig) {
        this.displayConfig = displayConfig != null ? displayConfig : new DisplayConfig().size(640, 480);
        return this;
    }

    /**
     * Returns the graphics.
     *
     * @return the graphics
     */
    public GraphicsAttachmentProvider graphics() {
        return graphics;
    }

    /**
     * Sets the graphics and returns this web application config.
     *
     * @param graphics the graphics context
     * @return this web application config for chaining
     */
    public WebApplicationConfig graphics(GraphicsAttachmentProvider graphics) {
        this.graphics = graphics;
        graphicsProvider(graphics != null ? graphics.providerId() : null);
        return this;
    }

    /**
     * Returns the web preload application listener.
     *
     * @return the preload application listener, or null for the default listener
     */
    public WebPreloadApplicationListener preloadApplicationListener() {
        return preloadApplicationListener;
    }

    /**
     * Sets the web preload application listener and returns this web application config.
     *
     * @param preloadApplicationListener the preload application listener, or null for the default listener
     * @return this web application config for chaining
     */
    public WebApplicationConfig preloadApplicationListener(WebPreloadApplicationListener preloadApplicationListener) {
        this.preloadApplicationListener = preloadApplicationListener;
        this.applicationPreloadListener = null;
        return this;
    }

    /**
     * Sets a standard application listener that owns rendering during web preloading.
     *
     * <p>The listener receives the same typed {@code Fdx} root, display, graphics, and input services as the main
     * application. Its first rendered frame is submitted before application asset preloading begins. Use
     * {@link WebAssetPreloader} to query progress, or use the context-aware
     * {@link #preloadApplicationListener(WebPreloadApplicationListener)} setter when direct access to a prepared
     * UI Kit root is preferred.
     * During startup the backend calls {@code create}, {@code resize}, {@code render}, {@code onFrameEnd}, and
     * {@code dispose}; it does not call {@code pause} or {@code resume}.</p>
     *
     * @param preloadApplicationListener the preload application listener, or null for the default listener
     * @return this web application config for chaining
     */
    public WebApplicationConfig preloadApplication(ApplicationListener preloadApplicationListener) {
        this.applicationPreloadListener = preloadApplicationListener;
        this.preloadApplicationListener = null;
        return this;
    }

    /**
     * Returns the standard application listener configured for web preloading.
     *
     * @return the standard preload application listener, or null when using the context-aware/default listener
     */
    public ApplicationListener applicationPreloadListener() {
        return applicationPreloadListener;
    }

    /**
     * Returns whether this instance can vas ID.
     *
     * @return the canvas ID
     */
    public String canvasId() {
        return canvasId;
    }

    /** Upper bound on framebuffer pixels per CSS pixel. Uncapped by default. */
    public float maxPixelRatio() {
        return maxPixelRatio;
    }

    /** Whether the application occupies the visible portion of the page, including under zoom. */
    public boolean fitVisualViewport() {
        return fitVisualViewport;
    }

    /**
     * Opts a full-page game into following the browser's visual viewport as it
     * moves or resizes. Overrides fixed sizing and positioning. Leave disabled
     * for embedded canvases. This setting does not change canvas touch gestures.
     */
    public WebApplicationConfig fitVisualViewport(boolean enabled) {
        fitVisualViewport = enabled;
        return this;
    }

    /** Whether the first canvas tap or mouse press requests fullscreen. Off by default. */
    public boolean fullscreenOnFirstInteraction() {
        return fullscreenOnFirstInteraction;
    }

    /**
     * Requests fullscreen for the document on the first canvas tap or primary mouse press.
     * Browsers require user activation and may decline. The game continues in the existing
     * viewport on refusal. Exiting fullscreen does not trigger another automatic request.
     * Use a window-sized canvas or {@link #fitVisualViewport(boolean)} to fill the available area.
     */
    public WebApplicationConfig fullscreenOnFirstInteraction(boolean enabled) {
        fullscreenOnFirstInteraction = enabled;
        return this;
    }

    /**
     * Limits backing storage for high-density displays. The logical display and
     * input remain in CSS pixels. UI scaling follows the effective ratio.
     * @param ratio finite upper bound of at least one
     * @return this configuration
     */
    public WebApplicationConfig maxPixelRatio(float ratio) {
        if (!Float.isFinite(ratio) || ratio < 1) throw new IllegalArgumentException("Expected a pixel ratio of at least one");
        maxPixelRatio = ratio;
        return this;
    }

    /**
     * Returns whether this instance can vas ID.
     *
     * @param canvasId the canvas ID
     * @return this web application config for chaining
     */
    public WebApplicationConfig canvasId(String canvasId) {
        this.canvasId = canvasId != null && canvasId.trim().length() > 0 ? canvasId : "libfdx-canvas";
        return this;
    }

    /**
     * Sets the title and returns this web application config.
     *
     * @param title the title
     * @return this web application config for chaining
     */
    public WebApplicationConfig title(String title) {
        displayConfig.title(title);
        return this;
    }

    /**
     * Sets the size and returns this web application config.
     *
     * @param width the width in pixels
     * @param height the height in pixels
     * @return this web application config for chaining
     */
    public WebApplicationConfig size(int width, int height) {
        displayConfig.size(width, height);
        return this;
    }

    /**
     * Sets the v sync and returns this web application config.
     *
     * @param vSync the v sync
     * @return this web application config for chaining
     */
    public WebApplicationConfig vSync(boolean vSync) {
        displayConfig.vSync(vSync);
        return this;
    }

    /**
     * Sets the foreground fps and returns this web application config.
     *
     * @param foregroundFps the foreground fps
     * @return this web application config for chaining
     */
    public WebApplicationConfig foregroundFps(int foregroundFps) {
        displayConfig.foregroundFps(foregroundFps);
        return this;
    }
}
