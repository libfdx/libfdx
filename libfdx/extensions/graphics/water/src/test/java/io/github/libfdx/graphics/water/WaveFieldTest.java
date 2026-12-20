package io.github.libfdx.graphics.water;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class WaveFieldTest {
    @Test
    void floatingMarkerMatchesNumericalSlopesAndHeaveVelocity() {
        var bands = new WaveField.Band[]{WaveField.Band.deepWater(6, .18, -.4),
                WaveField.Band.deepWater(2.1, .12, .1), WaveField.Band.deepWater(11, .31, 1.2)};
        var field = new WaveField(new WaveField.Groups(.2f, -.3f, .4f, 2, .93f, .35f, .4f, .6f),
                1.7, .28, bands);
        bands[0] = null;
        var marker = new WaveField.Sample();
        double h = 1e-5;
        for (int i = -300; i < 300; i++) {
            double x = i * .51, z = i * -.34, t = .35 * i;
            field.sample(x, z, t, marker);
            assertEquals(field.height(x, z, t), marker.height);
            assertTrue(Math.abs(marker.height) <= field.heightBound());
            assertEquals((field.height(x + h, z, t) - field.height(x - h, z, t)) / (2 * h), marker.slopeX, 2e-8);
            assertEquals((field.height(x, z + h, t) - field.height(x, z - h, t)) / (2 * h), marker.slopeZ, 2e-8);
            assertEquals((field.height(x, z, t + h) - field.height(x, z, t - h)) / (2 * h), marker.velocity, 2e-8);
        }
        assertTrue(field.wgsl().contains("fn sampleWaveField("));
    }

    @Test
    void unrolledShaderAccumulatesEachBandOnceInSpectrumOrder() {
        var bands = new WaveField.Band[12];
        for (int i = 0; i < bands.length; i++) {
            bands[i] = WaveField.Band.deepWater(i + 1, .1, i * .4);
        }
        for (int count : new int[]{1, 3, bands.length}) {
            var field = new WaveField(WaveField.Groups.NONE, 1.2, .3, java.util.Arrays.copyOf(bands, count));
            String loop = field.wgsl();
            String expanded = field.wgslUnrolled();
            assertTrue(loop.contains("i<WAVE_COUNT"));
            assertFalse(expanded.contains("i<WAVE_COUNT"));
            assertTrue(expanded.startsWith(loop.substring(0, loop.indexOf("struct WaveSurface"))));
            var calls = expanded.lines().map(String::strip).filter(line -> line.startsWith("wave=addWaveBand(")).toList();
            assertEquals(count, calls.size());
            for (int i = 0; i < count; i++) {
                assertTrue(calls.get(i).endsWith("," + i + ");"), calls.get(i));
            }
            assertEquals(loop.substring(loop.indexOf("wave.slope=wave.slope*fetch.x")),
                    expanded.substring(expanded.indexOf("wave.slope=wave.slope*fetch.x")));
        }
    }

    @Test
    void shaderLiteralsRoundTheStoredBandBeforeConvertingToFixedPoint() {
        // This coefficient is below a decimal midpoint in double precision
        // and above it in the single precision used by the shader.
        var band = WaveField.Band.deepWater(5.15, .052, 1.54);
        assertEquals(1_219_457L, Math.round(2 * Math.PI / 5.15 * Math.sin(1.54) * 1_000_000.));
        assertEquals(1_219_458L, Math.round(band.kz() * 1_000_000.));
        var field = new WaveField(WaveField.Groups.NONE, 1, 0, band);
        assertTrue(field.wgslBands("SWELL").contains("vec4f(37567e-6, 1219458e-6, 52000e-6, 3459560e-6)"));
    }

    @Test
    void straightChannelCrestsAdvectAtTheChosenSpeed() {
        var flow = new WaveField(WaveField.Groups.NONE, 2, 0,
                new WaveField.Band(.5f, 2, .2f, 3), new WaveField.Band(-1, 4, .3f, 6));
        var sample = new WaveField.Sample();
        for (int i = -8; i <= 8; i++) {
            flow.sample(i, 12, 1.2, sample);
            assertEquals(flow.height(i, 12 + 1.5 * 2, 3.2), sample.height, 1e-12);
            assertEquals(-1.5 * sample.slopeZ, sample.velocity, 1e-12);
        }
        assertThrows(IllegalArgumentException.class, () -> WaveField.Band.deepWater(0, .1, .4));
        assertThrows(IllegalArgumentException.class, () -> flow.wgslBands("bad()"));
    }

}
