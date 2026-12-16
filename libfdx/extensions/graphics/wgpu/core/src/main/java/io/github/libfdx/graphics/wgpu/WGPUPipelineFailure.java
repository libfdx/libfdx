package io.github.libfdx.graphics.wgpu;

import io.github.libfdx.graphics.shader.ShaderModuleDescriptor;
import io.github.libfdx.graphics.shader.runtime.ShaderPipelineException;
import io.github.libfdx.graphics.shader.runtime.ShaderPipelineRequest;

/** Dawn can put both translated Metal stages between the native error and the call site. */
final class WGPUPipelineFailure {
    private static final String INTERRUPTED = "XPC_ERROR_CONNECTION_INTERRUPTED";

    private WGPUPipelineFailure() {
    }

    static ShaderPipelineException rejected(ShaderPipelineRequest request, ShaderModuleDescriptor source,
            String status, String message, boolean refreshed, long elapsedMillis) {
        String driver = message == null ? "" : message;
        int sourceStart = driver.indexOf("from vertex MSL:");
        if (sourceStart < 0) sourceStart = driver.indexOf("from fragment MSL:");
        int end = sourceStart < 0 ? driver.length() : sourceStart;
        String heading = driver.substring(0, Math.min(end, 640)).trim();
        boolean interrupted = heading.contains("RenderPipelineMTL") && heading.contains(INTERRUPTED);
        String reason = interrupted ? "Metal compiler service disconnected" : "WebGPU pipeline failed (" + status + ")";
        String diagnostic = "WebGPU createRenderPipelineAsync returned " + status + " after " + elapsedMillis + " ms"
                + (refreshed ? " (after cache refresh)" : "");
        if (interrupted) {
            diagnostic += "\nThe connection error alone cannot identify a shader stage or explain why the service exited.";
        }
        if (!heading.isEmpty()) diagnostic += "\n" + heading + (end > 640 ? " …" : "");
        // A location in Dawn's pipeline initialization code is not a user shader line.
        if (sourceStart >= 0) {
            int site = driver.lastIndexOf("at InitializeImpl (");
            if (site > sourceStart) {
                int close = driver.indexOf(')', site);
                if (close > site && close - site < 250) diagnostic += "\nDawn " + driver.substring(site, close + 1);
            }
        }
        return new ShaderPipelineException(request, source, reason, diagnostic, message, null);
    }

}
