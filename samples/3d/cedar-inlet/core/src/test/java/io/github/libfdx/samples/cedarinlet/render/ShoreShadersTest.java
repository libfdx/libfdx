package io.github.libfdx.samples.cedarinlet.render;

import io.github.libfdx.graphics.GraphicsLimits;
import io.github.libfdx.graphics.RenderPipelineDescriptor;
import io.github.libfdx.graphics.g3d.ImageBasedLightingData;
import io.github.libfdx.graphics.shader.ShaderBundleArchive;
import io.github.libfdx.graphics.shader.ShaderModuleDescriptor;
import io.github.libfdx.graphics.shader.ShaderStage;
import io.github.libfdx.samples.cedarinlet.world.SceneryMesh;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Objects;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ShoreShadersTest {
    // Tint emits this for both integer select and its signed division guard.
    private static final Pattern INTEGER_MIX = Pattern.compile("\\bmix\\(\\s*\\w+\\s*,\\s*-?\\d+u?\\s*,");
    // Pixel 7 WebGL rejected the local array used for the three pebble chart offsets (S0032).
    private static final Pattern OFFSET_ARRAY = Pattern.compile("\\bvec2\\b(?:\\s+\\w+)?\\s*\\[\\s*3\\s*\\]");

    @Test
    void pipelineDiagnosticsIdentifyBothOriginalSourceFilesBeforeAssembly() throws IOException {
        var locations = new ShoreShaders.Locations();
        String relief = shader("surface-relief");
        assertSame(relief, locations.index("surface-relief.wgsl", relief));
        locations.index("warehouse.wgsl", shader("warehouse"));
        String label = locations.label(24, "reliefResolveVertex", "contactFragment");
        assertTrue(label.matches("Cedar Inlet pass 24 \\(vertex surface-relief\\.wgsl:\\d+, fragment warehouse\\.wgsl:\\d+\\)"), label);
        locations.index("custom.wgsl", "// test\r\n@vertex fn v() {}\r\n@fragment fn f() {}");
        assertEquals("Cedar Inlet pass 5 (vertex custom.wgsl:2, fragment custom.wgsl:3)", locations.label(5, "v", "f"));
    }

    @Test
    void shippedStagesMatchTheCurrentSourceAndPrepareBothWebTargets() throws IOException {
        String code = ShoreShaders.source(shader("cloud-volume"), shader("wind-waves"), shader("timber"),
                shader("shore"), shader("surface-relief"), shader("warehouse"));
        byte[] data = asset(ShoreShaders.ASSET);
        for (boolean webGpu : new boolean[]{false, true}) {
            var stages = ShoreShaders.read(data, code, webGpu);
            assertNotNull(stages, "Run bakeShoreShaders after changing the source");
            for (String fragment : new String[]{"movingFragment", "propFragment", "fragmentMain", "trunkFragment", "terrainFragment",
                    "basinFragment", "propParallaxFragment", "parallaxFragment", "reliefField", "ridgeFragment",
                    "ridgeMapFragment", "waterFragment", "waterDepthFragment",
                    "buildingDepthFragment", "crownDepthFragment", "crownFragment", "cardFragment", "warehouseFragment", "glassFragment",
                    "wireFragment", "floorFragment",
                    "contactFragment", "relightFragment", "filterProbesFragment", "beamBounceFragment", "swashFragment", "airFragment", "skyFragment"}) {
                String vertex = switch (fragment) {
                    case "movingFragment" -> "vertexMain";
                    case "cardFragment" -> "cardVertex";
                    case "propFragment", "propParallaxFragment", "trunkFragment" -> "groundVertex";
                    case "terrainFragment", "basinFragment", "fragmentMain", "parallaxFragment" -> "worldGroundVertex";
                    case "reliefField" -> "reliefVertex";
                    case "wireFragment" -> "wireVertex";
                    case "buildingDepthFragment", "warehouseFragment", "floorFragment", "glassFragment" -> "freightVertex";
                    case "contactFragment", "relightFragment", "filterProbesFragment", "beamBounceFragment", "swashFragment" -> "reliefResolveVertex";
                    case "airFragment" -> "airVertex";
                    case "skyFragment" -> "skyVertex";
                    case "waterDepthFragment" -> "waterDepthVertex";
                    case "waterFragment" -> "waterVertex";
                    case "ridgeFragment" -> "ridgeVertex";
                    case "ridgeMapFragment" -> "ridgeMapVertex";
                    default -> "sceneryVertex";
                };
                var source = ShaderModuleDescriptor.wgsl("shore", code).entryPoints(vertex, fragment);
                var result = stages.prepare(source);
                assertTrue(result.reflection().complete());
                assertEquals(fragment, result.fragmentEntryPoint());
                assertNotNull(result.targetArtifact());
                if (webGpu && (fragment.equals("crownDepthFragment") || fragment.equals("crownFragment")
                        || fragment.equals("waterDepthFragment") || fragment.equals("waterFragment"))) {
                    String output = vertex.startsWith("water") ? "WaterSurface" : "Surface";
                    assertTrue(Pattern.compile("struct\\s+" + output + "\\s*\\{\\s*@invariant\\s+@builtin\\(position\\)")
                            .matcher(result.wgslSource()).find(), vertex + " must preserve the depth pass position");
                }
                if (fragment.equals("airFragment")) {
                    var air = result.reflection().requireEntryPoint(ShaderStage.FRAGMENT, fragment);
                    assertTrue(Arrays.stream(air.resources()).anyMatch(use -> use.group() == 1 && use.binding() == 8),
                            "The air pass copies the static porch shadow into its unused chart space");
                }
                if (fragment.equals("skyFragment")) {
                    var sky = result.reflection().requireEntryPoint(ShaderStage.FRAGMENT, fragment);
                    assertTrue(Arrays.stream(sky.resources()).anyMatch(use -> use.group() == 1 && use.binding() == 8),
                            "The visible sky needs the same water content atlas as the reflected environment");
                    assertTrue(Arrays.stream(sky.resources()).anyMatch(use -> use.group() == 1 && use.binding() == 30),
                            "The sky must still read the integrated cloud and air columns");
                }
                if (fragment.equals("beamBounceFragment") || fragment.equals("warehouseFragment")) {
                    var entry = result.reflection().requireEntryPoint(ShaderStage.FRAGMENT, fragment);
                    assertTrue(Arrays.stream(entry.resources()).anyMatch(use -> use.group() == 1 && use.binding() == 24),
                            "The projected depth and diffuse surface data share a texture");
                    assertEquals(fragment.equals("warehouseFragment"),
                            Arrays.stream(entry.resources()).anyMatch(use -> use.group() == 1 && use.binding() == 2),
                            "The receiver reads both sources of diffuse light from the probe atlas");
                }
                if (fragment.equals("crownFragment") || fragment.equals("cardFragment")) {
                    var crown = result.reflection().requireEntryPoint(ShaderStage.FRAGMENT, fragment);
                    boolean card = fragment.equals("cardFragment");
                    for (int binding : new int[]{0, 8, 16}) {
                        assertEquals(binding == 8 ? !card : card, Arrays.stream(crown.resources())
                                .anyMatch(use -> use.group() == 1 && use.binding() == binding),
                                fragment + " must sample only its own foliage textures at binding " + binding);
                    }
                }
                if (fragment.equals("crownDepthFragment")) {
                    var cutout = result.reflection().requireEntryPoint(ShaderStage.FRAGMENT, fragment);
                    assertTrue(Arrays.stream(cutout.resources()).anyMatch(use -> use.group() == 1 && use.binding() == 8));
                    assertFalse(Arrays.stream(cutout.resources()).anyMatch(use ->
                            use.group() == 1 && (use.binding() == 0 || use.binding() == 16)));
                }
                if (vertex.equals("vertexMain") || vertex.equals("groundVertex") || vertex.equals("sceneryVertex") || vertex.equals("cardVertex")
                        || vertex.equals("reliefVertex")
                        || vertex.equals("waterVertex") || vertex.equals("waterDepthVertex")) {
                    new RenderPipelineDescriptor().label(fragment).vertexEntryPoint(vertex)
                            .shaderReflection(result.reflection())
                            .vertexLayouts(SceneryMesh.VERTICES, SceneryMesh.INSTANCES)
                            .validateVertexInputs(GraphicsLimits.conservativeRender());
                }
                if (!webGpu) {
                    String glsl = result.glslFragmentSource();
                    assertTrue(glsl.contains(fragment));
                    assertFalse(OFFSET_ARRAY.matcher(glsl).find(), fragment + " must avoid the vec2[3] precision failure");
                    if (fragment.equals("reliefField")) {
                        assertTrue(glsl.contains("pebbleLevels("));
                        assertTrue(glsl.contains("fdxDisplacementField("));
                    }
                    assertFalse(INTEGER_MIX.matcher(glsl).find(), fragment + " needs a GLSL ES 3.00 compatible mix");
                    if (fragment.equals("movingFragment") || fragment.equals("propFragment") || fragment.equals("trunkFragment")
                            || fragment.equals("propParallaxFragment")) {
                        assertFalse(glsl.contains("pebbleGround("));
                        assertFalse(glsl.contains("f_floorMap_"));
                    }
                    if (fragment.equals("propParallaxFragment")) {
                        assertTrue(glsl.contains("fdxHeightStep("), "Instanced bark still traces the height map");
                        assertFalse(glsl.contains("sampleProfile("), "Keep the layered terrain search out of the prop shader");
                        assertFalse(glsl.contains("pebbleLevels("));
                    }
                    if (fragment.equals("parallaxFragment")) assertTrue(glsl.contains("sampleProfile("));
                    if (fragment.equals("waterDepthFragment")) {
                        assertFalse(glsl.contains("lake("));
                        assertFalse(glsl.contains("lakeAir("));
                    }
                    if (fragment.equals("cardFragment")) {
                        assertTrue(glsl.contains("sampleCrown("));
                        assertFalse(glsl.contains("plantTexel("));
                        assertTrue(glsl.contains("flat in"), "Keep the atlas view fixed over each triangle");
                    }
                    if (fragment.equals("crownFragment")) assertFalse(glsl.contains("sampleCrown("));
                    if (fragment.equals("crownDepthFragment")) {
                        assertFalse(glsl.contains("sampleCrown("));
                        assertFalse(glsl.contains("foliageLight("));
                    }
                    if (fragment.equals("buildingDepthFragment")) {
                        assertFalse(glsl.contains("freightLight("));
                        assertFalse(glsl.contains("sampler2D"));
                    }
                    if (fragment.equals("trunkFragment")) assertTrue(glsl.contains("gl_FrontFacing"));
                    boolean terrain = fragment.equals("terrainFragment") || fragment.equals("basinFragment");
                    if (terrain) {
                        assertTrue(glsl.contains("pebbleGround("));
                        assertFalse(glsl.contains("sampleCrown("));
                    }
                    if (terrain || fragment.equals("trunkFragment")
                            || fragment.equals("fragmentMain") || fragment.equals("parallaxFragment")
                            || fragment.equals("warehouseFragment") || fragment.equals("waterFragment")) {
                        long textures = glsl.lines().filter(line -> line.startsWith("uniform ") && line.contains("sampler2D")).count();
                        assertTrue(textures > 0 && textures <= 15, fragment + " uses " + textures + " fragment samplers");
                    }
                }
            }
            // All baked cells must be drawable with just the packed vertex stream,
            // including shadow, reflection and optional surface detail passes.
            checkWorldVertex(stages, code, webGpu, "worldGroundVertex", "fragmentMain");
            checkWorldVertex(stages, code, webGpu, "worldGroundVertex", "terrainFragment");
            checkWorldVertex(stages, code, webGpu, "worldGroundVertex", "basinFragment");
            checkWorldVertex(stages, code, webGpu, "worldGroundVertex", "trunkFragment");
            checkWorldVertex(stages, code, webGpu, "worldGroundVertex", "parallaxFragment");
            checkWorldVertex(stages, code, webGpu, "worldCrownVertex", "crownFragment");
            checkWorldVertex(stages, code, webGpu, "worldSedgeVertex", "sedgeFragment");
            checkWorldVertex(stages, code, webGpu, "worldSedgeVertex", "sedgeEdgeFragment");
            checkWorldVertex(stages, code, webGpu, "worldSurveyVertex", "surveyFragment");
            checkWorldVertex(stages, code, webGpu, "worldReliefVertex", "reliefField");
            checkWorldVertex(stages, code, webGpu, "freightVertex", "buildingDepthFragment");
            checkWorldVertex(stages, code, webGpu, "freightVertex", "warehouseFragment");
            checkWorldVertex(stages, code, webGpu, "skyVertex", "skyFragment");
        }
        assertNull(ShoreShaders.read(data, code + "// edited", false));
        assertThrows(IOException.class, () -> ShoreShaders.read(Arrays.copyOf(data, data.length - 1), code, false));
        data[data.length - 1] ^= 1;
        assertThrows(IOException.class, () -> ShoreShaders.read(data, code, false));
    }

    private static void checkWorldVertex(ShaderBundleArchive stages, String code, boolean webGpu, String vertex, String fragment) {
        var source = ShaderModuleDescriptor.wgsl("shore", code).entryPoints(vertex, fragment);
        var program = stages.prepare(source);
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

    @Test
    void rippleAtlasPreservesEnergyAndWindDirectionInFilteredSlopes() throws IOException {
        var atlas = ImageIO.read(Objects.requireNonNull(getClass().getResource("/water/wind-ripples.png")));
        int size = atlas.getWidth();
        assertEquals(size, atlas.getHeight());
        assertEquals(0, size % 64);
        // Reconstruct the covariance skipped by a box filter. The shader gets the
        // trace from blue and estimates the shape from the wind spectrum.
        for (int box : new int[]{2, 16, 64}) {
            double xx = 0, xz = 0, zz = 0, trace = 0;
            for (int y = 0; y < size; y += box) {
                for (int x = 0; x < size; x += box) {
                    double sumX = 0, sumZ = 0;
                    for (int j = 0; j < box; j++) {
                        for (int i = 0; i < box; i++) {
                            int pixel = atlas.getRGB(x + i, y + j);
                            double u = ((pixel >> 16 & 255) - 128) / 360.;
                            double v = ((pixel >> 8 & 255) - 128) / 360.;
                            xx += u * u;
                            xz += u * v;
                            zz += v * v;
                            sumX += u;
                            sumZ += v;
                            trace += (pixel & 255) / 2500.;
                        }
                    }
                    int count = box * box;
                    xx -= sumX * sumX / count;
                    xz -= sumX * sumZ / count;
                    zz -= sumZ * sumZ / count;
                    trace -= (sumX * sumX + sumZ * sumZ) / count;
                }
            }
            assertEquals(xx + zz, trace, .02 * trace);
            assertEquals(.70, xx / (xx + zz), .055);
            assertEquals(.14, xz / (xx + zz), .025);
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
