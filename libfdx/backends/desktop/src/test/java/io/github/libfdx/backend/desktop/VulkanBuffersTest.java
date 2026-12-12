package io.github.libfdx.backend.desktop;

import io.github.libfdx.backend.desktop.DesktopVulkanProvider.VulkanResourceDomain;
import io.github.libfdx.backend.desktop.DesktopVulkanProvider.VulkanResources;
import io.github.libfdx.core.FdxException;
import io.github.libfdx.graphics.BufferUsage;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class VulkanBuffersTest {
    @Test
    void replacingStorageKeepsRecordedAllocationAliveUntilItsLastRelease() {
        // A resource domain without a VkDevice exercises retirement without native calls.
        VulkanResourceDomain domain = new VulkanResourceDomain();
        var buffer = new VulkanBuffers.Handle(domain, new VulkanBuffers.Allocation(1, 2, null),
                32, 0, BufferUsage.VERTEX);
        var previous = buffer.resource();
        previous.retainForRecording();
        previous.retainForRecording();
        buffer.nativeAllocation(new VulkanBuffers.Allocation(3, 4, null));
        assertTrue(previous.isRetired());
        assertFalse(previous.isReleased());
        assertSame(buffer, VulkanResources.requireBuffer(buffer, domain, "Vertex buffer"));
        assertThrows(FdxException.class,
                () -> VulkanResources.requireBuffer(buffer, new VulkanResourceDomain(), "Vertex buffer"));

        previous.releaseFromRecording();
        assertFalse(previous.isReleased());
        buffer.dispose();
        assertTrue(buffer.resource().isReleased());
        assertThrows(FdxException.class, () -> VulkanResources.requireBuffer(buffer, domain, "Vertex buffer"));
        previous.releaseFromRecording();
        assertTrue(previous.isReleased());
    }

}
