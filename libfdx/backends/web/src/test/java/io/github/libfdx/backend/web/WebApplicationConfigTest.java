package io.github.libfdx.backend.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.libfdx.application.ApplicationAdapter;
import org.junit.jupiter.api.Test;

final class WebApplicationConfigTest {
    @Test
    void fullscreenIsIndependentOfViewportSizingAndOptIn() {
        var config = new WebApplicationConfig().fitVisualViewport(true);
        assertFalse(config.fullscreenOnFirstInteraction());
        assertSame(config, config.fullscreenOnFirstInteraction(true));
        assertTrue(config.fullscreenOnFirstInteraction());
        assertFalse(config.fullscreenOnFirstInteraction(false).fullscreenOnFirstInteraction());
        assertTrue(config.fitVisualViewport());
    }

    @Test
    void framebufferLimitIsOptionalAndRejectsInvalidRatios() {
        var config = new WebApplicationConfig();
        assertEquals(Float.MAX_VALUE, config.maxPixelRatio());
        assertSame(config, config.maxPixelRatio(1.5f));
        assertEquals(1.5f, config.maxPixelRatio());
        for (float invalid : new float[]{0, .5f, Float.NaN, Float.POSITIVE_INFINITY})
            assertThrows(IllegalArgumentException.class, () -> config.maxPixelRatio(invalid));
    }

    @Test
    void checkpointsKeepRecentCompleteEntriesWithinBudget() {
        String history = "";
        for (int i = 0; i < 100; i++) history = WebDiagnostics.append(history, "stage " + i + " " + "a".repeat(300));
        assertTrue(history.length() <= 2048);
        assertTrue(history.startsWith("stage "));
        assertTrue(history.contains("stage 99 "));
        assertTrue(history.lines().allMatch(line -> line.length() == 256));
    }

    @Test
    void pipelineRecoveryIsOptInAndRequiresAnExplicitAction() {
        var config = new WebApplicationConfig();
        assertNull(config.pipelineFailureAction());
        Runnable restart = () -> { throw new AssertionError("Invoked during configuration"); };
        assertThrows(IllegalArgumentException.class, () -> config.pipelineFailureAction(" ", restart));
        assertThrows(IllegalArgumentException.class, () -> config.pipelineFailureAction("Restart", null));
        assertSame(config, config.pipelineFailureAction("Restart", restart));
        assertEquals("Restart", config.pipelineFailureAction().label());
        assertSame(restart, config.pipelineFailureAction().action());
    }

    @Test
    void deferredPathsAreCopiedAndMatchExactFilesOrDirectoryPrefixes() {
        String[] paths={"./assets/music/", "levels/next.tmj"};
        WebApplicationConfig config=new WebApplicationConfig().deferAssets(paths);
        paths[0]="changed";
        String[] selected=config.deferredAssets();
        assertTrue(WebAssetPreloader.isDeferred("music/track.wav",selected));
        assertTrue(WebAssetPreloader.isDeferred("levels/next.tmj",selected));
        org.junit.jupiter.api.Assertions.assertFalse(WebAssetPreloader.isDeferred("music-box.wav",selected));
        org.junit.jupiter.api.Assertions.assertFalse(WebAssetPreloader.isDeferred("levels/next.tmj.bak",selected));
        selected[0]="changed";
        org.junit.jupiter.api.Assertions.assertEquals("music/",config.deferredAssets()[0]);
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,()->config.deferAssets("../other"));
    }
    @Test
    void acceptsAStandardApplicationListenerForPreloadRendering() {
        ApplicationAdapter listener = new ApplicationAdapter();

        WebApplicationConfig config = new WebApplicationConfig().preloadApplication(listener);

        assertSame(listener, config.applicationPreloadListener());
        assertTrue(config.preloadApplicationListener() == null);
    }

    @Test
    void contextAwarePreloadListenerReplacesAStandardListener() {
        ApplicationAdapter applicationListener = new ApplicationAdapter();
        WebPreloadApplicationListener webListener = context -> {
        };
        WebApplicationConfig config = new WebApplicationConfig()
                .preloadApplication(applicationListener)
                .preloadApplicationListener(webListener);

        assertSame(webListener, config.preloadApplicationListener());
        assertTrue(config.applicationPreloadListener() == null);
    }
}
