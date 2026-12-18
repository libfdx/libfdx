package io.github.libfdx.backend.web;

import org.teavm.jso.JSBody;

/**
 * Page-local diagnostics for web applications. Call on the browser event loop.
 * No data is transmitted. Checkpoints opt the page into retaining one bounded
 * report in session storage under the current path. Never include personal data
 * or credentials in progress messages. Storage may be unavailable or discarded.
 */
public final class WebDiagnostics {
    private static final int HISTORY_LIMIT = 2048;
    private static final int REPORT_LIMIT = 16384;
    private static String history;
    private static String previous;

    private WebDiagnostics() {
    }

    /**
     * Records a transition such as starting an expensive asset or shader.
     * Call between loading stages, outside steady-state frame and input loops.
     * The first call retrieves the prior page's last report before replacing it.
     */
    public static void checkpoint(String status) {
        if (status == null || status.isBlank() || WebRuntimeBootstrap.hasFailure()) return;
        if (history == null) {
            previous = readPrevious();
            history = "";
        }
        history = append(history, status);
        save(report(null));
    }

    /** Opens a scrollable, copyable report, including the prior load if available. */
    public static void showReport() {
        String text = report(null);
        if (previous != null && !previous.isEmpty()) text += "\n\nPrevious page load\n" + previous;
        WebRuntimeBootstrap.showReport(text);
    }

    static String failure(String message) {
        String text = report(message);
        if (history != null) save(text.substring(0, Math.min(text.length(), REPORT_LIMIT)));
        return text;
    }

    private static String report(String message) {
        return (message == null ? "" : message + "\n\n") + WebApplicationBackend.diagnosticContext()
                + (history == null ? "" : "\n\nRecent activity\n" + history);
    }

    static String append(String log, String status) {
        String entry = status.substring(0, Math.min(status.length(), 256));
        int start = 0;
        while (log.length() - start + entry.length() + 1 > HISTORY_LIMIT) {
            int next = log.indexOf('\n', start);
            if (next == -1) return entry;
            start = next + 1;
        }
        return start == log.length() ? entry : log.substring(start) + "\n" + entry;
    }

    @JSBody(script = """
            try { return sessionStorage.getItem('libfdx.report:' + location.pathname); }
            catch (ignored) { return null; }
            """)
    private static native String readPrevious();

    @JSBody(params = "text", script = """
            try { sessionStorage.setItem('libfdx.report:' + location.pathname, text); }
            catch (ignored) {}
            """)
    private static native void save(String text);

}
