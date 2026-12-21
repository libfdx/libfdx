package io.github.libfdx.graphics.g3d.internal;

import io.github.libfdx.graphics.GraphicsDevice;
import io.github.libfdx.graphics.shader.ShaderProfile;

/** Shared shader selection for asset preparation, lighting and rendering. */
public final class ModelShaderSupport {
    private ModelShaderSupport() {
    }

    public static boolean usesGpuPbrShader(String providerId) {
        return "gl".equals(providerId) || "gles".equals(providerId) || "webgl".equals(providerId)
                || "wgpu".equals(providerId) || "vulkan".equals(providerId) || "metal".equals(providerId)
                || "d3d12".equals(providerId);
    }

    public static ShaderProfile profile(GraphicsDevice device) {
        return device.capabilities().supports(ShaderProfile.PORTABLE_WEBGPU) ? ShaderProfile.PORTABLE_WEBGPU
                : device.capabilities().supports(ShaderProfile.PORTABLE_WEBGL2) ? ShaderProfile.PORTABLE_WEBGL2 : ShaderProfile.NATIVE;
    }

}
