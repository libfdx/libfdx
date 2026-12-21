package io.github.libfdx.graphics.pipeline;

import io.github.libfdx.core.FdxException;
import io.github.libfdx.core.ProviderId;
import io.github.libfdx.graphics.GraphicsCapabilities;
import io.github.libfdx.graphics.GraphicsLimits;
import io.github.libfdx.graphics.shader.ShaderLanguage;
import io.github.libfdx.graphics.shader.ShaderModule;
import io.github.libfdx.graphics.shader.ShaderProfile;
import io.github.libfdx.graphics.shader.ShaderStage;
import io.github.libfdx.graphics.shader.reflection.ShaderAttribute;
import io.github.libfdx.graphics.shader.reflection.ShaderBinding;
import io.github.libfdx.graphics.shader.reflection.ShaderBindingType;
import io.github.libfdx.graphics.shader.reflection.ShaderEntryPoint;
import io.github.libfdx.graphics.shader.reflection.ShaderReflection;
import io.github.libfdx.graphics.shader.reflection.ShaderReflectionDecoderTest;
import io.github.libfdx.graphics.shader.reflection.ShaderScalarType;
import io.github.libfdx.graphics.shader.reflection.ShaderStageVariable;
import io.github.libfdx.graphics.shader.reflection.ShaderValueType;
import io.github.libfdx.graphics.texture.TextureFormat;
import io.github.libfdx.graphics.vertex.VertexAttribute;
import io.github.libfdx.graphics.vertex.VertexFormat;
import io.github.libfdx.graphics.vertex.VertexLayout;
import io.github.libfdx.math.ClipDepthRange;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class RenderPipelineDescriptorTest {
    @Test
    void inheritsModuleReflectionAndDerivesSampledTextureCount() {
        ShaderReflection reflection = ShaderReflection.fromRuntime(ShaderReflectionDecoderTest.runtimeFixture());
        RenderPipelineDescriptor descriptor = RenderPipelineDescriptor.shader(
                        new FakeShaderModule(reflection), TextureFormat.RGBA8_UNORM)
                .vertexEntryPoint("vs_main")
                .fragmentEntryPoint("fs_main");

        assertFalse(descriptor.hasExplicitShaderReflection());
        assertFalse(descriptor.hasExplicitSampledTextureCount());
        assertSame(reflection, descriptor.shaderReflection());
        assertEquals(1, descriptor.sampledTextureCount());
    }

    @Test
    void completeOverrideMustPhysicallyMatchModuleAndExplicitCountMustMatch() {
        ShaderReflection reflection = ShaderReflection.fromRuntime(ShaderReflectionDecoderTest.runtimeFixture());
        ShaderReflection stale = ShaderReflection.complete(ShaderProfile.PORTABLE_WEBGPU,
                new ShaderEntryPoint[] {
                        ShaderEntryPoint.builder("vs_main", ShaderStage.VERTEX).build(),
                        ShaderEntryPoint.builder("fs_main", ShaderStage.FRAGMENT).build()
                }, new ShaderBinding[0], new String[0]);
        RenderPipelineDescriptor descriptor = RenderPipelineDescriptor.shader(
                        new FakeShaderModule(reflection), TextureFormat.RGBA8_UNORM)
                .vertexEntryPoint("vs_main")
                .fragmentEntryPoint("fs_main")
                .shaderReflection(stale);

        assertTrue(descriptor.hasExplicitShaderReflection());
        assertThrows(FdxException.class, descriptor::shaderReflection);

        RenderPipelineDescriptor wrongCount = RenderPipelineDescriptor.shader(
                        new FakeShaderModule(reflection), TextureFormat.RGBA8_UNORM)
                .vertexEntryPoint("vs_main")
                .fragmentEntryPoint("fs_main")
                .sampledTextureCount(2);
        assertThrows(FdxException.class, wrongCount::sampledTextureCount);
    }

    @Test
    void incompleteOverrideIsValidatedAsSubsetAndExplicitEmptyRemainsEmpty() {
        ShaderReflection reflection = ShaderReflection.fromRuntime(ShaderReflectionDecoderTest.runtimeFixture());
        ShaderReflection coarse = ShaderReflection.of(new ShaderBinding[] {
                ShaderBinding.of(1, 0, "color_texture", ShaderBindingType.TEXTURE)
        }, new ShaderAttribute[0]);
        RenderPipelineDescriptor subset = RenderPipelineDescriptor.shader(
                        new FakeShaderModule(reflection), TextureFormat.RGBA8_UNORM)
                .vertexEntryPoint("vs_main")
                .fragmentEntryPoint("fs_main")
                .shaderReflection(coarse);
        assertSame(reflection, subset.shaderReflection());

        RenderPipelineDescriptor explicitlyEmpty = RenderPipelineDescriptor.shader(
                        new FakeShaderModule(reflection), TextureFormat.RGBA8_UNORM)
                .vertexEntryPoint("vs_main")
                .fragmentEntryPoint("fs_main")
                .shaderReflection(null);
        assertSame(ShaderReflection.empty(), explicitlyEmpty.shaderReflection());
        assertEquals(0, explicitlyEmpty.sampledTextureCount());
    }

    @Test
    void rejectsNonPortableStrideOffsetsAndDuplicateLocations() {
        var position = VertexAttribute.of(0, VertexFormat.FLOAT32X3, 0);
        assertThrows(FdxException.class, () -> VertexLayout.of(14, position));
        assertThrows(FdxException.class, () -> VertexLayout.of(8, position));
        assertThrows(FdxException.class, () -> VertexLayout.of(16,
                VertexAttribute.of(1, VertexFormat.UNORM8X4, 1)));
        assertThrows(FdxException.class, () -> VertexLayout.of(16,
                VertexAttribute.of(1, VertexFormat.FLOAT32X4, Integer.MAX_VALUE - 3)));
        assertThrows(FdxException.class, () -> VertexLayout.of(16, position, position));
        var caps = GraphicsCapabilities.conservativeRender();
        var state = RenderPipelineDescriptor.shader(new FakeShaderModule(ShaderReflection.empty()), TextureFormat.RGBA8_UNORM);
        state.vertexLayouts(VertexLayout.of(12, position), VertexLayout.instance(12, position));
        assertThrows(FdxException.class, () -> state.validate(caps));
        state.vertexLayout(VertexLayout.of(4, VertexAttribute.of(caps.limits().maxVertexAttributes(), VertexFormat.FLOAT32, 0)));
        assertThrows(FdxException.class, () -> state.validate(caps));
    }

    @Test
    void creatingAPortablePipelineEnforcesWebLimitsOnMoreCapableDevices() {
        var device = GraphicsCapabilities.builder().profile(ShaderProfile.PORTABLE_WEBGPU)
                .profile(ShaderProfile.NATIVE).clipDepthRange(ClipDepthRange.ZERO_TO_ONE)
                .colorFormats(TextureFormat.RGBA8_UNORM).sampleCounts(1)
                .limits(GraphicsLimits.builder().maxVertexBufferStride(2048)
                        .maxVertexBuffers(8).maxVertexAttributes(32).build()).build();
        var position = VertexAttribute.of(0, VertexFormat.FLOAT32X3, 0);
        var pipeline = RenderPipelineDescriptor.shader(new FakeShaderModule(ShaderReflection.empty()),
                TextureFormat.RGBA8_UNORM).label("terrain").vertexLayout(VertexLayout.of(252, position));
        pipeline.validate(device);
        pipeline.vertexLayout(VertexLayout.of(256, position));
        var stride = assertThrows(FdxException.class, () -> pipeline.validate(device));
        assertTrue(stride.getMessage().contains("'terrain' vertex buffer slot 0 has stride 256 bytes, portable limit 255"));
        var streams = new VertexLayout[5];
        for (int i = 0; i < streams.length; i++) {
            streams[i] = VertexLayout.of(4, VertexAttribute.of(i, VertexFormat.FLOAT32, 0));
        }
        pipeline.vertexLayouts(streams);
        assertThrows(FdxException.class, () -> pipeline.validate(device));
        pipeline.vertexLayout(VertexLayout.of(4, VertexAttribute.of(16, VertexFormat.FLOAT32, 0)));
        assertThrows(FdxException.class, () -> pipeline.validate(device));

        var nativeShader = new FakeShaderModule(ShaderReflection.builder(ShaderProfile.NATIVE).complete(false).build());
        var nativePipeline = RenderPipelineDescriptor.shader(nativeShader, TextureFormat.RGBA8_UNORM)
                .vertexLayout(VertexLayout.of(256, position));
        nativePipeline.validate(device);
        assertThrows(FdxException.class, () -> nativePipeline.validate(GraphicsCapabilities.conservativeRender()));
    }

    @Test
    void canCheckPortabilityBeforeCreatingADevice() {
        var position = VertexAttribute.of(0, VertexFormat.FLOAT32X3, 0);
        var state = new RenderPipelineDescriptor().label("terrain").vertexLayout(VertexLayout.of(252, position));
        var portable = GraphicsLimits.conservativeRender();
        state.validateVertexInputs(portable);
        state.vertexLayout(VertexLayout.of(256, position));
        state.validateVertexInputs(GraphicsLimits.builder().maxVertexBufferStride(2048).build());
        var failure = assertThrows(FdxException.class, () -> state.validateVertexInputs(portable));
        assertTrue(failure.getMessage().contains("'terrain' vertex buffer slot 0 has stride 256 bytes, limit 255"));
        assertThrows(FdxException.class, () -> GraphicsLimits.builder().maxVertexBufferStride(0).build());
        var caps = GraphicsCapabilities.conservativeRender();
        var pipeline = RenderPipelineDescriptor.shader(new FakeShaderModule(ShaderReflection.empty()), TextureFormat.RGBA8_UNORM);
        pipeline.vertexLayouts(VertexLayout.of(12, position),
                VertexLayout.instance(4, VertexAttribute.of(1, VertexFormat.FLOAT32, 0)));
        pipeline.validateVertexInputs(portable);
        var unsupported = assertThrows(FdxException.class, () -> pipeline.validate(caps));
        assertTrue(unsupported.getMessage().contains("INSTANCED_DRAW"), unsupported::getMessage);
    }

    @Test
    void checksTheSelectedVertexEntryEvenWhenTheCountOfAttributesMatches() {
        var caps = GraphicsCapabilities.conservativeRender();
        var color = VertexLayout.of(4, VertexAttribute.of(2, VertexFormat.UNORM8X4, 0));
        var wrong = VertexLayout.of(4, VertexAttribute.of(1, VertexFormat.UNORM8X4, 0));
        var state = reflectedInput(ShaderScalarType.F32).vertexLayout(wrong);
        var missing = assertThrows(FdxException.class, () -> state.validate(caps));
        assertTrue(missing.getMessage().contains("location 2"), missing::getMessage);
        state.vertexLayouts(wrong, color).validate(caps);
        assertThrows(FdxException.class, () -> reflectedInput(ShaderScalarType.U32).vertexLayout(color).validate(caps));
    }

    private static RenderPipelineDescriptor reflectedInput(ShaderScalarType type) {
        var color = ShaderStageVariable.of("color", "color", 2, -1, -1, ShaderValueType.vector(type, 4), null, null);
        var vertex = ShaderEntryPoint.builder("paint", ShaderStage.VERTEX).inputs(color).build();
        var fragment = ShaderEntryPoint.builder("fragmentMain", ShaderStage.FRAGMENT).build();
        var reflection = ShaderReflection.complete(ShaderProfile.PORTABLE_WEBGL2,
                new ShaderEntryPoint[]{vertex, fragment}, new ShaderBinding[0], new String[0]);
        return RenderPipelineDescriptor.shader(new FakeShaderModule(reflection), TextureFormat.RGBA8_UNORM)
                .vertexEntryPoint("paint");
    }

    private static final class FakeShaderModule implements ShaderModule {
        private final ShaderReflection reflection;
        private boolean disposed;

        private FakeShaderModule(ShaderReflection reflection) {
            this.reflection = reflection;
        }

        @Override
        public ShaderLanguage language() {
            return ShaderLanguage.WGSL;
        }

        @Override
        public ShaderReflection reflection() {
            return reflection;
        }

        @Override
        public ProviderId providerId() {
            return ProviderId.of("test");
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> T as() {
            return (T) this;
        }

        @Override
        public void dispose() {
            disposed = true;
        }

        @Override
        public boolean isDisposed() {
            return disposed;
        }
    }
}
