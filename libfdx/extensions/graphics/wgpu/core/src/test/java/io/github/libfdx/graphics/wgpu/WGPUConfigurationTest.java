package io.github.libfdx.graphics.wgpu;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class WGPUConfigurationTest {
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
