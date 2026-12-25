package io.github.libfdx.tiled;

import io.github.libfdx.core.FdxException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

final class TiledReaderTest {
    @Test
    void relativePathsStayPortable() {
        assertEquals("tiled/images/terrain.png", TiledReader.resolve("tiled/tilesets/terrain.tsj", "..\\images/./terrain.png"));
        assertThrows(FdxException.class, () -> TiledReader.resolve("tiled/level.tmj", "/absolute.png"));
        assertThrows(FdxException.class, () -> TiledReader.resolve("tiled/level.tmj", "https://example.com/image.png"));
    }

}
