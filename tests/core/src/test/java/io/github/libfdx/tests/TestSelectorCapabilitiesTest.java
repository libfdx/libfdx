package io.github.libfdx.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.libfdx.graphics.GraphicsCapabilities;
import io.github.libfdx.graphics.GraphicsFeature;
import io.github.libfdx.graphics.shader.ShaderProfile;
import io.github.libfdx.graphics.texture.TextureFormat;
import io.github.libfdx.math.ClipDepthRange;
import io.github.libfdx.tests.utils.testselector.TestSelector;
import org.junit.jupiter.api.Test;

final class TestSelectorCapabilitiesTest {
    @Test
    void transparencyRecognizesBlendControlFromCompletePipelineState() {
        var test = TestSelector.descriptor("Transparency3DTest");
        var builder = GraphicsCapabilities.builder().profile(ShaderProfile.PORTABLE_WEBGPU)
                .clipDepthRange(ClipDepthRange.ZERO_TO_ONE).colorFormats(TextureFormat.RGBA8_UNORM)
                .depthStencilFormats(TextureFormat.DEPTH24_STENCIL8)
                .feature(GraphicsFeature.DEPTH_STENCIL_ATTACHMENTS);
        var basic = builder.build();
        assertFalse(test.supports(basic));
        assertEquals("ALPHA_BLEND_CONTROL", test.unsupportedFeatures(basic));
        var complete = builder.feature(GraphicsFeature.COMPLETE_RENDER_PIPELINE_STATE).build();
        assertTrue(test.supports(complete));
        assertEquals("", test.unsupportedFeatures(complete));
        assertFalse(TestSelector.descriptor("ComputeBufferTest").supports(complete));
    }

}
