package io.github.libfdx.tools.shader;

import io.github.libfdx.graphics.shader.ShaderBundleArchive;
import io.github.libfdx.graphics.shader.ShaderModuleDescriptor;
import io.github.libfdx.graphics.shader.ShaderStage;
import io.github.libfdx.graphics.shader.target.ShaderEntryPointSelection;
import io.github.libfdx.graphics.shader.target.ShaderTarget;
import io.github.libfdx.runtime.core.shader.RuntimeShaderCompileResult;
import io.github.libfdx.runtime.core.shader.RuntimeShaderCompiler;
import io.github.libfdx.runtime.core.shader.RuntimeShaderReflection;
import java.io.IOException;
import java.util.Arrays;
import java.util.Base64;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class ShaderBundleWriterTest {
    private static final String SOURCE = "@compute @workgroup_size(4) fn clearValues() {}";
    // Native Tint FDXI reflection for SOURCE. Keep the unit test independent of the desktop runtime.
    private static final RuntimeShaderReflection REFLECTION = RuntimeShaderReflection.fromBytes(Base64.getDecoder().decode(
            "RkRYSQEAAAABAAAACwAAAGNsZWFyVmFsdWVzAwAAAAEAAAAEAAAAAQAAAAEAAAAAAAAAAAAAAP////8AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="));
    private static final RuntimeShaderCompiler COMPILER = request -> RuntimeShaderCompileResult.text(request.source(), REFLECTION);
    private static final ShaderTarget WGPU = ShaderTarget.WGPU_WGSL;

    @Test
    void roundTripPreservesComputeAndUsesDeterministicOrdering() throws IOException {
        var writer = new ShaderBundleWriter(COMPILER, "example-1");
        byte[] archive = writer.write(SOURCE, ShaderTarget.WEBGPU_WGSL, WGPU);
        assertArrayEquals(archive, writer.write(SOURCE, WGPU, ShaderTarget.WEBGPU_WGSL));
        for (ShaderTarget target : new ShaderTarget[]{WGPU, ShaderTarget.WEBGPU_WGSL}) {
            var library = ShaderBundleArchive.read(archive, SOURCE, target, "example-1");
            assertNotNull(library);
            assertEquals("example-1", library.producer());
            assertEquals(target, library.target());
            assertNotNull(library.reflection().findEntryPoint(ShaderStage.COMPUTE, "clearValues"));
            var original = ShaderModuleDescriptor.wgsl("fill", SOURCE);
            var prepared = library.prepare(original);
            assertNotSame(original, prepared);
            assertNull(original.targetArtifact());
            assertEquals("fill", prepared.label());
            assertEquals(target.id(), prepared.targetArtifact().target());
            assertTrue(library.bundle(original).hasTarget(target));
            assertNull(library.prepare(ShaderModuleDescriptor.wgsl("changed", SOURCE + "\n")).targetArtifact());
        }
    }

    @Test
    void invalidatesIncompatibleInputsAndDetectsTruncationAndDamage() throws IOException {
        byte[] archive = new ShaderBundleWriter(COMPILER, "example-1").write(SOURCE);
        assertNull(ShaderBundleArchive.read(archive, SOURCE, WGPU, "example-2"));
        assertNull(ShaderBundleArchive.read(archive, SOURCE + " ", WGPU));
        assertNull(ShaderBundleArchive.read(archive, SOURCE, ShaderTarget.WEBGL_GLSL_ES));
        assertThrows(IOException.class, () -> ShaderBundleArchive.read(Arrays.copyOf(archive, archive.length - 1), SOURCE, WGPU));
        assertThrows(IOException.class, () -> ShaderBundleArchive.read(Arrays.copyOf(archive, archive.length + 1), SOURCE, WGPU));
        archive[archive.length - 5] ^= 1;
        assertThrows(IOException.class, () -> ShaderBundleArchive.read(archive, SOURCE, WGPU));
        archive[7] ^= 1;
        assertNull(ShaderBundleArchive.read(archive, SOURCE, WGPU));
    }

    @Test
    void validatesCompilerAndEntrySelections() {
        assertThrows(IllegalArgumentException.class, () -> new ShaderBundleWriter(COMPILER));
        var writer = new ShaderBundleWriter(COMPILER, "example-1");
        var entry = ShaderEntryPointSelection.of(ShaderStage.COMPUTE, "clearValues");
        assertThrows(IllegalArgumentException.class, () -> writer.writeSelected(SOURCE,
                new ShaderEntryPointSelection[]{entry, entry}));
        assertThrows(io.github.libfdx.core.FdxException.class, () -> writer.writeSelected(SOURCE,
                new ShaderEntryPointSelection[]{ShaderEntryPointSelection.of(ShaderStage.COMPUTE, "missing")}));
        var broken = new ShaderBundleWriter(request -> RuntimeShaderCompileResult.text("wrong source", REFLECTION), "bad");
        assertThrows(IOException.class, () -> broken.write(SOURCE));
        assertThrows(IOException.class, () -> writer.write(SOURCE, ShaderTarget.VULKAN_SPIRV));
    }

}
