package io.github.libfdx.graphics.wgpu;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class WGPUConfigurationTest {
    @Test
    void browserFlightLimitIsOptInAndIndependentOfCompilerConcurrency() {
        var config = new WGPUConfiguration().webPipelineLimit(3);
        assertEquals(0, config.webMaxFramesInFlight());
        assertEquals(0, config.webFrameBacklogMillis());
        assertSame(config, config.webMaxFramesInFlight(4, 32));
        assertThrows(IllegalArgumentException.class, () -> config.webMaxFramesInFlight(0, 1));
        assertThrows(IllegalArgumentException.class, () -> config.webMaxFramesInFlight(4, -1));
        assertEquals(4, config.webMaxFramesInFlight());
        assertEquals(32, config.webFrameBacklogMillis());
        assertSame(config, config.webMaxFramesInFlight(2));
        assertEquals(0, config.webFrameBacklogMillis());
        assertThrows(IllegalArgumentException.class, () -> config.webMaxFramesInFlight(-1));
        assertThrows(IllegalArgumentException.class, () -> config.webMaxFramesInFlight(65));
        assertEquals(2, config.webMaxFramesInFlight());
        assertEquals(3, config.webPipelineLimit());
        assertEquals(0, config.webMaxFramesInFlight(0).webMaxFramesInFlight());
    }

    @Test
    void browserPipelineLimitIsPositiveAndIndependentOfNativeWorkers() {
        var config = new WGPUConfiguration().preparationWorkerLimit(5);
        assertEquals(2, config.webPipelineLimit());
        assertSame(config, config.webPipelineLimit(1));
        assertEquals(1, config.webPipelineLimit());
        assertEquals(5, config.preparationWorkerLimit());
        assertThrows(IllegalArgumentException.class, () -> config.webPipelineLimit(0));
        assertThrows(IllegalArgumentException.class, () -> config.webPipelineLimit(-1));
        assertEquals(1, config.webPipelineLimit());
    }

    @Test
    void platformDefaultsRespectAvailableProcessorsAndExplicitOverrides() {
        WGPUConfiguration configuration = new WGPUConfiguration();
        int available = Runtime.getRuntime().availableProcessors();
        assertEquals(Math.min(2, available), configuration.preparationWorkerLimitOrDefault(2));
        assertEquals(Math.min(8, available), configuration.preparationWorkerLimit());
        configuration.preparationWorkerLimit(4);
        assertEquals(4, configuration.preparationWorkerLimitOrDefault(2));
        assertEquals(4, configuration.preparationWorkerLimit());
        assertThrows(IllegalArgumentException.class, () -> configuration.preparationWorkerLimit(0));
    }
}
