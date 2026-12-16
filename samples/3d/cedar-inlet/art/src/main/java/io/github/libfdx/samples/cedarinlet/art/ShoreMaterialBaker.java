package io.github.libfdx.samples.cedarinlet.art;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageTypeSpecifier;
import javax.imageio.ImageWriteParam;
import javax.imageio.metadata.IIOMetadataNode;
import javax.imageio.plugins.jpeg.JPEGImageWriteParam;
import javax.imageio.stream.MemoryCacheImageOutputStream;

/** Wrapped geology colours and registered normals (RG), roughness (B) and half-size occlusion. */
public final class ShoreMaterialBaker {
    private static final int TILE = 1024;
    private static final int TRAIL = 1, ROCKS = 4, BARK = 5, FOREST = 6;
    private static final String[] PANELS = {
            "terrain/aerial_grass_rock", "terrain/sandy_gravel_02", "terrain/rock_face_03", "terrain/dry_river_pebbles",
            "rock-moss/rock_moss_set_01", "fir/bark", "terrain/forest_floor", "terrain/river_small_rocks"
    };

    private static final int[] GEOLOGY = {2, 3, FOREST, 7};

    public static void main(String[] args) throws IOException {
        Path inputs = Path.of(args[0]);
        var atlas = new BufferedImage(TILE * 4, TILE * 5 / 2, BufferedImage.TYPE_INT_RGB);
        for (int panel = 0; panel < PANELS.length; panel++) {
            String key = inputs.resolve(PANELS[panel]).toString();
            boolean bark = panel == BARK;
            var normal = new Scan(key + (panel == TRAIL ? "-nor.jpg" : "-nor_gl.jpg"));
            var material = new Scan(key + (bark ? "-AO.jpg" : "-arm.jpg"));
            var rough = bark ? new Scan(key + "-Rough.jpg") : material;
            pack(atlas, panel, normal, rough, material);
        }
        var litter = new NeedleLitter(inputs);
        litter.material(atlas, FOREST);
        write(atlas, Path.of(args[1]), .96f);
        write(geology(inputs, litter), Path.of(args[2]), .95f);
    }

    // Match the colour charts to the inset used by geoUv. A six-tap Lanczos
    // filter preserves the high-frequency stone grain when making room for the wrap.
    private static BufferedImage geology(Path materials, NeedleLitter litter) throws IOException {
        int size = 2 * TILE, border = 8, inner = size - 2 * border;
        var atlas = new BufferedImage(2 * size, 2 * size, BufferedImage.TYPE_INT_RGB);
        int[][] taps = filter(size, inner);
        int[] rows = new int[size * inner];
        int[] tile = new int[size * size];
        for (int panel = 0; panel < GEOLOGY.length; panel++) {
            String name = PANELS[GEOLOGY[panel]];
            var image = new Scan(materials.resolve(name + "-Diffuse.jpg").toString());
            if (image.size != size) throw new IOException("Expected 2048 px geology scan " + name);
            for (int y = 0; y < inner; y++) {
                for (int x = 0; x < size; x++) rows[y * size + x] = filter(image.data, x, size, taps[y]);
            }
            for (int y = 0; y < size; y++) {
                int row = Math.floorMod(y - border, inner) * size;
                for (int x = 0; x < size; x++) {
                    tile[y * size + x] = filter(rows, row, 1, taps[Math.floorMod(x - border, inner)]);
                }
            }
            if (GEOLOGY[panel] == FOREST) litter.colour(tile);
            atlas.setRGB(panel % 2 * size, panel / 2 * size, size, size, tile, 0, size);
        }
        return atlas;
    }

    // The original charts use 64 phases, twelve fractional bits and a
    // separately rounded vertical pass. Preserve the other scans on rebake.
    private static int[][] filter(int size, int inner) {
        int[][] taps = new int[inner][12];
        double step = (double) size / inner;
        double[] weights = new double[6];
        for (int i = 0; i < inner; i++) {
            double centre = (i + .5) * step - .5;
            int first = (int) Math.floor(centre) - 2;
            double phase = Math.round((centre - Math.floor(centre)) * 64) / 64.;
            double sum = 0;
            for (int j = 0; j < weights.length; j++) {
                double u = (j - 2 - phase) * Math.PI / step;
                weights[j] = u == 0 ? 1 : 3 * Math.sin(u) * Math.sin(u / 3) / (u * u);
                sum += weights[j];
                taps[i][2 * j] = Math.clamp(first + j, 0, size - 1);
            }
            for (int j = 0; j < weights.length; j++) taps[i][2 * j + 1] = (int) (weights[j] * 4096 / sum);
        }
        return taps;
    }

    private static int filter(int[] source, int start, int stride, int[] taps) {
        int r = 2048, g = 2048, b = 2048;
        for (int i = 0; i < taps.length; i += 2) {
            int color = source[start + taps[i] * stride], weight = taps[i + 1];
            r += (color >> 16 & 255) * weight;
            g += (color >> 8 & 255) * weight;
            b += (color & 255) * weight;
        }
        return Math.clamp(r >> 12, 0, 255) << 16 | Math.clamp(g >> 12, 0, 255) << 8 | Math.clamp(b >> 12, 0, 255);
    }

