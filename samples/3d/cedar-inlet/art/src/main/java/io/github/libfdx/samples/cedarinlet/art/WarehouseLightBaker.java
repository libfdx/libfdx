package io.github.libfdx.samples.cedarinlet.art;

import io.github.libfdx.graphics.g3d.DiffuseProbeGrid;
import io.github.libfdx.samples.cedarinlet.world.Boathouse;
import io.github.libfdx.samples.cedarinlet.world.Warehouse;
import java.awt.image.BufferedImage;
import java.io.BufferedOutputStream;
import io.github.libfdx.samples.cedarinlet.world.WarehouseCharts;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;

/**
 * Diffuse radiosity on the Blender charts. Trace form factors once, then reuse
 * them for all skies and bounces. Values are linear irradiance divided
 * by pi. The charts contain sky and emitters only. The sun's first and second
 * diffuse bounces use separate paths relit against the current shadow map.
 */
public final class WarehouseLightBaker {
    private static final int SIZE = 2048, RAYS = 64;
    private static final float[][] SKY = {{.37f, .46f, .60f}, {.48f, .58f, .71f}, {.003f, .006f, .014f}};
    private static final String[] MAPS = {Warehouse.LIGHT, Warehouse.MORNING, Warehouse.NIGHT};
    // Octahedral captures in Blender coordinates. Keep the columns in
    // the same order as the projection boxes in warehouse.wgsl.
    private static final int TILE = 512;
    private static final V[] PROBES = {
            new V(0, 15.4f, 1.6f), new V(14.4f, 5.14f, 1.6f),
            new V(14.4f, 15.4f, 1.6f), new V(14.4f, 25.66f, 1.6f),
            new V(0, -16.8f, 1.6f)
    };

    public static void main(String[] args) throws IOException {
        Path folder = Path.of(args[0]);
        var charts = new WarehouseCharts(Files.readAllBytes(folder.resolve("warehouse.glb")));
        var faces = new Face[charts.count()];
        for (int i = 0; i < faces.length; i++) {
            charts.next();
            faces[i] = new Face(charts);
        }
        Node tree = new Node(faces.clone(), 0, faces.length);
        traceSunPaths(tree, folder.resolve(Path.of(Warehouse.TRANSFER).getFileName()));
        floorLighting(tree, folder.resolve(Path.of(Warehouse.CONTACT).getFileName()));
        // The exporter sorts by decreasing chart height. Interleave rows so a
        // single worker cannot end up with the entire floor and the roof.
        var rows = Arrays.stream(faces).flatMap(f -> IntStream.range(0, f.h).mapToObj(y -> new Row(f, y))).toList();
        int stripes = Math.max(1, Runtime.getRuntime().availableProcessors() * 8);
        IntStream.range(0, stripes).parallel().forEach(stripe -> {
            for (int i = stripe; i < rows.size(); i += stripes) rows.get(i).trace(tree);
        });
        System.out.println("Traced " + faces.length + " charts");
        fittingLight(faces, folder.resolve(Path.of(Warehouse.FITTING_LIGHT).getFileName()));
        var probes = new BufferedImage(PROBES.length * TILE, MAPS.length * TILE, BufferedImage.TYPE_INT_RGB);
        var volume = new BufferedImage(Warehouse.HALL_GRID.width(),
                MAPS.length * (Warehouse.HALL_GRID.rows() + Warehouse.CABIN_GRID.rows()), BufferedImage.TYPE_INT_RGB);
        for (int time = 0; time < MAPS.length; time++) {
            BufferedImage map = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
            int[] outgoing = new int[SIZE * SIZE];
            for (int channel = 0; channel < 3; channel++) {
                float[] radiance = new float[SIZE * SIZE], incoming = new float[radiance.length];
                float sky = SKY[time][channel];
                int component = channel;
                for (int bounce = 0; bounce < 3; bounce++) {
                    rows.parallelStream().forEach(row -> row.scatter(radiance, incoming, component));
                    rows.parallelStream().forEach(row -> row.gather(radiance, incoming, sky));
                }
                rows.parallelStream().forEach(row -> row.scatter(radiance, incoming, component));
                // Square root encoding keeps dark corners precise without requiring float image decoders.
                int shift = 16 - 8 * channel;
                for (Face f : faces) {
                    for (int y = 0; y < f.h; y++) {
                        for (int x = 0; x < f.w; x++) {
                            int i = f.first + y * SIZE + x;
                            int value = Math.min(255, (int) (127.5 * Math.sqrt(f.filter(incoming, x, y)) + .5));
                            // Keep near-field visibility separate from the denoised light.
                            // A 5x5 filter would wash out the contact of a shelf with a wall.
                            int ao = Math.round(255 * f.visibility[y * f.w + x]);
                            map.setRGB(i % SIZE, i / SIZE, map.getRGB(i % SIZE, i / SIZE) | value << shift | ao << 24);
                            outgoing[i] |= encode(radiance[i]) << shift;
                        }
                    }
                }
            }
            capture(tree, outgoing, probes, time);
            captureVolume(tree, outgoing, volume, time);
            String name = MAPS[time];
            ImageIO.write(map, "png", folder.resolve(Path.of(name).getFileName()).toFile());
        }
        ImageIO.write(probes, "png", folder.resolve(Path.of(Warehouse.PROBES).getFileName()).toFile());
        ImageIO.write(volume, "png", folder.resolve(Path.of(Warehouse.VOLUME).getFileName()).toFile());
    }

