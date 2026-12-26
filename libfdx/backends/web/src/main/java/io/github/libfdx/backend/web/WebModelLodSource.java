package io.github.libfdx.backend.web;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

/** Compiler-only resource reader replaced with a string constant by the web plugin. */
final class WebModelLodSource {
    static final String RESOURCE = "io/github/libfdx/backend/web/internal/lod-worker.js";

    private WebModelLodSource() { }

    static String source() {
        try (var stream = WebModelLodSource.class.getClassLoader().getResourceAsStream(RESOURCE)) {
            if (stream == null) throw new IllegalStateException("Missing compiled LOD worker: " + RESOURCE);
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

}
