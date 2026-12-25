package io.github.libfdx.graphics.g3d.impostor;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class ImpostorAtlasTest {
    @Test
    void unevenPitchStepsPolesAndPartiallyFilledRows() {
        var pitches = new double[]{.1, .28, 1.15};
        var atlas = new ImpostorAtlas(7, 4, 12, 1.5, pitches);
        pitches[0] = 0;
        assertEquals(49, atlas.columns());
        assertEquals(14, atlas.rows());
        boolean[] visited = new boolean[atlas.columns() * atlas.rows()];
        for (int model = 0; model < 7; model++) {
            for (int i = 0; i < atlas.capturesPerModel(); i++) {
                var view = atlas.capture(model, i);
                int tile = view.column() + atlas.columns() * view.row();
                assertFalse(visited[tile]);
                visited[tile] = true;
                if (i < 84) {
                    assertEquals(i / 12, atlas.row(view.elevation()), 1e-9);
                    assertEquals(0, atlas.poleWeight(view.elevation()));
                    assertEquals((i % 12) * Math.PI / 6, view.azimuth(), 1e-9);
                } else {
                    assertEquals(1, atlas.poleWeight(view.elevation()));
                    assertEquals(48, view.column());
                    assertEquals(2 * model + (i - 84), view.row());
                }
            }
        }
        assertEquals(4.5, atlas.row(.19), 1e-10);
        assertEquals(1.5, atlas.row(-.19), 1e-10);
        assertEquals(.5, atlas.poleWeight(1.325), 1e-9);
        assertEquals(.5, atlas.poleWeight(-1.325), 1e-9);
        assertEquals(20, new ImpostorAtlas(10, 10, 6, 1.5, .7).rows());
        assertThrows(IllegalArgumentException.class, () -> new ImpostorAtlas(1, 1, 8, 1.5, .4, .4));
    }

    @Test
    void continuousOverheadAndReflectionCoverageWithBatchReuse() {
        var policy = new ImpostorTransition(48, 98, .25, .8, 2, 1.05);
        double scale = 6 * 500;
        for (double distance = 10; distance <= 180; distance += .5) {
            for (int i = -30; i <= 30; i++) {
                double elevation = i / 30.;
                double slope = Math.clamp((elevation - .25) / .55, 0., 1.);
                double gain = .7 * slope * slope * (3 - 2 * slope);
                double pixels = scale * (1 + gain) / distance;
                assertEquals(pixels, policy.projectedHeight(scale / distance, elevation, .7), 1e-10);
                for (int j = -2; j <= 2; j++) {
                    if (pixels > 48) assertTrue(policy.needsMesh(scale, distance + j, elevation * distance, .7));
                    if (pixels < 98) assertTrue(policy.needsImpostor(scale, distance + j));
                }
            }
        }
        assertThrows(IllegalArgumentException.class, () -> new ImpostorTransition(48, 32, .2, .8, 0, 1));
    }

}
