package io.github.libfdx.graphics.wgpu;

import io.github.libfdx.graphics.pipeline.RenderPipelineDescriptor;
import io.github.libfdx.graphics.shader.ShaderModuleDescriptor;
import io.github.libfdx.graphics.shader.runtime.ShaderPassId;
import io.github.libfdx.graphics.shader.runtime.ShaderPipelineRequest;
import io.github.libfdx.graphics.texture.TextureFormat;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class WGPUPipelineFailureTest {
    private final ShaderModuleDescriptor shader = ShaderModuleDescriptor.wgsl("surface.wgsl", "abc");
    private final ShaderPipelineRequest request = new ShaderPipelineRequest(shader,
            new RenderPipelineDescriptor().label("props").colorFormat(TextureFormat.RGBA8_UNORM)
                    .vertexEntryPoint("groundVertex").fragmentEntryPoint("propFragment"), ShaderPassId.FORWARD, 0);

    @Test
    void metalServiceExitKeepsTheReasonAndDawnLocationWithoutBothGeneratedStages() {
        String source = "#include <metal_stdlib>\n" + "float4 tint_member;\n".repeat(8000);
        String driver = "RenderPipelineMTL: error creating pipeline state: Compilation failed due to an interrupted "
                + "connection: XPC_ERROR_CONNECTION_INTERRUPTED. This error occurred after multiple retries."
                + " from vertex MSL:\n\n" + source + "\n\nand fragment MSL:\n\n" + source
                + "\n - While initializing [RenderPipeline \"props\"]\n"
                + "    at InitializeImpl (../../third_party/dawn/src/dawn/native/metal/RenderPipelineMTL.mm:490)\n";
        var error = WGPUPipelineFailure.rejected(request, shader, "InternalError", driver, false, 473);
        String brief = error.getMessage();
        assertEquals("Metal compiler service disconnected", error.reason());
        assertTrue(brief.contains("XPC_ERROR_CONNECTION_INTERRUPTED"));
        assertTrue(brief.contains("multiple retries"));
        assertTrue(brief.contains("InternalError after 473 ms"));
        assertTrue(brief.contains("Vertex: groundVertex\nFragment: propFragment"));
        assertTrue(brief.contains("RenderPipelineMTL.mm:490"));
        assertFalse(brief.contains("MSL:"));
        assertFalse(brief.contains("tint_member"));
        assertTrue(brief.length() < 1024);
        assertTrue(error.report().endsWith(driver));
    }

    @Test
    void validationKeepsUsefulCompilerLinesAndNeverInfersAnInterruptionFromSource() {
        String driver = "RenderPipelineMTL: compile failed\nmetal:113:12: error: invalid operand\n"
                + "from vertex MSL:\n// XPC_ERROR_CONNECTION_INTERRUPTED\n";
        var error = WGPUPipelineFailure.rejected(request, shader, "ValidationError", driver, true, 8);
        assertTrue(error.reason().contains("ValidationError"));
        assertTrue(error.getMessage().contains("after cache refresh"));
        assertTrue(error.getMessage().contains("metal:113:12: error: invalid operand"));
        assertFalse(error.getMessage().contains("XPC_ERROR"));
        assertFalse(error.getMessage().contains("disconnected"));
    }

    @Test
    void otherDriversCanReturnMissingOrUnboundedDiagnostics() {
        var empty = WGPUPipelineFailure.rejected(request, shader, "InternalError", null, false, 1);
        assertEquals(empty.report(), empty.getMessage());
        String message = "pipeline validation\nentry point invalid\n" + "shader".repeat(4000);
        var error = WGPUPipelineFailure.rejected(request, shader, "ValidationError", message, false, 0);
        assertTrue(error.getMessage().contains("entry point invalid"));
        assertTrue(error.getMessage().length() < 1100);
        assertTrue(error.report().endsWith(message));
    }

}
