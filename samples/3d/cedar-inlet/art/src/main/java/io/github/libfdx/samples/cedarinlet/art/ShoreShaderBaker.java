package io.github.libfdx.samples.cedarinlet.art;

import io.github.libfdx.Fdx;
import io.github.libfdx.application.ApplicationAdapter;
import io.github.libfdx.backend.desktop.DesktopApplicationBackend;
import io.github.libfdx.backend.desktop.DesktopApplicationConfig;
import io.github.libfdx.backend.desktop.DesktopOpenGLProvider;
import io.github.libfdx.runtime.core.RuntimeCore;
import io.github.libfdx.runtime.core.shader.*;
import io.github.libfdx.runtime.core.shader.internal.NativeRuntimeShaderResultEnvelope;
import io.github.libfdx.samples.cedarinlet.render.ShoreShaders;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;
import java.util.zip.GZIPOutputStream;

/** Builds the portable shoreline stages with the same Tint compiler used by the live renderer. */
public final class ShoreShaderBaker {
    private ShoreShaderBaker() {
    }

    public static void main(String[] args) {
        var config = new DesktopApplicationConfig().size(32, 32).visible(false).graphics(new DesktopOpenGLProvider());
        new DesktopApplicationBackend().start(config, new ApplicationAdapter() {
            @Override
            public void create(Fdx fdx) {
                try {
                    bake(Path.of(args[0]));
                } catch (IOException error) {
                    throw new UncheckedIOException(error);
                }
                fdx.app().requestExit();
            }

        });
    }

    private static void bake(Path assets) throws IOException {
        var shaders = assets.resolve("shaders");
        String source = ShoreShaders.source(Files.readString(shaders.resolve("cloud-volume.wgsl")),
                Files.readString(shaders.resolve("wind-waves.wgsl")), Files.readString(shaders.resolve("timber.wgsl")),
                Files.readString(shaders.resolve("shore.wgsl")), Files.readString(shaders.resolve("surface-relief.wgsl")),
                Files.readString(shaders.resolve("warehouse.wgsl")));
        var entries = Pattern.compile("@(vertex|fragment)\\s+fn\\s+(\\w+)").matcher(source).results().toList();
        var bytes = new ByteArrayOutputStream();
        try (var out = new DataOutputStream(new GZIPOutputStream(bytes))) {
            out.writeInt(ShoreShaders.VERSION);
            out.writeUTF(ShoreShaders.fingerprint(source));
            out.writeShort(entries.size() + 1);
            write(out, source, RuntimeShaderCompileTarget.WGPU_WGSL, RuntimeShaderCompileStage.MODULE, "");
            for (var entry : entries) {
                var stage = entry.group(1).equals("vertex") ? RuntimeShaderCompileStage.VERTEX : RuntimeShaderCompileStage.FRAGMENT;
                write(out, source, RuntimeShaderCompileTarget.WEBGL_GLSL_ES, stage, entry.group(2));
            }
        }
        Files.write(assets.resolve(ShoreShaders.ASSET), bytes.toByteArray());
        System.out.println("Baked " + entries.size() + " shoreline stages and shared reflection (" + bytes.size() + " bytes)");
    }

    private static void write(DataOutputStream out, String source, RuntimeShaderCompileTarget target,
            RuntimeShaderCompileStage stage, String entry) throws IOException {
        var request = RuntimeShaderCompileRequest.builder(source, target).stage(stage).entryPoint(entry)
                .glslProfile("330").glslEsProfile("300").build();
        var result = RuntimeCore.shaderCompiler().compile(request);
        if (!result.success()) throw new IOException("Cannot compile " + target + " " + entry + ": "
                + java.util.Arrays.stream(result.diagnostics()).map(diagnostic -> diagnostic.message())
                        .collect(java.util.stream.Collectors.joining("\n")));
        byte[] data = NativeRuntimeShaderResultEnvelope.encode(result);
        out.writeUTF(entry);
        out.writeInt(data.length);
        out.write(data);
    }

}