    private static void pack(BufferedImage atlas, int panel, Scan normal, Scan rough, Scan ao) {
        boolean rocks = panel == ROCKS, bark = panel == BARK;
        // The two right columns wrap at the same inset as geoUv in the shore shader.
        int gutter = panel % 4 >= 2 ? 4 : 0;
        int extent = TILE - 2 * gutter;
        int[] occlusion = new int[TILE / 2 * (TILE / 2)];
        for (int y = 0; y < TILE; y++) {
            double v = (Math.floorMod(y - gutter, extent) + .5) / extent;
            for (int x = 0; x < TILE; x++) {
                double u = (Math.floorMod(x - gutter, extent) + .5) / extent;
                double s = bark ? v : u, t = bark ? 1 - u : v;
                int n = normal.read(s, t);
                int r = (n >> 16) & 255, g = (n >> 8) & 255;
                if (bark) {
                    int old = r;
                    r = g;
                    g = 255 - old;
                }
                // Only the occlusion/roughness scan starts at rock 2. Panels run in
                // two rows of three, with the first rock last in this scan.
                // Translate only the material channels, keeping the original mesh charts intact.
                if (rocks && v < 2. / 3) {
                    int col = (int) (u * 3), row = (int) (v * 3);
                    int tile = (row * 3 + col + 5) % 6;
                    s += (tile % 3 - col) / 3.;
                    t += (tile / 3 - row) / 3.;
                }
                int m = ao.read(s, t);
                int b = ((bark ? rough.read(s, t) : m) >> 8) & 255;
                atlas.setRGB(TILE * (panel % 4) + x, TILE * (panel / 4) + y, (r << 16) | (g << 8) | b);
                occlusion[(y / 2) * (TILE / 2) + x / 2] += (m >> 16) & 255;
            }
        }
        for (int i = 0; i < occlusion.length; i++) {
            int x = (TILE / 2) * panel + i % (TILE / 2), y = TILE * 2 + i / (TILE / 2);
            atlas.setRGB(x, y, 0x010101 * ((occlusion[i] + 2) / 4));
        }
    }

    // Downsample in data space, including single-channel JPEGs. getRGB applies a transfer
    // curve to gray images that would brighten crevices in the bark.
    private static final class Scan {
        final int[] data;
        final int size;

        Scan(String name) throws IOException {
            var image = ImageIO.read(Path.of(name).toFile());
            if (image == null) throw new IOException("Unreadable material scan " + name);
            size = image.getWidth();
            if (image.getHeight() != size || (size != TILE && size != 2 * TILE)) {
                throw new IllegalArgumentException("Expected 1K or 2K square scan " + name);
            }
            if (image.getRaster().getNumBands() == 1) {
                data = image.getRaster().getSamples(0, 0, size, size, 0, (int[]) null);
                for (int i = 0; i < data.length; i++) data[i] *= 0x010101;
            } else {
                data = image.getRGB(0, 0, size, size, null, 0, size);
            }
        }

        int read(double u, double v) {
            // Each target pixel covers two source texels per axis for a 2K input.
            // Use fractional endpoints on the wrapped charts and shifted ARM tiles.
            int width = size / TILE;
            double left = u * size - width * .5, top = v * size - width * .5;
            int ix = (int) Math.floor(left), iy = (int) Math.floor(top);
            double dx = left - ix, dy = top - iy;
            double r = 0, g = 0, b = 0;
            for (int y = 0; y <= width; y++) {
                double wy = y == 0 ? 1 - dy : y == width ? dy : 1;
                int row = Math.floorMod(iy + y, size) * size;
                for (int x = 0; x <= width; x++) {
                    double weight = wy * (x == 0 ? 1 - dx : x == width ? dx : 1);
                    int c = data[row + Math.floorMod(ix + x, size)];
                    r += ((c >> 16) & 255) * weight;
                    g += ((c >> 8) & 255) * weight;
                    b += (c & 255) * weight;
                }
            }
            double area = width * width;
            return ((int) Math.round(r / area) << 16) | ((int) Math.round(g / area) << 8) | (int) Math.round(b / area);
        }

    }

    private static void write(BufferedImage atlas, Path path, float quality) throws IOException {
        // Chroma subsampling would blur roughness across normal discontinuities.
        var writer = ImageIO.getImageWritersByFormatName("JPEG").next();
        var settings = (JPEGImageWriteParam) writer.getDefaultWriteParam();
        settings.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        settings.setCompressionQuality(quality);
        settings.setOptimizeHuffmanTables(true);
        try (var file = Files.newOutputStream(path); var out = new MemoryCacheImageOutputStream(file)) {
            writer.setOutput(out);
            var metadata = writer.getDefaultImageMetadata(new ImageTypeSpecifier(atlas), settings);
            String format = metadata.getNativeMetadataFormatName();
            var tree = (IIOMetadataNode) metadata.getAsTree(format);
            var channels = tree.getElementsByTagName("componentSpec");
            for (int i = 0; i < channels.getLength(); i++) {
                var channel = (IIOMetadataNode) channels.item(i);
                channel.setAttribute("HsamplingFactor", "1");
                channel.setAttribute("VsamplingFactor", "1");
            }
            metadata.setFromTree(format, tree);
            writer.write(null, new IIOImage(atlas, null, metadata), settings);
        } finally {
            writer.dispose();
        }
    }

}
