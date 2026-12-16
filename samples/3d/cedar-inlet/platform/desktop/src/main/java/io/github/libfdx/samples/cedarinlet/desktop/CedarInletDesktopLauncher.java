package io.github.libfdx.samples.cedarinlet.desktop;

import io.github.libfdx.backend.desktop.DesktopApplicationBackend;
import io.github.libfdx.backend.desktop.DesktopApplicationConfig;
import io.github.libfdx.backend.desktop.DesktopAssetExecutor;
import io.github.libfdx.backend.desktop.DesktopOpenGLProvider;
import io.github.libfdx.backend.desktop.DesktopVulkanProvider;
import io.github.libfdx.graphics.wgpu.WGPUProvider;
import io.github.libfdx.samples.cedarinlet.CedarInletApplication;
import java.io.IOException;
import java.util.Properties;

public final class CedarInletDesktopLauncher {
    private CedarInletDesktopLauncher() {
    }

    public static void main(String[] args) throws IOException {
        var properties = new Properties();
        try (var file = CedarInletDesktopLauncher.class.getResourceAsStream("/libfdx-desktop-launch.properties")) {
            if (file != null) properties.load(file);
        }
        String provider = System.getProperty("libfdx.sample.graphics", properties.getProperty("graphics", "gl"));
        DesktopApplicationConfig config = new DesktopApplicationConfig()
                .title("Cedar Inlet · " + provider).size(1280, 800).vSync(false).foregroundFps(0)
                .graphics(switch (provider) {
                    case "gl" -> new DesktopOpenGLProvider();
                    case "vulkan" -> new DesktopVulkanProvider().vSync(false);
                    case "wgpu" -> new WGPUProvider().vSync(false);
                    default -> throw new IllegalArgumentException("Unknown desktop renderer " + provider);
                });
        boolean benchmark = Boolean.parseBoolean(System.getProperty(
                "libfdx.sample.benchmark", properties.getProperty("benchmark", "false")));
        if (benchmark) {
            boolean hidden = Boolean.parseBoolean(System.getProperty(
                    "libfdx.sample.hidden", properties.getProperty("hidden", "false")));
            config.borderlessFullscreen(true).visible(!hidden);
        }
        long frames = Long.getLong("libfdx.sample.exitAfterFrames", 0L);
        int workers = Math.clamp(Runtime.getRuntime().availableProcessors() - 1, 2, 4);
        var assets = new DesktopAssetExecutor(workers, 24);
        try {
            new DesktopApplicationBackend().start(config, new CedarInletApplication(frames, assets, benchmark));
        } finally {
            assets.dispose();
        }
    }

}
