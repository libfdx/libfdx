package io.github.libfdx.samples.cedarinlet.world;

import java.nio.ByteBuffer;
import java.util.function.ToIntFunction;

/** Packed offset in metres from the horizontal projection at each ground vertex. */
final class ShoreChart implements ToIntFunction<SceneryMesh.Point> {
    static final String FILE = "terrain/shingle.bin";
    static final int MAGIC = 0x53484331;
    static final float UNITS = 4096;
    private final ByteBuffer offsets;

    ShoreChart(byte[] asset) {
        offsets = ByteBuffer.wrap(asset);
        if (asset.length < 8 || asset.length % 4 != 0 || offsets.getInt() != MAGIC
                || offsets.getInt() != offsets.remaining() / 4)
            throw new IllegalArgumentException("Invalid shore texture coordinates");
    }

    @Override
    public int applyAsInt(SceneryMesh.Point ignored) {
        if (!offsets.hasRemaining()) throw new IllegalStateException("Missing shore texture coordinates");
        return offsets.getInt();
    }

    void finish() {
        if (offsets.hasRemaining()) throw new IllegalStateException("Unused shore texture coordinates");
    }

}
