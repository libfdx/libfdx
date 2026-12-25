package io.github.libfdx.graphics.g3d.environment;

import io.github.libfdx.graphics.shader.reflection.ShaderParameter;
import io.github.libfdx.graphics.shader.reflection.ShaderParameterLayout;
import io.github.libfdx.graphics.shader.reflection.ShaderScalarType;
import io.github.libfdx.graphics.shader.reflection.ShaderValueType;
import io.github.libfdx.graphics.shader.runtime.ShaderParameterBlock;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class WindFieldTest {
    private static ShaderParameterBlock block(int count) {
        var vec4 = ShaderValueType.vector(ShaderScalarType.F32, 4);
        var array = ShaderValueType.array(vec4, count, 16);
        var layout = ShaderParameterLayout.of(16 * count, 16,
                ShaderParameter.builder("wind", "wind", array, 0, count * 16, 16).arrayStride(16).build());
        return ShaderParameterBlock.allocate(layout);
    }

    @Test
    void clothAndEmitterKeepTheirPhaseAfterAWorldOriginShift() {
        var bands = new WindField.Band[7];
        for (int i = 0; i < bands.length; i++) {
            bands[i] = new WindField.Band(.21 * i, -.42, 2 - .73 * i, .23, i - 3.8);
        }
        var wind = new WindField(-.6, .8, .2, 1.4, bands);
        double x = -1_500_000.5, z = 346_000.25, time = 604_800;
        var block = block(wind.vectorCount());
        var binding = new WindField.Parameters(block.layout().requireHandle("wind"));
        wind.write(block, binding, x, z, time);
        var floats = block.readOnlyData().asFloatBuffer();
        assertEquals(10, wind.vectorCount());
        assertEquals(-.6f, floats.get(0));
        assertEquals(.8f, floats.get(1));
        for (int i = -10; i <= 10; i++) {
            float dx = i * .21f, dz = -i * 2f, dt = i * .5f;
            float load = floats.get(2);
            for (int j = 0; j < bands.length; j++) {
                int k = 4 * (1 + j);
                float angle = dx * floats.get(k) + dz * floats.get(k + 1) - dt * floats.get(k + 2)
                        + floats.get(32 + j);
                load += floats.get(k + 3) * (float) Math.sin(angle);
            }
            assertEquals(wind.pressure(x + dx, z + dz, time + dt), floats.get(3) * load, 4e-6);
        }
        var calm = new WindField(1, 0, 3, 0, bands);
        assertEquals(wind.wgsl("gust", "env.wind"), calm.wgsl("gust", "env.wind"));
        calm.write(block, binding, 0, 0, 0);
        assertEquals(0, floats.get(3));
        assertEquals(0, Math.abs(calm.pressure(x, z, time)));
    }

    @Test
    void constantWindAndIndependentWaves() {
        var bands = new WindField.Band[]{new WindField.Band(1, -2, 1, 4, Math.PI / 2)};
        var wind = new WindField(1, 0, 1, 2, bands);
        bands[0] = null;
        assertEquals(10, wind.pressure(17, 7, 3), 1e-9);
        assertEquals(-6, wind.pressure(17, 7, 3 + Math.PI), 1e-9);
        var constant = new WindField(0, -1, -.5, .4);
        assertEquals(-.2, constant.pressure(1, 2, 3));
        assertEquals(1, constant.vectorCount());
        var binding = new WindField.Parameters(block(1).layout().requireHandle("wind"));
        assertThrows(IllegalArgumentException.class, () -> wind.write(block(1), binding, 0, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> wind.wgsl("x", "bad;code"));
        assertThrows(IllegalArgumentException.class, () -> new WindField(1, 0, 0, Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> new WindField.Band(0, 0, 0, 1e60));
    }

}
