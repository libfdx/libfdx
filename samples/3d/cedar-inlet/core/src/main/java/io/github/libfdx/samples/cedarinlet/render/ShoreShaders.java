package io.github.libfdx.samples.cedarinlet.render;

import io.github.libfdx.graphics.g3d.PbrLighting;
import io.github.libfdx.graphics.g3d.DiffuseProbeGrid;
import io.github.libfdx.graphics.shader.ShaderModuleDescriptor;
import io.github.libfdx.graphics.shader.ShaderModuleDescriptors;
import io.github.libfdx.graphics.shader.reflection.ShaderReflection;
import io.github.libfdx.graphics.shader.runtime.ShaderCacheKey;
import io.github.libfdx.graphics.shader.runtime.ShaderCacheLayer;
import io.github.libfdx.graphics.shader.target.RuntimeShaderTargetCompiler;
import io.github.libfdx.graphics.shader.target.RuntimeWgslTargetVerifier;
import io.github.libfdx.graphics.shader.target.ShaderCompilerRegistry;
import io.github.libfdx.graphics.shader.target.ShaderTarget;
import io.github.libfdx.graphics.shader.target.ShaderVerificationRequirement;
import io.github.libfdx.runtime.core.shader.RuntimeShaderCompileResult;
import io.github.libfdx.runtime.core.shader.RuntimeShaderCompiler;
import io.github.libfdx.runtime.core.shader.internal.NativeRuntimeShaderResultEnvelope;
import io.github.libfdx.samples.cedarinlet.boating.LakeWaves;
import io.github.libfdx.samples.cedarinlet.world.FirCrown;
import io.github.libfdx.samples.cedarinlet.world.LakeFootprint;
import io.github.libfdx.samples.cedarinlet.world.LakeTerrain;
import io.github.libfdx.samples.cedarinlet.world.PebbleRidge;
import io.github.libfdx.samples.cedarinlet.world.VegetationWind;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.zip.GZIPInputStream;

/** Offline Tint stage outputs shared by the shoreline passes. Drivers still link their own pipelines. */
public final class ShoreShaders {
    public static final String ASSET = "shaders/shore-stages.bin";
    public static final int VERSION = 1;
    private final HashMap<String, RuntimeShaderCompileResult> stages = new HashMap<>();
    private final ShaderCompilerRegistry registry;
    private final ShaderReflection layout;
    private ShaderModuleDescriptor webGpuModule;

    public static String source(String clouds, String waves, String timber, String scenery, String relief, String warehouse) {
        return (PbrLighting.WGSL + DiffuseProbeGrid.WGSL + clouds + LakeWaves.shaderConstants() + waves + timber + FirCrown.shaderConstants()
                + VegetationWind.shaderSource() + LakeTerrain.ROOT_CHART + LakeFootprint.SHADER_GRID + PebbleRidge.SHADER_BOUNDS
                + WaterOptics.WGSL + scenery + relief + warehouse).replace("\r\n", "\n");
    }

    public static String fingerprint(String source) {
        return ShaderCacheKey.of(ShaderCacheLayer.TRANSLATION, RuntimeShaderTargetCompiler.VERSION, source).digest();
    }

    public static ShoreShaders read(byte[] bytes, String source, boolean webGpu) throws IOException {
        try (var input = new DataInputStream(new GZIPInputStream(new ByteArrayInputStream(bytes)))) {
            if (input.readInt() != VERSION || !input.readUTF().equals(fingerprint(source))) return null;
            return new ShoreShaders(input, webGpu);
        }
    }

    private ShoreShaders(DataInputStream input, boolean webGpu) throws IOException {
        int count = input.readUnsignedShort();
        for (int i = 0; i < count; i++) {
            String entry = input.readUTF();
            int size = input.readInt();
            if (size <= 0 || size > 8 * 1024 * 1024) throw new IOException("Invalid shoreline shader stage size");
            byte[] data = new byte[size];
            input.readFully(data);
            if (!webGpu || entry.isEmpty()) {
                var result = NativeRuntimeShaderResultEnvelope.decode(data);
                if (!result.success()) throw new IOException("Invalid shoreline shader stage " + entry);
                stages.put(entry, result);
            }
            if (webGpu && entry.isEmpty()) break;
        }
        var module = stages.get("");
        if (module == null) throw new IOException("Missing shoreline shader reflection");
        layout = ShaderReflection.fromRuntime(module.reflection());
        RuntimeShaderCompiler baked = request -> stages.get(request.entryPoint());
        registry = ShaderCompilerRegistry.builder().compiler(new RuntimeShaderTargetCompiler(baked))
                .verifier(new RuntimeWgslTargetVerifier(baked)).build();
    }

    public ShaderModuleDescriptor prepare(ShaderModuleDescriptor source, boolean webGpu) {
        var target = webGpu ? ShaderTarget.WGPU_WGSL : ShaderTarget.WEBGL_GLSL_ES;
        source.reflection(layout);
        if (webGpu && webGpuModule != null) return webGpuModule.copy().entryPoints(source.vertexEntryPoint(), source.fragmentEntryPoint());
        var compiled = ShaderModuleDescriptors.requireTarget(source, target.id(), target.format(), target.environment(),
                registry, webGpu ? ShaderVerificationRequirement.REQUIRED : ShaderVerificationRequirement.PROVIDER_PIPELINE,
                "Cedar Inlet");
        if (webGpu) webGpuModule = compiled;
        return compiled.entryPoints(source.vertexEntryPoint(), source.fragmentEntryPoint());
    }

}
