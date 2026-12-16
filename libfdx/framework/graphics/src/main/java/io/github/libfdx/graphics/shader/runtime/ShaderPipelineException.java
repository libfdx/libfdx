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
    private final String reason;
    private final String label;
    private final String vertex;
    private final String fragment;
    private final String heading;
    private final String details;

    /**
     * Captures the immutable request and optional generated module at the failure site.
     * The summary includes the provider's reason and a bounded preview of its diagnostic.
     * Pass null for unavailable compiler details or cause.
     */
    public ShaderPipelineException(ShaderPipelineRequest request, ShaderModuleDescriptor module,
            String reason, String details, Throwable cause) {
        this(request, module, reason, preview(details), details, cause);
    }

    /**
     * Providers can supply a short explanation and a source-free diagnostic for logs and
     * clipboard use via {@link #getMessage()}. Only {@link #report()} includes the unabridged
     * driver output. Pass null for unavailable diagnostic, details or cause.
     */
    public ShaderPipelineException(ShaderPipelineRequest request, ShaderModuleDescriptor module,
            String reason, String diagnostic, String details, Throwable cause) {
        this(request, reason, describe(request, module, reason), diagnostic, details, cause);
    }

    private ShaderPipelineException(ShaderPipelineRequest request, String reason, String heading,
            String diagnostic, String details, Throwable cause) {
        super(heading + diagnosticText(diagnostic), cause);
        this.reason = reason;
        this.heading = heading;
        label = request.label();
        vertex = request.vertexEntryPoint();
        fragment = request.fragmentEntryPoint();
        this.details = details;
    }

    /** Short provider explanation for a status line, without the pipeline metadata or driver dump. */
    public String reason() { return reason; }

    /** Submitted pipeline label, possibly empty. */
    public String label() { return label; }

    /** Vertex entry selected by the pipeline. */
    public String vertexEntryPoint() { return vertex; }

    /** Fragment entry selected by the pipeline. */
    public String fragmentEntryPoint() { return fragment; }

    /** Full text for a local diagnostic report. Driver output can include generated shader source. */
    public String report() {
        return details == null || details.isEmpty() ? getMessage() : heading + "\n" + details;
    }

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

    private static String diagnosticText(String text) {
        if (text == null || text.isEmpty()) return "";
        return "\n" + (text.length() > 1024 ? text.substring(0, 1024) + " …" : text);
    }

    private static String preview(String text) {
        if (text == null || text.isEmpty()) return "";
        int start = 0;
        while (start < text.length() && text.charAt(start) <= ' ') start++;
        int end = start;
        while (end < text.length() && end - start < 480 && text.charAt(end) != '\n' && text.charAt(end) != '\r') end++;
        return text.substring(start, end) + (end < text.length() ? " …" : "");
    }

}
