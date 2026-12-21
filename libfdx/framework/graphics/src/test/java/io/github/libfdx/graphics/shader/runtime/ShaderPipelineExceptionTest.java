package io.github.libfdx.graphics.shader.runtime;

import io.github.libfdx.graphics.pipeline.RenderPipelineDescriptor;
import io.github.libfdx.graphics.shader.ShaderModuleDescriptor;
import io.github.libfdx.graphics.shader.ShaderModuleSource;
import io.github.libfdx.graphics.texture.TextureFormat;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ShaderPipelineExceptionTest {
    @Test
    void identifiesTheSubmittedPairAndKeepsTheCompleteDriverReport() {
        var state = new RenderPipelineDescriptor().label("lake view").colorFormat(TextureFormat.RGBA8_UNORM)
                .vertexEntryPoint("lakeVertex").fragmentEntryPoint("lakeFragment");
        var module = ShaderModuleDescriptor.wgsl("shore.wgsl", "abc");
        var request = new ShaderPipelineRequest(module, state, ShaderPassId.FORWARD, 8);
        state.label("other").vertexEntryPoint("wrongVertex").fragmentEntryPoint("wrongFragment");
        String driver = "XPC_ERROR_CONNECTION_INTERRUPTED\nfrom vertex MSL:\n" + "x".repeat(32000) + "\nend";
        var error = new ShaderPipelineException(request, module, "WebGPU (InternalError)", driver, null);
        module.label("changed").wgsl("other");

        assertEquals("lake view", error.label());
        assertEquals("lakeVertex", error.vertexEntryPoint());
        assertEquals("lakeFragment", error.fragmentEntryPoint());
        String summary = error.getMessage();
        assertTrue(summary.contains("InternalError"));
        assertTrue(summary.contains("lake view (pass forward, revision 8)"));
        assertTrue(summary.contains("Vertex: lakeVertex\nFragment: lakeFragment"));
        assertTrue(summary.contains("shore.wgsl"));
        assertTrue(summary.contains("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"));
        assertTrue(summary.contains("XPC_ERROR_CONNECTION_INTERRUPTED"));
        assertFalse(summary.contains("from vertex MSL"));
        assertTrue(error.report().endsWith(driver));
    }

    @Test
    void providerSummaryAndRawDiagnosticStaySeparate() {
        var state = new RenderPipelineDescriptor().label("shade").colorFormat(TextureFormat.RGBA8_UNORM);
        var module = ShaderModuleDescriptor.wgsl("surface", "abc");
        var request = new ShaderPipelineRequest(module, state, ShaderPassId.FORWARD, 0);
        var error = new ShaderPipelineException(request, null, "Link failure",
                "Invalid input\nLocation 5", "driver message\ntranslated program", null);
        assertEquals("Link failure", error.reason());
        assertTrue(error.getMessage().endsWith("Invalid input\nLocation 5"));
        assertFalse(error.getMessage().contains("translated program"));
        assertTrue(error.report().endsWith("driver message\ntranslated program"));
        assertFalse(error.report().contains("Invalid input"));
        var longSummary = new ShaderPipelineException(request, module, "Failed", "x".repeat(5000), "full", null);
        assertTrue(longSummary.getMessage().length() < 1400);
        assertTrue(longSummary.report().endsWith("full"));
    }

    @Test
    void neverRunsDeferredCodeToDescribeFailureAndLimitsSingleLinePreviews() {
        var source = ShaderModuleSource.deferred("vertex", "fragment", () -> fail("Unexpected source generation"));
        var state = new RenderPipelineDescriptor().colorFormat(TextureFormat.RGBA8_UNORM)
                .vertexEntryPoint("vertex").fragmentEntryPoint("fragment");
        var request = new ShaderPipelineRequest(source, state, ShaderPassId.DEPTH, 0);
        var cause = new IllegalStateException("source unavailable");
        var missing = new ShaderPipelineException(request, null, "Generation failed", null, cause);
        assertSame(cause, missing.getCause());
        assertEquals(missing.getMessage(), missing.report());
        assertTrue(missing.report().contains("Vertex: vertex\nFragment: fragment"));
        String longLine = "x".repeat(8192);
        var error = new ShaderPipelineException(request, null, "Compiler failure", longLine, null);
        assertTrue(error.getMessage().length() < 700);
        assertTrue(error.report().endsWith(longLine));
    }

}
