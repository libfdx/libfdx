package io.github.libfdx.backend.desktop;

import io.github.libfdx.files.ClasspathResourceResolver;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLConnection;

/** JVM classpath lookup kept inside the JVM desktop backend. */
final class DesktopClasspathResourceResolver
        implements ClasspathResourceResolver {
    @Override
    public InputStream open(String path) {
        ClassLoader context = Thread.currentThread().getContextClassLoader();
        InputStream resource = open(context, path);
        ClassLoader defining = DesktopClasspathResourceResolver.class
                .getClassLoader();
        if(resource == null && defining != context) {
            resource = open(defining, path);
        }
        ClassLoader system = ClassLoader.getSystemClassLoader();
        if(resource == null && system != context && system != defining) {
            resource = open(system, path);
        }
        if(resource == null && system == null) {
            resource = ClassLoader.getSystemResourceAsStream(path);
        }
        return resource;
    }

    private static InputStream open(ClassLoader loader, String path) {
        if (loader == null) return null;
        URL resource = loader.getResource(path);
        if (resource != null && ("jar".equals(resource.getProtocol()) || "file".equals(resource.getProtocol()))) {
            try {
                URLConnection connection = openResource(resource);
                long length = connection.getContentLengthLong();
                return new ResourceStream(connection.getInputStream(), resource, length);
            } catch (IOException ignored) {
                // A custom loader can still provide the resource as a stream.
            }
        }
        return loader.getResourceAsStream(path);
    }

    private static URLConnection openResource(URL resource) throws IOException {
        URLConnection connection = resource.openConnection();
        // A cached JarURLConnection can hold the archive open after the loader closes.
        connection.setUseCaches(false);
        return connection;
    }

    private static final class ResourceStream extends FilterInputStream implements ReopenableStream {
        private final URL resource;
        private final long length;

        ResourceStream(InputStream input, URL resource, long length) {
            super(input);
            this.resource = resource;
            this.length = length;
        }

        @Override
        public long length() {
            return length;
        }

        @Override
        public InputStream reopen() throws IOException {
            return openResource(resource).getInputStream();
        }

    }

}
