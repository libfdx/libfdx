package io.github.libfdx.samples.cedarinlet.desktop.art;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;

/** Trim the six scanned stones and their two reduced meshes to a common ground-contact plane. */
public final class ShoreStoneBaker {
    // Positions use 15,000 units per metre. Retain the irregular shoulders just below the scan centre.
    private static final int BED = -1800, VERTEX_BYTES = 16;

    public static void main(String[] args) throws IOException {
        var input = ByteBuffer.wrap(Files.readAllBytes(Path.of(args[0]))).order(ByteOrder.LITTLE_ENDIAN);
        // Clipping can split one triangle into two.
        var out = ByteBuffer.allocate(input.capacity() * 2).order(ByteOrder.LITTLE_ENDIAN);
        int meshes = input.getInt();
        out.putInt(meshes);
        for (int mesh = 0; mesh < meshes; mesh++) {
            int count = input.getInt(), header = out.position();
            out.putInt(0);
            for (int i = 0; i < count; i += 3) {
                int[][] tri = {vertex(input), vertex(input), vertex(input)};
                int[][] clipped = new int[4][];
                int n = 0;
                for (int j = 0; j < 3; j++) {
                    int[] a = tri[(j + 2) % 3], b = tri[j];
                    if ((a[1] < BED && b[1] > BED) || (b[1] < BED && a[1] > BED))
                        clipped[n++] = a[1] < BED ? intersection(a, b) : intersection(b, a);
                    if (b[1] >= BED) clipped[n++] = b;
                }
                for (int j = 2; j < n; j++) triangle(out, clipped[0], clipped[j - 1], clipped[j]);
            }
            out.putInt(header, (out.position() - header - 4) / VERTEX_BYTES);
        }
        Files.write(Path.of(args[1]), java.util.Arrays.copyOf(out.array(), out.position()));
        System.out.printf("Grounded %d rock meshes: %,d to %,d bytes%n", meshes, input.capacity(), out.position());
    }

    private static int[] vertex(ByteBuffer in) {
        return new int[] {in.getShort(), in.getShort(), in.getShort(), in.getShort(), in.getShort(),
                in.getShort(), Short.toUnsignedInt(in.getShort()), Short.toUnsignedInt(in.getShort())};
    }

    private static int[] intersection(int[] below, int[] above) {
        double t = (double) (BED - below[1]) / (above[1] - below[1]);
        int[] cut = new int[8];
        for (int i = 0; i < cut.length; i++) cut[i] = (int) Math.round(below[i] + t * (above[i] - below[i]));
        double length = Math.sqrt((double) cut[3] * cut[3] + (double) cut[4] * cut[4] + (double) cut[5] * cut[5]);
        if (length > 0) for (int i = 3; i <= 5; i++) cut[i] = (int) Math.round(cut[i] * 32767 / length);
        return cut;
    }

    private static void triangle(ByteBuffer out, int[] a, int[] b, int[] c) {
        int ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2];
        int vx = c[0] - a[0], vy = c[1] - a[1], vz = c[2] - a[2];
        if ((long) uy * vz == (long) uz * vy && (long) uz * vx == (long) ux * vz
                && (long) ux * vy == (long) uy * vx) return;
        write(out, a);
        write(out, b);
        write(out, c);
    }

    private static void write(ByteBuffer out, int[] vertex) {
        for (int i = 0; i < vertex.length; i++) out.putShort((short) (i == 1 ? vertex[i] - BED : vertex[i]));
    }

}
