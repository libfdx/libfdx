package io.github.libfdx.graphics.wgpu;

import com.github.xpenatan.jparser.api.NativeBuffer;
import com.github.xpenatan.jparser.api.helper.NativeIntArray;
import com.github.xpenatan.webgpu.JWebGPU;
import com.github.xpenatan.webgpu.WGPUBindGroupDescriptor;
import com.github.xpenatan.webgpu.WGPUBindGroupEntry;
import com.github.xpenatan.webgpu.WGPUBuffer;
import com.github.xpenatan.webgpu.WGPUBufferDescriptor;
import com.github.xpenatan.webgpu.WGPUQueue;
import com.github.xpenatan.webgpu.WGPUColor;
import com.github.xpenatan.webgpu.WGPUCommandBufferDescriptor;
import com.github.xpenatan.webgpu.WGPUCommandEncoderDescriptor;
import com.github.xpenatan.webgpu.WGPUComputePassDescriptor;
import com.github.xpenatan.webgpu.WGPUExtent3D;
import com.github.xpenatan.webgpu.WGPURenderPassColorAttachment;
import com.github.xpenatan.webgpu.WGPURenderPassDepthStencilAttachment;
import com.github.xpenatan.webgpu.WGPURenderPassDescriptor;
import com.github.xpenatan.webgpu.WGPUSamplerDescriptor;
import com.github.xpenatan.webgpu.WGPUSurfaceConfiguration;
import com.github.xpenatan.webgpu.WGPUSurfaceTexture;
import com.github.xpenatan.webgpu.WGPUTexelCopyBufferInfo;
import com.github.xpenatan.webgpu.WGPUTexelCopyBufferLayout;
import com.github.xpenatan.webgpu.WGPUTexelCopyTextureInfo;
import com.github.xpenatan.webgpu.WGPUTextureDescriptor;
import com.github.xpenatan.webgpu.WGPUTextureViewDescriptor;
import com.github.xpenatan.webgpu.WGPUVectorBindGroupEntry;
import com.github.xpenatan.webgpu.WGPUVectorRenderPassColorAttachment;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Reusable inputs for synchronous calls on the context's render thread. */
final class WGPUScratch {
    static final JWebGPU API = new JWebGPU();

    final WGPUSurfaceConfiguration surfaceConfiguration = API.createWGPUSurfaceConfiguration();
    final WGPUTextureDescriptor textureDescriptor = API.createWGPUTextureDescriptor();
    final WGPUTextureViewDescriptor textureViewDescriptor = API.createWGPUTextureViewDescriptor();
    final WGPUCommandEncoderDescriptor commandEncoderDescriptor = API.createWGPUCommandEncoderDescriptor();
    final WGPUSurfaceTexture surfaceTexture = API.createWGPUSurfaceTexture();
    final WGPURenderPassDescriptor renderPassDescriptor = API.createWGPURenderPassDescriptor();
    final WGPURenderPassColorAttachment renderPassColorAttachment = API.createWGPURenderPassColorAttachment();
    final WGPUColor clearValue = renderPassColorAttachment.getClearValue();
    final WGPURenderPassDepthStencilAttachment renderPassDepthStencilAttachment = API.createWGPURenderPassDepthStencilAttachment();
    final WGPUVectorRenderPassColorAttachment vectorRenderPassColorAttachment = API.createWGPUVectorRenderPassColorAttachment();
    final WGPUCommandBufferDescriptor commandBufferDescriptor = API.createWGPUCommandBufferDescriptor();
    final WGPUComputePassDescriptor computePassDescriptor = API.createWGPUComputePassDescriptor();
    final WGPUBufferDescriptor bufferDescriptor = API.createWGPUBufferDescriptor();
    final WGPUTexelCopyTextureInfo texelCopyTextureInfo = API.createWGPUTexelCopyTextureInfo();
    final WGPUTexelCopyBufferInfo texelCopyBufferInfo = API.createWGPUTexelCopyBufferInfo();
    final WGPUTexelCopyBufferLayout texelCopyBufferLayout = API.createWGPUTexelCopyBufferLayout();
    final WGPUExtent3D extent3D = API.createWGPUExtent3D();
    final WGPUVectorBindGroupEntry vectorBindGroupEntry = API.createWGPUVectorBindGroupEntry();
    final WGPUBindGroupEntry bindGroupEntry = API.createWGPUBindGroupEntry();
    final WGPUBindGroupDescriptor bindGroupDescriptor = API.createWGPUBindGroupDescriptor();
    final WGPUSamplerDescriptor samplerDescriptor = API.createWGPUSamplerDescriptor();
    private final NativeIntArray words = API.memory().ints(0);
    private NativeBuffer.Lease lease;