    // Small props have many one-texel faces. A shared lighting value at
    // each millimetre-grid corner avoids seams across those faces and lets
    // the runtime remove chart splits before indexing. Keep visibility of
    // the nearby fixtures separate from ambient and changing sunlight.
    private static final V[] BULBS = {
            new V(.538f, -15.09f, 2.15f), new V(-.788f, -14.191f, 1.365f),
            new V(2.35f, -16.26f, .95f), new V(-.741f, -15.073f, .68f),
            new V(15.80f, 2.893f, 1.62f), new V(18.30f, 8.14f, 1.62f),
            new V(-7.26f, 8.35f, 1.82f), new V(18.23f, 29.18f, 1.65f)
    };

    private static float lampVisibility(Node tree, Ray ray) {
        V p = ray.origin;
        float sum = 0, lit = 0;
        for (V bulb : BULBS) {
            V delta = bulb.minus(p);
            float d2 = delta.dot(delta);
            if (d2 > 5.76f || d2 < .0025f) continue;
            float weight = (1 - d2 / 5.76f) / (.09f + d2);
            sum += weight;
            // A small disk around each bulb softens penumbrae. Directions
            // stay unnormalised so that the target is at ray parameter one.
            for (int i = 0; i < 8; i++) {
                double a = i * 2.399963229728653;
                float r = .029f * (float) Math.sqrt(i + .5);
                V d = delta.add(new V(r * (float) Math.cos(a), r * (float) Math.sin(a), 0));
                if (ray.cast(tree, d) < 0 || ray.distance >= .985f || ray.surface.emissive) lit += weight * .125f;
            }
        }
        return sum == 0 ? 1 : lit / sum;
    }

    private static final class Corner {
        float ambient, lamp;
        int count;

        void add(Face f, int index) {
            ambient += f.visibility[index];
            lamp += f.lamp[index];
            count++;
        }

        void write(DataOutputStream out) throws IOException {
            out.writeByte(Math.round(255 * Math.clamp(ambient / count, 0f, 1f)));
            out.writeByte(Math.round(255 * Math.clamp(lamp / count, 0f, 1f)));
        }

    }

    private static long cornerKey(V p) {
        return (long) Math.round(p.x * 1000) << 32
                | (Math.round(p.y * 1000) & 65535L) << 16 | Math.round(p.z * 1000) & 65535L;
    }

