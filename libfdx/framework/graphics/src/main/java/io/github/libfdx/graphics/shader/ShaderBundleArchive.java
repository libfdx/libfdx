package io.github.libfdx.graphics.shader;

import io.github.libfdx.graphics.shader.internal.ShaderArchiveFormat;
import io.github.libfdx.graphics.shader.internal.ShaderTranslationCache;
import io.github.libfdx.graphics.shader.reflection.ShaderReflection;
import io.github.libfdx.graphics.shader.target.RuntimeShaderTargetCompiler;
import io.github.libfdx.graphics.shader.target.ShaderCompilerRegistry;
import io.github.libfdx.graphics.shader.target.ShaderTarget;
import io.github.libfdx.graphics.shader.target.ShaderTargetId;
import io.github.libfdx.graphics.shader.target.artifact.ShaderTargetArtifact;
import io.github.libfdx.graphics.shader.target.verification.RuntimeWgslTargetVerifier;
import io.github.libfdx.graphics.shader.target.verification.ShaderVerificationRequirement;
import io.github.libfdx.runtime.core.shader.RuntimeShaderCompileResult;
import io.github.libfdx.runtime.core.shader.RuntimeShaderCompileStage;
import io.github.libfdx.runtime.core.shader.RuntimeShaderCompiler;
import io.github.libfdx.runtime.core.shader.internal.NativeRuntimeShaderResultEnvelope;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.zip.GZIPInputStream;

/**
 * Portable stages for one target of a handwritten WGSL library. Create during
 * loading using the exact source passed to the offline ShaderBundleWriter.
 * The archive retains the immutable source and decoded results, never the input
 * byte array, a device or a live compiler. The provider still links pipelines.
 */
public final class ShaderBundleArchive {
    private final String source, producer;
    private final ShaderTarget target;
    private final ShaderReflection layout;
    private final Map<String, RuntimeShaderCompileResult> stages;
    private final ShaderCompilerRegistry registry;
    private final ShaderTargetArtifact module;

    /**
     * Read only the selected target and common reflection. Return null for an
     * obsolete schema, changed source, missing target or incompatible compiler.
     * Malformed data throws IOException. In either case use the original WGSL.
     */
    public static ShaderBundleArchive read(byte[] bytes, String source, ShaderTarget target) throws IOException {
        return read(bytes, source, target, null);
    }

    /** Optionally pin the offline compiler identity. Null accepts any producer with the current runtime ABI. */
    public static ShaderBundleArchive read(byte[] bytes, String source, ShaderTarget target,
            String expectedProducer) throws IOException {
        Objects.requireNonNull(source);
        Objects.requireNonNull(target);
        var raw = new ByteArrayInputStream(bytes);
        try (var input = new DataInputStream(raw)) {
            if (input.readInt() != ShaderArchiveFormat.MAGIC || input.readInt() != ShaderArchiveFormat.VERSION)
                return null;
            String producer = input.readUTF();
            if (producer.isBlank()) throw new IOException("Missing shader compiler identity");
            if (expectedProducer != null && !expectedProducer.equals(producer)) return null;
            String fingerprint = input.readUTF();
            if (!fingerprint.equals(ShaderArchiveFormat.fingerprint(source, producer))) return null;
            int blocks = input.readUnsignedShort();
            if (blocks == 0 || blocks > ShaderTarget.values().length) throw new IOException("Invalid shader target count");
            var seen = new HashSet<ShaderTarget>();
            Map<String, RuntimeShaderCompileResult> common = null, selected = null;
            for (int i = 0; i < blocks; i++) {
                var kind = ShaderTarget.fromId(ShaderTargetId.of(input.readUTF()));
                if (!seen.add(kind)) throw new IOException("Duplicate shader target " + kind);
                int length = input.readInt();
                String checksum = input.readUTF();
                if (length <= 0 || length > ShaderArchiveFormat.MAX_BLOCK_BYTES || length > raw.available())
                    throw new IOException("Invalid shader block length");
                int offset = bytes.length - raw.available();
                if (kind == target || kind == ShaderTarget.WGPU_WGSL) {
                    if (!checksum.equals(ShaderArchiveFormat.checksum(fingerprint, kind, bytes, offset, length)))
                        throw new IOException("Invalid shader block checksum for " + kind);
                    var results = decode(bytes, offset, length, source, kind);
                    if (kind == ShaderTarget.WGPU_WGSL) common = results;
                    if (kind == target) selected = results;
                }
                if (raw.skip(length) != length) throw new IOException("Truncated shader block");
            }
            if (common == null || raw.available() != 0) throw new IOException("Invalid shader module directory");
            if (selected == null) return null;
            var reflection = ShaderReflection.fromRuntime(common.get(key(RuntimeShaderCompileStage.MODULE, "")).reflection());
            return new ShaderBundleArchive(source, producer, target, reflection, selected);
        } catch (RuntimeException invalid) {
            throw new IOException("Invalid shader archive", invalid);
        }
    }

