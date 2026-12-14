package io.github.libfdx.samples.cedarinlet.render;

import io.github.libfdx.graphics.GraphicsLimits;
import io.github.libfdx.graphics.RenderPipelineDescriptor;
import io.github.libfdx.graphics.g3d.ImageBasedLightingData;
import io.github.libfdx.graphics.shader.ShaderModuleDescriptor;
import io.github.libfdx.graphics.shader.ShaderStage;
import io.github.libfdx.samples.cedarinlet.world.SceneryMesh;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ShoreShadersTest {
    @Test
    void shippedStagesMatchTheCurrentSourceAndPrepareBothWebTargets() throws IOException {
        String code = ShoreShaders.source(shader("cloud-volume"), shader("wind-waves"), shader("timber"),
                shader("shore"), shader("surface-relief"), shader("warehouse"));
        byte[] data = asset(ShoreShaders.ASSET);
        for (boolean webGpu : new boolean[]{false, true}) {
            var stages = ShoreShaders.read(data, code, webGpu);
            assertNotNull(stages, "Run bakeShoreShaders after changing the source");
            for (String fragment : new String[]{"movingFragment", "fragmentMain", "trunkFragment", "terrainFragment", "propParallaxFragment",
                    "parallaxFragment", "reliefField", "ridgeFragment", "ridgeMapFragment", "waterFragment", "warehouseFragment", "glassFragment", "wireFragment",
                    "floorFragment", "contactFragment", "relightFragment", "filterProbesFragment", "swashFragment", "airFragment"}) {
                String vertex = switch (fragment) {
                    case "movingFragment" -> "vertexMain";
                    case "propParallaxFragment", "trunkFragment" -> "groundVertex";
                    case "terrainFragment", "fragmentMain", "parallaxFragment" -> "worldGroundVertex";
                    case "reliefField" -> "worldReliefVertex";
                    case "wireFragment" -> "wireVertex";
                    case "warehouseFragment", "floorFragment", "glassFragment" -> "freightVertex";
                    case "contactFragment", "relightFragment", "filterProbesFragment", "swashFragment" -> "reliefResolveVertex";
                    case "airFragment" -> "airVertex";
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
                if (vertex.equals("vertexMain") || vertex.equals("groundVertex") || vertex.equals("waterVertex")) {
                    new RenderPipelineDescriptor().label(fragment).vertexEntryPoint(vertex)
                            .shaderReflection(result.reflection())
                            .vertexLayouts(SceneryMesh.VERTICES, SceneryMesh.INSTANCES)
                            .validateVertexInputs(GraphicsLimits.conservativeRender());
                }
                if (!webGpu) {
                    String glsl = result.glslFragmentSource();
                    assertTrue(glsl.contains(fragment));
                    if (fragment.equals("movingFragment") || fragment.equals("trunkFragment") || fragment.equals("propParallaxFragment")) {
                        assertFalse(glsl.contains("pebbleGround("));
                        assertFalse(glsl.contains("f_floorMap_"));
                    }
                    if (fragment.equals("trunkFragment")) assertTrue(glsl.contains("gl_FrontFacing"));
                    if (fragment.equals("terrainFragment")) {
                        assertTrue(glsl.contains("pebbleGround("));
                        assertFalse(glsl.contains("sampleCrown("));
                    }
                    if (fragment.equals("terrainFragment") || fragment.equals("trunkFragment")
                            || fragment.equals("fragmentMain") || fragment.equals("parallaxFragment")
                            || fragment.equals("warehouseFragment")) {
                        long textures = glsl.lines().filter(line -> line.startsWith("uniform ") && line.contains("sampler2D")).count();
                        assertTrue(textures > 0 && textures <= 15, fragment + " uses " + textures + " fragment samplers");
                    }
                }
            }
            // All baked cells must be drawable with just the packed vertex stream,
            // including shadow, reflection and optional surface detail passes.
            checkWorldVertex(stages, code, webGpu, "worldGroundVertex", "fragmentMain");
            checkWorldVertex(stages, code, webGpu, "worldGroundVertex", "terrainFragment");
            checkWorldVertex(stages, code, webGpu, "worldGroundVertex", "trunkFragment");
            checkWorldVertex(stages, code, webGpu, "worldGroundVertex", "parallaxFragment");
            checkWorldVertex(stages, code, webGpu, "worldCrownVertex", "crownFragment");
            checkWorldVertex(stages, code, webGpu, "worldSedgeVertex", "sedgeFragment");
            checkWorldVertex(stages, code, webGpu, "worldSedgeVertex", "sedgeEdgeFragment");
            checkWorldVertex(stages, code, webGpu, "worldSurveyVertex", "surveyFragment");
            checkWorldVertex(stages, code, webGpu, "worldReliefVertex", "reliefField");
            checkWorldVertex(stages, code, webGpu, "freightVertex", "warehouseFragment");
            checkWorldVertex(stages, code, webGpu, "skyVertex", "skyFragment");
        }
        assertNull(ShoreShaders.read(data, code + "// edited", false));
    }

    private static void checkWorldVertex(ShoreShaders stages, String code, boolean webGpu, String vertex, String fragment) {
        var source = ShaderModuleDescriptor.wgsl("shore", code).entryPoints(vertex, fragment);
        var program = stages.prepare(source, webGpu);
        var entry = program.reflection().requireEntryPoint(ShaderStage.VERTEX, vertex);
        new RenderPipelineDescriptor().label(fragment).vertexEntryPoint(vertex)
                .shaderReflection(program.reflection()).vertexLayout(SceneryMesh.VERTICES)
                .validateVertexInputs(GraphicsLimits.conservativeRender());
        assertEquals(4, entry.inputCount(), vertex);
        for (var input : entry.inputs()) assertTrue(input.location() >= 0 && input.location() < 4, vertex);
        for (var use : entry.resources()) {
            assertFalse(use.group() == 1 && use.binding() == 12, vertex + " still samples the animation atlas");
        }
    }

    @Test
    void skyIrradianceFitsItsTileAtNativeResolution() throws IOException {
        for (String sky : new String[]{"morning", "evening"}) {
            var probe = ImageBasedLightingData.decode(asset("sky/" + sky + ".fdxibl"));
            assertEquals(32, probe.diffuseWidth());
            assertEquals(16, probe.diffuseHeight());
        }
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
