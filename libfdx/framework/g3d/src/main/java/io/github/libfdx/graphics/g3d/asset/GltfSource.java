package io.github.libfdx.graphics.g3d.asset;

import io.github.libfdx.core.FdxException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/** Shared document framing. Borrow the original GLB bytes for the lifetime of the import. */
final class GltfSource {
    private static final int GLB = 0x46546c67, JSON = 0x4e4f534a, BIN = 0x004e4942;
    final String json;
    final byte[] binary;
    final int offset, length;

    private GltfSource(String json, byte[] binary, int offset, int length) {
        this.json = json;
        this.binary = binary;
        this.offset = offset;
        this.length = length;
    }

    static GltfSource read(byte[] bytes) {
        ByteBuffer input = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        if (bytes.length < 4 || input.getInt() != GLB)
            return new GltfSource(new String(bytes, StandardCharsets.UTF_8), null, 0, 0);
        if (bytes.length < 20 || input.getInt() != 2 || input.getInt() != bytes.length)
            throw new FdxException("Invalid GLB 2.0 header");
        String json = null;
        int offset = 0, length = 0;
        while (input.hasRemaining()) {
            if (input.remaining() < 8) throw new FdxException("Truncated GLB chunk header");
            int size = input.getInt(), type = input.getInt(), start = input.position();
            if (size < 0 || size > input.remaining() || (size & 3) != 0)
                throw new FdxException("Invalid GLB chunk length");
            if (type == JSON && json == null) {
                json = new String(bytes, start, size, StandardCharsets.UTF_8);
            } else if (json == null || type == JSON) {
                throw new FdxException("GLB must start with a single JSON chunk");
            } else if (type == BIN) {
                if (offset != 0) throw new FdxException("Duplicate GLB binary chunk");
                offset = start;
                length = size;
            }
            input.position(start + size);
        }
        return new GltfSource(json, offset == 0 ? null : bytes, offset, length);
    }

}
