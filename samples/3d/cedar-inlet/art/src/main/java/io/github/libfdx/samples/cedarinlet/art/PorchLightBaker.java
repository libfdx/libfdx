package io.github.libfdx.samples.cedarinlet.art;

import io.github.libfdx.samples.cedarinlet.art.BakeGeometry.Facet;
import io.github.libfdx.samples.cedarinlet.art.BakeGeometry.Node;
import io.github.libfdx.samples.cedarinlet.art.BakeGeometry.Ray;
import io.github.libfdx.samples.cedarinlet.art.BakeGeometry.V;
import io.github.libfdx.samples.cedarinlet.world.Boathouse;
import io.github.libfdx.samples.cedarinlet.world.CedarModels;
import io.github.libfdx.samples.cedarinlet.world.SceneryMesh;
import io.github.libfdx.samples.cedarinlet.world.Warehouse;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import javax.imageio.ImageIO;

/** First surface seen by the porch lantern, in the cabin's static exterior mesh. */
public final class PorchLightBaker {
    private static final int WIDTH = 480, HEIGHT = 256;
    private static final double RANGE = 6.4;

    private PorchLightBaker() {}

    public static void main(String[] args) throws IOException {
        Path assets = Path.of(args[0]);
        var models = new CedarModels(Files.readAllBytes(assets.resolve(CedarModels.FILE)));
        var mesh = new SceneryMesh();
        models.append(mesh, "cabin");
        int shell = mesh.count() * SceneryMesh.FLOATS;
        new Warehouse(Files.readAllBytes(assets.resolve("structures/warehouse.glb")), mesh);
        var vertices = mesh.copyVertices();
        var lamp = Boathouse.LANTERN;
        var origin = new V(lamp.x(), lamp.z(), lamp.y());
        var faces = new ArrayList<Facet>();
        for (int i = 0; i < vertices.length; i += 3 * SceneryMesh.FLOATS) {
            // The cladding and jambs belong to the building export. Exclude
            // the moving door, the lamp fittings and the distant hall.
            if (i >= shell) {
                int material = (int) vertices[i + 8];
                if (vertices[i + 2] >= 5 || material != 60 && material != 61) continue;
            }
            var a = point(vertices, i);
            var b = point(vertices, i + SceneryMesh.FLOATS);
            var c = point(vertices, i + 2 * SceneryMesh.FLOATS);
            // The glass subtends a large angle at its mounting block.
            // Integrate its partial shadow separately in shelfLight.
            if (a.minus(origin).length() < .37 && b.minus(origin).length() < .37 && c.minus(origin).length() < .37) continue;
            faces.add(new Facet(a, b, c, false));
        }
        var tree = new Node(faces.toArray(Facet[]::new), 0, faces.size());
        var centre = Boathouse.world(-7, 0, -7.2);
        var forward = Boathouse.world(-7, 0, -6.2);
        // Spin around the cabin's right axis so a straight stair edge
        // occupies one column. The offline tracer uses Z up.
        var front = new V(forward.x() - centre.x(), forward.z() - centre.z(), 0).unit();
        var right = new V(front.y, -front.x, 0);
        var ray = new Ray();
        ray.origin = origin;
        var image = new BufferedImage(WIDTH, HEIGHT / 4, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < HEIGHT; y += 4) {
            for (int x = 0; x < WIDTH; x++) {
                double yaw = Math.TAU * ((x + .5) / WIDTH - .5);
                // Consecutive angular samples fill R, G, B and A.
                int rgba = 0;
                for (int row = 0; row < 4; row++) {
                    double pitch = Math.PI * ((y + row + .5) / HEIGHT - .5);
                    double horizontal = Math.cos(pitch);
                    V outward = front.mul((float) (Math.cos(yaw) * horizontal));
                    V up = new V(0, 0, (float) (Math.sin(yaw) * horizontal));
                    ray.trace(tree, outward.add(up).add(right.mul((float) Math.sin(pitch))));
                    int depth = (int) Math.round(255 * Math.min(1, ray.distance / RANGE));
                    rgba = (rgba << 8) | depth;
                }
                image.setRGB(x, y / 4, Integer.rotateRight(rgba, 8));
            }
        }
        ImageIO.write(image, "png", assets.resolve(Boathouse.PORCH_DEPTH).toFile());
    }

    private static V point(float[] vertices, int start) {
        return new V(vertices[start], vertices[start + 2], vertices[start + 1]);
    }

}
