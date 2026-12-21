package io.github.libfdx.graphics.vertex;

import io.github.libfdx.core.FdxException;
import io.github.libfdx.graphics.internal.PortableSha256;

import java.util.Arrays;
import java.util.Objects;

/**
 * Describes one vertex or instance stream. Stride and offsets use bytes and
 * must be four-byte aligned for the supported formats. Every attribute must
 * fit in the stride. Padding after the final attribute is optional at the
 * very end of a buffer.
 *
 * @author xpenatan
 */
public final class VertexLayout {
    private final int arrayStride;
    private final int attributeEnd;
    private final VertexStepMode stepMode;
    private final VertexAttribute[] attributes;
    private final String structuralKey;

    private VertexLayout(int arrayStride, VertexStepMode stepMode, VertexAttribute[] attributes) {
        if (arrayStride <= 0 || (arrayStride & 3) != 0) {
            throw new FdxException("Vertex layout stride must be a positive multiple of four bytes");
        }
        if (stepMode == null) {
            throw new FdxException("Vertex layout step mode cannot be null");
        }
        if (attributes == null || attributes.length == 0) {
            throw new FdxException("Vertex layout must contain at least one attribute");
        }
        int end = 0;
        for (int i = 0; i < attributes.length; i++) {
            VertexAttribute attribute = attributes[i];
            if (attribute == null) {
                throw new FdxException("Vertex layout attribute cannot be null");
            }
            int bytes = attribute.format().byteSize();
            if ((attribute.offset() & 3) != 0 || attribute.offset() > arrayStride - bytes) {
                throw new FdxException("Vertex attribute at location " + attribute.location() + " (offset "
                        + attribute.offset() + ", " + bytes + " bytes) must be four-byte aligned and fit stride " + arrayStride);
            }
            for (int j = 0; j < i; j++) {
                if (attributes[j].location() == attribute.location())
                    throw new FdxException("Duplicate vertex attribute location " + attribute.location());
            }
            end = Math.max(end, attribute.offset() + bytes);
        }
        this.attributeEnd = end;
        this.arrayStride = arrayStride;
        this.stepMode = stepMode;
        this.attributes = copy(attributes);
        structuralKey = computeStructuralKey();
    }

    /**
     * Creates a vertex layout from the supplied values.
     *
     * @param arrayStride the array stride
     * @param attributes the attributes
     * @return a new vertex layout
     */
    public static VertexLayout of(int arrayStride, VertexAttribute... attributes) {
        return new VertexLayout(arrayStride, VertexStepMode.VERTEX, attributes);
    }

    /**
     * Creates a vertex layout from the supplied values.
     *
     * @param arrayStride the array stride
     * @param stepMode the step mode
     * @param attributes the attributes
     * @return a new vertex layout
     */
    public static VertexLayout of(int arrayStride, VertexStepMode stepMode, VertexAttribute... attributes) {
        return new VertexLayout(arrayStride, stepMode, attributes);
    }

    /**
     * Creates a vertex layout.
     *
     * @param arrayStride the array stride
     * @param attributes the attributes
     * @return a new vertex layout
     */
    public static VertexLayout instance(int arrayStride, VertexAttribute... attributes) {
        return new VertexLayout(arrayStride, VertexStepMode.INSTANCE, attributes);
    }

    /**
     * Returns the array stride.
     *
     * @return the array stride
     */
    public int arrayStride() {
        return arrayStride;
    }

    /** Exclusive byte end of the last attribute in a record, excluding trailing padding. */
    public int attributeEnd() {
        return attributeEnd;
    }

    /**
     * Returns the step mode.
     *
     * @return the step mode
     */
    public VertexStepMode stepMode() {
        return stepMode;
    }

    /**
     * Returns the attributes.
     *
     * @return the attributes
     */
    public VertexAttribute[] attributes() {
        return copy(attributes);
    }

    /**
     * Returns the number of attributes in this layout without creating a defensive copy.
     *
     * @return the attribute count
     */
    public int attributeCount() {
        return attributes.length;
    }

    /**
     * Returns an attribute in this layout without creating a defensive copy.
     *
     * @param index the zero-based attribute index
     * @return the attribute at the supplied index
     */
    public VertexAttribute attribute(int index) {
        return attributes[index];
    }

    /**
     * Returns a deterministic structural cache key.
     *
     * @return structural key
     */
    public String structuralKey() {
        return structuralKey;
    }

    @Override
    public boolean equals(Object object) {
        return object instanceof VertexLayout other
                && arrayStride == other.arrayStride && stepMode == other.stepMode
                && Arrays.equals(attributes, other.attributes);
    }

    @Override
    public int hashCode() {
        return Objects.hash(arrayStride, stepMode, Arrays.hashCode(attributes));
    }

    private String computeStructuralKey() {
        PortableSha256 digest = new PortableSha256()
                .updateSizedUtf8("fdx-vertex-layout-v1")
                .updateInt(arrayStride)
                .updateSizedUtf8(stepMode.name())
                .updateInt(attributes.length);
        for (VertexAttribute attribute : attributes) {
            digest.updateInt(attribute.location())
                    .updateSizedUtf8(attribute.format().name())
                    .updateInt(attribute.offset());
        }
        return digest.digestHex();
    }

    private static VertexAttribute[] copy(VertexAttribute[] source) {
        VertexAttribute[] copy = new VertexAttribute[source.length];
        for (int i = 0; i < source.length; i++) {
            copy[i] = source[i];
        }
        return copy;
    }
}
