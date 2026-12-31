package io.github.libfdx.backend.desktop.vulkan;

import io.github.libfdx.backend.desktop.vulkan.DesktopVulkanProvider.VulkanCleanup;
import io.github.libfdx.backend.desktop.vulkan.DesktopVulkanProvider.VulkanContext;
import io.github.libfdx.backend.desktop.vulkan.DesktopVulkanProvider.VulkanRecordedResource;
import io.github.libfdx.backend.desktop.vulkan.DesktopVulkanProvider.VulkanResourceDomain;
import io.github.libfdx.backend.desktop.vulkan.DesktopVulkanProvider.VulkanResources;
import io.github.libfdx.core.FdxException;
import io.github.libfdx.core.ProviderId;
import io.github.libfdx.graphics.buffer.Buffer;
import io.github.libfdx.graphics.buffer.BufferDescriptor;
import io.github.libfdx.graphics.buffer.BufferInitialization;
import io.github.libfdx.graphics.buffer.BufferUsage;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.LongBuffer;

import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VK10;
import org.lwjgl.vulkan.VkBufferCopy;
import org.lwjgl.vulkan.VkBufferCreateInfo;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkMemoryAllocateInfo;
import org.lwjgl.vulkan.VkMemoryRequirements;

import static org.lwjgl.system.MemoryStack.stackPush;
import static org.lwjgl.system.MemoryUtil.memByteBuffer;
import static org.lwjgl.vulkan.VK10.VK_BUFFER_USAGE_INDEX_BUFFER_BIT;
import static org.lwjgl.vulkan.VK10.VK_BUFFER_USAGE_TRANSFER_DST_BIT;
import static org.lwjgl.vulkan.VK10.VK_BUFFER_USAGE_TRANSFER_SRC_BIT;
import static org.lwjgl.vulkan.VK10.VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT;
import static org.lwjgl.vulkan.VK10.VK_BUFFER_USAGE_VERTEX_BUFFER_BIT;
import static org.lwjgl.vulkan.VK10.VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT;
import static org.lwjgl.vulkan.VK10.VK_MEMORY_PROPERTY_HOST_CACHED_BIT;
import static org.lwjgl.vulkan.VK10.VK_MEMORY_PROPERTY_HOST_COHERENT_BIT;
import static org.lwjgl.vulkan.VK10.VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT;
import static org.lwjgl.vulkan.VK10.VK_SHARING_MODE_EXCLUSIVE;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO;
import static org.lwjgl.vulkan.VK10.VK_NULL_HANDLE;
import static org.lwjgl.vulkan.VK10.vkAllocateMemory;
import static org.lwjgl.vulkan.VK10.vkBindBufferMemory;
import static org.lwjgl.vulkan.VK10.vkCmdCopyBuffer;
import static org.lwjgl.vulkan.VK10.vkCreateBuffer;
import static org.lwjgl.vulkan.VK10.vkDestroyBuffer;
import static org.lwjgl.vulkan.VK10.vkDeviceWaitIdle;
import static org.lwjgl.vulkan.VK10.vkFreeMemory;
import static org.lwjgl.vulkan.VK10.vkGetBufferMemoryRequirements;
import static org.lwjgl.vulkan.VK10.vkMapMemory;
import static org.lwjgl.vulkan.VK10.vkUnmapMemory;

/** Owns buffer allocation, mapping and uploads for one desktop Vulkan context. */
final class VulkanBuffers {
    private enum Memory {
        DEVICE_LOCAL(VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT),
        HOST_VISIBLE(VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT),
        READBACK(VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT),
        MAPPED(VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT);

        final int properties;

        Memory(int properties) {
            this.properties = properties;
        }

    }

    private final VulkanContext context;

    VulkanBuffers(VulkanContext context) {
        this.context = context;
    }

