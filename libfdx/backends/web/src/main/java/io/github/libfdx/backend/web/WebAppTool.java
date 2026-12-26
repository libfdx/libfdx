package io.github.libfdx.backend.web;

import io.github.libfdx.backend.web.internal.ModelLodWorkerMain;
import io.github.libfdx.backend.web.internal.PreparationWorkerMain;
import io.github.libfdx.backend.web.project.TeaVMOptimization;
import io.github.libfdx.backend.web.project.WebBuilder;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/**
 * Command-line entry point for the web backend build and application packaging.
 *
 * @author xpenatan
 */
public final class WebAppTool {
    private WebAppTool() {
    }

    /**
     * Builds the backend's bundled workers or generates a web application shell.
     *
     * @param args the request-file path, or {@code --workers} and the backend resource directory
     * @throws IOException if the request or generated files cannot be read or written
     */
    public static void main(String[] args) throws IOException {
        if (args.length == 2 && "--workers".equals(args[0])) {
            Path resources = Path.of(args[1]);
            WebBuilder builder = WebBuilder.create().classpathFromCurrentJvm()
                    .optimization(TeaVMOptimization.NONE).asyncEnabled(false);
            builder.mainClass(PreparationWorkerMain.class.getName())
                    .buildWorker(resources.resolve(WebWorkerSource.RESOURCE));
            // Keep the optimizer out of games that do not use runtime LOD.
            builder.mainClass(ModelLodWorkerMain.class.getName())
                    .buildWorker(resources.resolve(WebModelLodSource.RESOURCE));
            return;
        }
        Properties request = loadRequest(args);
        if (!"true".equals(required(request, "wasm"))) {
            throw new IllegalArgumentException("Unsupported web target. Migrate the project to libfdx { web { ... } }.");
        }
        WebAppWriter.write(
                WebApp.builder()
                        .webappDirectory(path(request, "webappDirectory"))
                        .title(required(request, "title"))
                        .width(integer(request, "width"))
                        .height(integer(request, "height"))
                        .canvasId(required(request, "canvasId"))
                        .entryPointName(required(request, "entryPointName"))
                        .mainClassArgs(required(request, "mainClassArgs"))
                        .targetFileName(required(request, "targetFileName"))
                        .assets(paths(request, "assets"))
                        .runtimeClasspath(paths(request, "runtimeClasspath"))
                        .build());
    }

    private static Properties loadRequest(String[] args) throws IOException {
        if (args.length != 1) {
            throw new IllegalArgumentException("Expected one libFDX tool request-file path.");
        }
        Properties request = new Properties();
        try (Reader reader = Files.newBufferedReader(Path.of(args[0]), StandardCharsets.UTF_8)) {
            request.load(reader);
        }
        if (!"1".equals(request.getProperty("formatVersion"))) {
            throw new IllegalArgumentException("Unsupported libFDX tool request format: "
                    + request.getProperty("formatVersion"));
        }
        return request;
    }

    private static Path path(Properties request, String name) {
        return Path.of(required(request, name));
    }

    private static List<Path> paths(Properties request, String name) {
        int count = integer(request, name + ".count");
        ArrayList<Path> paths = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            paths.add(path(request, name + "." + index));
        }
        return List.copyOf(paths);
    }

    private static int integer(Properties request, String name) {
        return Integer.parseInt(required(request, name));
    }

    private static String required(Properties request, String name) {
        String value = request.getProperty(name);
        if (value == null) {
            throw new IllegalArgumentException("Missing libFDX tool request property: " + name);
        }
        return value;
    }
}
