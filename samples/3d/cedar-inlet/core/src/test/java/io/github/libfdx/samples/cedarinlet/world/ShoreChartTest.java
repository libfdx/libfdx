package io.github.libfdx.samples.cedarinlet.world;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.HashMap;
import org.junit.jupiter.api.Test;

final class ShoreChartTest {
    @Test
    void shippedCoordinatesPreserveSeamsAndReduceWetBankStretchOnBothShores() throws IOException {
        var mesh = new SceneryMesh();
        var offsets = new HashMap<SceneryMesh.Point, Integer>();
        try (var stream = getClass().getResourceAsStream("/" + ShoreChart.FILE)) {
            assertNotNull(stream);
            var chart = new ShoreChart(stream.readAllBytes());
            mesh.shingle = p -> {
                int packed = chart.applyAsInt(p);
                Integer old = offsets.putIfAbsent(p, packed);
                if (old != null) assertEquals(old.intValue(), packed);
                return packed;
            };
            NorthShore.surface(mesh);
            int start = mesh.count() * SceneryMesh.FLOATS;
            new AlpineShore(mesh, null).groundSurface();
            chart.finish();
            float[] vertices = mesh.copyVertices();
            checkBank(vertices, 0, start, false);
            checkBank(vertices, start, vertices.length, true);
        }
    }

    private static void checkBank(float[] v, int start, int end, boolean landing) {
        int step = SceneryMesh.FLOATS;
        int ridge = 0;
        double flat = 0, fitted = 0;
        for (int a = start; a < end; a += 3 * step) {
            int b = a + step, c = b + step;
            double x = v[b] - v[a], z = v[b + 2] - v[a + 2];
            double u = v[c] - v[a], w = v[c + 2] - v[a + 2];
            double area = x * w - z * u;
            x += v[b + 6] - v[a + 6];
            z += v[b + 7] - v[a + 7];
            u += v[c + 6] - v[a + 6];
            w += v[c + 7] - v[a + 7];
            assertTrue(area * (x * w - z * u) > 0, "Folded shingle triangle");
            boolean displaced = landing && PebbleRidge.touches(v, a);
            if (displaced) ridge++;
            double y = (v[a + 1] + v[b + 1] + v[c + 1]) / 3.;
            for (int i = a; i <= c; i += step) {
                if (displaced) {
                    // The filter footprint must also fit the precomputed height chart.
                    assertTrue(Math.abs(v[i + 6]) < PebbleRidge.MAP_MARGIN - .02);
                    assertTrue(Math.abs(v[i + 7]) < PebbleRidge.MAP_MARGIN - .02);
                }
                if (y < -.30 || y > .35) continue;
                int j = i == c ? a : i + step;
                double dx = v[j] - v[i], dy = v[j + 1] - v[i + 1], dz = v[j + 2] - v[i + 2];
                double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
                flat += strain(dx, dz, length);
                fitted += strain(dx + v[j + 6] - v[i + 6], dz + v[j + 7] - v[i + 7], length);
            }
        }
        if (landing) assertTrue(ridge > 0);
        assertTrue(fitted < .25 * flat, "Shingle edge length error " + fitted + " against " + flat);
    }

    private static double strain(double dx, double dz, double length) {
        double error = 1 - Math.sqrt(dx * dx + dz * dz) / length;
        return error * error;
    }

    @Test
    void rejectIncompleteAndMismatchedCharts() {
        assertThrows(IllegalArgumentException.class, () -> new ShoreChart(new byte[4]));
        var header = ByteBuffer.allocate(12).putInt(ShoreChart.MAGIC).putInt(2);
        assertThrows(IllegalArgumentException.class, () -> new ShoreChart(header.array()));
        var chart = new ShoreChart(header.putInt(4, 1).array());
        assertThrows(IllegalStateException.class, chart::finish);
        var point = SceneryMesh.p(1, 2, 3);
        chart.applyAsInt(point);
        assertThrows(IllegalStateException.class, () -> chart.applyAsInt(point));
    }

}
