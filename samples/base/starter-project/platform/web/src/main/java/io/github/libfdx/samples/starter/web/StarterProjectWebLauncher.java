package io.github.libfdx.samples.starter.web;

import io.github.libfdx.backend.web.WebApplicationBackend;
import io.github.libfdx.backend.web.WebApplicationConfig;
import io.github.libfdx.graphics.gl.web.WebGLProvider;
import io.github.libfdx.graphics.wgpu.WebWGPUProvider;
import io.github.libfdx.samples.starter.StarterProjectApplication;
import org.teavm.jso.JSBody;

/**
 * Launches the Starter Project in a browser.
 *
 * @author xpenatan
 */
public final class StarterProjectWebLauncher {
    private static final String CANVAS_ID = "libfdx-canvas";

    private StarterProjectWebLauncher() {
    }

    /**
     * @param args launch options supplied by TeaVM
     */
    public static void main(String[] args) {
        WebApplicationConfig config = new WebApplicationConfig()
                .title("libFDX Starter Project")
                .size(0, 0)
                .canvasId(CANVAS_ID)
                .graphics(webGpuRequested(args) ? new WebWGPUProvider() : new WebGLProvider());

        new WebApplicationBackend().start(config, new StarterProjectApplication());
    }

    private static boolean webGpuRequested(String[] args) {
        return isWebGpu(graphics(args));
    }

    private static String graphics(String[] args) {
        String prefix = "--graphics=";
        if (args != null) {
            for (String arg : args) {
                if (arg != null && arg.startsWith(prefix)) {
                    return arg.substring(prefix.length());
                }
            }
        }
        return query("graphics", "webgl");
    }

    private static boolean isWebGpu(String graphics) {
        return "webgpu".equalsIgnoreCase(graphics)
                || "wgpu".equalsIgnoreCase(graphics);
    }

    @JSBody(params = {"name", "fallback"}, script =
            "var params = new URLSearchParams(window.location.search || '');\n"
                    + "var value = params.get(name);\n"
                    + "return value || fallback;")
    private static native String query(String name, String fallback);

}
