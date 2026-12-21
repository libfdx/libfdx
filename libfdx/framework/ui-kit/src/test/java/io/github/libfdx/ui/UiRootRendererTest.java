package io.github.libfdx.ui;

import io.github.libfdx.ui.render.UiRenderer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

final class UiRootRendererTest {
    @Test
    void rootOwnsEachRendererUntilReplacementRemovalOrShutdown() {
        UiRoot root = new UiRoot(null, null, null, null);
        CountingRenderer first = new CountingRenderer();
        CountingRenderer second = new CountingRenderer();
        CountingRenderer last = new CountingRenderer();
        root.renderer(first);
        root.renderer(first);
        assertSame(first, root.renderer());
        assertEquals(0, first.disposals);

        root.renderer(second);
        assertEquals(1, first.disposals);
        assertSame(second, root.renderer());
        root.renderer(null);
        assertNull(root.renderer());
        assertEquals(1, second.disposals);

        root.renderer(last);
        root.dispose();
        root.dispose();
        assertNull(root.renderer());
        assertEquals(1, last.disposals);
    }

    private static final class CountingRenderer implements UiRenderer {
        int disposals;

        @Override
        public void render(UiRoot root, UiNode node) {
        }

        @Override
        public void dispose() {
            disposals++;
        }

        @Override
        public boolean isDisposed() {
            return disposals != 0;
        }

    }

}
