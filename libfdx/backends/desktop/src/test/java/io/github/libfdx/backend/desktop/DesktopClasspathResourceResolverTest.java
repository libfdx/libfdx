package io.github.libfdx.backend.desktop;

import io.github.libfdx.files.DefaultFileSystem;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

final class DesktopClasspathResourceResolverTest {
    @Test
    void internalJarAssetCanRewindAfterTheContextLoaderChanges(@TempDir Path directory) throws Exception {
        String path = "audio/loop.bin";
        Path jar = directory.resolve("application.jar");
        try (var output = new JarOutputStream(Files.newOutputStream(jar))) {
            output.putNextEntry(new JarEntry(path));
            output.write(new byte[] {10, 20, 30, 40});
            output.closeEntry();
        }
        Thread thread = Thread.currentThread();
        ClassLoader previous = thread.getContextClassLoader();
        try (var loader = new URLClassLoader(new URL[] {jar.toUri().toURL()}, previous)) {
            var files = new DefaultFileSystem().classpathResourceResolver(new DesktopClasspathResourceResolver());
            thread.setContextClassLoader(loader);
            var source = files.internal(path).openRead(2).get();
            try {
                thread.setContextClassLoader(previous);
                assertTrue(source.isSeekable());
                assertEquals(4, source.length());
                byte[] bytes = new byte[2];
                for (int i = 0; i < 3; i++) {
                    assertEquals(2, source.read(2, bytes, 0, 2).get());
                    assertArrayEquals(new byte[] {30, 40}, bytes);
                    assertEquals(2, source.read(0, bytes, 0, 2).get());
                    assertArrayEquals(new byte[] {10, 20}, bytes);
                }
                assertEquals(-1, source.read(4, bytes, 0, 1).get());
            } finally {
                source.dispose();
            }
        } finally {
            thread.setContextClassLoader(previous);
        }
    }

}
