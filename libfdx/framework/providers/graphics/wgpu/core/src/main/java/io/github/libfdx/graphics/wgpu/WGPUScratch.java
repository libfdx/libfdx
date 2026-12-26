package io.github.libfdx.graphics.wgpu;

import com.github.xpenatan.webgpu.JWebGPU;
import com.github.xpenatan.webgpu.WGPUBindGroupDescriptor;
import com.github.xpenatan.webgpu.WGPUBindGroupEntry;
import com.github.xpenatan.webgpu.WGPUBufferDescriptor;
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

    void dispose(WGPUCleanup cleanup) {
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
