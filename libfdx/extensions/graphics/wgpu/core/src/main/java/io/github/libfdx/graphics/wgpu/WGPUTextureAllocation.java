package io.github.libfdx.graphics.wgpu;

import com.github.xpenatan.webgpu.WGPUSampler;
import com.github.xpenatan.webgpu.WGPUTexture;
import com.github.xpenatan.webgpu.WGPUTextureView;
import io.github.libfdx.collections.array.Array;

/**
 * Owns one native texture/view/sampler allocation used by a logical WGPU texture.
 */
final class WGPUTextureAllocation extends WGPURecordedResource {
    private final WGPUTexture nativeTexture;
    private final WGPUTextureView nativeView;
    private final WGPUTextureView nativeStorageView;
    private final WGPUSampler nativeSampler;
    private final WGPUTextureView[] attachmentViews;
    private Array<WGPUTextureBindGroupResource> textureBindGroups;

    WGPUTextureAllocation(WGPUResourceDomain resourceDomain,
            WGPUTexture nativeTexture, WGPUTextureView nativeView,
            WGPUTextureView nativeStorageView, WGPUSampler nativeSampler) {
        this(resourceDomain, nativeTexture, nativeView, nativeStorageView, nativeSampler, null);
    }

    WGPUTextureAllocation(WGPUResourceDomain resourceDomain,
            WGPUTexture nativeTexture, WGPUTextureView nativeView,
            WGPUTextureView nativeStorageView, WGPUSampler nativeSampler, WGPUTextureView[] attachmentViews) {
        super(resourceDomain);
        this.nativeTexture = nativeTexture;
        this.nativeView = nativeView;
        this.nativeStorageView = nativeStorageView;
        this.nativeSampler = nativeSampler;
        this.attachmentViews = attachmentViews;
    }

    WGPUTexture nativeTexture() {
        return nativeTexture;
    }

    WGPUTextureView nativeView() {
        return nativeView;
    }

    WGPUTextureView nativeAttachmentView(int level) {
        return attachmentViews == null ? nativeView : attachmentViews[level];
    }

    WGPUTextureView nativeStorageView() {
        return nativeStorageView != null ? nativeStorageView : nativeView;
    }

    WGPUSampler nativeSampler() {
        return nativeSampler;
    }

    void addTextureBindGroup(WGPUTextureBindGroupResource bindGroup) {
        if (bindGroup == null) {
            return;
        }
        if (textureBindGroups == null) {
            textureBindGroups = new Array<WGPUTextureBindGroupResource>();
        }
        if (!textureBindGroups.contains(bindGroup)) {
            textureBindGroups.add(bindGroup);
        }
    }

    void removeTextureBindGroup(WGPUTextureBindGroupResource bindGroup) {
        if (textureBindGroups == null) {
            return;
        }
        for (int i = 0; i < textureBindGroups.size(); i++) {
            if (textureBindGroups.get(i) == bindGroup) {
                textureBindGroups.removeIndex(i);
                return;
            }
        }
    }

    @Override
    protected void onRetired() {
        while (textureBindGroups != null && !textureBindGroups.isEmpty()) {
            textureBindGroups.get(textureBindGroups.size() - 1).invalidate();
        }
    }

    @Override
    protected void releaseNative() {
        WGPUCleanup cleanup = new WGPUCleanup();
        if (attachmentViews != null) for (WGPUTextureView view : attachmentViews) {
            if (view != null) {
                cleanup.run(() -> { if (view.isValid()) view.release(); });
                cleanup.run(view::dispose);
            }
        }
        if (nativeSampler != null) {
            cleanup.run(() -> {
                if (nativeSampler.isValid()) {
                    nativeSampler.release();
                }
            });
            cleanup.run(nativeSampler::dispose);
        }
        if (nativeView != null) {
            cleanup.run(() -> {
                if (nativeView.isValid()) {
                    nativeView.release();
                }
            });
            cleanup.run(nativeView::dispose);
        }
        if (nativeStorageView != null) {
            cleanup.run(() -> {
                if (nativeStorageView.isValid()) {
                    nativeStorageView.release();
                }
            });
            cleanup.run(nativeStorageView::dispose);
        }
        if (nativeTexture != null) {
            cleanup.run(() -> {
                if (nativeTexture.isValid()) {
                    nativeTexture.destroyHandle();
                }
            });
            cleanup.run(() -> {
                if (nativeTexture.isValid()) {
                    nativeTexture.release();
                }
            });
            cleanup.run(nativeTexture::dispose);
        }
        cleanup.throwIfFailed();
    }
}
