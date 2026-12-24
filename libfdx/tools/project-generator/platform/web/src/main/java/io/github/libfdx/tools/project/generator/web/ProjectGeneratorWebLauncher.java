package io.github.libfdx.tools.project.generator.web;

import io.github.libfdx.backend.web.WebApplicationBackend;
import io.github.libfdx.backend.web.WebApplicationConfig;
import io.github.libfdx.graphics.gl.web.WebGLProvider;
import io.github.libfdx.graphics.wgpu.WebWGPUProvider;
import io.github.libfdx.tools.project.generator.ProjectGenerator;
import io.github.libfdx.tools.project.generator.ProjectSample;
import io.github.libfdx.tools.project.generator.ui.ProjectGeneratorApplication;
import org.teavm.jso.JSBody;

/**
 * Launches the project generator in a browser.
 *
 * @author xpenatan
 */
public final class ProjectGeneratorWebLauncher {
    private static final String CANVAS_ID = "libfdx-canvas";

    private ProjectGeneratorWebLauncher() {
    }

    /**
     * @param args launch options supplied by TeaVM
     */
    public static void main(String[] args) {
        WebApplicationConfig config = new WebApplicationConfig()
                .title("libfdx Project Generator")
                .size(0, 0)
                .canvasId(CANVAS_ID)
                .deferAssets(new ProjectGenerator().samples().stream().map(ProjectSample::archivePath).toArray(String[]::new))
                .graphics(webGpuRequested(args) ? new WebWGPUProvider() : new WebGLProvider());

        new WebApplicationBackend().start(config, new ProjectGeneratorApplication(new WebProjectExportTarget()));
    }

    private static String graphics(String[] args) {
        String prefix = "--graphics=";
        if (args != null) {
            for (int i = 0; i < args.length; i++) {
                String arg = args[i];
                if (arg != null && arg.startsWith(prefix)) {
                    return arg.substring(prefix.length());
                }
            }
        }
        return query("graphics", "webgl");
    }

    private static boolean isWebGPU(String graphics) {
        return "webgpu".equalsIgnoreCase(graphics) || "wgpu".equalsIgnoreCase(graphics);
    }

    private static boolean webGpuRequested(String[] args) {
        return isWebGPU(graphics(args));
    }

    @JSBody(params = { "name", "fallback" }, script =
            "var params = new URLSearchParams(window.location.search || '');\n" +
                    "var value = params.get(name);\n" +
                    "return value || fallback;")
    private static native String query(String name, String fallback);

}
