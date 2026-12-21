package io.github.libfdx.graphics.shader.target;

import io.github.libfdx.core.FdxException;
import io.github.libfdx.graphics.shader.ShaderProfile;
import io.github.libfdx.graphics.shader.ShaderStage;
import io.github.libfdx.graphics.shader.reflection.*;
import io.github.libfdx.graphics.shader.target.artifact.ShaderArtifactFormats;
import io.github.libfdx.graphics.shader.target.artifact.ShaderArtifactStage;
import io.github.libfdx.graphics.shader.target.artifact.ShaderStageArtifact;
import io.github.libfdx.graphics.shader.target.binding.ShaderBindingRemap;
import io.github.libfdx.graphics.shader.target.binding.ShaderBindingRemapKind;
import io.github.libfdx.graphics.shader.target.binding.ShaderEntryPointRemap;
import io.github.libfdx.graphics.shader.target.binding.ShaderTargetBinding;
import io.github.libfdx.graphics.shader.target.binding.ShaderTranslatedInterface;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SpirvRenderBindingsTest {
    private static final ShaderArtifactStage VERTEX = ShaderArtifactStage.VERTEX;
    private static final ShaderArtifactStage FRAGMENT = ShaderArtifactStage.FRAGMENT;

    @Test
    void textureUsedOnlyByVertexStageMovesWithoutChangingAnotherGroupOrCachedInput() {
        var layout = layout();
        var stages = stages();
        var original = stages[0];
        var linked = SpirvRenderBindings.link(stages, layout);
        assertEquals(1, binding(stages[0], 8));
        assertEquals(0, binding(stages[0], 16));
        assertEquals(0, binding(stages[1], 8));
        assertEquals(0, binding(original, 8));
        assertEquals(0, layout.findBinding(VERTEX, "vert", 1, 4).targetBinding());
        assertEquals(1, linked.findBinding(VERTEX, "vert", 1, 4).targetBinding());
        assertEquals(1, linked.findBinding(VERTEX, "vert", 1, 5).targetBinding());
        assertEquals(0, linked.findBinding(FRAGMENT, "frag", 1, 0).targetBinding());
    }

    @Test
    void malformedInstructionCannotHangTheLinker() {
        var stages = stages();
        var bytes = stages[0].payload();
        ByteBuffer.wrap(bytes).putInt(20, 0);
        stages[0] = ShaderStageArtifact.binary(VERTEX, "vert", ShaderArtifactFormats.SPIRV_BINARY, bytes);
        assertThrows(FdxException.class, () -> SpirvRenderBindings.link(stages, layout()));
    }

    private static int binding(ShaderStageArtifact stage, int word) {
        return ByteBuffer.wrap(stage.payload()).order(ByteOrder.LITTLE_ENDIAN).getInt(word * 4);
    }

    private static ShaderStageArtifact[] stages() {
        // Two OpDecorate pairs, with the set specified after the binding.
        var data = ByteBuffer.allocate(21 * 4).order(ByteOrder.LITTLE_ENDIAN);
        data.asIntBuffer().put(new int[] {0x07230203, 0x10000, 0, 4, 0,
                0x40047, 1, 33, 0, 0x40047, 1, 34, 1,
                0x40047, 2, 33, 0, 0x40047, 2, 34, 0});
        return new ShaderStageArtifact[] {
                ShaderStageArtifact.binary(VERTEX, "vert", ShaderArtifactFormats.SPIRV_BINARY, data.array()),
                ShaderStageArtifact.binary(FRAGMENT, "frag", ShaderArtifactFormats.SPIRV_BINARY, data.array())
        };
    }

    private static ShaderTranslatedInterface layout() {
        // Binding 2 belongs to another fragment entry in the same WGSL file.
        // Its presence must not shift the pose texture from slot 1 to slot 2.
        var reflected = ShaderReflection.builder(ShaderProfile.PORTABLE_WEBGPU)
                .entryPoints(entry("vert", ShaderStage.VERTEX, 4), entry("frag", ShaderStage.FRAGMENT, 0),
                        entry("unused", ShaderStage.FRAGMENT, 2))
                .bindings(image(0), sampler(1), image(2), sampler(3), image(4), sampler(5))
                .build();
        return ShaderTranslatedInterface.of(reflected, reflected, new ShaderEntryPointRemap[] {
                        ShaderEntryPointRemap.of(VERTEX, "vert", "vert"),
                        ShaderEntryPointRemap.of(FRAGMENT, "frag", "frag")},
                new ShaderBindingRemap[] {remap(0), remap(1), remap(4), remap(5)});
    }

    private static ShaderEntryPoint entry(String name, ShaderStage stage, int binding) {
        return ShaderEntryPoint.builder(name, stage)
                .resources(ShaderResourceUse.of(1, binding, 0), ShaderResourceUse.of(1, binding + 1, 0)).build();
    }

    private static ShaderBinding image(int at) {
        return ShaderBinding.builder(1, at, "texture" + at, ShaderResourceKind.SAMPLED_TEXTURE)
                .visibility(at < 4 ? ShaderStageVisibility.FRAGMENT : ShaderStageVisibility.VERTEX)
                .access(ShaderResourceAccess.READ)
                .texture(ShaderTextureDimension.D2, ShaderTextureSampleType.UNKNOWN_FILTERABLE).build();
    }

    private static ShaderBinding sampler(int at) {
        return ShaderBinding.builder(1, at, "sampler" + at, ShaderResourceKind.SAMPLER)
                .visibility(at < 4 ? ShaderStageVisibility.FRAGMENT : ShaderStageVisibility.VERTEX)
                .access(ShaderResourceAccess.NONE).samplerKind(ShaderSamplerKind.UNKNOWN_FILTERING).build();
    }

    private static ShaderBindingRemap remap(int binding) {
        boolean texture = binding % 2 == 0;
        var target = ShaderTargetBinding.of(texture ? "texture" : "sampler", 1, 0, "resource", "");
        return ShaderBindingRemap.ofEntryPoint(binding < 4 ? FRAGMENT : VERTEX, binding < 4 ? "frag" : "vert",
                1, binding, new ShaderTargetBinding[] {target},
                texture ? ShaderBindingRemapKind.COMBINED_TEXTURE : ShaderBindingRemapKind.COMBINED_SAMPLER);
    }

}
