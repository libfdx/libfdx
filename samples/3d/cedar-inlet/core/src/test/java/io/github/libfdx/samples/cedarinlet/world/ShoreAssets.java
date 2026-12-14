package io.github.libfdx.samples.cedarinlet.world;

import java.io.IOException;
import java.util.Objects;

final class ShoreAssets {
    private ShoreAssets() {}

    static ShoreStones stones(ForestStands forest) throws IOException {
        return new ShoreStones(read("terrain/shore-stones.glb"), read("terrain/driftwood.glb"), forest);
    }

    static byte[] read(String name) throws IOException {
        try (var file = Objects.requireNonNull(ShoreAssets.class.getResourceAsStream("/" + name), name)) {
            return file.readAllBytes();
        }
    }

}
