package io.github.libfdx.backend.android;

import io.github.libfdx.core.FdxException;
import io.github.libfdx.graphics.texture.TextureDescriptor;
import io.github.libfdx.graphics.texture.TextureFilter;
import io.github.libfdx.graphics.texture.TextureFormat;
import io.github.libfdx.graphics.texture.TextureMipmapFilter;
import io.github.libfdx.graphics.texture.TextureUsage;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AndroidVulkanProviderTest {
    @Test
    void offscreenColorAndDepthUseSeparateVulkanFormats() {
        var color = TextureDescriptor.rgba8RenderTarget("scene", 1200, 540);
        var depth = new TextureDescriptor().size(1200, 540).format(TextureFormat.DEPTH32_FLOAT)
                .usage(TextureUsage.RENDER_ATTACHMENT);

        assertEquals(37, AndroidVulkanProvider.checkedTextureFormat(color)); // VK_FORMAT_R8G8B8A8_UNORM
        assertEquals(126, AndroidVulkanProvider.checkedTextureFormat(depth)); // VK_FORMAT_D32_SFLOAT
    }

    @Test
    void depthSamplingAndMultisamplingAreRejectedBeforeNativeAllocation() {
        var depth = new TextureDescriptor().size(64, 64).format(TextureFormat.DEPTH32_FLOAT);
        assertThrows(FdxException.class, () -> AndroidVulkanProvider.checkedTextureFormat(depth));
        depth.usage(TextureUsage.SAMPLED_RENDER_ATTACHMENT);
        assertThrows(FdxException.class, () -> AndroidVulkanProvider.checkedTextureFormat(depth));
        depth.usage(TextureUsage.RENDER_ATTACHMENT).sampleCount(4);
        assertThrows(FdxException.class, () -> AndroidVulkanProvider.checkedTextureFormat(depth));
    }

    @Test
    void sampledMipTargetsCacheEachLevelWithItsOwnDimensions() {
        var descriptor = TextureDescriptor.rgba8RenderTarget("odd", 9, 3).mipLevelCount(4)
                .filters(TextureFilter.LINEAR, TextureFilter.NEAREST, TextureMipmapFilter.LINEAR);
        assertEquals(37, AndroidVulkanProvider.checkedTextureFormat(descriptor));
        var texture = new AndroidVulkanProvider.AndroidVulkanTextureHandle(null, 0, descriptor);
        descriptor.size(1, 1).mipLevelCount(1);

        assertEquals(4, texture.mipLevelCount());
        assertSame(texture.view(), texture.view(0));
        assertEquals(9, texture.view().width());
        assertEquals(3, texture.view().height());
        assertSame(texture.view(1), texture.view(1));
        assertEquals(1, texture.view(1).mipLevel());
        assertEquals(4, texture.view(1).width());
        assertEquals(1, texture.view(1).height());
        assertEquals(1, texture.view(3).width());
        assertEquals(1, texture.view(3).height());
        assertThrows(FdxException.class, () -> texture.view(-1));
        assertThrows(FdxException.class, () -> texture.view(4));
    }

    @Test
    void mipSamplerModesAndFormatLimitsMatchNativeContract() {
        assertEquals(0, AndroidVulkanProvider.toNativeMipmapFilter(TextureMipmapFilter.NONE));
        assertEquals(1, AndroidVulkanProvider.toNativeMipmapFilter(TextureMipmapFilter.NEAREST));
        assertEquals(2, AndroidVulkanProvider.toNativeMipmapFilter(TextureMipmapFilter.LINEAR));
        var descriptor = TextureDescriptor.rgba8("srgb", 3, 2).format(TextureFormat.RGBA8_UNORM_SRGB)
                .mipLevelCount(2).filters(TextureFilter.NEAREST, TextureFilter.LINEAR, TextureMipmapFilter.NEAREST);
        assertEquals(43, AndroidVulkanProvider.checkedTextureFormat(descriptor));
        descriptor.mipLevelCount(3);
        assertThrows(FdxException.class, () -> AndroidVulkanProvider.checkedTextureFormat(descriptor));
        var depth = new TextureDescriptor().size(8, 8).format(TextureFormat.DEPTH32_FLOAT)
                .usage(TextureUsage.RENDER_ATTACHMENT).mipLevelCount(2);
        assertThrows(FdxException.class, () -> AndroidVulkanProvider.checkedTextureFormat(depth));
    }

    @Test
    void mipUploadBorrowsExactDirectRangesAndPreservesCallerBuffers() {
        var descriptor = TextureDescriptor.rgba8("packed", 3, 2).mipLevelCount(2);
        var texture = new AndroidVulkanProvider.AndroidVulkanTextureHandle(null, 0, descriptor);
        ByteBuffer base = ByteBuffer.allocateDirect(32);
        base.position(3).limit(30);
        ByteBuffer tail = ByteBuffer.allocate(10);
        tail.position(2).limit(8);
        tail.put(2, (byte) 42);
        ByteBuffer[] input = {base, tail};
        ByteBuffer[] upload = texture.checkedMipUpload(input);

        assertSame(base, input[0]);
        assertSame(tail, input[1]);
        assertEquals(3, base.position());
        assertEquals(30, base.limit());
        assertEquals(2, tail.position());
        assertEquals(8, tail.limit());
        assertTrue(upload[0].isDirect());
        assertTrue(upload[1].isDirect());
        assertEquals(24, upload[0].capacity());
        assertEquals(4, upload[1].capacity());
        assertEquals(42, upload[1].get(0));
        base.put(3, (byte) 71);
        assertEquals(71, upload[0].get(0));
        assertSame(upload, texture.checkedMipUpload(upload));
    }

    @Test
    void textureWritesRequireAllAllocatedLevelsBeforeSubmission() {
        var descriptor = TextureDescriptor.rgba8("mip", 2, 2).mipLevelCount(2);
        var texture = new AndroidVulkanProvider.AndroidVulkanTextureHandle(null, 0, descriptor);
        ByteBuffer base = ByteBuffer.allocateDirect(16);
        assertThrows(FdxException.class, () -> texture.checkedSingleUpload(base));
        assertThrows(FdxException.class, () -> texture.checkedMipUpload(new ByteBuffer[]{base}));
        assertThrows(FdxException.class, () -> texture.checkedMipUpload(new ByteBuffer[]{base, ByteBuffer.allocate(3)}));
        var single = new AndroidVulkanProvider.AndroidVulkanTextureHandle(null, 0, descriptor.mipLevelCount(1));
        assertSame(base, single.checkedSingleUpload(base));
    }

}
