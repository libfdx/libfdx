package io.github.libfdx.samples.cedarinlet.art;

import io.github.libfdx.graphics.g3d.DiffuseProbeGrid;
import io.github.libfdx.samples.cedarinlet.art.BakeGeometry.Node;
import io.github.libfdx.samples.cedarinlet.art.BakeGeometry.V;
import io.github.libfdx.samples.cedarinlet.world.Boathouse;
import io.github.libfdx.samples.cedarinlet.world.Warehouse;
import io.github.libfdx.samples.cedarinlet.world.WarehouseCharts;
import java.awt.image.BufferedImage;
import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;

import static io.github.libfdx.samples.cedarinlet.art.BakeGeometry.filterFloor;
import static io.github.libfdx.samples.cedarinlet.art.BakeGeometry.floorRay;

/**
 * Diffuse radiosity on the Blender charts. Trace form factors once, then reuse
 * them for all skies and bounces. Values are linear irradiance divided
 * by pi. The charts contain sky and emitters only. The sun's first and second
 * diffuse bounces use separate paths relit against the current shadow map.
 */
public final class WarehouseLightBaker {
    private static final int SIZE = 2048, RAYS = 64;
    private static final float[][] SKY = {{.37f, .46f, .60f}, {.48f, .58f, .71f}, {.003f, .006f, .014f}};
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
        var probes = new BufferedImage(PROBES.length * TILE, SKY.length * TILE, BufferedImage.TYPE_INT_RGB);
        var volume = new BufferedImage(Warehouse.HALL_GRID.width(),
                SKY.length * (Warehouse.HALL_GRID.rows() + Warehouse.CABIN_GRID.rows()), BufferedImage.TYPE_INT_RGB);
        // The tour fades from afternoon to night. Both charts must be accessible
        // from one binding, with each chart retaining its full resolution.
        var cycle = new BufferedImage(SIZE, 2 * SIZE, BufferedImage.TYPE_INT_ARGB);
        float[] bulbs = new float[SIZE * SIZE];
        for (int time = 0; time < SKY.length; time++) {
            BufferedImage map = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
            int[] outgoing = new int[SIZE * SIZE];
            for (int channel = 0; channel < 3; channel++) {
                float[] radiance = new float[SIZE * SIZE], incoming = new float[radiance.length];
                float sky = SKY[time][channel];
                int component = channel;
                float power = time == 2 ? 5 : 3.8f;
                for (int bounce = 0; bounce < 3; bounce++) {
                    rows.parallelStream().forEach(row -> row.scatter(radiance, incoming, component, power));
                    rows.parallelStream().forEach(row -> row.gather(radiance, incoming, sky));
                }
                rows.parallelStream().forEach(row -> row.scatter(radiance, incoming, component, power));
                // The direct fixture contribution is evaluated by workshopLamp.
                // Keep diffuse bounces and the complete outgoing radiance for
                // reflections, but do not add a second, sparsely sampled bulb.
                for (Face f : faces) {
                    if (!f.emissive) continue;
                    for (int y = 0; y < f.h; y++) {
                        int i = f.first + y * SIZE;
                        System.arraycopy(radiance, i, bulbs, i, f.w);
                    }
                }
                rows.parallelStream().forEach(row -> row.subtractDirect(incoming, bulbs));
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
            if (time == 1) {
                ImageIO.write(map, "png", folder.resolve(Path.of(Warehouse.MORNING).getFileName()).toFile());
            } else {
                cycle.getRaster().setRect(0, time == 0 ? 0 : SIZE, map.getRaster());
            }
        }
        ImageIO.write(cycle, "png", folder.resolve(Path.of(Warehouse.LIGHT).getFileName()).toFile());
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

    // A small disk around each bulb softens penumbrae. Directions stay
    // unnormalised so that the target is at ray parameter one.
    private static boolean seesBulb(Node tree, Ray ray, V delta, int i) {
        double a = i * 2.399963229728653;
        float r = .029f * (float) Math.sqrt(i + .5);
        V d = delta.add(new V(r * (float) Math.cos(a), r * (float) Math.sin(a), 0));
        return ray.cast(tree, d) < 0 || ray.distance >= .985f || ray.surface.emissive;
    }

    private static float lampVisibility(Node tree, Ray ray) {
        V p = ray.origin;
        float sum = 0, lit = 0;
        for (V bulb : BULBS) {
            V delta = bulb.minus(p);
            float d2 = delta.dot(delta);
            if (d2 > 5.76f || d2 < .0025f) continue;
            float weight = (1 - d2 / 5.76f) / (.09f + d2);
            sum += weight;
            for (int i = 0; i < 8; i++) {
                if (seesBulb(tree, ray, delta, i)) lit += weight * .125f;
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

    // The same opening should admit the same radiance to a painted wall,
    // a small fitting and its reflection. The dominant view through a
    // vertical window is the bright horizon and darker ground below.
    private static float outsideLight(float elevation) {
        // The lowest elevation band looks across terrain and tree cover.
        // Use a smooth horizon to keep the radiance continuous at eye level.
        float edge = Math.clamp((elevation + .025f) / .135f, 0, 1);
        return .42f + (2.82f - 1.88f * elevation) * edge * edge * (3 - 2 * edge);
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
        int height = atlas.getHeight() / SKY.length;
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
                        float light = outsideLight(d.z);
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
                float scale = outsideLight(d.z);
                float[] sky = SKY[time];
                int outside = encode(sky[0] * scale) << 16 | encode(sky[1] * scale) << 8 | encode(sky[2] * scale);
                for (int room = 0; room < PROBES.length; room++) {
                    ray.origin = PROBES[room];
                    int hit = ray.cast(tree, d);
                    int color = hit < 0 ? outside : outgoing[hit];
                    // Keep the soot on the door in the reflection. The shader
                    // intersects the actual aperture for the moving coals. The
                    // diffuse bounces and probe volume still use the hot face.
                    if (room == 4 && hit >= 0 && ray.surface.emissive && ray.surface.albedo[2] < .036f)
                        color = encode(.009f) << 16 | encode(.004f) << 8 | encode(.003f);
                    pixels[y * width + room * TILE + x] = color;
                }
            }
        });
        atlas.setRGB(0, time * TILE, width, TILE, pixels, 0, width);
    }

    // Downward power of the first four BULBS in the order used by workshopLamp.
    private static final float[] CABIN_POWER = {1.74f, .393f, .26f, .156f};

    private static final V DOWN = new V(0, 0, -1);

    // The slab and loose paper share the floor atlas. Start above the curled
    // edges but below the furniture. Keep contact (red) at floor level even
    // where the lighting receiver (green) needs to move up onto a fragment.
    private static void freightFloor(Node tree, int size, float[] contact, float[] lamp) {
        int samples = 12;
        IntStream.range(0, size).parallel().forEach(y -> {
            Ray ray = new Ray();
            FloorLight light = new FloorLight();
            for (int x = 0; x < size; x++) {
                int j = y * size + x;
                V p = new V((x + .5f) * 40 / size - 10, (y + .5f) / 32 - .6f, .007f);
                ray.origin = p;
                double rotation = 2.399963229728653 * j;
                float open = 0;
                for (int k = 0; k < samples; k++) {
                    ray.cast(tree, floorRay(rotation, k, samples));
                    contact[j] += Math.min(1, ray.distance / .62f) / samples;
                    open += Math.min(1, ray.distance / 2.5f) / samples;
                }
                // Avoid lighting the chips from inside. Tall legs and rails
                // still cast onto the slab.
                if (contact[j] < .995f) {
                    ray.origin = new V(p.x, p.y, .2f);
                    ray.cast(tree, DOWN);
                    float height = .2f - ray.distance;
                    if (height > p.z && ray.surface.max.z < .2f && ray.surface.n.z > .65f) {
                        ray.origin = new V(p.x, p.y, height + .003f);
                        open = 0;
                        for (int k = 0; k < samples; k++) {
                            ray.cast(tree, floorRay(rotation, k, samples));
                            open += Math.min(1, ray.distance / 2.5f) / samples;
                        }
                    } else {
                        ray.origin = p;
                    }
                }
                lamp[j] = light.visibility(tree, ray, open);
            }
        });
    }

    // Estimate the fraction of irradiance reaching an upward receiver.
    // Use the ceiling and task light weights from warehouse.wgsl. Direct
    // beams see each fixture, reflected light sees the surrounding room.
    private static final class FloorLight {
        private static final V OFFICE = new V(14.075f, 3.718f, 4.09f);
        private static final V PUMP = new V(15.37f, 18, 4.09f);
        private static final V STORE = new V(13.41f, 27.29f, 4.09f);
        private static final V FRONT = new V(4.01f, 6.6f, 5.4f);
        private static final V BACK = new V(4.01f, 24.2f, 5.4f);
        private float received, total;

        float visibility(Node tree, Ray ray, float open) {
            V p = ray.origin;
            received = total = 0;
            if (p.x > 8.75f) {
                bay(tree, ray, p.y < 10.285f ? OFFICE : p.y > 20.515f ? STORE : PUMP, 1.56f, open);
                if (p.x > 14 && p.y < 10.28f) {
                    V d = BULBS[p.y < 5.5f ? 4 : 5].minus(p);
                    float cone = smooth(.28f, .91f, (.53f * d.x + .848f * d.z) / d.length());
                    task(tree, ray, d, .53f * cone * smooth(0, .85f, Math.min(p.x - 14, 10.28f - p.y)));
                } else if (p.x > 15 && p.y > 24) {
                    task(tree, ray, BULBS[7].minus(p), .52f * smooth(0, 1, Math.min(p.x - 15, p.y - 24)));
                }
            } else {
                bay(tree, ray, FRONT, .17f, open);
                bay(tree, ray, BACK, .17f, open);
                if (p.x < -4 && p.y < 11) {
                    task(tree, ray, BULBS[6].minus(p), .64f * smooth(0, 1, Math.min(-4 - p.x, 11 - p.y)));
                }
            }
            return Math.clamp(received / total, 0f, 1f);
        }

        private static float smooth(float lo, float hi, float x) {
            float a = Math.clamp((x - lo) / (hi - lo), 0f, 1f);
            return a * a * (3 - 2 * a);
        }

        private void bay(Node tree, Ray ray, V center, float span, float open) {
            V d = center.minus(ray.origin);
            float r2 = d.dot(d), cosine = d.z / d.length();
            float beam = 3.5f * cosine * smooth(-.12f, .92f, cosine) / (1 + r2);
            float wrap = .861f / (9 + r2);
            total += beam + wrap;
            float seen = 0;
            for (int k = 0; k < 8; k++) {
                V target = d.add(new V(span * ((k + .5f) / 8 - .5f), 0, 0));
                if (ray.cast(tree, target) < 0 || ray.distance >= .976f || ray.surface.emissive) seen += .125f;
            }
            received += beam * seen + wrap * (seen + (1 - seen) * open);
        }

        private void task(Node tree, Ray ray, V d, float power) {
            if (power <= 0) return;
            float r2 = d.dot(d), wrap = .13f / (1 + r2);
            float weight = power * (d.z / d.length() + wrap) / ((1 + wrap) * (.072f + r2));
            total += weight;
            for (int i = 0; i < 8; i++) {
                if (seesBulb(tree, ray, d, i)) received += weight * .125f;
            }
        }

    }

    // Offsets on the contact texture, then origin and extent in the cabin's
    // local XZ plane. Height is measured from the floor, above the wood,
    // cloth or tile so a receiver never casts a shadow on itself.
    private record Receiver(int x, int y, int width, int height, float left, float front, float across,
                            float depth, float heightAboveFloor) {}

    private static final Receiver DINING_TABLE = new Receiver(0, 1024, 320, 256, 1.6f, 2.62f, 1.2f, 1.8f, .792f);

    private static void cabinContact(Node tree, BufferedImage map, Receiver patch, boolean redGreen) {
        int width = patch.width, height = patch.height;
        float[] contact = new float[width * height], lamp = new float[contact.length];
        boolean floor = patch.y == 0;
        int rays = floor ? 20 : 40;
        IntStream.range(0, height).parallel().forEach(y -> {
            Ray ray = new Ray();
            for (int x = 0; x < width; x++) {
                int j = y * width + x;
                float across = patch.left + (x + .5f) * patch.across / width;
                float depth = patch.front + (y + .5f) * patch.depth / height;
                // Sample 2 mm above the supporting surface. The runner adds
                // 4 mm only in the centre, beside the book on the bare boards.
                boolean cloth = patch == DINING_TABLE && across >= 1.96f && across <= 2.418f
                        && depth >= 2.7075f && depth <= 4.3305f;
                // The loose yarn at each end is only 2 to 4 mm thick.
                // Sample the boards below it, and lift the origin only over
                // the actual 14 mm pile, with room for its rolled edges.
                boolean pile = floor && across >= -1.0f && across <= .70f
                        && depth >= 2.547f && depth <= 5.013f;
                float receiver = patch.heightAboveFloor + (cloth ? .004f : 0);
                V p = new V(across, depth - 20, pile ? .017f : receiver);
                ray.origin = p;
                double phase = j * 2.399963229728653;
                for (int k = 0; k < rays; k++) {
                    ray.cast(tree, floorRay(phase, k, rays));
                    contact[j] += Math.min(1, ray.distance / (floor ? .33f : .11f)) / rays;
                }
                // Combine the visible fraction of each shade with its share
                // of the direct light on this horizontal receiver.
                float flux = 0;
                for (int i = 0; i < CABIN_POWER.length; i++) {
                    V d = BULBS[i].minus(p);
                    if (d.z <= 0) continue;
                    float distance2 = d.dot(d), cosine = d.z / (float) Math.sqrt(distance2);
                    float weight = CABIN_POWER[i] * cosine / (.072f + distance2);
                    flux += weight;
                    int samples = floor ? (i == 0 ? 9 : 4) : 24;
                    for (int k = 0; k < samples; k++) {
                        double a = phase + k * 2.399963229728653;
                        float r = (i == 0 ? .135f : .065f) * (float) Math.sqrt((k + .5) / samples);
                        V dir = d.add(new V(r * (float) Math.cos(a), r * (float) Math.sin(a), 0));
                        if (ray.cast(tree, dir) < 0 || ray.surface.emissive || ray.distance > .955f) {
                            lamp[j] += weight / samples;
                        }
                    }
                }
                lamp[j] = flux > 0 ? lamp[j] / flux : 1;
            }
        });
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int ambient = Math.round(255 * filterFloor(contact, width, height, x, y));
                // Leave diffuse fill below occluders. Keep alpha nonzero
                // through image decoders that premultiply on load.
                int glow = 32 + Math.round(223 * filterFloor(lamp, width, height, x, y));
                int offsetX = patch.x + x, offsetY = patch.y + y;
                int combined = redGreen ? 0xff0000ff | ambient << 16 | glow << 8
                        : (map.getRGB(offsetX, offsetY) & 0xffff00) | ambient | glow << 24;
                map.setRGB(offsetX, offsetY, combined);
            }
        }
    }

    // One strip below the floors. RG covers the counter. BA covers the
    // dining and bedside tables, two stoneware shelves and the hearth.
    private static void furnishings(Node tree, BufferedImage map) {
        cabinContact(tree, map, new Receiver(0, 1024, 1024, 256, -1.12f, 5.42f, 4, 1, .944f), true);
        cabinContact(tree, map, DINING_TABLE, false);
        cabinContact(tree, map, new Receiver(320, 1024, 192, 192, -1.12f, 4.6f, .75f, .75f, .519f), false);
        cabinContact(tree, map, new Receiver(512, 1024, 512, 64, -1.12f, 5.86f, 4, .5f, 1.780f), false);
        cabinContact(tree, map, new Receiver(512, 1088, 512, 64, -1.12f, 5.86f, 4, .5f, 2.235f), false);
        cabinContact(tree, map, new Receiver(512, 1152, 256, 128, -2.25f, 1.72f, 1.2f, 1, .077f), false);
    }

    private static void floorLighting(Node tree, Path path) throws IOException {
        int size = 1024;
        float[] contact = new float[size * size], lamp = new float[size * size];
        freightFloor(tree, size, contact, lamp);
        var map = new BufferedImage(size, size + 256, BufferedImage.TYPE_INT_ARGB);
        for (int y = 1; y < size - 1; y++) {
            for (int x = 1; x < size - 1; x++) {
                int ambient = Math.round(255 * filterFloor(contact, size, size, x, y));
                int glow = Math.round(255 * filterFloor(lamp, size, size, x, y));
                map.setRGB(x, y, ambient << 16 | glow << 8);
            }
        }
        cabinContact(tree, map, new Receiver(0, 0, size, size, -3, 0, 6, 6.4f, .001f), false);
        furnishings(tree, map);
        ImageIO.write(map, "png", path.toFile());
    }

    private record Row(Face face, int y) {
        void trace(Node tree) {
            Face f = face;
            Ray ray = new Ray();
            // Anchor the sample sequence to the physical surface. Repacking a
            // chart after an edit in another room must not change its lighting.
            long phase = cornerKey(f.center) * 0x9e3779b97f4a7c15L;
            double rotation = (phase >>> 11) * 0x1.0p-53 * (2 * Math.PI);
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
                // Neighbours must not repeat the same rays one step farther
                // along the spiral. Interleave one cosine hemisphere across
                // the footprint of the chart filter. Narrow strips and edges
                // still need independent, well-distributed sets.
                boolean tile = f.w >= 8 && f.h >= 8;
                int cell = tile ? x % 4 + y % 4 * 4 : 0;
                int stride = tile ? 16 : 1;
                double offset = rotation + (tile ? cell * 2.399963229728653
                        : (x * .754877666 + y * .569840296) * (2 * Math.PI));
                for (int i = 0; i < f.samples; i++) {
                    float t = (i + (cell + .5f) / stride) / f.samples;
                    double angle = offset + i * (stride * 2.399963229728653);
                    V d = f.tangent.mul((float) Math.cos(angle)).add(f.bitangent.mul((float) Math.sin(angle)))
                            .mul((float) Math.sqrt(t)).add(f.n.mul((float) Math.sqrt(1 - t)));
                    int hit = ray.cast(tree, d);
                    f.hits[j * f.samples + i] = hit;
                    f.visibility[j] += Math.min(1, .24f + ray.distance * 2.15f) / f.samples;
                    if (hit < 0) f.sky[j] += outsideLight(d.z);
                }
                if (f.lamp == null) f.visibility[j] *= .47f + .53f * light;
            }
        }

        void scatter(float[] radiance, float[] incoming, int component, float power) {
            Face f = face;
            // Dusk raises the lights in the cabin. The porch and the hot
            // coals behind the oven door maintain their own light levels.
            // The firebox is tagged by blue < .22 in sRGB in freightLight.
            boolean lamp = f.center.y > -20 && f.center.y < -10 && f.albedo[2] >= .036f;
            float emission = lamp ? power : 5;
            for (int x = 0; x < f.w; x++) {
                int k = f.first + y * SIZE + x;
                radiance[k] = f.albedo[component] * (f.emissive ? emission : incoming[k]);
            }
        }

        void subtractDirect(float[] incoming, float[] bulbs) {
            Face f = face;
            for (int x = 0; x < f.w; x++) {
                int start = (y * f.w + x) * f.samples;
                float sum = 0;
                for (int i = start; i < start + f.samples; i++) {
                    int hit = f.hits[i];
                    if (hit >= 0) sum += bulbs[hit];
                }
                int index = f.first + y * SIZE + x;
                incoming[index] = Math.max(0, incoming[index] - sum / f.samples);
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

    private static final class Face extends BakeGeometry.Facet {
        final V n, tangent, bitangent;
        final float skew;
        final int first, w, h, samples;
        final float[] albedo = new float[3], sky, visibility, lamp;
        final boolean emissive;
        final int[] hits;

        Face(WarehouseCharts in) {
            super(read(in, 0), read(in, 1), read(in, 2), in.paint() < 0);
            int paint = in.paint();
            emissive = ((paint >>> 24) & 127) == 4;
            for (int k = 0; k < 3; k++)
                albedo[k] = (float) Math.pow((paint >> (16 - k * 8) & 255) / 255., 2.2);
            int x = in.texel(0, 0) / 16, y = in.texel(0, 1) / 16;
            w = in.texel(1, 0) / 16 - x + 1;
            float u = in.texel(2, 0) / 16f - x - .5f;
            h = in.texel(2, 1) / 16 - y + 1;
            skew = w == 1 ? 0 : u / (w - 1);
            first = y * SIZE + x;
            n = ab.cross(ac).unit();
            tangent = ab.unit();
            bitangent = n.cross(tangent);
            // Large walls and floors reveal even low-frequency error in
            // skylight and small emitters. Most of the props need one pixel.
            samples = w * h == 1 ? RAYS / 2 : w * h >= 1024 ? RAYS * 2 : RAYS;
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

    }

    private static final class Ray extends BakeGeometry.Ray {
        Face surface;

        int cast(Node tree, V direction) {
            trace(tree, direction);
            surface = (Face) nearest;
            if (surface == null) return -1;
            return surface.first + Math.round((u + surface.skew * v) * (surface.w - 1))
                    + SIZE * Math.round(v * (surface.h - 1));
        }

    }

}
