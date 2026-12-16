package io.github.libfdx.tools.impostor;

import io.github.libfdx.graphics.g3d.impostor.ImpostorAtlas;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.Objects;

/**
 * Offline, two-sided orthographic rasterizer for relightable model views. The two output
 * images use linear UNORM sampling. RGB and object-space normals in [0,1] are both weighted
 * by subpixel coverage. The color alpha records coverage, and the other alpha stores signed
 * distance toward the eye encoded as (0.5 + distance / depthRange) times coverage.
 * Use non-premultiplied ARGB image storage so that an image encoder preserves these bytes.
 * Reuse one instance serially. No GPU, file I/O, lighting or scene placement is involved.
 */
public final class ImpostorBaker {
    /** Orthographic size and model-relative pivot in mesh units. */
    public record Frame(float x, float y, float z, double width, double height, double depthRange) {
        public Frame {
            if (!(width > 0 && height > 0 && depthRange > 0) || !Double.isFinite(x) || !Double.isFinite(y)
                    || !Double.isFinite(z) || !Double.isFinite(width + height + depthRange)) {
                throw new IllegalArgumentException("Invalid impostor frame");
            }
        }

    }

    /** Triangle list. Indices are optional. The stride and the two XYZ offsets are in floats. */
    public record Mesh(float[] data, int[] indices, int stride, int position, int normal) {
        public Mesh {
            if (stride < 3 || position < 0 || normal < 0 || position > stride - 3 || normal > stride - 3
                    || data.length % stride != 0 || (indices == null ? data.length / stride : indices.length) % 3 != 0) {
                throw new IllegalArgumentException("Invalid triangle layout");
            }
            if (indices != null) {
                for (int index : indices) Objects.checkIndex(index, data.length / stride);
            }
        }

        private int offset(int index) {
            return (indices == null ? index : indices[index]) * stride;
        }

    }

    /** Return opaque ARGB, or zero for a cutout. Offsets are vertex starts in the borrowed data. */
    @FunctionalInterface
    public interface Material {
        int sample(float[] data, int i, int j, int k, double a, double b, double c);

    }

    private final int tileWidth, tileHeight, samples, width, height;
    private final int[] color, normal;
    private final float[] depth;
    private final double[] x = new double[3], y = new double[3], z = new double[3];

    /** Supersampling is per axis. Each subpixel keeps the nearest opaque surface. */
    public ImpostorBaker(int tileWidth, int tileHeight, int samples) {
        if (tileWidth <= 0 || tileHeight <= 0 || samples <= 0 || (long) samples * samples > Integer.MAX_VALUE / 256) {
            throw new IllegalArgumentException("Invalid tile or sample count");
        }
        this.tileWidth = tileWidth;
        this.tileHeight = tileHeight;
        this.samples = samples;
        width = Math.multiplyExact(tileWidth, samples);
        height = Math.multiplyExact(tileHeight, samples);
        int size = Math.multiplyExact(width, height);
        color = new int[size];
        normal = new int[size];
        depth = new float[size];
    }

    /**
     * Fill only the given model's tiles, clearing uncovered texels. Inputs are borrowed for this
     * call. Both images must have exactly the layout's dimensions times the tile size and distinct
     * writable storage. On a callback failure discard the partially written model.
     */
    public void bake(ImpostorAtlas layout, int model, Frame frame, Mesh mesh, Material material,
            BufferedImage colors, BufferedImage surfaces) {
        requireImage(layout, colors);
        requireImage(layout, surfaces);
        if (colors == surfaces) throw new IllegalArgumentException("Expected separate color and surface maps");
        Objects.requireNonNull(material);
        for (int i = 0; i < layout.capturesPerModel(); i++) {
            var capture = layout.capture(model, i);
            render(capture, frame, mesh, material);
            resolve(capture, frame.depthRange, colors, surfaces);
        }
    }

    private void requireImage(ImpostorAtlas layout, BufferedImage image) {
        if (image.getWidth() != (long) tileWidth * layout.columns()
                || image.getHeight() != (long) tileHeight * layout.rows()
                || !image.getColorModel().hasAlpha() || image.isAlphaPremultiplied()) {
            throw new IllegalArgumentException("Expected an unassociated RGBA image matching the atlas");
        }
    }

