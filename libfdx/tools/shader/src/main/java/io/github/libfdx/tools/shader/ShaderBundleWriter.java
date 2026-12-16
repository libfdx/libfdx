package io.github.libfdx.tools.shader;

import io.github.libfdx.graphics.shader.ShaderStage;
import io.github.libfdx.graphics.shader.internal.ShaderArchiveFormat;
import io.github.libfdx.graphics.shader.internal.ShaderTranslationCache;
import io.github.libfdx.graphics.shader.reflection.ShaderReflection;
import io.github.libfdx.graphics.shader.target.ShaderEntryPointSelection;
import io.github.libfdx.graphics.shader.target.ShaderTarget;
import io.github.libfdx.runtime.core.shader.RuntimeShaderCompileResult;
import io.github.libfdx.runtime.core.shader.RuntimeShaderCompileStage;
import io.github.libfdx.runtime.core.shader.RuntimeShaderCompiler;
import io.github.libfdx.runtime.core.shader.internal.NativeRuntimeShaderResultEnvelope;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.EnumSet;
import java.util.Objects;
import java.util.TreeSet;
import java.util.zip.GZIPOutputStream;

/**
 * Offline packager for a finished WGSL module. The host supplies and owns the
 * compiler. Results contain portable shader data only. Driver pipelines are
 * still created on the target device. See {@code ShaderBundleArchive} for loading.
 */
public final class ShaderBundleWriter {
    private final RuntimeShaderCompiler compiler;
    private final String producer;

    /** Uses the compiler's binary cache identity. */
    public ShaderBundleWriter(RuntimeShaderCompiler compiler) {
        this(compiler, compiler.cacheIdentity());
    }

    /** Supply a stable version including the toolchain and options when no binary identity is available. */
    public ShaderBundleWriter(RuntimeShaderCompiler compiler, String producer) {
        this.compiler = Objects.requireNonNull(compiler);
        if (producer == null || producer.isBlank()) throw new IllegalArgumentException("Missing shader compiler identity");
        this.producer = producer;
    }

    /** Always include the reflected WGPU WGSL module. Translate all reflected entries for additional targets. */
    public byte[] write(String source, ShaderTarget... targets) throws IOException {
        return writeSelected(source, new ShaderEntryPointSelection[0], targets);
    }

    /**
     * An empty selection translates every entry. The selection limits translated
     * targets only. WGSL modules retain all entry points. Each selection must exist
     * in the compiler reflection. The returned bytes belong to the caller.
     */
    public byte[] writeSelected(String source, ShaderEntryPointSelection[] entries, ShaderTarget... targets)
            throws IOException {
        var requested = EnumSet.of(ShaderTarget.WGPU_WGSL);
        for (ShaderTarget target : targets) requested.add(target);
        var module = compile(source, ShaderTarget.WGPU_WGSL, RuntimeShaderCompileStage.MODULE, "");
        var layout = ShaderReflection.fromRuntime(module.reflection());
        var selected = select(layout, entries);
        String fingerprint = ShaderArchiveFormat.fingerprint(source, producer);
        var bytes = new ByteArrayOutputStream();
        try (var output = new DataOutputStream(bytes)) {
            output.writeInt(ShaderArchiveFormat.MAGIC);
            output.writeInt(ShaderArchiveFormat.VERSION);
            output.writeUTF(producer);
            output.writeUTF(fingerprint);
            output.writeShort(requested.size());
            for (ShaderTarget target : requested) {
                byte[] block = block(source, target, module, selected);
                if (block.length > ShaderArchiveFormat.MAX_BLOCK_BYTES) throw new IOException("Shader block too large");
                output.writeUTF(target.id().value());
                output.writeInt(block.length);
                output.writeUTF(ShaderArchiveFormat.checksum(fingerprint, target, block, 0, block.length));
                output.write(block);
            }
        }
        return bytes.toByteArray();
    }

    private static TreeSet<ShaderEntryPointSelection> select(ShaderReflection reflection,
            ShaderEntryPointSelection[] entries) {
        var selected = new TreeSet<ShaderEntryPointSelection>();
        if (entries.length == 0) {
            for (var entry : reflection.entryPoints())
                selected.add(ShaderEntryPointSelection.of(entry.stage(), entry.name()));
        } else {
            for (var entry : entries) {
                reflection.requireEntryPoint(ShaderStage.valueOf(entry.stage().name()), entry.entryPoint());
                if (!selected.add(entry)) throw new IllegalArgumentException("Duplicate entry " + entry.entryPoint());
            }
        }
        if (selected.size() > ShaderArchiveFormat.MAX_ENTRIES)
            throw new IllegalArgumentException("Too many shader entry points");
        return selected;
    }

    private byte[] block(String source, ShaderTarget target, RuntimeShaderCompileResult module,
            TreeSet<ShaderEntryPointSelection> selected) throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var out = new DataOutputStream(new GZIPOutputStream(bytes))) {
            if (ShaderArchiveFormat.module(target)) {
                out.writeShort(1);
                var result = target == ShaderTarget.WGPU_WGSL ? module
                        : compile(source, target, RuntimeShaderCompileStage.MODULE, "");
                writeEntry(out, RuntimeShaderCompileStage.MODULE, "", result);
            } else {
                if (selected.isEmpty()) throw new IOException("No reflected entries for " + target);
                out.writeShort(selected.size());
                long total = 0;
                for (var entry : selected) {
                    var stage = RuntimeShaderCompileStage.valueOf(entry.stage().name());
                    var result = compile(source, target, stage, entry.entryPoint());
                    total += writeEntry(out, stage, entry.entryPoint(), result);
                    if (total > ShaderArchiveFormat.MAX_BLOCK_BYTES) throw new IOException("Too much shader data");
                }
            }
        }
        return bytes.toByteArray();
    }

    private static int writeEntry(DataOutputStream out, RuntimeShaderCompileStage stage, String name,
            RuntimeShaderCompileResult result) throws IOException {
        byte[] data = NativeRuntimeShaderResultEnvelope.encode(result);
        if (data.length > ShaderArchiveFormat.MAX_ENTRY_BYTES) throw new IOException("Shader entry too large");
        out.writeUTF(stage.name());
        out.writeUTF(name);
        out.writeInt(data.length);
        out.write(data);
        return data.length;
    }

    private RuntimeShaderCompileResult compile(String source, ShaderTarget target,
            RuntimeShaderCompileStage stage, String name) throws IOException {
        var request = ShaderArchiveFormat.request(source, target, stage, name);
        var result = compiler.compile(request);
        if (!ShaderTranslationCache.valid(request, result)) {
            var message = new StringBuilder("Invalid shader result for ").append(target).append(' ')
                    .append(stage).append(' ').append(name);
            if (result != null) for (var diagnostic : result.diagnostics()) message.append('\n').append(diagnostic.message());
            throw new IOException(message.toString());
        }
        return result;
    }

}
