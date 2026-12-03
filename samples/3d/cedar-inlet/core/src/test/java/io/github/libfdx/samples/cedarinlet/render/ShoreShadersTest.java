package io.github.libfdx.samples.cedarinlet.render;

import io.github.libfdx.graphics.shader.ShaderModuleDescriptor;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ShoreShadersTest {
    @Test
    void shippedStagesMatchTheCurrentSourceAndPrepareBothWebTargets() throws IOException {
        String code = ShoreShaders.source(shader("cloud-volume"), shader("wind-waves"), shader("timber"),
                shader("shore"), shader("surface-relief"));
        byte[] data = asset(ShoreShaders.ASSET);
        for (boolean webGpu : new boolean[]{false, true}) {
            var stages = ShoreShaders.read(data, code, webGpu);
            assertNotNull(stages, "Run bakeShoreShaders after changing the source");
            for (String fragment : new String[]{"fragmentMain", "parallaxFragment", "reliefField", "ridgeFragment", "ridgeMapFragment", "waterFragment"}) {
                String vertex = switch (fragment) {
                    case "waterFragment" -> "waterVertex";
                    case "ridgeFragment" -> "ridgeVertex";
                    case "ridgeMapFragment" -> "ridgeMapVertex";
                    default -> "sceneryVertex";
                };
                var source = ShaderModuleDescriptor.wgsl("shore", code).entryPoints(vertex, fragment);
                var result = stages.prepare(source, webGpu);
                assertTrue(result.reflection().complete());
                assertEquals(fragment, result.fragmentEntryPoint());
                assertNotNull(result.targetArtifact());
                if (!webGpu) assertTrue(result.glslFragmentSource().contains(fragment));
            }
        }
        assertNull(ShoreShaders.read(data, code + "// edited", false));
    }

    private static String shader(String name) throws IOException {
        return new String(asset("shaders/" + name + ".wgsl"), StandardCharsets.UTF_8);
    }

    private static byte[] asset(String name) throws IOException {
        try (var input = Objects.requireNonNull(ShoreShadersTest.class.getResourceAsStream("/" + name))) {
            return input.readAllBytes();
        }
    }

}