    private static void fittingLight(Face[] faces, Path output) throws IOException {
        var samples = new HashMap<Long, Corner>();
        for (Face f : faces) {
            if (f.lamp == null) continue;
            samples.computeIfAbsent(cornerKey(f.a), k -> new Corner()).add(f, 0);
            samples.computeIfAbsent(cornerKey(f.a.add(f.ab)), k -> new Corner()).add(f, f.w - 1);
            samples.computeIfAbsent(cornerKey(f.a.add(f.ac)), k -> new Corner()).add(f, (f.h - 1) * f.w);
            if (f.panel) samples.computeIfAbsent(cornerKey(f.a.add(f.ab).add(f.ac)), k -> new Corner()).add(f, f.w * f.h - 1);
        }
        try (var out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(output)))) {
            out.writeInt(faces.length);
            for (Face f : faces) {
                if (f.lamp == null) continue;
                samples.get(cornerKey(f.a)).write(out);
                samples.get(cornerKey(f.a.add(f.ab))).write(out);
                samples.get(cornerKey(f.a.add(f.ac))).write(out);
                if (f.panel) samples.get(cornerKey(f.a.add(f.ab).add(f.ac))).write(out);
            }
        }
    }

    private static V probePosition(DiffuseProbeGrid grid, int col, int row, int layer) {
        return grid == Warehouse.CABIN_GRID ? new V(col * .4f - 3, row * .4f - 19.8f, layer * .35f + .175f)
                : new V(col - 9.5f, row - .1f, layer + .5f);
    }

    // Four-path groups contain three one-bounce paths and one two-bounce
    // path. Both quality levels use complete groups. The projection is
    // shared with relightFragment and spans 48 x 24 x 64 world metres.
    private static void traceSunPaths(Node tree, Path output) throws IOException {
        int count = Warehouse.HALL_GRID.count() + Warehouse.CABIN_GRID.count();
        int width = 12 * Warehouse.PATHS * 3;
        int height = (count + 11) / 12;
        int[] rgb = new int[width * height];
        IntStream.range(0, count).parallel().forEach(i -> {
            boolean cabin = i >= Warehouse.HALL_GRID.count();
            var grid = cabin ? Warehouse.CABIN_GRID : Warehouse.HALL_GRID;
            int index = cabin ? i - Warehouse.HALL_GRID.count() : i;
            int col = index % grid.columns(), row = index / grid.width(), layer = index % grid.width() / grid.columns();
            V start = probePosition(grid, col, row, layer);
            var ray = new Ray();
            var random = new java.util.SplittableRandom(8321L + i);
            double rotation = random.nextDouble(2 * Math.PI);
            for (int j = 0; j < Warehouse.PATHS; j++) {
                // Interleaved spherical spirals keep the cheaper prefix uniform.
                double z = 1 - 2 * ((j % 24) + random.nextDouble()) / 24;
                double r = Math.sqrt(1 - z * z), a = rotation + j * 2.399963229728653;
                V d = new V((float) (r * Math.cos(a)), (float) (r * Math.sin(a)), (float) z);
                ray.origin = start;
                V energy = new V(1, 1, 1);
                for (int depth = j % 4 == 3 ? 2 : 1; depth > 0; depth--) {
                    if (ray.cast(tree, d) < 0 || ray.surface.emissive) break;
                    Face f = ray.surface;
                    V p = ray.origin.add(d.mul(ray.distance));
                    if (cabin != (p.y < -10)) break;
                    V n = f.n.dot(d) > 0 ? f.n.mul(-1) : f.n;
                    energy = energy.product(new V(f.albedo[0], f.albedo[1], f.albedo[2]));
                    if (depth == 1) {
                        writePath(rgb, 3 * (i * Warehouse.PATHS + j), p, n, energy, cabin);
                        break;
                    }
                    ray.origin = p.add(n.mul(.008f));
                    float u = (float) random.nextDouble();
                    double theta = random.nextDouble(2 * Math.PI);
                    d = f.tangent.mul((float) Math.cos(theta)).add(f.bitangent.mul((float) Math.sin(theta)))
                            .mul((float) Math.sqrt(u)).add(n.mul((float) Math.sqrt(1 - u)));
                }
            }
        });
        var atlas = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        atlas.setRGB(0, 0, width, height, rgb, 0, width);
        ImageIO.write(atlas, "png", output.toFile());
    }

    private static void writePath(int[] pixels, int offset, V p, V n, V energy, boolean cabin) {
        float x = Warehouse.X - p.x, y = Warehouse.FLOOR + p.z, z = Warehouse.FRONT + p.y;
        float nx = -n.x, nz = n.y;
        if (cabin) {
            var point = Boathouse.world(p.x - 7, 1.64 + p.z, -24 - p.y);
            var end = Boathouse.world(p.x + n.x - 7, 1.64, -24 - p.y - n.y);
            x = (float) point.x();
            y = (float) point.y();
            z = (float) point.z();
            nx = (float) end.x() - x;
            nz = (float) end.z() - z;
        }
        DiffuseProbeGrid.encodePath(pixels, offset, (x + 46) / 48, (y + 2) / 24, (z + 16) / 64,
                nx, n.z, nz, energy.x, energy.y, energy.z);
    }

    // The sky and sun atlases share probe locations. Average incident
    // radiance in linear space before repacking it.
    private static void captureVolume(Node tree, int[] outgoing, BufferedImage atlas, int time) {
        V[] directions = new V[96];
        for (int i = 0; i < directions.length; i++) {
            double z = 1 - (i + .5) * 2 / directions.length, r = Math.sqrt(1 - z * z);
            double angle = i * 2.399963229728653;
            directions[i] = new V((float) (r * Math.cos(angle)), (float) (r * Math.sin(angle)), (float) z);
        }
        int width = atlas.getWidth();
        int height = atlas.getHeight() / MAPS.length;
        int[] pixels = new int[height * width];
        IntStream.range(0, height).parallel().forEach(y -> {
            Ray ray = new Ray();
            float[] sky = SKY[time];
            boolean cabin = y >= Warehouse.HALL_GRID.rows();
            var grid = cabin ? Warehouse.CABIN_GRID : Warehouse.HALL_GRID;
            for (int x = 0; x < grid.width(); x++) {
                ray.origin = probePosition(grid, x % grid.columns(), y % Warehouse.HALL_GRID.rows(), x / grid.columns());
                float red = 0, green = 0, blue = 0;
                for (V d : directions) {
                    int hit = ray.cast(tree, d);
                    if (hit < 0) {
                        float light = d.z < 0 ? .23f : 2.8f - 1.55f * d.z;
                        red += sky[0] * light;
                        green += sky[1] * light;
                        blue += sky[2] * light;
                    } else {
                        int c = outgoing[hit];
                        red += decode(c >> 16);
                        green += decode(c >> 8);
                        blue += decode(c);
                    }
                }
                pixels[y * width + x] = encode(red / directions.length) << 16
                        | encode(green / directions.length) << 8 | encode(blue / directions.length);
            }
        });
        atlas.setRGB(0, time * height, width, height, pixels, 0, width);
    }

    private static float decode(int value) {
        float v = (value & 255) / 90f;
        return v * v;
    }

    private static int encode(float radiance) {
        return Math.min(255, Math.round(90 * (float) Math.sqrt(radiance)));
    }

    // Capture the visible outgoing radiance, including the actual trusses,
    // machinery, broken window bars and emitters. A miss sees the sky or ground.
    private static void capture(Node tree, int[] outgoing, BufferedImage atlas, int time) {
        int width = atlas.getWidth();
        int[] pixels = new int[TILE * width];
        IntStream.range(0, TILE).parallel().forEach(y -> {
            Ray ray = new Ray();
            for (int x = 0; x < TILE; x++) {
                float u = (x + .5f) * (2f / TILE) - 1;
                float v = (y + .5f) * (2f / TILE) - 1;
                float z = 1 - Math.abs(u) - Math.abs(v);
                V d = z >= 0 ? new V(u, v, z)
                        : new V(Math.copySign(1 - Math.abs(v), u), Math.copySign(1 - Math.abs(u), v), z);
                d = d.unit();
                float scale = d.z < 0 ? .23f : 2.8f - 1.55f * d.z;
                float[] sky = SKY[time];
                int outside = encode(sky[0] * scale) << 16 | encode(sky[1] * scale) << 8 | encode(sky[2] * scale);
                for (int room = 0; room < PROBES.length; room++) {
                    ray.origin = PROBES[room];
                    int hit = ray.cast(tree, d);
                    pixels[y * width + room * TILE + x] = hit < 0 ? outside : outgoing[hit];
                }
            }
        });
        atlas.setRGB(0, time * TILE, width, TILE, pixels, 0, width);
    }

    // The slab has its own 3 cm grid. Directional sky and diffuse lighting
    // stay on the triangle charts. A second visibility term catches small
    // objects (chair legs, debris) and the penumbra from each long fixture.
    private static void floorLighting(Node tree, Path path) throws IOException {
        int size = 1024, samples = 12;
        float[] contact = new float[size * size], lamp = new float[size * size];
        IntStream.range(0, size).parallel().forEach(y -> {
            Ray ray = new Ray();
            for (int x = 0; x < size; x++) {
                int j = y * size + x;
                V p = new V((x + .5f) * 40 / size - 10, (y + .5f) / 32 - .6f, .003f);
                ray.origin = p;
                boolean wing = p.x > 8.75f;
                V fixture = wing
                        ? p.y < 10.28 ? new V(14.075f, 3.718f, 3.99f)
                        : p.y < 20.51 ? new V(15.37f, 17.996f, 3.99f) : new V(13.41f, 27.291f, 3.99f)
                        : new V(4.01f, p.y < 15.4 ? 6.6f : 24.2f, 5.19f);
                double rotation = 2.399963229728653 * j;
                for (int k = 0; k < samples; k++) {
                    double angle = rotation + k * 2.399963229728653;
                    double t = (k + .5) / samples;
                    V dir = new V((float) (Math.cos(angle) * Math.sqrt(t)),
                            (float) (Math.sin(angle) * Math.sqrt(t)), (float) Math.sqrt(1 - t));
                    ray.cast(tree, dir);
                    contact[j] += Math.min(1, ray.distance / .62f) / samples;
                    if (k % 3 == 0) {
                        V end = fixture.add(new V((wing ? 1.56f : .17f) * ((k + 1.5f) / samples - .5f), 0, 0));
                        ray.cast(tree, end.minus(p));
                        if (ray.distance >= 1) lamp[j] += 3f / samples;
                    }
                }
            }
        });
        var map = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        for (int y = 1; y < size - 1; y++) {
            for (int x = 1; x < size - 1; x++) {
                float ao = 0, visibility = 0;
                for (int r = y - 1; r <= y + 1; r++) for (int c = x - 1; c <= x + 1; c++) {
                    float weight = (2 - Math.abs(x - c)) * (2 - Math.abs(y - r)) / 16f;
                    ao += weight * contact[r * size + c];
                    visibility += weight * lamp[r * size + c];
                }
                map.setRGB(x, y, Math.round(255 * ao) << 16 | Math.round(255 * visibility) << 8);
            }
        }
        ImageIO.write(map, "png", path.toFile());
    }

    private record Row(Face face, int y) {
        void trace(Node tree) {
            Face f = face;
            Ray ray = new Ray();
            for (int x = 0; x < f.w; x++) {
                int j = y * f.w + x;
                // Stay a few mm inside the chart, even for texels on an edge.
                float v = f.h == 1 ? (f.panel ? .5f : 1f / 3) : (float) y / (f.h - 1);
                float end = f.panel ? 1 : 1 - v;
                float u = f.w == 1 ? end / 2 : Math.clamp((float) x / (f.w - 1) - v * f.skew, 0, end);
                V p = f.a.add(f.ab.mul(u)).add(f.ac.mul(v));
                V toCenter = f.center.minus(p);
                ray.origin = p.add(toCenter.mul(Math.min(.15f, .014f / (toCenter.length() + .001f)))).add(f.n.mul(f.lamp == null ? .008f : .0015f));
                // Keep broad contact shadows on the supporting desks and
                // shelves. Fine props carry the fixture term at their corners.
                float light = lampVisibility(tree, ray);
                if (f.lamp != null) f.lamp[j] = light;
                // A low discrepancy cosine hemisphere, independently rotated at each texel.
                double offset = (f.first + x + y * SIZE) * 2.399963229728653;
                for (int i = 0; i < f.samples; i++) {
                    float t = (i + .5f) / f.samples;
                    double angle = offset + i * 2.399963229728653;
                    V d = f.tangent.mul((float) Math.cos(angle)).add(f.bitangent.mul((float) Math.sin(angle)))
                            .mul((float) Math.sqrt(t)).add(f.n.mul((float) Math.sqrt(1 - t)));
                    int hit = ray.cast(tree, d);
                    f.hits[j * f.samples + i] = hit;
                    f.visibility[j] += Math.min(1, .24f + ray.distance * 2.15f) / f.samples;
                    if (hit < 0) f.sky[j] += .16f + .84f * Math.max(0, d.z);
                }
                if (f.lamp == null) f.visibility[j] *= .47f + .53f * light;
            }
        }

        void scatter(float[] radiance, float[] incoming, int component) {
            Face f = face;
            for (int x = 0; x < f.w; x++) {
                int k = f.first + y * SIZE + x;
                radiance[k] = f.albedo[component] * (f.emissive ? 5 : incoming[k]);
            }
        }

        void gather(float[] radiance, float[] incoming, float sky) {
            Face f = face;
            for (int x = 0; x < f.w; x++) {
                int j = y * f.w + x;
                float sum = sky * f.sky[j];
                int start = j * f.samples;
                for (int i = start; i < start + f.samples; i++) {
                    int hit = f.hits[i];
                    if (hit >= 0) sum += radiance[hit];
                }
                incoming[f.first + y * SIZE + x] = sum / f.samples;
            }
        }

    }

    private static final class Face {
        final V a, ab, ac, n, tangent, bitangent, center, min, max;
        final float skew;
        final int first, w, h, samples;
        final float[] albedo = new float[3], sky, visibility, lamp;
        final boolean emissive, panel;
        final int[] hits;

        Face(WarehouseCharts in) {
            int paint = in.paint();
            panel = paint < 0;
            emissive = ((paint >>> 24) & 127) == 4;
            for (int k = 0; k < 3; k++)
                albedo[k] = (float) Math.pow((paint >> (16 - k * 8) & 255) / 255., 2.2);
            a = read(in, 0);
            int x = in.texel(0, 0) / 16, y = in.texel(0, 1) / 16;
            V b = read(in, 1);
            w = in.texel(1, 0) / 16 - x + 1;
            V c = read(in, 2);
            float u = in.texel(2, 0) / 16f - x - .5f;
            h = in.texel(2, 1) / 16 - y + 1;
            skew = w == 1 ? 0 : u / (w - 1);
            first = y * SIZE + x;
            ab = b.minus(a);
            ac = c.minus(a);
            V opposite = panel ? b.add(ac) : a;
            center = panel ? b.add(c).mul(.5f) : a.add(b).add(c).mul(1f / 3);
            min = a.min(b).min(c).min(opposite);
            max = a.max(b).max(c).max(opposite);
            n = ab.cross(ac).unit();
            tangent = ab.unit();
            bitangent = n.cross(tangent);
            samples = w * h == 1 ? RAYS / 2 : RAYS;
            hits = new int[w * h * samples];
            sky = new float[w * h];
            visibility = new float[w * h];
            lamp = Warehouse.isFitting(50 + ((paint >>> 24) & 127)) ? new float[w * h] : null;
        }

        private static V read(WarehouseCharts input, int corner) {
            return new V(input.coordinate(corner, 0) * .001f, input.coordinate(corner, 1) * .001f,
                    input.coordinate(corner, 2) * .001f);
        }

        float filter(float[] light, int x, int y) {
            float total = 0, weight = 0;
            for (int r = Math.max(0, y - 2); r <= Math.min(h - 1, y + 2); r++) {
                for (int c = Math.max(0, x - 2); c <= Math.min(w - 1, x + 2); c++) {
                    float k = (3 - Math.abs(c - x)) * (3 - Math.abs(r - y));
                    total += k * light[first + r * SIZE + c];
                    weight += k;
                }
            }
            return total / weight;
        }

        void intersect(Ray ray) {
            V p = ray.dir.cross(ac);
            float det = ab.dot(p);
            if (Math.abs(det) < 1e-9f) return;
            V t = ray.origin.minus(a);
            float u = t.dot(p) / det;
            if (u < 0 || u > 1) return;
            V q = t.cross(ab);
            float v = ray.dir.dot(q) / det;
            if (v < 0 || v > (panel ? 1 : 1 - u)) return;
            float d = ac.dot(q) / det;
            if (d < .0001f || d >= ray.distance) return;
            ray.distance = d;
            ray.surface = this;
            ray.hit = first + Math.round((u + skew * v) * (w - 1)) + SIZE * Math.round(v * (h - 1));
        }

    }

    private static final class Ray {
        V origin, dir, inverse;
        Face surface;
        int hit;
        float distance;

        int cast(Node tree, V direction) {
            hit = -1;
            distance = Float.MAX_VALUE;
            dir = direction;
            inverse = new V(1 / dir.x, 1 / dir.y, 1 / dir.z);
            tree.trace(this);
            return hit;
        }

    }

    private static final class Node {
        final V min, max;
        final Node left, right;
        final Face[] leaves;
        final int axis;

        Node(Face[] faces, int first, int end) {
            V low = faces[first].min, high = faces[first].max;
            for (int i = first + 1; i < end; i++) {
                low = low.min(faces[i].min);
                high = high.max(faces[i].max);
            }
            min = low;
            max = high;
            V span = max.minus(min);
            axis = span.x > span.y && span.x > span.z ? 0 : span.y > span.z ? 1 : 2;
            if (end - first <= 6) {
                leaves = Arrays.copyOfRange(faces, first, end);
                left = right = null;
            } else {
                leaves = null;
                Arrays.sort(faces, first, end, Comparator.comparingDouble(f -> f.center.get(axis)));
                int mid = (first + end) >>> 1;
                left = new Node(faces, first, mid);
                right = new Node(faces, mid, end);
            }
        }

        void trace(Ray ray) {
            V a = min.minus(ray.origin).product(ray.inverse);
            V b = max.minus(ray.origin).product(ray.inverse);
            V lo = a.min(b), hi = a.max(b);
            float entry = Math.max(lo.x, Math.max(lo.y, lo.z));
            float exit = Math.min(hi.x, Math.min(hi.y, hi.z));
            if (entry > exit || exit < 0 || entry >= ray.distance) return;
            if (leaves != null) {
                for (Face f : leaves) f.intersect(ray);
            } else if (ray.dir.get(axis) > 0) {
                left.trace(ray);
                right.trace(ray);
            } else {
                right.trace(ray);
                left.trace(ray);
            }
        }

    }

    private record V(float x, float y, float z) {
        float get(int i) {
            return i == 0 ? x : i == 1 ? y : z;
        }

        float dot(V v) {
            return x * v.x + y * v.y + z * v.z;
        }

        float length() {
            return (float) Math.sqrt(dot(this));
        }

        V unit() {
            return mul(1 / Math.max(.0000001f, length()));
        }

        V mul(float k) {
            return new V(x * k, y * k, z * k);
        }

        V product(V v) {
            return new V(x * v.x, y * v.y, z * v.z);
        }

        V cross(V v) {
            return new V(y * v.z - z * v.y, z * v.x - x * v.z, x * v.y - y * v.x);
        }

        V add(V v) {
            return new V(x + v.x, y + v.y, z + v.z);
        }

        V minus(V v) {
            return new V(x - v.x, y - v.y, z - v.z);
        }

        V min(V v) {
            return new V(Math.min(x, v.x), Math.min(y, v.y), Math.min(z, v.z));
        }

        V max(V v) {
            return new V(Math.max(x, v.x), Math.max(y, v.y), Math.max(z, v.z));
        }

    }

}
