package io.github.libfdx.samples.g2d.platformer.iosc;

import io.github.libfdx.backend.iosc.IosCApplicationBackend;
import io.github.libfdx.backend.iosc.IosCApplicationConfig;
import io.github.libfdx.backend.iosc.gles.IosCOpenGLESProvider;
import io.github.libfdx.samples.g2d.platformer.PlatformerApplication;

/**
 * Launches the platformer iOS C entry point.
 *
 * @author xpenatan
 */
public final class PlatformerIosCLauncher {
    private PlatformerIosCLauncher() {
    }

    /**
     * Runs the launcher entry point.
     *
     * @param args the args
     */
    public static void main(String[] args) {
        IosCApplicationConfig config = new IosCApplicationConfig()
                .title("libfdx Platformer - GLES iOS C")
                .size(960, 540)
                .graphics(new IosCOpenGLESProvider());

        new IosCApplicationBackend().start(config, new PlatformerApplication(exitAfterFrames(args)));
    }

    private static long exitAfterFrames(String[] args) {
        if (args != null) {
            for (String arg : args) {
                long parsed = parseLong(arg);
                if (parsed > 0L) {
                    return parsed;
                }
            }
        }
        String value = System.getProperty("libfdx.sample.exitAfterFrames");
        if (value == null || value.trim().isEmpty()) {
            return 0L;
        }
        return parseLong(value.trim());
    }

    private static long parseLong(String value) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException ignored) {
            return 0L;
        }
    }
}
