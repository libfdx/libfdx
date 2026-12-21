package io.github.libfdx.backend.desktop;

import io.github.libfdx.application.ApplicationConfig;
import io.github.libfdx.display.DisplayConfig;
import io.github.libfdx.graphics.attachment.GraphicsAttachmentProvider;

/**
 * Stores configuration values for a desktop application.
 *
 * @author xpenatan
 */
public final class DesktopApplicationConfig extends ApplicationConfig {
    private DisplayConfig displayConfig = new DisplayConfig();
    private GraphicsAttachmentProvider graphics;
    private boolean borderlessFullscreen;
    private io.github.libfdx.audio.AudioProvider audio;

    /** Returns explicit optional audio setup, or null to disable audio. */
    public io.github.libfdx.audio.AudioProvider audio() { return audio; }

    /** Configures backend-owned audio. Device setup failure aborts startup. */
    public DesktopApplicationConfig audio(io.github.libfdx.audio.AudioProvider audio) {
        this.audio = audio;
        audioProvider(audio != null ? audio.providerId() : null);
        return this;
    }

    /**
     * Returns the display config.
     *
     * @return the display config
     */
    public DisplayConfig displayConfig() {
        return displayConfig;
    }

    /**
     * Sets the display config and returns this desktop application config.
     *
     * @param displayConfig the display config
     * @return this desktop application config for chaining
     */
    public DesktopApplicationConfig displayConfig(DisplayConfig displayConfig) {
        this.displayConfig = displayConfig != null ? displayConfig : new DisplayConfig();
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
     * Sets the graphics and returns this desktop application config.
     *
     * @param graphics the graphics context
     * @return this desktop application config for chaining
     */
    public DesktopApplicationConfig graphics(GraphicsAttachmentProvider graphics) {
        this.graphics = graphics;
        graphicsProvider(graphics != null ? graphics.providerId() : null);
        return this;
    }

    /**
     * Sets the title and returns this desktop application config.
     *
     * @param title the title
     * @return this desktop application config for chaining
     */
    public DesktopApplicationConfig title(String title) {
        displayConfig.title(title);
        return this;
    }

    /**
     * Sets the size and returns this desktop application config.
     *
     * @param width the width in pixels
     * @param height the height in pixels
     * @return this desktop application config for chaining
     */
    public DesktopApplicationConfig size(int width, int height) {
        displayConfig.size(width, height);
        return this;
    }

    /** Whether the main window starts borderless at the primary monitor's current mode. */
    public boolean borderlessFullscreen() {
        return borderlessFullscreen;
    }

    /**
     * Opens the main window over the whole primary monitor without changing the video mode.
     * When enabled, the window starts undecorated and non-resizable, ignoring the configured
     * window size and maximized state. Visibility and secondary windows are unaffected.
     * Startup fails if the current mode is unavailable. Disabled by default.
     *
     * @return this configuration
     */
    public DesktopApplicationConfig borderlessFullscreen(boolean enabled) {
        borderlessFullscreen = enabled;
        return this;
    }

    /**
     * Sets the resizable and returns this desktop application config.
     *
     * @param resizable the resizable
     * @return this desktop application config for chaining
     */
    public DesktopApplicationConfig resizable(boolean resizable) {
        displayConfig.resizable(resizable);
        return this;
    }

    /**
     * Sets the visible and returns this desktop application config.
     *
     * @param visible the visible
     * @return this desktop application config for chaining
     */
    public DesktopApplicationConfig visible(boolean visible) {
        displayConfig.visible(visible);
        return this;
    }

    /**
     * Sets the maximized startup state and returns this desktop application config.
     *
     * @param maximized the maximized startup state
     * @return this desktop application config for chaining
     */
    public DesktopApplicationConfig maximized(boolean maximized) {
        displayConfig.maximized(maximized);
        return this;
    }

    /**
     * Sets the v sync and returns this desktop application config.
     *
     * @param vSync the v sync
     * @return this desktop application config for chaining
     */
    public DesktopApplicationConfig vSync(boolean vSync) {
        displayConfig.vSync(vSync);
        return this;
    }

    /**
     * Sets the foreground fps and returns this desktop application config.
     *
     * @param foregroundFps the foreground fps
     * @return this desktop application config for chaining
     */
    public DesktopApplicationConfig foregroundFps(int foregroundFps) {
        displayConfig.foregroundFps(foregroundFps);
        return this;
    }

    /**
     * Sets the framebuffer sample count and returns this desktop application config.
     *
     * @param samples the sample count, or zero to disable multisampling
     * @return this desktop application config for chaining
     */
    public DesktopApplicationConfig samples(int samples) {
        displayConfig.samples(samples);
        return this;
    }
}
