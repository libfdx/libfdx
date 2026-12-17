package io.github.libfdx.tests;

import io.github.libfdx.tests.utils.graphicsregressiontest.GraphicsReference;
import io.github.libfdx.tests.utils.graphicsregressiontest.VisualCheck;
import io.github.libfdx.tests.utils.shared.FramebufferCapture;
import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class GraphicsRegressionRunnerTest {
    @TempDir
    Path directory;

    @Test
    void browserCorruptionFailsAndWritesLocalizableEvidence() throws Exception {
        Files.writeString(directory.resolve("web.log"), "GraphicsRegressionTest created for graphics provider wgpu\n");
        Path capture = directory.resolve("web-actual.png");
        var reference = GraphicsReference.expected(129, 81);
        BufferedImage image = new BufferedImage(129, 81, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) image.setRGB(x, y, reference.pixels().argb(x, y));
        }
        ImageIO.write(image, "png", capture.toFile());
        assertEquals("PASS", VisualCheck.verify(directory, "web", "js-webgpu", capture).status());
        image.setRGB(1, 2, 0);
        ImageIO.write(image, "png", capture.toFile());
        var result = VisualCheck.verify(directory, "web", "wasm-webgpu", capture);
        assertEquals("FAIL", result.status());
        assertTrue(result.detail().contains("different=1 unexpectedBlack=1 maxDelta=255 first=1,2"));
        assertEquals(0xffff00ff, ImageIO.read(directory.resolve("web-difference.png").toFile()).getRGB(1, 2));
        assertEquals(0xff00ffff, ImageIO.read(directory.resolve("web-expected.png").toFile()).getRGB(1, 2));
    }

    @Test
    void nativeCaptureRequiresCorrectProviderAndCompleteReadback() throws Exception {
        Path capture = directory.resolve("native.ppm");
        Path log = directory.resolve("native.log");
        Files.writeString(log, "GraphicsRegressionTest created for graphics provider gles\n");
        assertEquals("FAIL", VisualCheck.verify(directory, "native", "gles", capture).status());
        Files.writeString(capture, "P6\n64 64\n255\n");
        assertEquals("FAIL", VisualCheck.verify(directory, "native", "gles", capture).status());
        var reference = GraphicsReference.expected(64, 64);
        ByteBuffer bytes = ByteBuffer.allocate(64 * 64 * 4);
        for (int y = 63; y >= 0; y--) {
            for (int x = 0; x < 64; x++) bytes.putInt(Integer.rotateLeft(reference.pixels().argb(x, y), 8));
        }
        Files.write(capture, FramebufferCapture.ppmBytes(64, 64, bytes.flip()));
        assertEquals("FAIL", VisualCheck.verify(directory, "native", "gl", capture).status());
        assertEquals("PASS", VisualCheck.verify(directory, "native", "gles", capture).status());
        assertTrue(Files.isRegularFile(directory.resolve("native-actual.png")));
    }

}
