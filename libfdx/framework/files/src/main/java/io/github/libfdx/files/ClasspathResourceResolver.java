package io.github.libfdx.files;

import java.io.IOException;
import java.io.InputStream;

/**
 * Platform hook for resources that are not represented by ordinary files.
 */
public interface ClasspathResourceResolver {
    /**
     * Optional capability of a stream returned by {@link #open(String)}. Bounded
     * reads can seek backwards by opening the same resource again. Other streams
     * support sequential reads only.
     */
    interface ReopenableStream {
        /** Returns the length in bytes, or -1 when unknown. */
        long length();

        /**
         * Opens a fresh caller-owned stream at byte zero, even if this stream
         * has already been closed. The resource must remain unchanged.
         */
        InputStream reopen() throws IOException;

    }

    /**
     * Opens a normalized, leading-slash-free resource path.
     *
     * @param path resource path
     * @return the resource stream, or {@code null} when absent
     */
    InputStream open(String path);

}
