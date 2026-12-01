package io.github.libfdx.samples.cedarinlet.boating;

import io.github.libfdx.samples.cedarinlet.world.SceneryMesh;

import static io.github.libfdx.samples.cedarinlet.world.SceneryMesh.p;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Seated Rocketbox mesh. Vertex weights drive the upper arm, forearm and hand. */
public final class Paddler {
    public static void build(SceneryMesh mesh, byte[] bytes) {
        ByteBuffer data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        int vertices = data.getInt(), indices = data.getInt();
        if (vertices <= 0
                || vertices > 65536
                || indices <= 0
                || indices % 3 != 0
                || 8L + 20L * vertices + 2L * indices != bytes.length)
            throw new IllegalArgumentException("Invalid paddler mesh");
        int table = 8 + 20 * vertices;
        for (int i = 0; i < indices; i++) {
            int id = data.getShort(table + 2 * i) & 65535;
            if (id >= vertices) throw new IllegalArgumentException("Invalid paddler vertex");
            int pos = 8 + 20 * id;
            int weights =
                    ((data.get(pos + 16) & 255) << 16)
                            | ((data.get(pos + 17) & 255) << 8)
                            | (data.get(pos + 18) & 255);
            mesh.vertex(
                    p(
                            data.getShort(pos) / 12000.,
                            data.getShort(pos + 2) / 12000.,
                            data.getShort(pos + 4) / 12000.),
                    p(
                            data.getShort(pos + 6) / 32767.,
                            data.getShort(pos + 8) / 32767.,
                            data.getShort(pos + 10) / 32767.),
                    (data.getShort(pos + 12) & 65535) / 65535.,
                    (data.getShort(pos + 14) & 65535) / 65535.,
                    data.get(pos + 19),
                    weights);
        }
    }

}