    // Queue writes and mapped copies use four-byte aligned ranges. Keep the same
    // allocation and address until a larger transfer needs it, including on Wasm.
    private long address(int bytes) {
        if ((bytes & 3) != 0) throw new IllegalArgumentException("Unaligned WGPU copy");
        int count = bytes / 4;
        if (count > words.size()) {
            if (lease != null) lease.close();
            lease = null;
            words.resize(Math.max(count, words.size() * 2));
        }
        if (lease == null) lease = words.bytes().borrow(API.memory(), true);
        return lease.address();
    }

    interface Transfers {
        void writeBuffer(WGPUQueue queue, WGPUBuffer target, int offset, ByteBuffer data, int bytes);

        void writeTexture(WGPUQueue queue, WGPUTexelCopyTextureInfo target, ByteBuffer data, int bytes,
                WGPUTexelCopyBufferLayout layout, WGPUExtent3D extent);

        void read(WGPUBuffer buffer, int offset, ByteBuffer output);

    }

    Transfers transfers;

    void writeBuffer(WGPUQueue queue, WGPUBuffer target, int offset, ByteBuffer data, int bytes) {
        if (transfers != null && data.isDirect()) {
            transfers.writeBuffer(queue, target, offset, data, bytes);
        } else {
            queue.writeBuffer(target, offset, upload(data, bytes), bytes);
        }
    }

    void writeTexture(WGPUQueue queue, WGPUTexelCopyTextureInfo target, ByteBuffer data, int bytes,
            WGPUTexelCopyBufferLayout layout, WGPUExtent3D extent) {
        if (transfers != null && data.isDirect()) {
            transfers.writeTexture(queue, target, data, bytes, layout, extent);
        } else {
            queue.writeTexture(target, upload(data, bytes), bytes, layout, extent);
        }
    }

    private long upload(ByteBuffer data, int bytes) {
        long address = address(bytes);
        boolean reverse = data.order() != ByteOrder.nativeOrder();
        for (int i = 0; i < bytes; i += 4) {
            int value = data.getInt(data.position() + i);
            words.set(i / 4, reverse ? Integer.reverseBytes(value) : value);
        }
        return address;
    }

    void read(WGPUBuffer buffer, int offset, ByteBuffer pixels) {
        if (transfers != null && pixels.isDirect()) {
            transfers.read(buffer, offset, pixels);
            return;
        }
        int bytes = pixels.remaining();
        buffer.getConstMappedRange(offset, bytes, address(bytes));
        for (int i = 0; i < bytes; i += 4) pixels.putInt(i, words.get(i / 4));
    }

    void dispose(WGPUCleanup cleanup) {
        if (lease != null) cleanup.run(lease::close);
        cleanup.run(words::dispose);
        cleanup.run(surfaceConfiguration::dispose);
        cleanup.run(textureDescriptor::dispose);
        cleanup.run(textureViewDescriptor::dispose);
        cleanup.run(commandEncoderDescriptor::dispose);
        cleanup.run(surfaceTexture::dispose);
        cleanup.run(renderPassDescriptor::dispose);
        cleanup.run(renderPassColorAttachment::dispose);
        cleanup.run(renderPassDepthStencilAttachment::dispose);
        cleanup.run(vectorRenderPassColorAttachment::dispose);
        cleanup.run(commandBufferDescriptor::dispose);
        cleanup.run(computePassDescriptor::dispose);
        cleanup.run(bufferDescriptor::dispose);
        cleanup.run(texelCopyTextureInfo::dispose);
        cleanup.run(texelCopyBufferInfo::dispose);
        cleanup.run(texelCopyBufferLayout::dispose);
        cleanup.run(extent3D::dispose);
        cleanup.run(vectorBindGroupEntry::dispose);
        cleanup.run(bindGroupEntry::dispose);
        cleanup.run(bindGroupDescriptor::dispose);
        cleanup.run(samplerDescriptor::dispose);
    }

}
