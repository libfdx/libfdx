package io.github.libfdx.samples.cedarinlet.art;

import io.github.libfdx.Fdx;
import io.github.libfdx.application.ApplicationAdapter;
import io.github.libfdx.backend.desktop.DesktopApplicationBackend;
import io.github.libfdx.backend.desktop.DesktopApplicationConfig;
import io.github.libfdx.backend.desktop.DesktopOpenGLProvider;
import io.github.libfdx.runtime.core.RuntimeCore;
import io.github.libfdx.graphics.shader.target.ShaderTarget;
import io.github.libfdx.samples.cedarinlet.render.ShoreShaders;
import io.github.libfdx.tools.shader.ShaderBundleWriter;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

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
        var writer = new ShaderBundleWriter(RuntimeCore.shaderCompiler());
        byte[] data = writer.write(source, ShaderTarget.WEBGL_GLSL_ES);
        Files.write(assets.resolve(ShoreShaders.ASSET), data);
        System.out.println("Packed shoreline stages and shared reflection (" + data.length + " bytes)");
    }

}
