package io.github.libfdx.graphics.internal;

import io.github.libfdx.core.FdxException;
import io.github.libfdx.graphics.buffer.Buffer;
import io.github.libfdx.graphics.pipeline.RenderPipelineDescriptor;
import io.github.libfdx.graphics.vertex.VertexLayout;
import io.github.libfdx.graphics.vertex.VertexStepMode;

/**
 * Immutable fetch requirements captured at pipeline creation. Providers own
 * resource identity and lifetime. No copies, GPU reads or index scans per draw.
 */
public final class DrawValidation {
    private final String label;
    private final VertexLayout[] layouts;
    private final boolean instanced;

    public DrawValidation(RenderPipelineDescriptor descriptor) {
        this(descriptor.label(), descriptor.vertexLayouts());
    }

    /** Takes ownership of the provider's immutable layout snapshot. */
    public DrawValidation(String label, VertexLayout[] layouts) {
        this.label = label;
        this.layouts = layouts;
        boolean instances = false;
        for (VertexLayout layout : layouts) instances |= layout.stepMode() == VertexStepMode.INSTANCE;
        instanced = instances;
    }

    public boolean instanced() {
        return instanced;
    }

    public static void requireSlot(int slot, int limit) {
        if (slot < 0 || slot >= limit)
            throw new FdxException("Vertex buffer slot " + slot + " is outside the device limit of " + limit);
    }

    /** Call after checking pass lifetime and before touching any native state. */
    public static boolean hasWork(int count, int instances, int first, int firstInstance) {
        if (count < 0 || instances < 0 || first < 0 || firstInstance < 0)
            throw new FdxException("Negative draw argument (count " + count + ", instanceCount " + instances
                    + ", first " + first + ", firstInstance " + firstInstance + ")");
        return count != 0 && instances != 0;
    }

    public void draw(Buffer[] vertices, int count, int instances, int first, int firstInstance) {
        checkStreams(vertices, count, instances, first, firstInstance);
    }

    public void drawIndexed(Buffer[] vertices, Buffer indices, int count, int instances, int first,
            int baseVertex, int firstInstance) {
        if (indices == null || indices.isDisposed())
            throw new FdxException("Pipeline '" + label + "' requires a live index buffer before drawIndexed");
        if (count > indices.size() / 2 - first)
            throw new FdxException("Pipeline '" + label + "' reads " + count + " uint16 indices from index "
                    + first + " in a " + indices.size() + "-byte buffer");
        // The index values live on the GPU. Repeated indices are legal, so
        // indexCount is not a vertex count. Check the smallest possible fetch.
        if (baseVertex < -65535)
            throw new FdxException("Pipeline '" + label + "' cannot address a vertex with uint16 indices and baseVertex " + baseVertex);
        checkStreams(vertices, 1, instances, Math.max(0, baseVertex), firstInstance);
    }

    private void checkStreams(Buffer[] vertices, int count, int instances, int first, int firstInstance) {
        for (int slot = 0; slot < layouts.length; slot++) {
            Buffer buffer = slot < vertices.length ? vertices[slot] : null;
            if (buffer == null || buffer.isDisposed())
                throw new FdxException("Pipeline '" + label + "' requires a live vertex buffer at slot " + slot);
            VertexLayout layout = layouts[slot];
            boolean instance = layout.stepMode() == VertexStepMode.INSTANCE;
            int start = instance ? firstInstance : first;
            int records = instance ? instances : count;
            int remaining = buffer.size() - layout.attributeEnd();
            // Equivalent to (start + records - 1) * stride + end <= size.
            // Keep the hot path in the signed int range, even on the JS backend.
            if (remaining < 0 || records - 1 > remaining / layout.arrayStride() - start) {
                long required = ((long) start + records - 1) * layout.arrayStride() + layout.attributeEnd();
                throw new FdxException("Pipeline '" + label + "' " + layout.stepMode() + " buffer slot " + slot
                        + " requires " + required + " bytes, bound " + buffer.size() + " (first " + start
                        + ", count " + records + ", stride " + layout.arrayStride() + ")");
            }
        }
    }

}