    Buffer create(BufferDescriptor descriptor) {
        if (descriptor == null) {
            throw new FdxException("BufferDescriptor cannot be null");
        }
        context.requireDeviceUsable("create a buffer");
        int usage = switch (descriptor.usage()) {
            case VERTEX -> VK_BUFFER_USAGE_VERTEX_BUFFER_BIT;
            case INDEX -> VK_BUFFER_USAGE_INDEX_BUFFER_BIT;
            case UNIFORM -> VK10.VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT;
            case STORAGE -> VK10.VK_BUFFER_USAGE_STORAGE_BUFFER_BIT;
            case READBACK -> 0;
        };
        usage |= VK10.VK_BUFFER_USAGE_TRANSFER_SRC_BIT | VK_BUFFER_USAGE_TRANSFER_DST_BIT;
        boolean mapped = descriptor.dynamic() || descriptor.usage() == BufferUsage.READBACK;
        Allocation allocation = allocate(descriptor.size(), usage, mapped ? Memory.MAPPED : Memory.DEVICE_LOCAL);
        return new Handle(context.resourceDomain(), allocation, descriptor.size(), usage, descriptor.usage());
    }

    ByteBuffer read(Buffer buffer, int offset, int size) {
        context.requireDeviceUsable("read a buffer");
        Handle value = VulkanResources.requireBuffer(buffer, context.resourceDomain(), "Readback buffer");
        if (value.usage() != BufferUsage.READBACK || offset < 0 || size < 0 || offset > value.size() - size) {
            throw new FdxException("Invalid Vulkan readback buffer or range");
        }
        context.check(vkDeviceWaitIdle(context.deviceHandle()), "Could not wait for Vulkan readback");
        ByteBuffer result = ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder());
        result.put(value.mappedMemory().duplicate().position(offset).limit(offset + size)).flip();
        return result;
    }

    void write(Buffer buffer, ByteBuffer data) {
        if (buffer == null) {
            throw new FdxException("Buffer cannot be null");
        }
        if (data == null) {
            throw new FdxException("Buffer data cannot be null");
        }
        context.requireDeviceUsable("write a buffer");
        Handle vulkanBuffer = VulkanResources.requireBuffer(buffer, context.resourceDomain(),
                "Buffer");
        if (data.remaining() > vulkanBuffer.size()) {
            throw new FdxException("Buffer data is larger than the destination buffer");
        }

        if (vulkanBuffer.resource().hasRecordingReferences() && !vulkanBuffer.reuseIdleStorage()) {
            Memory memory = vulkanBuffer.mappedMemory() != null ? Memory.MAPPED : Memory.DEVICE_LOCAL;
            vulkanBuffer.nativeAllocation(allocate(vulkanBuffer.size(), vulkanBuffer.nativeUsage(), memory));
        }
        ByteBuffer mapped = vulkanBuffer.mappedMemory();
        if (mapped != null) {
            mapped.put(0, data, data.position(), data.remaining());
            return;
        }
        writeStaticBuffer(vulkanBuffer, data.duplicate(), 0);
    }

    void initializeRange(Buffer buffer, int offset, ByteBuffer data) {
        context.requireDeviceUsable("initialize a buffer");
        Handle target = VulkanResources.requireBuffer(buffer, context.resourceDomain(), "Buffer");
        BufferInitialization.validate(target, offset, data);
        if (target.resource().hasRecordingReferences())
            throw new FdxException("Cannot initialize a buffer referenced by recorded commands");
        ByteBuffer mapped = target.mappedMemory();
        if (mapped != null) mapped.duplicate().position(offset).put(data.duplicate());
        else writeStaticBuffer(target, data.duplicate(), offset);
    }

    Allocation readback(int size) {
        return allocate(size, VK_BUFFER_USAGE_TRANSFER_DST_BIT, Memory.READBACK);
    }

    Allocation uniform(int size) {
        return allocate(size, VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT, Memory.MAPPED);
    }

    Allocation staging(int size) {
        return allocate(size, VK_BUFFER_USAGE_TRANSFER_SRC_BIT, Memory.HOST_VISIBLE);
    }

    private Allocation allocate(int size, int usage, Memory kind) {
        VkDevice device = context.deviceHandle();
        try (MemoryStack stack = stackPush()) {
            VkBufferCreateInfo bufferInfo = VkBufferCreateInfo.calloc(stack)
                    .sType(VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO)
                    .size(size)
                    .usage(usage)
                    .sharingMode(VK_SHARING_MODE_EXCLUSIVE);

            LongBuffer pBuffer = stack.mallocLong(1);
            context.check(vkCreateBuffer(device, bufferInfo, null, pBuffer),
                    "Could not create Vulkan buffer");
            long nativeBuffer = pBuffer.get(0);

            long memory = VK_NULL_HANDLE;
            boolean mapped = false;
            try {
                VkMemoryRequirements requirements = VkMemoryRequirements.malloc(stack);
                vkGetBufferMemoryRequirements(device, nativeBuffer, requirements);
                // Write-combined upload memory can be very slow for CPU reads.
                int preferred = kind == Memory.READBACK ? VK_MEMORY_PROPERTY_HOST_CACHED_BIT : 0;
                VkMemoryAllocateInfo allocationInfo = VkMemoryAllocateInfo.calloc(stack)
                        .sType(VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO)
                        .allocationSize(requirements.size())
                        .memoryTypeIndex(context.findMemoryType(requirements.memoryTypeBits(), kind.properties, preferred));

                LongBuffer pMemory = stack.mallocLong(1);
                context.check(vkAllocateMemory(device, allocationInfo, null, pMemory),
                        "Could not allocate Vulkan buffer memory");
                memory = pMemory.get(0);
                context.check(vkBindBufferMemory(device, nativeBuffer, memory, 0L),
                        "Could not bind Vulkan buffer memory");
                if (kind != Memory.MAPPED) return new Allocation(nativeBuffer, memory, null);

                PointerBuffer mappedPointer = stack.mallocPointer(1);
                context.check(vkMapMemory(device, memory, 0L, size, 0, mappedPointer),
                        "Could not map Vulkan buffer memory");
                mapped = true;
                ByteBuffer bytes = memByteBuffer(mappedPointer.get(0), size).order(ByteOrder.nativeOrder());
                return new Allocation(nativeBuffer, memory, bytes);
            } catch (RuntimeException | Error failure) {
                // Ownership passes to Allocation only after every requested step succeeds.
                try {
                    Allocation.release(device, nativeBuffer, memory, mapped);
                } catch (RuntimeException | Error cleanup) {
                    if (failure != cleanup) failure.addSuppressed(cleanup);
                }
                throw failure;
            }
        }
    }

    private void writeStaticBuffer(Handle destination, ByteBuffer source, int offset) {
        int byteCount = source.remaining();
        Allocation staging = staging(byteCount);
        try {
            try (MemoryStack stack = stackPush()) {
                PointerBuffer mappedPointer = stack.mallocPointer(1);
                context.check(vkMapMemory(context.deviceHandle(), staging.memory(), 0L, byteCount, 0,
                        mappedPointer), "Could not map Vulkan static buffer staging memory");
                ByteBuffer mapped = memByteBuffer(mappedPointer.get(0), byteCount);
                mapped.put(source);
                vkUnmapMemory(context.deviceHandle(), staging.memory());
            }
            copyBuffer(staging.buffer(), destination.buffer(), offset, byteCount);
        } finally {
            staging.dispose(context.deviceHandle());
        }
    }

    private void copyBuffer(long sourceBuffer, long destinationBuffer, int offset, long byteCount) {
        VkCommandBuffer commandBuffer = context.beginSingleTimeCommands();
        try (MemoryStack stack = stackPush()) {
            VkBufferCopy.Buffer copyRegion = VkBufferCopy.calloc(1, stack)
                    .srcOffset(0L)
                    .dstOffset(offset)
                    .size(byteCount);
            vkCmdCopyBuffer(commandBuffer, sourceBuffer, destinationBuffer, copyRegion);
        }
        context.endSingleTimeCommands(commandBuffer);
    }

    static final class Handle implements Buffer {
        private Resource resource;
        private Resource spare;
        private final int size;
        private final int nativeUsage;
        private final BufferUsage usage;
        private boolean disposed;

        Handle(VulkanResourceDomain domain, Allocation allocation, int size, int nativeUsage, BufferUsage usage) {
            resource = new Resource(domain, allocation);
            this.size = size;
            this.nativeUsage = nativeUsage;
            this.usage = usage != null ? usage : BufferUsage.VERTEX;
        }

        long buffer() {
            return resource.allocation().buffer();
        }

        ByteBuffer mappedMemory() {
            return resource.allocation().mappedMemory();
        }

        int nativeUsage() {
            return nativeUsage;
        }

        VulkanRecordedResource resource() {
            return resource;
        }

        // Streamed geometry usually alternates between two in-flight frames. Keep at most
        // one previous mapping per handle. Only the frame fence (or an abandoned recording)
        // releases its recording references, even across multiple contexts.
        boolean reuseIdleStorage() {
            if (spare == null || spare.hasRecordingReferences()) return false;
            Resource previous = resource;
            resource = spare;
            spare = previous;
            return true;
        }

        void nativeAllocation(Allocation allocation) {
            Resource previous = resource;
            resource = new Resource(previous.resourceDomain(), allocation);
            if (spare == null && previous.allocation().mappedMemory() != null
                    && (usage == BufferUsage.VERTEX || usage == BufferUsage.INDEX)) {
                spare = previous;
            } else {
                previous.retire();
            }
        }

        @Override
        public int size() {
            return size;
        }

        @Override
        public BufferUsage usage() {
            return usage;
        }

        @Override
        public ProviderId providerId() {
            return DesktopVulkanProvider.ID;
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> T as() {
            return (T) this;
        }

        @Override
        public void dispose() {
            if (disposed) {
                return;
            }
            disposed = true;
            try {
                resource.retire();
            } finally {
                if (spare != null) {
                    spare.retire();
                    spare = null;
                }
            }
        }

        @Override
        public boolean isDisposed() {
            return disposed;
        }

    }

    private static final class Resource extends VulkanRecordedResource {
        private final Allocation allocation;

        Resource(VulkanResourceDomain resourceDomain, Allocation allocation) {
            super(resourceDomain);
            if (allocation == null) {
                throw new FdxException("Desktop Vulkan buffer allocation cannot be null");
            }
            this.allocation = allocation;
        }

        Allocation allocation() {
            return allocation;
        }

        @Override
        protected void releaseNative(VkDevice device) {
            allocation.dispose(device);
        }

    }

    static final class Allocation {
        private final long buffer;
        private final long memory;
        private final ByteBuffer mappedMemory;

        Allocation(long buffer, long memory, ByteBuffer mappedMemory) {
            this.buffer = buffer;
            this.memory = memory;
            this.mappedMemory = mappedMemory;
        }

        long buffer() {
            return buffer;
        }

        long memory() {
            return memory;
        }

        ByteBuffer mappedMemory() {
            return mappedMemory;
        }

        void dispose(VkDevice device) {
            release(device, buffer, memory, mappedMemory != null);
        }

        private static void release(VkDevice device, long buffer, long memory, boolean mapped) {
            Throwable firstFailure = null;
            if (mapped) {
                try {
                    vkUnmapMemory(device, memory);
                } catch (RuntimeException | Error failure) {
                    firstFailure = VulkanCleanup.merge(firstFailure, failure);
                }
            }
            try {
                vkDestroyBuffer(device, buffer, null);
            } catch (RuntimeException | Error failure) {
                firstFailure = VulkanCleanup.merge(firstFailure, failure);
            }
            if (memory != VK_NULL_HANDLE) {
                try {
                    vkFreeMemory(device, memory, null);
                } catch (RuntimeException | Error failure) {
                    firstFailure = VulkanCleanup.merge(firstFailure, failure);
                }
            }
            VulkanCleanup.rethrow(firstFailure);
        }

    }

}
