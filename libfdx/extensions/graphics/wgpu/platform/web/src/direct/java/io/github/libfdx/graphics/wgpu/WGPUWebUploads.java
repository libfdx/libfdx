package io.github.libfdx.graphics.wgpu;

import com.github.xpenatan.webgpu.WGPUBuffer;
import com.github.xpenatan.webgpu.WGPUExtent3D;
import com.github.xpenatan.webgpu.WGPUQueue;
import com.github.xpenatan.webgpu.WGPUTexelCopyBufferLayout;
import com.github.xpenatan.webgpu.WGPUTexelCopyTextureInfo;
import com.github.xpenatan.webgpu.WGPUWebBuffers;
import java.nio.ByteBuffer;

final class WGPUWebUploads implements WGPUScratch.Transfers {
    private static final WGPUWebUploads INSTANCE = new WGPUWebUploads();

    static WGPUScratch.Transfers available() {
        return INSTANCE;
    }

    @Override
    public void writeBuffer(WGPUQueue queue, WGPUBuffer target, int offset, ByteBuffer data, int bytes) {
        WGPUWebBuffers.writeBuffer(queue, target, offset, data, bytes);
    }

    @Override
    public void writeTexture(WGPUQueue queue, WGPUTexelCopyTextureInfo target, ByteBuffer data, int bytes,
            WGPUTexelCopyBufferLayout layout, WGPUExtent3D extent) {
        WGPUWebBuffers.writeTexture(queue, target, data, bytes, layout, extent);
    }

    @Override
    public void read(WGPUBuffer buffer, int offset, ByteBuffer output) {
        WGPUWebBuffers.getConstMappedRange(buffer, offset, output, output.remaining());
    }

}
