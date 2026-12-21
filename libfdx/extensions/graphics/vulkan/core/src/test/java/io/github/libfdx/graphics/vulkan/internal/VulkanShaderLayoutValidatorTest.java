package io.github.libfdx.graphics.vulkan.internal;

import io.github.libfdx.core.FdxException;
import io.github.libfdx.graphics.shader.ShaderProfile;
import io.github.libfdx.graphics.shader.ShaderStage;
import io.github.libfdx.graphics.shader.reflection.ShaderAttribute;
import io.github.libfdx.graphics.shader.reflection.ShaderBinding;
import io.github.libfdx.graphics.shader.reflection.ShaderBindingType;
import io.github.libfdx.graphics.shader.reflection.ShaderEntryPoint;
import io.github.libfdx.graphics.shader.reflection.ShaderReflection;
import io.github.libfdx.graphics.shader.reflection.ShaderResourceAccess;
import io.github.libfdx.graphics.shader.reflection.ShaderResourceKind;
import io.github.libfdx.graphics.shader.reflection.ShaderResourceUse;
import io.github.libfdx.graphics.shader.reflection.ShaderStageVisibility;
import io.github.libfdx.graphics.shader.reflection.ShaderTextureDimension;
import io.github.libfdx.graphics.shader.reflection.ShaderTextureSampleType;
import io.github.libfdx.graphics.shader.target.ShaderCompilerId;
import io.github.libfdx.graphics.shader.target.ShaderTargetEnvironments;
import io.github.libfdx.graphics.shader.target.ShaderTargets;
import io.github.libfdx.graphics.shader.target.artifact.ShaderArtifactFormats;
import io.github.libfdx.graphics.shader.target.artifact.ShaderArtifactStage;
import io.github.libfdx.graphics.shader.target.artifact.ShaderStageArtifact;
import io.github.libfdx.graphics.shader.target.artifact.ShaderTargetArtifact;
import io.github.libfdx.graphics.shader.target.binding.ShaderBindingRemap;
import io.github.libfdx.graphics.shader.target.binding.ShaderBindingRemapKind;
import io.github.libfdx.graphics.shader.target.binding.ShaderEntryPointRemap;
import io.github.libfdx.graphics.shader.target.binding.ShaderTargetBinding;
import io.github.libfdx.graphics.shader.target.binding.ShaderTranslatedInterface;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

final class VulkanShaderLayoutValidatorTest {
    private static final ShaderReflection REFLECTION = ShaderReflection.of(
            new ShaderBinding[] {
                    ShaderBinding.of(0, 0, "firstTexture",
                            ShaderBindingType.TEXTURE),
                    ShaderBinding.of(0, 1, "firstSampler",
                            ShaderBindingType.SAMPLER),
                    ShaderBinding.of(0, 4, "secondTexture",
                            ShaderBindingType.TEXTURE),
                    ShaderBinding.of(0, 7, "secondSampler",
                            ShaderBindingType.SAMPLER),
                    ShaderBinding.of(1, 3, "uniforms",
                            ShaderBindingType.UNIFORM_BUFFER)
            }, new ShaderAttribute[0]);

    @Test
    void acceptsCompactCombinedSamplerBindings() {
        assertDoesNotThrow(() -> VulkanShaderLayoutValidator.requireArtifact(
                artifact(1, 0)));
    }

    @Test
    void vertexImageIsAtSlotZeroWhenTheFirstTextureIsUnused() {
        var reflection = ShaderReflection.builder(ShaderProfile.PORTABLE_WEBGPU)
                .entryPoints(ShaderEntryPoint.builder("vertexMain", ShaderStage.VERTEX)
                        .resources(ShaderResourceUse.of(0, 4, 0)).build(),
                        ShaderEntryPoint.builder("unused", ShaderStage.VERTEX)
                                .resources(ShaderResourceUse.of(0, 0, 0)).build())
                .bindings(vertexTexture(0), vertexTexture(4))
                .build();
        ShaderBindingRemap image = ShaderBindingRemap.ofEntryPoint(ShaderArtifactStage.VERTEX,
                "vertexMain", 0, 4, new ShaderTargetBinding[] {
                        ShaderTargetBinding.of("texture", 0, 0, "resource", "") },
                ShaderBindingRemapKind.DIRECT);
        ShaderTargetArtifact vertexOnly = artifact(reflection, new ShaderBindingRemap[] {image});
        assertDoesNotThrow(() -> VulkanShaderLayoutValidator.requireArtifact(vertexOnly));
    }