    private static Map<String, RuntimeShaderCompileResult> decode(byte[] bytes, int offset, int length,
            String source, ShaderTarget target) throws IOException {
        var results = new HashMap<String, RuntimeShaderCompileResult>();
        boolean module = ShaderArchiveFormat.module(target);
        try (var input = new DataInputStream(new GZIPInputStream(new ByteArrayInputStream(bytes, offset, length)))) {
            int count = input.readUnsignedShort();
            if (count == 0 || count > ShaderArchiveFormat.MAX_ENTRIES || (module && count != 1))
                throw new IOException("Invalid shader entry count");
            int remaining = ShaderArchiveFormat.MAX_BLOCK_BYTES;
            for (int i = 0; i < count; i++) {
                var stage = RuntimeShaderCompileStage.valueOf(input.readUTF());
                String name = input.readUTF();
                if (module != (stage == RuntimeShaderCompileStage.MODULE) || module != name.isEmpty())
                    throw new IOException("Unexpected shader entry " + name);
                int size = input.readInt();
                if (size <= 0 || size > ShaderArchiveFormat.MAX_ENTRY_BYTES || size > remaining)
                    throw new IOException("Invalid shader entry size");
                remaining -= size;
                byte[] data = new byte[size];
                input.readFully(data);
                var result = NativeRuntimeShaderResultEnvelope.decode(data);
                var request = ShaderArchiveFormat.request(source, target, stage, name);
                if (!ShaderTranslationCache.valid(request, result)) throw new IOException("Invalid shader entry " + name);
                if (results.put(key(stage, name), result) != null) throw new IOException("Duplicate shader entry " + name);
            }
            if (input.read() != -1) throw new IOException("Trailing shader data");
        }
        return results;
    }

    private static String key(RuntimeShaderCompileStage stage, String name) {
        return stage.name() + "/" + name;
    }

    private ShaderBundleArchive(String source, String producer, ShaderTarget target, ShaderReflection layout,
            Map<String, RuntimeShaderCompileResult> stages) {
        this.source = source;
        this.producer = producer;
        this.target = target;
        this.layout = layout;
        this.stages = stages;
        RuntimeShaderCompiler compiler = request -> stages.get(key(request.stage(), request.entryPoint()));
        registry = ShaderCompilerRegistry.builder()
                .compiler(new RuntimeShaderTargetCompiler(compiler, RuntimeShaderTargetCompiler.VERSION + "/" + producer))
                .verifier(new RuntimeWgslTargetVerifier(compiler)).build();
        module = ShaderArchiveFormat.module(target) ? artifact(ShaderModuleDescriptor.wgsl("WGSL", source)) : null;
    }

    /** Identity of the offline compiler that produced the checksummed blocks. */
    public String producer() {
        return producer;
    }

    public ShaderTarget target() {
        return target;
    }

    public ShaderReflection reflection() {
        return layout;
    }

    private boolean contains(ShaderStage stage, String name) {
        if (layout.findEntryPoint(stage, name) == null) return false;
        return module != null || stages.containsKey(key(RuntimeShaderCompileStage.valueOf(stage.name()), name));
    }

    private boolean includes(ShaderModuleDescriptor descriptor) {
        if (!source.equals(descriptor.wgslSource())) return false;
        if (ShaderModuleDescriptors.computeOnly(layout)) {
            for (var entry : layout.entryPoints()) if (!contains(entry.stage(), entry.name())) return false;
            return true;
        }
        return contains(ShaderStage.VERTEX, descriptor.vertexEntryPoint())
                && contains(ShaderStage.FRAGMENT, descriptor.fragmentEntryPoint());
    }

    private ShaderTargetArtifact artifact(ShaderModuleDescriptor descriptor) {
        var verification = ShaderArchiveFormat.module(target) ? ShaderVerificationRequirement.REQUIRED
                : ShaderVerificationRequirement.PROVIDER_PIPELINE;
        return ShaderModuleDescriptors.requireTarget(descriptor.copy().reflection(layout),
                target.id(), target.format(), target.environment(), registry, verification, "shader archive").targetArtifact();
    }

    /**
     * Select the requested render pair or compute-only module, preserving reflected
     * bindings and entry remaps. Returns null if the source or selection is absent.
     */
    public ShaderBundle bundle(ShaderModuleDescriptor descriptor) {
        if (!includes(descriptor)) return null;
        return ShaderBundle.builder(descriptor.label()).wgsl(source).reflection(layout).profile(layout.profile())
                .artifact(module != null ? module : artifact(descriptor)).build();
    }

    /** Returns a new descriptor. Missing entries or changed source keep the original source path. */
    public ShaderModuleDescriptor prepare(ShaderModuleDescriptor descriptor) {
        ShaderBundle selected = bundle(descriptor);
        if (selected == null) return descriptor.copy();
        return selected.descriptorForTarget(target).entryPoints(descriptor.vertexEntryPoint(), descriptor.fragmentEntryPoint());
    }

}
