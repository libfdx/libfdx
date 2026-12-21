package io.github.libfdx.backend.desktop.vulkan;

import io.github.libfdx.backend.desktop.vulkan.DesktopVulkanProvider.VulkanResourceDomain;
import io.github.libfdx.backend.desktop.vulkan.DesktopVulkanProvider.VulkanResources;
import io.github.libfdx.core.FdxException;
import io.github.libfdx.graphics.buffer.BufferUsage;
import java.nio.ByteBuffer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class VulkanBuffersTest {
    @ParameterizedTest
    @EnumSource(value = BufferUsage.class, names = {"VERTEX", "INDEX"})
    void dynamicGeometryReusesOnlyCompletedMappings(BufferUsage usage) {
        var domain = new VulkanResourceDomain();
        var first = ByteBuffer.allocateDirect(32);
        var second = ByteBuffer.allocateDirect(32);
        var buffer = new VulkanBuffers.Handle(domain, new VulkanBuffers.Allocation(1, 2, first), 32, 0, usage);
        var a = buffer.resource();
        a.retainForRecording();
        a.retainForRecording();
        assertFalse(buffer.reuseIdleStorage());
        buffer.nativeAllocation(new VulkanBuffers.Allocation(3, 4, second));
        var b = buffer.resource();
        b.retainForRecording();
        a.releaseFromRecording();
        assertFalse(buffer.reuseIdleStorage());
        assertSame(second, buffer.mappedMemory());
        a.releaseFromRecording();
        assertTrue(buffer.reuseIdleStorage());
        assertSame(first, buffer.mappedMemory());
        assertSame(a, buffer.resource());
        a.retainForRecording();
        b.releaseFromRecording();
        assertTrue(buffer.reuseIdleStorage());
        assertSame(b, buffer.resource());

        buffer.dispose();
        buffer.dispose();
        assertTrue(b.isReleased());
        assertTrue(a.isRetired());
        assertFalse(a.isReleased());
        a.releaseFromRecording();
        assertTrue(a.isReleased());
    }

    @Test
    void overlappingWritesKeepOnlyOneSpareAndRetireOverflow() {
        var buffer = new VulkanBuffers.Handle(new VulkanResourceDomain(),
                new VulkanBuffers.Allocation(1, 2, ByteBuffer.allocateDirect(8)), 8, 0, BufferUsage.VERTEX);
        var a = buffer.resource();
        a.retainForRecording();
        buffer.nativeAllocation(new VulkanBuffers.Allocation(3, 4, ByteBuffer.allocateDirect(8)));
        var b = buffer.resource();
        b.retainForRecording();
        assertFalse(buffer.reuseIdleStorage());
        buffer.nativeAllocation(new VulkanBuffers.Allocation(5, 6, ByteBuffer.allocateDirect(8)));
        assertTrue(b.isRetired());
        assertFalse(b.isReleased());
        b.releaseFromRecording();
        assertTrue(b.isReleased());
        a.releaseFromRecording();
        assertTrue(buffer.reuseIdleStorage());
        assertSame(a, buffer.resource());
        buffer.dispose();
        assertTrue(a.isReleased());
    }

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