    private void render(ImpostorAtlas.Capture view, Frame frame, Mesh mesh, Material material) {
        Arrays.fill(depth, Float.NEGATIVE_INFINITY);
        Arrays.fill(color, 0);
        double cs = Math.cos(view.azimuth()), sn = Math.sin(view.azimuth());
        double up = Math.cos(view.elevation()), tilt = Math.sin(view.elevation());
        float[] data = mesh.data;
        int count = mesh.indices == null ? data.length / mesh.stride : mesh.indices.length;
        for (int triangle = 0; triangle < count; triangle += 3) {
            for (int k = 0; k < 3; k++) {
                int p = mesh.offset(triangle + k) + mesh.position;
                double dx = data[p] - frame.x, dy = data[p + 1] - frame.y, dz = data[p + 2] - frame.z;
                x[k] = width * (.5 + (cs * dx - sn * dz) / frame.width);
                double toward = sn * dx + cs * dz;
                y[k] = height * (.5 - (up * dy - tilt * toward) / frame.height);
                z[k] = up * toward + tilt * dy;
            }
            double det = (x[1] - x[0]) * (y[2] - y[0]) - (y[1] - y[0]) * (x[2] - x[0]);
            if (Math.abs(det) < 1e-6) continue;
            int left = (int) Math.max(0, Math.min(x[0], Math.min(x[1], x[2])));
            int top = (int) Math.max(0, Math.min(y[0], Math.min(y[1], y[2])));
            int right = (int) Math.min(width - 1, Math.max(x[0], Math.max(x[1], x[2])));
            int bottom = (int) Math.min(height - 1, Math.max(y[0], Math.max(y[1], y[2])));
            int first = mesh.offset(triangle), second = mesh.offset(triangle + 1), third = mesh.offset(triangle + 2);
            for (int row = top; row <= bottom; row++) {
                for (int col = left; col <= right; col++) {
                    double sx = col + .5 - x[0], sy = row + .5 - y[0];
                    double b = (sx * (y[2] - y[0]) - sy * (x[2] - x[0])) / det;
                    double c = ((x[1] - x[0]) * sy - (y[1] - y[0]) * sx) / det;
                    double a = 1 - b - c;
                    if (a < 0 || b < 0 || c < 0) continue;
                    int pixel = row * width + col;
                    float distance = (float) (a * z[0] + b * z[1] + c * z[2]);
                    if (distance <= depth[pixel]) continue;
                    int shade = material.sample(data, first, second, third, a, b, c);
                    if ((shade >>> 24) == 0) continue;
                    int i = first + mesh.normal, j = second + mesh.normal, k = third + mesh.normal;
                    double nx = a * data[i] + b * data[j] + c * data[k];
                    double ny = a * data[i + 1] + b * data[j + 1] + c * data[k + 1];
                    double nz = a * data[i + 2] + b * data[j + 2] + c * data[k + 2];
                    double len = Math.sqrt(nx * nx + ny * ny + nz * nz);
                    if (!(len > 0)) throw new IllegalArgumentException("Cannot encode zero-length normal");
                    depth[pixel] = distance;
                    normal[pixel] = rgb(127.5 + 127.5 * nx / len, 127.5 + 127.5 * ny / len, 127.5 + 127.5 * nz / len);
                    color[pixel] = shade;
                }
            }
        }
    }

    private void resolve(ImpostorAtlas.Capture view, double range, BufferedImage colors, BufferedImage surfaces) {
        int count = samples * samples, half = count / 2;
        for (int row = 0; row < tileHeight; row++) {
            for (int col = 0; col < tileWidth; col++) {
                int n = 0, r = 0, g = 0, b = 0, nx = 0, ny = 0, nz = 0;
                double surfaceDepth = 0;
                for (int dy = 0; dy < samples; dy++) {
                    for (int dx = 0; dx < samples; dx++) {
                        int i = (row * samples + dy) * width + col * samples + dx;
                        if (color[i] == 0) continue;
                        n++;
                        r += (color[i] >> 16) & 255;
                        g += (color[i] >> 8) & 255;
                        b += color[i] & 255;
                        nx += (normal[i] >> 16) & 255;
                        ny += (normal[i] >> 8) & 255;
                        nz += normal[i] & 255;
                        surfaceDepth += Math.clamp(.5 + depth[i] / range, 0., 1.);
                    }
                }
                int x0 = view.column() * tileWidth + col, y0 = view.row() * tileHeight + row;
                int alpha = ((255 * n + half) / count) << 24;
                colors.setRGB(x0, y0, alpha | rgb((r + half) / count, (g + half) / count, (b + half) / count));
                int depthByte = (int) Math.round(255 * surfaceDepth / count);
                surfaces.setRGB(x0, y0, (depthByte << 24) | rgb(nx / count, ny / count, nz / count));
            }
        }
    }

    private static int rgb(double r, double g, double b) {
        return (int) Math.clamp(r, 0, 255) << 16 | (int) Math.clamp(g, 0, 255) << 8 | (int) Math.clamp(b, 0, 255);
    }

}
