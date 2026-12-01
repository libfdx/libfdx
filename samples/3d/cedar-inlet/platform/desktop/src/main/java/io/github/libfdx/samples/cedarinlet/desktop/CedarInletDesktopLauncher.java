package io.github.libfdx.samples.cedarinlet.desktop;

import io.github.libfdx.backend.desktop.DesktopApplicationBackend;
import io.github.libfdx.backend.desktop.DesktopApplicationConfig;
import io.github.libfdx.backend.desktop.DesktopOpenGLProvider;
import io.github.libfdx.samples.cedarinlet.CedarInletApplication;

public final class CedarInletDesktopLauncher {
    private CedarInletDesktopLauncher() {
    }

    public static void main(String[] args) {
        DesktopApplicationConfig config = new DesktopApplicationConfig()
                .title("Cedar Inlet").size(1280, 800).vSync(true)
                .graphics(new DesktopOpenGLProvider());
        long frames = Long.getLong("libfdx.sample.exitAfterFrames", 0L);
        new DesktopApplicationBackend().start(config, new CedarInletApplication(frames));
    }

}
