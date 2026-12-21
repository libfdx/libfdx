package io.github.libfdx.backend.iosc;

import io.github.libfdx.backend.iosc.project.IosCProject;
import io.github.libfdx.backend.iosc.project.IosCProjectWriter;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/**
 * Command-line entry point used by build integrations to generate an iOS C project.
 *
 * @author xpenatan
 */
public final class IosCProjectTool {
    private IosCProjectTool() {
    }

    /**
     * Generates the iOS C project described by the versioned request file.
     *
     * @param args the request-file path
     * @throws IOException if the request or generated files cannot be read or written
     */
    public static void main(String[] args) throws IOException {
        Properties request = loadRequest(args);
        IosCProjectWriter.write(
                IosCProject.builder()
                        .buildRoot(path(request, "buildRoot"))
                        .generatedSourcesDirectory(path(request, "generatedSourcesDirectory"))
                        .releaseDirectory(path(request, "releaseDirectory"))
                        .xcodeProjectDirectory(path(request, "xcodeProjectDirectory"))
                        .projectName(required(request, "projectName"))
                        .bundleIdentifier(required(request, "bundleIdentifier"))
                        .graphicsApi(IosCGraphicsApi.fromId(required(request, "graphicsApi")))
                        .nativeResourceClasspath(paths(request, "nativeResourceClasspath"))
                        .assets(paths(request, "assets"))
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
        int count = Integer.parseInt(required(request, name + ".count"));
        ArrayList<Path> paths = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            paths.add(path(request, name + "." + index));
        }
        return List.copyOf(paths);
    }

    private static String required(Properties request, String name) {
        String value = request.getProperty(name);
        if (value == null) {
            throw new IllegalArgumentException("Missing libFDX tool request property: " + name);
        }
        return value;
    }
}
