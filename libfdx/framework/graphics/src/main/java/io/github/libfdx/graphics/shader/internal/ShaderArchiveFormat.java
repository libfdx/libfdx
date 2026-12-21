package io.github.libfdx.graphics.shader.internal;

import io.github.libfdx.graphics.internal.PortableSha256;
import io.github.libfdx.graphics.shader.runtime.ShaderArtifactCache;
import io.github.libfdx.graphics.shader.runtime.cache.ShaderCacheKey;
import io.github.libfdx.graphics.shader.runtime.cache.ShaderCacheLayer;
import io.github.libfdx.graphics.shader.target.RuntimeShaderTargetCompiler;
import io.github.libfdx.graphics.shader.target.ShaderTarget;
import io.github.libfdx.graphics.shader.target.verification.RuntimeWgslTargetVerifier;
import io.github.libfdx.runtime.core.shader.RuntimeShaderCompileRequest;
import io.github.libfdx.runtime.core.shader.RuntimeShaderCompileStage;
import io.github.libfdx.runtime.core.shader.RuntimeShaderCompileTarget;
import io.github.libfdx.runtime.core.shader.RuntimeShaderReflection;

/** Wire format shared with the offline shader tool. One compressed block per target. */
public final class ShaderArchiveFormat {
    public static final int MAGIC = 0x46445853; // FDXS
    public static final int VERSION = 1;
    public static final int MAX_ENTRIES = 1024;
    public static final int MAX_ENTRY_BYTES = ShaderArtifactCache.MAX_PAYLOAD_BYTES;
    public static final int MAX_BLOCK_BYTES = 64 * 1024 * 1024;

    private ShaderArchiveFormat() {
    }

    public static String fingerprint(String source, String producer) {
        return ShaderCacheKey.of(ShaderCacheLayer.TRANSLATION, "FDXS-" + VERSION, producer,
                RuntimeShaderTargetCompiler.VERSION, RuntimeWgslTargetVerifier.VERSION,
                "FDXI-" + RuntimeShaderReflection.SCHEMA_VERSION, source).digest();
    }

    public static String checksum(String fingerprint, ShaderTarget target, byte[] data, int start, int length) {
        return new PortableSha256().updateSizedUtf8(fingerprint)
                .updateSizedUtf8(target.id().value()).updateSizedUtf8(target.environment().cacheKey())
                .update(data, start, length).digestHex();
    }

    public static boolean module(ShaderTarget target) {
        return target == ShaderTarget.WGPU_WGSL || target == ShaderTarget.WEBGPU_WGSL;
    }

    public static RuntimeShaderCompileRequest request(String source, ShaderTarget target,
            RuntimeShaderCompileStage stage, String name) {
        var options = target.environment().options();
        return RuntimeShaderCompileRequest.builder(source, RuntimeShaderCompileTarget.valueOf(target.name()))
                .glslProfile(options.value("glsl.version", "330"))
                .glslEsProfile(options.value("glsl-es.version", "300"))
                .stage(stage).entryPoint(name).build();
    }

}
