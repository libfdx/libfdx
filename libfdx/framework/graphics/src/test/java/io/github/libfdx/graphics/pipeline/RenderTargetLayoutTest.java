package io.github.libfdx.graphics.pipeline;

import io.github.libfdx.graphics.texture.TextureFormat;
import java.util.HashMap;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class RenderTargetLayoutTest {
    @Test
    void equalTargetLayoutsRemainInterchangeableAsPipelineCacheKeys() {
        TextureFormat[] colors = {TextureFormat.RGBA8_UNORM};
        var target = RenderTargetLayout.color(colors[0]);
        var other = RenderTargetLayout.of(colors, TextureFormat.UNKNOWN, 1);
        assertEquals(target, other);
        assertEquals(target.hashCode(), other.hashCode());
        var cache = new HashMap<RenderTargetLayout, Object>();
        Object pipeline = new Object();
        cache.put(target, pipeline);
        assertSame(pipeline, cache.get(other));
        assertNotEquals(target, RenderTargetLayout.of(colors, TextureFormat.DEPTH32_FLOAT, 1));
        assertNotEquals(target, RenderTargetLayout.of(colors, TextureFormat.UNKNOWN, 4));
    }

}