    private static ShaderBinding vertexTexture(int binding) {
        return ShaderBinding.builder(0, binding, "image" + binding, ShaderResourceKind.SAMPLED_TEXTURE)
                .visibility(ShaderStageVisibility.VERTEX)
                .access(ShaderResourceAccess.READ)
                .texture(ShaderTextureDimension.D2, ShaderTextureSampleType.UNKNOWN_FILTERABLE)
                .build();
    }

    @Test
    void acceptsSamplerlessImageAtTheSameCompactDescriptorSlot() {
        assertDoesNotThrow(() -> VulkanShaderLayoutValidator.requireArtifact(artifact(1, 0, ShaderBindingRemapKind.DIRECT)));
        assertThrows(FdxException.class, () -> VulkanShaderLayoutValidator.requireArtifact(artifact(4, 0, ShaderBindingRemapKind.DIRECT)));
    }

    @Test
    void rejectsSparseCombinedSamplerBindingsBeforePipelineCreation() {
        assertThrows(FdxException.class,
                () -> VulkanShaderLayoutValidator.requireArtifact(
                        artifact(4, 0)));
    }

    @Test
    void rejectsUniformBindingThatDoesNotMatchProviderLayout() {
        assertThrows(FdxException.class,
                () -> VulkanShaderLayoutValidator.requireArtifact(
                        artifact(1, 3)));
    }

    private static ShaderTargetArtifact artifact(int secondTextureTarget,
            int uniformTarget) {
        return artifact(secondTextureTarget, uniformTarget, ShaderBindingRemapKind.COMBINED_TEXTURE);
    }

    private static ShaderTargetArtifact artifact(int secondTextureTarget,
            int uniformTarget, ShaderBindingRemapKind textureKind) {
        ShaderBindingRemap[] remaps = {
                remap(0, 0, "texture", 0,
                        textureKind),
                remap(0, 1, "sampler", 0,
                        ShaderBindingRemapKind.COMBINED_SAMPLER),
                remap(0, 4, "texture", secondTextureTarget,
                        textureKind),
                remap(0, 7, "sampler", secondTextureTarget,
                        ShaderBindingRemapKind.COMBINED_SAMPLER),
                remap(1, 3, "buffer", uniformTarget,
                        ShaderBindingRemapKind.DIRECT)
        };
        return artifact(REFLECTION, remaps);
    }

    private static ShaderTargetArtifact artifact(ShaderReflection reflection, ShaderBindingRemap[] remaps) {
        ShaderTranslatedInterface translated = ShaderTranslatedInterface.of(
                reflection, reflection,
                new ShaderEntryPointRemap[] {
                        ShaderEntryPointRemap.of(ShaderArtifactStage.VERTEX, "vertexMain", "vertexMain") },
                remaps);
        return ShaderTargetArtifact.compiled(ShaderTargets.VULKAN_SPIRV,
                ShaderArtifactFormats.SPIRV_BINARY,
                ShaderTargetEnvironments.VULKAN_1_0_SPIRV_1_0,
                new ShaderStageArtifact[] {
                        ShaderStageArtifact.binary(ShaderArtifactStage.VERTEX,
                                "vertexMain",
                                ShaderArtifactFormats.SPIRV_BINARY,
                                new byte[] { 3, 2, 35, 7 })
                }, translated, ShaderCompilerId.of("test.vulkan"),
                "1", "");
    }

    private static ShaderBindingRemap remap(int group, int binding,
            String namespace, int targetBinding,
            ShaderBindingRemapKind kind) {
        return ShaderBindingRemap.of(group, binding, namespace,
                group, targetBinding, "", kind);
    }

}
