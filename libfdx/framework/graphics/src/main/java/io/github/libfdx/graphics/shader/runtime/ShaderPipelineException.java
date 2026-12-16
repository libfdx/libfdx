package io.github.libfdx.graphics.shader.runtime;

import io.github.libfdx.core.FdxException;
import io.github.libfdx.graphics.internal.PortableSha256;
import io.github.libfdx.graphics.shader.ShaderModuleDescriptor;

/**
 * Failure preparing one render pipeline. The entry points identify the requested pair.
 * A driver may reject the pair without identifying an individual stage. The exception
 * snapshots diagnostic text only and never regenerates source or holds the pipeline alive.
 */
public final class ShaderPipelineException extends FdxException {
    private final String label;
    private final String vertex;
    private final String fragment;
    private final String report;

    /**
     * Captures the immutable request and optional generated module at the failure site.
     * The summary includes the provider's reason and a bounded preview of its diagnostic.
     * Pass null for unavailable compiler details or cause.
     */
    public ShaderPipelineException(ShaderPipelineRequest request, ShaderModuleDescriptor module,
            String reason, String details, Throwable cause) {
        this(request, describe(request, module, reason), details, cause);
    }

    private ShaderPipelineException(ShaderPipelineRequest request, String summary, String details, Throwable cause) {
        super(summary + preview(details), cause);
        label = request.label();
        vertex = request.vertexEntryPoint();
        fragment = request.fragmentEntryPoint();
        report = details == null || details.isEmpty() ? summary : summary + "\n" + details;
    }

    /** Submitted pipeline label, possibly empty. */
    public String label() { return label; }

    /** Vertex entry selected by the pipeline. */
    public String vertexEntryPoint() { return vertex; }

    /** Fragment entry selected by the pipeline. */
    public String fragmentEntryPoint() { return fragment; }

    /** Full text for a local diagnostic report. Driver output can include generated shader source. */
    public String report() { return report; }

    private static String describe(ShaderPipelineRequest request, ShaderModuleDescriptor module, String reason) {
        String summary = reason + "\nPipeline: " + request.label() + " (pass " + request.passId().value()
                + (request.providerRevision() == 0 ? "" : ", revision " + request.providerRevision()) + ")"
                + "\nVertex: " + request.vertexEntryPoint() + "\nFragment: " + request.fragmentEntryPoint();
        if (module != null) {
            summary += "\nModule: " + module.label();
            if (module.wgslSource() != null) summary += "\nWGSL SHA-256: " + PortableSha256.hashUtf8(module.wgslSource());
        }
        return summary;
    }

    private static String preview(String text) {
        if (text == null || text.isEmpty()) return "";
        int end = Math.min(480, text.length());
        int newline = text.indexOf('\n');
        if (newline > 0) end = Math.min(end, newline);
        return "\n" + text.substring(0, end) + (end < text.length() ? " …" : "");
    }

}
