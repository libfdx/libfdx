package io.github.libfdx.graphics.g3d.asset;

import io.github.libfdx.core.FdxException;
import io.github.libfdx.json.JsonReader;
import io.github.libfdx.json.JsonValue;
import java.nio.ByteBuffer;

/**
 * CPU views of mesh-local triangle primitives in a self-contained GLB 2.0 file.
 * For collision, instancing, offline tools and renderers that pack their own vertex layouts.
 * Use {@link G3DAssetLoaders} to import a complete scene with materials and animation.
 *
 * <p>Creation and attribute lookup are synchronous and may be done on a worker. Keep the input
 * bytes unchanged while any view is in use. The views have no graphics resources to dispose.
 * Confine each document to one thread during lookup. Sparse accessors expand on first lookup,
 * dense ones read directly from the file. Accessor bounds are checked at lookup and individual
 * indices and float components when read. Node transforms are deliberately left to the caller.
 */
public final class GlbGeometry {
    private final JsonValue document;
    private final JsonValue meshes;
    private final GltfAccessors accessors;

    /** Read the document and embedded buffer. External buffers are unsupported in this API. */
    public GlbGeometry(byte[] bytes) {
        GltfSource source = GltfSource.read(bytes);
        if (source.binary == null) throw new FdxException("GLB geometry requires an embedded binary chunk");
        document = new JsonReader().parse(source.json);
        GltfValidation.document(document);
        JsonValue buffers = document.require("buffers");
        if (buffers.arrayValues().size() != 1 || buffers.require(0).get("uri") != null)
            throw new FdxException("Expected one embedded GLB buffer");
        accessors = new GltfAccessors(document, new byte[][] {bytes}, source);
        meshes = document.require("meshes");
    }

    /** Borrow the metadata for node transforms, materials and extras. Treat it as read-only. */
    public JsonValue document() {
        return document;
    }

    public int meshCount() {
        return meshes.arrayValues().size();
    }

    /** Returns the authored name or an empty string. Names need not be unique. */
    public String meshName(int mesh) {
        return meshes.require(mesh).stringValue("name", "");
    }

    public int primitiveCount(int mesh) {
        return meshes.require(mesh).require("primitives").arrayValues().size();
    }

    /** Returns one mesh-local primitive, with optional explicit indices. */
    public Primitive triangles(int mesh, int primitive) {
        return new Primitive(accessors, meshes.require(mesh).require("primitives").require(primitive));
    }

    /** An indexed or unindexed triangle list. Resolve attribute views once outside vertex loops. */
    public static final class Primitive {
        private final GltfAccessors accessors;
        private final JsonValue attributes;
        private final GltfAccessors.Accessor indices;
        private final int vertices, corners;

        private Primitive(GltfAccessors accessors, JsonValue primitive) {
            if (GltfAccessors.integer(primitive, "mode", 4) != 4)
                throw new FdxException("Expected glTF TRIANGLES");
            this.accessors = accessors;
            attributes = primitive.require("attributes");
            var position = accessors.geometry(GltfAccessors.integer(attributes, "POSITION", -1), "POSITION");
            vertices = position.count;
            indices = primitive.get("indices") == null ? null
                    : accessors.geometry(GltfAccessors.integer(primitive, "indices", -1), "INDICES");
            corners = indices == null ? vertices : indices.count;
            if (corners % 3 != 0) throw new FdxException("Incomplete triangle list");
        }

        public int vertexCount() {
            return vertices;
        }

        public int cornerCount() {
            return corners;
        }

        /** Look up the vertex referenced by a triangle corner. */
        public int index(int corner) {
            if (corner < 0 || corner >= corners) throw new IndexOutOfBoundsException();
            int vertex = indices == null ? corner : indices.index(corner);
            if (vertex >= vertices) throw new FdxException("glTF index outside POSITION");
            return vertex;
        }

        /** Includes application attributes whose semantic starts with an underscore. */
        public boolean has(String semantic) {
            return attributes.get(semantic) != null;
        }

        /** Resolve a required attribute and check its shape and vertex count. */
        public Attribute attribute(String semantic, int components) {
            int index = GltfAccessors.integer(attributes, semantic, -1);
            if (index < 0) throw new FdxException("Missing glTF attribute " + semantic);
            var field = accessors.geometry(index, semantic);
            if (field.count != vertices || field.components != components)
                throw new FdxException("Unexpected glTF attribute dimensions for " + semantic);
            return new Attribute(field);
        }

    }

    /** Read-only scalar or vector data. Integer normalization follows the accessor declaration. */
    public static final class Attribute {
        private final GltfAccessors.Accessor field;

        private Attribute(GltfAccessors.Accessor field) {
            this.field = field;
        }

        /** Byte distance between successive elements in a dense view. */
        public int byteStride() {
            return field.stride;
        }

        /**
         * Borrow a little-endian, read-only slice starting at this field when all requested fields
         * are adjacent FLOAT vectors in the given order. Returns null for a different layout or
         * sparse data. The last element ends at the last field. Advance by {@link #byteStride()}
         * between elements. Raw values bypass the per-component finite checks of {@link #get}.
         */
        public ByteBuffer interleavedFloats(Attribute... following) {
            if (!field.packedFloat(0, field)) return null;
            int width = field.elementBytes;
            for (Attribute other : following) {
                if (!other.field.packedFloat(width, field)) return null;
                width += other.field.elementBytes;
            }
            return width <= field.stride ? field.bytes(width) : null;
        }

        /** Read a single component without materializing an array. */
        public float get(int vertex, int component) {
            if (vertex < 0 || vertex >= field.count || component < 0 || component >= field.components)
                throw new IndexOutOfBoundsException();
            return field.value(vertex, component);
        }

        /** Copy all components of a single vertex to caller-owned storage. */
        public void copy(int vertex, float[] target, int offset) {
            if (vertex < 0 || vertex >= field.count) throw new IndexOutOfBoundsException();
            for (int i = 0; i < field.components; i++) target[offset + i] = field.value(vertex, i);
        }

    }

}
