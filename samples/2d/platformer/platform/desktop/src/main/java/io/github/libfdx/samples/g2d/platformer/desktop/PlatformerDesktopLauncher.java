package io.github.libfdx.samples.g2d.platformer.desktop;

import io.github.libfdx.audio.openal.OpenALAudioProvider;
import io.github.libfdx.backend.desktop.DesktopApplicationBackend;
import io.github.libfdx.backend.desktop.DesktopApplicationConfig;
import io.github.libfdx.backend.desktop.DesktopAssetExecutor;
import io.github.libfdx.backend.desktop.gl.DesktopOpenGLProvider;
import io.github.libfdx.backend.desktop.vulkan.DesktopVulkanProvider;
import io.github.libfdx.graphics.attachment.GraphicsAttachmentProvider;
import io.github.libfdx.graphics.d3d12.D3D12Provider;
import io.github.libfdx.graphics.wgpu.WGPUProvider;
import io.github.libfdx.samples.g2d.platformer.PlatformerApplication;
import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/**
 * Launches the platformer desktop entry point.
 *
 * @author xpenatan
 */
public final class PlatformerDesktopLauncher {
    private static final String LAUNCH_PROPERTIES_PATH = "libfdx-desktop-launch.properties";
    private static final Properties LAUNCH_PROPERTIES = loadLaunchProperties();

    private PlatformerDesktopLauncher() {
    }

    /**
     * Runs the launcher entry point.
     *
     * @param args the args
     */
    public static void main(String[] args) {
        String graphics = graphicsName(args);
        boolean maximized = Boolean.parseBoolean(option(args, "--maximized=",
                System.getProperty("libfdx.sample.maximized", "true")));
        DesktopApplicationConfig config = new DesktopApplicationConfig()
                .title("libfdx Platformer - " + graphicsDisplayName(args, graphics))
                .size(960, 540)
                .maximized(maximized)
                .visible(Boolean.parseBoolean(System.getProperty("libfdx.sample.visible","true")))
                .vSync(true)
                .foregroundFps(60)
                .graphics(graphicsProvider(graphics));

        if (Boolean.parseBoolean(System.getProperty("libfdx.sample.audio","true"))) config.audio(new OpenALAudioProvider());
        new DesktopApplicationBackend().start(config, new PlatformerApplication(exitAfterFrames(args),new DesktopAssetExecutor(2,8)));
    }

    private static GraphicsAttachmentProvider graphicsProvider(String graphics) {
        if ("gl".equalsIgnoreCase(graphics) || "opengl".equalsIgnoreCase(graphics)) {
            return new DesktopOpenGLProvider();
        }
        if ("vulkan".equalsIgnoreCase(graphics) || "vk".equalsIgnoreCase(graphics)) {
            return new DesktopVulkanProvider();
        }
        if (isD3D12(graphics)) {
            return new D3D12Provider();
        }
        return new WGPUProvider();
    }

    private static String graphicsName(String[] args) {
        return option(args, "--graphics=",
                System.getProperty("libfdx.sample.graphics", launchProperty("graphics", "wgpu")));
    }

    private static String graphicsDisplayName(String[] args, String graphics) {
        String configured = option(args, "--graphics-label=",
                System.getProperty("libfdx.sample.graphicsLabel", launchProperty("graphicsLabel", null)));
        if (configured != null && configured.trim().length() > 0) {
            return configured.trim();
        }
        if ("gl".equalsIgnoreCase(graphics) || "opengl".equalsIgnoreCase(graphics)) {
            return "GL";
        }
        if ("vulkan".equalsIgnoreCase(graphics) || "vk".equalsIgnoreCase(graphics)) {
            return "Vulkan";
        }
        if (isD3D12(graphics)) {
            return "Direct3D 12";
        }
        return "WGPU";
    }

    private static boolean isD3D12(String graphics) {
        return "d3d12".equalsIgnoreCase(graphics)
                || "direct3d12".equalsIgnoreCase(graphics)
                || "directx12".equalsIgnoreCase(graphics)
                || "dx12".equalsIgnoreCase(graphics);
    }

    private static long exitAfterFrames(String[] args) {
        String value = option(args, "--exit-after-frames=", System.getProperty("libfdx.sample.exitAfterFrames"));
        if (value != null) {
            return Long.parseLong(value);
        }
        return 0L;
    }

    private static String option(String[] args, String prefix, String fallback) {
        if (args == null) {
            return fallback;
        }
        for (String arg : args) {
            if (arg != null && arg.startsWith(prefix)) {
                return arg.substring(prefix.length());
            }
        }
        return fallback;
    }

    private static String launchProperty(String name, String fallback) {
        String value = LAUNCH_PROPERTIES.getProperty(name);
        if (value != null && value.trim().length() > 0) {
            return value.trim();
        }
        return fallback;
    }

    private static Properties loadLaunchProperties() {
        Properties properties = new Properties();
        try (InputStream stream = PlatformerDesktopLauncher.class.getClassLoader()
                .getResourceAsStream(LAUNCH_PROPERTIES_PATH)) {
            if (stream != null) {
                properties.load(stream);
            }
        } catch (IOException ignored) {
            // Launch properties are optional outside release jars.
        }
        return properties;
    }
}
