package io.github.libfdx.graphics.texture;

import io.github.libfdx.core.FdxException;
import io.github.libfdx.core.ProviderId;
import io.github.libfdx.graphics.GraphicsCapabilities;
import io.github.libfdx.graphics.GraphicsDevice;
import io.github.libfdx.graphics.GraphicsFeature;
import io.github.libfdx.graphics.GraphicsFrame;
import io.github.libfdx.graphics.GraphicsLimits;
import io.github.libfdx.graphics.pass.CommandEncoder;
import io.github.libfdx.graphics.pass.RenderPass;
import io.github.libfdx.graphics.pipeline.RenderPassCompatibility;
import io.github.libfdx.graphics.pipeline.RenderPipeline;
import io.github.libfdx.graphics.pipeline.RenderTargetLayout;
import io.github.libfdx.graphics.shader.ShaderModule;
import io.github.libfdx.graphics.shader.ShaderProfile;
import io.github.libfdx.graphics.shader.reflection.*;
import io.github.libfdx.graphics.shader.runtime.ShaderParameterBlock;
import io.github.libfdx.math.ClipDepthRange;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class TextureMipGeneratorTest {
    @Test
    void keepsInputsUnmodifiedAndRetiresOnlyTheStagingTextures() {
        for (TextureOrigin origin : TextureOrigin.values()) {
            var test = new Recorder(origin);
            var generator = new TextureMipGenerator(test.device);
            var input = TextureDescriptor.rgba8("art", 19, 11).mipLevelCount(5)
                    .wrap(TextureWrap.REPEAT, TextureWrap.CLAMP_TO_EDGE)
                    .filters(TextureFilter.LINEAR, TextureFilter.LINEAR, TextureMipmapFilter.LINEAR)
                    .maxAnisotropy(4);
            var pixels = ByteBuffer.allocateDirect(19 * 11 * 4 + 5).position(5);
            Texture result = generator.upload(test.frame, input, pixels, true, true);
            assertEquals(5, pixels.position());
            assertEquals(TextureUsage.SAMPLED, input.usage());
            assertEquals(TextureUsage.SAMPLED_RENDER_ATTACHMENT, test.output.usage());
            assertEquals(input.wrapS(), test.output.wrapS());
            assertEquals(input.wrapT(), test.output.wrapT());
            assertEquals(input.mipmapFilter(), test.output.mipmapFilter());
            assertEquals(4, test.output.maxAnisotropy());
            assertEquals(List.of("19x11/0/0", "9x5/0/1", "4x2/0/1", "2x1/2/1",
                    "1x1/2/1", "9x5/0/0", "2x1/2/0"), test.filters);
            assertEquals(7, test.ended);
            assertEquals(List.of(), test.released);
            generator.releaseStaging();
            generator.releaseStaging();
            assertEquals(List.of("RGBA8 upload", "Intermediate mip levels"), test.released);
            generator.dispose();
            generator.dispose();
            assertEquals(List.of("RGBA8 upload", "Intermediate mip levels", "pipeline", "shader"), test.released);
            assertTrue(generator.isDisposed());
            assertThrows(FdxException.class, () -> generator.upload(test.frame, input, pixels, true, true));
            result.dispose();
            assertEquals("art", test.released.getLast());
        }
    }

    @Test
    void directInitializationSkipsTheFullSizeCopyAndPreservesAllSmallerLevels() {
        for (TextureOrigin origin : TextureOrigin.values()) {
            var test = new Recorder(origin);
            test.direct = true;
            var generator = new TextureMipGenerator(test.device);
            var descriptor = TextureDescriptor.rgba8("art", 19, 11).mipLevelCount(5);
            var data = ByteBuffer.allocateDirect(19 * 11 * 4 + 5).position(5);
            Texture result = generator.upload(test.frame, descriptor, data, true, true);
            assertSame(data, test.initialData);
            assertEquals(2, test.allocations);
            assertEquals(List.of("9x5/0/1", "4x2/0/1", "2x1/2/1", "1x1/2/1", "9x5/0/0", "2x1/2/0"),
                    test.filters);
            assertEquals(6, test.ended);
            generator.releaseStaging();
            assertEquals(List.of("Intermediate mip levels"), test.released);
            result.dispose();
            generator.dispose();
        }
    }

    @Test
    void directSingleLevelUsesNoStagingOrRenderPass() {
        var test = new Recorder(TextureOrigin.TOP_LEFT);
        test.direct = true;
        var generator = new TextureMipGenerator(test.device);
        Texture result = generator.upload(test.frame, TextureDescriptor.rgba8("art", 1, 1),
                ByteBuffer.allocate(4), false, false);
        assertEquals(1, test.allocations);
        assertEquals(0, test.ended);
        generator.dispose();
        assertEquals(List.of("shader"), test.released);
        result.dispose();
    }

    @Test
    void rejectsUnsupportedInputsBeforeRecording() {
        assertFalse(TextureMipGenerator.supported(GraphicsCapabilities.conservativeRender()));
        var test = new Recorder(TextureOrigin.TOP_LEFT);
        var generator = new TextureMipGenerator(test.device);
        var data = ByteBuffer.allocateDirect(16);
        for (TextureDescriptor descriptor : List.of(TextureDescriptor.rgba8("short", 1, 5),
                TextureDescriptor.rgba8("storage", 2, 2).usage(TextureUsage.SAMPLED_STORAGE),
                TextureDescriptor.rgba8("hardware conversion", 2, 2).format(TextureFormat.RGBA8_UNORM_SRGB),
                TextureDescriptor.rgba8("multisampled", 2, 2).sampleCount(4),
                TextureDescriptor.rgba8("too many levels", 2, 2).mipLevelCount(3))) {
            assertThrows(FdxException.class, () -> generator.upload(test.frame, descriptor, data, false, false));
        }
        assertEquals(0, test.allocations);
        assertEquals(0, test.ended);
        generator.dispose();
        assertEquals(List.of("shader"), test.released);
    }

    @Test
    void abandonedFrameRetainsFailedOutputUntilRetirement() {
        var test = new Recorder(TextureOrigin.BOTTOM_LEFT);
        var generator = new TextureMipGenerator(test.device);
        test.failAt = 2;
        assertThrows(FdxException.class, () -> generator.upload(test.frame,
                TextureDescriptor.rgba8("aborted", 1, 9).mipLevelCount(4),
                ByteBuffer.allocateDirect(36), true, true));
        assertEquals(2, test.ended);
        assertTrue(test.released.isEmpty());
        generator.dispose();
        assertEquals(List.of("RGBA8 upload", "Intermediate mip levels", "aborted", "pipeline", "shader"),
                test.released);
    }

    private static final class Recorder {
        private static final ProviderId ID = ProviderId.of("mip-test");
        private final ArrayList<String> filters = new ArrayList<>();
        private final ArrayList<String> released = new ArrayList<>();
        private final GraphicsDevice device;
        private final GraphicsFrame frame;
        private TextureDescriptor output;
        private boolean direct;
        private ByteBuffer initialData;
        private int allocations, ended, failAt;

        Recorder(TextureOrigin origin) {
            var caps = GraphicsCapabilities.builder().profile(ShaderProfile.PORTABLE_WEBGPU)
                    .feature(GraphicsFeature.TEXTURE_MIP_LEVELS)
                    .limits(GraphicsLimits.builder().maxSamplerAnisotropy(4).build())
                    .clipDepthRange(ClipDepthRange.ZERO_TO_ONE).renderedTextureOrigin(origin)
                    .colorFormats(TextureFormat.RGBA8_UNORM).sampleCounts(1).build();
            var vec4 = ShaderValueType.vector(ShaderScalarType.F32, 4);
            var layout = ShaderParameterLayout.of(32, 16, ShaderParameter.of("extent", vec4, 0, 16, 16),
                    ShaderParameter.of("options", vec4, 16, 16, 16));
            var binding = ShaderBinding.builder(0, 0, "params", ShaderResourceKind.UNIFORM_BUFFER)
                    .visibility(ShaderStageVisibility.FRAGMENT).access(ShaderResourceAccess.READ)
                    .buffer(32, 32, 16, layout).build();
            var reflection = ShaderReflection.of(new ShaderBinding[]{binding}, new ShaderAttribute[0]);
            device = stub(GraphicsDevice.class, (p, m, a) -> switch (m.getName()) {
                case "providerId" -> ID;
                case "capabilities" -> caps;
                case "supportsTextureBaseInitialization" -> direct;
                case "createTextureWithBaseLevel" -> {
                    assertTrue(direct);
                    initialData = (ByteBuffer) a[1];
                    yield texture((TextureDescriptor) a[0]);
                }
                case "createTexture" -> texture((TextureDescriptor) a[0]);
                case "writeTexture" -> null;
                case "createShaderModule" -> stub(ShaderModule.class, (s, method, args) -> switch (method.getName()) {
                    case "reflection" -> reflection;
                    case "dispose" -> released.add("shader");
                    default -> throw new AssertionError(method);
                });
                case "createRenderPipeline" -> stub(RenderPipeline.class, (s, method, args) -> released.add("pipeline"));
                default -> throw new AssertionError(m);
            });
            var pass = stub(RenderPass.class, (p, m, a) -> switch (m.getName()) {
                case "compatibility" -> RenderPassCompatibility.layout(RenderTargetLayout.color(TextureFormat.RGBA8_UNORM));
                case "setPipeline", "setTexture" -> null;
                case "setParameterBlock" -> {
                    ByteBuffer params = ((ShaderParameterBlock) a[2]).readOnlyData();
                    int w = (int) params.getFloat(8), h = (int) params.getFloat(12);
                    int level = (int) params.getFloat(16), srgb = (int) params.getFloat(20);
                    assertEquals(srgb, params.getFloat(24));
                    assertEquals(origin == TextureOrigin.BOTTOM_LEFT ? 1 : -1, params.getFloat(28));
                    filters.add(w + "x" + h + "/" + level + "/" + srgb);
                    yield null;
                }
                case "draw" -> {
                    if (filters.size() == failAt) throw new FdxException("Simulated draw failure");
                    yield null;
                }
                case "end" -> ended++;
                default -> throw new AssertionError(m);
            });
            var encoder = stub(CommandEncoder.class, (p, m, a) -> pass);
            frame = stub(GraphicsFrame.class, (p, m, a) -> switch (m.getName()) {
                case "providerId" -> ID;
                case "commandEncoder" -> encoder;
                default -> throw new AssertionError(m);
            });
        }

        private Texture texture(TextureDescriptor d) {
            if (++allocations == (direct ? 1 : 2)) output = d;
            var view = stub(TextureView.class, (p, m, a) -> null);
            return stub(Texture.class, (p, m, a) -> switch (m.getName()) {
                case "mipWidth" -> Math.max(1, d.width() >> (int) a[0]);
                case "mipHeight" -> Math.max(1, d.height() >> (int) a[0]);
                case "view" -> view;
                case "dispose" -> released.add(d.label());
                default -> throw new AssertionError(m);
            });
        }

        private static <T> T stub(Class<T> type, InvocationHandler handler) {
            return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
        }

    }

}
