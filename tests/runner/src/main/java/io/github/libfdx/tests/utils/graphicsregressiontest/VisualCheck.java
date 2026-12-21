package io.github.libfdx.tests.utils.graphicsregressiontest;

import io.github.libfdx.tests.utils.runner.GraphicsMatrixRunner;
import io.github.libfdx.validation.scenario.capture.VisualRegression.Image;
import io.github.libfdx.validation.scenario.capture.VisualRegression;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;

/** Checks a fresh native readback or browser canvas after the worker has shut down. */
public final class VisualCheck {
    private VisualCheck() {
    }

    public static GraphicsMatrixRunner.Result verify(Path directory, String stem, String variant, Path capture) {
        try {
            String provider = switch (variant) {
                case "js-webgpu", "wasm-webgpu", "wgpu_jni" -> "wgpu";
                case "js-webgl", "wasm-webgl" -> "webgl";
                default -> variant;
            };
            String log = Files.readString(directory.resolve(stem + ".log"));
            if (!Pattern.compile("GraphicsRegressionTest created for graphics provider " + Pattern.quote(provider) + "\\b")
                    .matcher(log).find()) throw new IOException("Missing confirmation of active provider " + provider);
            BufferedImage actual = capture.toString().endsWith(".ppm") ? readPpm(capture) : ImageIO.read(capture.toFile());
            if (actual == null) throw new IOException("Unreadable capture " + capture);
            int width = actual.getWidth(), height = actual.getHeight();
            Image expected = GraphicsReference.expected(width, height);
            BufferedImage reference = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            BufferedImage diff = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            var result = VisualRegression.compare(expected, new Image(width, height, actual::getRGB),
                    VisualRegression.Tolerance.EXACT, (x, y, color) -> {
                        reference.setRGB(x, y, expected.pixels().argb(x, y));
                        diff.setRGB(x, y, color);
                    });
            Path png = directory.resolve(stem + "-actual.png");
            if (!capture.equals(png)) {
                ImageIO.write(actual, "png", png.toFile());
                Files.delete(capture);
            }
            ImageIO.write(reference, "png", directory.resolve(stem + "-expected.png").toFile());
            ImageIO.write(diff, "png", directory.resolve(stem + "-difference.png").toFile());
            String detail = provider + " " + width + "x" + height + " " + result.summary();
            return new GraphicsMatrixRunner.Result(result.matched() ? "PASS" : "FAIL", detail);
        } catch (IOException | RuntimeException error) {
            return new GraphicsMatrixRunner.Result("FAIL", "Visual verification failed: " + error);
        }
    }

    // Accept only the exact P6 layout emitted by FramebufferCapture. RGB bytes can themselves be whitespace.
    private static BufferedImage readPpm(Path file) throws IOException {
        byte[] data = Files.readAllBytes(file);
        String header = new String(data, 0, Math.min(data.length, 48), StandardCharsets.US_ASCII);
        var match = Pattern.compile("P6\n([1-9][0-9]*) ([1-9][0-9]*)\n255\n").matcher(header);
        if (!match.lookingAt()) throw new IOException("Invalid framebuffer header");
        int width = Integer.parseInt(match.group(1)), height = Integer.parseInt(match.group(2));
        int offset = match.end();
        if ((long) width * height != (data.length - offset) / 3 || (data.length - offset) % 3 != 0)
            throw new IOException("Wrong framebuffer length for " + width + "x" + height);
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int rgb = (data[offset++] & 255) << 16 | (data[offset++] & 255) << 8 | (data[offset++] & 255);
                image.setRGB(x, y, rgb);
            }
        }
        return image;
    }

}
