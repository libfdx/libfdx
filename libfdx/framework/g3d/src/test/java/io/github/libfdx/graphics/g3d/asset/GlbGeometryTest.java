package io.github.libfdx.graphics.g3d.asset;

import io.github.libfdx.core.FdxException;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class GlbGeometryTest {
    private static final String TRIANGLE = """
            {"asset":{"version":"2.0"},"buffers":[{"byteLength":68}],
             "bufferViews":[{"buffer":0,"byteOffset":4,"byteLength":60,"byteStride":20},
                            {"buffer":0,"byteOffset":64,"byteLength":3}],
             "accessors":[{"bufferView":0,"componentType":5126,"count":3,"type":"VEC3","min":[0,0,0],"max":[1,1,0]},
                          {"bufferView":0,"byteOffset":12,"componentType":5126,"count":3,"type":"SCALAR"},
                          {"bufferView":0,"byteOffset":16,"componentType":5121,"normalized":true,"count":3,"type":"VEC4"},
                          {"bufferView":1,"componentType":5121,"count":3,"type":"SCALAR"}],
             "meshes":[{"name":"sample","primitives":[{"attributes":{"POSITION":0,"_MASK":1,"COLOR_0":2},"indices":3}]}]}
            """;

    @Test
    void borrowsContiguousFloatsAndReadsStridedNormalizedAttributes() {
        byte[] bytes = triangle(TRIANGLE);
        GlbGeometry scene = new GlbGeometry(bytes);
        assertEquals("sample", scene.meshName(0));
        var mesh = scene.triangles(0, 0);
        assertEquals(3, mesh.vertexCount());
        assertEquals(2, mesh.index(1));
        assertThrows(IndexOutOfBoundsException.class, () -> mesh.index(3));
        var position = mesh.attribute("POSITION", 3);
        var mask = mesh.attribute("_MASK", 1);
        var color = mesh.attribute("COLOR_0", 4);
        assertEquals(128 / 255f, color.get(1, 0));
        assertEquals(1f, color.get(2, 3));
        var packed = position.interleavedFloats(mask);
        assertTrue(packed.isReadOnly());
        assertEquals(ByteOrder.LITTLE_ENDIAN, packed.order());
        assertEquals(56, packed.remaining());
        assertEquals(20, position.byteStride());
        assertEquals(1f, packed.getFloat(position.byteStride()));
        assertEquals(2.5f, packed.getFloat(52));
        assertNull(position.interleavedFloats(mask, color));
        assertNull(mask.interleavedFloats(position));
        assertThrows(FdxException.class, () -> mesh.attribute("_MASK", 2));
        assertThrows(FdxException.class, () -> mesh.attribute("NORMAL", 3));
        assertThrows(IndexOutOfBoundsException.class, () -> mask.get(3, 0));
    }

    @Test
    void checksRangesTypesAndNonFiniteValues() {
        byte[] badIndex = triangle(TRIANGLE);
        badIndex[badIndex.length - 2] = 3;
        var mesh = new GlbGeometry(badIndex).triangles(0, 0);
        assertThrows(FdxException.class, () -> mesh.index(2));
        byte[] badFloat = triangle(TRIANGLE);
        ByteBuffer.wrap(badFloat).order(ByteOrder.LITTLE_ENDIAN).putFloat(badFloat.length - 64, Float.NaN);
        var field = new GlbGeometry(badFloat).triangles(0, 0).attribute("POSITION", 3);
        assertThrows(FdxException.class, () -> field.get(0, 0));
        for (String json : new String[]{
                TRIANGLE.replace(":68", ":69"),
                TRIANGLE.replace(":60", ":40"),
                TRIANGLE.replace(":20", ":4"),
                TRIANGLE.replace(":20", ":20.1"),
                TRIANGLE.replace("\"bufferView\":1", "\"bufferView\":1,\"normalized\":true")}) {
            assertThrows(FdxException.class, () -> new GlbGeometry(triangle(json)).triangles(0, 0));
        }
    }

    @Test
    void rejectsMalformedChunksAndMissingBinary() {
        byte[] bytes = triangle(TRIANGLE);
        assertThrows(FdxException.class, () -> new GlbGeometry(Arrays.copyOf(bytes, bytes.length - 1)));
        assertThrows(FdxException.class, () -> new GlbGeometry(TRIANGLE.getBytes(StandardCharsets.UTF_8)));
        for (int offset : new int[]{0, 4, 12, 16, bytes.length - 76, bytes.length - 72}) {
            byte[] broken = bytes.clone();
            ByteBuffer.wrap(broken).order(ByteOrder.LITTLE_ENDIAN).putInt(offset, -1);
            assertThrows(FdxException.class, () -> new GlbGeometry(broken));
        }
    }

    @Test
    void requiresQuantizationDeclarationAndPreservesLocalCoordinates() {
        var mesh = new GlbGeometry(quantized(true)).triangles(0, 0);
        assertEquals(2, mesh.index(2));
        var position = mesh.attribute("POSITION", 3);
        assertNull(position.interleavedFloats());
        float[] result = new float[3];
        position.copy(1, result, 0);
        assertArrayEquals(new float[]{1000, 0, 0}, result);
        assertThrows(FdxException.class, () -> new GlbGeometry(quantized(false)).triangles(0, 0));
    }

    static byte[] quantized(boolean enabled) {
        String extension = enabled ? """
                "extensionsUsed":["KHR_mesh_quantization"],"extensionsRequired":["KHR_mesh_quantization"],
                """ : "";
        String json = """
                {"asset":{"version":"2.0"},%s
                 "buffers":[{"byteLength":24}],"bufferViews":[{"buffer":0,"byteLength":24,"byteStride":8}],
                 "accessors":[{"bufferView":0,"componentType":5122,"type":"VEC3","count":3,
                               "min":[0,0,0],"max":[1000,1000,0]}],
                 "meshes":[{"primitives":[{"attributes":{"POSITION":0}}]}],
                 "nodes":[{"mesh":0,"scale":[0.001,0.001,0.001]}],"scenes":[{"nodes":[0]}],"scene":0}
                """.formatted(extension);
        return glb(json, ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN)
                .putShort(8, (short)1000).putShort(18, (short)1000).array());
    }

    private static byte[] triangle(String json) {
        ByteBuffer bin = ByteBuffer.allocate(68).order(ByteOrder.LITTLE_ENDIAN);
        bin.position(4);
        for (int i = 0; i < 3; i++) {
            bin.putFloat(i == 1 ? 1 : 0).putFloat(i == 2 ? 1 : 0).putFloat(0)
                    .putFloat(i + .5f).putInt(0xff000080);
        }
        return glb(json, bin.putInt(0x010200).array());
    }

    private static byte[] glb(String json, byte[] data) {
        byte[] text = json.getBytes(StandardCharsets.UTF_8);
        int padded = (text.length + 3) & ~3;
        ByteBuffer file = ByteBuffer.allocate(28 + padded + data.length).order(ByteOrder.LITTLE_ENDIAN);
        file.putInt(0x46546c67).putInt(2).putInt(file.capacity()).putInt(padded).putInt(0x4e4f534a).put(text);
        while (file.position() % 4 != 0) file.put((byte)' ');
        return file.putInt(data.length).putInt(0x004e4942).put(data).array();
    }

}
