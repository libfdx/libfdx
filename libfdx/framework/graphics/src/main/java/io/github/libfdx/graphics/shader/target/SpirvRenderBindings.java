package io.github.libfdx.graphics.shader.target;

import io.github.libfdx.core.FdxException;
import io.github.libfdx.graphics.shader.reflection.ShaderBinding;
import io.github.libfdx.graphics.shader.target.artifact.ShaderArtifactStage;
import io.github.libfdx.graphics.shader.target.artifact.ShaderStageArtifact;
import io.github.libfdx.graphics.shader.target.binding.ShaderBindingRemap;
import io.github.libfdx.graphics.shader.target.binding.ShaderTargetBinding;
import io.github.libfdx.graphics.shader.target.binding.ShaderTranslatedInterface;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.HashMap;
import java.util.Map;

/**
 * Tint compacts combined image samplers independently for each entry point.
 * A render pipeline shares one descriptor set across stages. Link the stage
 * slots to the merged reflection before caching the artifact. The canonical
 * API and the original per-entry compilation results remain unchanged.
 */
final class SpirvRenderBindings {
    private static final int OP_DECORATE = 71, BINDING = 33, DESCRIPTOR_SET = 34;

    private SpirvRenderBindings() {
    }

    static ShaderTranslatedInterface link(ShaderStageArtifact[] stages, ShaderTranslatedInterface layout) {
        ShaderBindingRemap[] bindings = layout.bindings();
        for (int i = 0; i < stages.length; i++) {
            ShaderStageArtifact stage = stages[i];
            if (stage.stage() != ShaderArtifactStage.VERTEX && stage.stage() != ShaderArtifactStage.FRAGMENT) continue;
            Map<Long, Integer> slots = new HashMap<>();
            int ordinal = 0;
            for (ShaderBinding resource : layout.canonical().bindings()) {
                // A module can also contain entry points for unrelated passes.
                // Count the union of the selected stages only, just like ShaderRenderBindings.
                if (layout.findBinding(resource.group(), resource.binding()) == null) continue;
                switch (resource.resourceKind()) {
                    case SAMPLED_TEXTURE, DEPTH_TEXTURE, MULTISAMPLED_TEXTURE, DEPTH_MULTISAMPLED_TEXTURE, EXTERNAL_TEXTURE:
                        break;
                    default:
                        continue;
                }
                for (ShaderBindingRemap binding : bindings) {
                    if (binding.stage() != stage.stage() || binding.sourceGroup() != resource.group()
                            || binding.sourceBinding() != resource.binding() || binding.targetCount() != 1) continue;
                    long key = key(binding.targetGroup(), binding.targetBinding());
                    if (slots.put(key, ordinal) != null) throw new FdxException("Conflicting SPIR-V image descriptors");
                }
                ordinal++;
            }
            slots.entrySet().removeIf(e -> e.getKey().intValue() == e.getValue());
            if (slots.isEmpty()) continue;
            byte[] bytes = stage.payload();
            relocate(bytes, slots);
            stages[i] = ShaderStageArtifact.binary(stage.stage(), stage.entryPoint(), stage.format(), bytes);
            // The image and its paired sampler share the same physical slot.
            for (int j = 0; j < bindings.length; j++) {
                ShaderBindingRemap b = bindings[j];
                if (b.stage() != stage.stage() || b.targetCount() != 1) continue;
                ShaderTargetBinding target = b.target(0);
                Integer slot = slots.get(key(target.group(), target.binding()));
                if (slot == null) continue;
                ShaderTargetBinding moved = ShaderTargetBinding.of(target.namespace(), target.group(), slot,
                        target.role(), target.name());
                bindings[j] = ShaderBindingRemap.ofEntryPoint(b.stage(), b.sourceEntryPoint(), b.sourceGroup(),
                        b.sourceBinding(), new ShaderTargetBinding[] {moved}, b.kind());
            }
        }
        return ShaderTranslatedInterface.of(layout.canonical(), layout.target(), layout.entryPoints(), bindings);
    }

    private static long key(int group, int binding) {
        return (long) group << 32 | (binding & 0xffff_ffffL);
    }

    // SPIR-V permits decorations in any order. Only modify the numeric Binding
    // operand on IDs in the selected descriptor set, never other equal literals.
    private static void relocate(byte[] bytes, Map<Long, Integer> slots) {
        ByteBuffer data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        if (bytes.length < 20 || bytes.length % 4 != 0 || data.getInt(0) != 0x07230203)
            throw new FdxException("Invalid SPIR-V header during descriptor linking");
        Map<Integer, Integer> groups = new HashMap<>(), offsets = new HashMap<>();
        for (int pos = 20; pos < bytes.length;) {
            int instruction = data.getInt(pos), length = (instruction >>> 16) * 4;
            if (length == 0 || length > bytes.length - pos) throw new FdxException("Invalid SPIR-V instruction length");
            if ((instruction & 65535) == OP_DECORATE && length == 16) {
                int id = data.getInt(pos + 4), decoration = data.getInt(pos + 8);
                if (decoration == DESCRIPTOR_SET) groups.put(id, data.getInt(pos + 12));
                if (decoration == BINDING) offsets.put(id, pos + 12);
            }
            pos += length;
        }
        for (var entry : offsets.entrySet()) {
            Integer group = groups.get(entry.getKey());
            if (group == null) continue;
            int offset = entry.getValue();
            Integer slot = slots.get(key(group, data.getInt(offset)));
            if (slot != null) data.putInt(offset, slot);
        }
    }

}
