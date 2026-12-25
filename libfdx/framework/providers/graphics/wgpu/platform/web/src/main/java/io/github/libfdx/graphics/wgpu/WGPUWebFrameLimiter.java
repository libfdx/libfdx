package io.github.libfdx.graphics.wgpu;

import static io.github.libfdx.graphics.wgpu.WGPUScratch.API;

import com.github.xpenatan.webgpu.WGPUBufferMapCallbackRegistration;
import com.github.xpenatan.webgpu.WGPUCallbackMode;
import com.github.xpenatan.webgpu.WGPUMapAsyncStatus;
import com.github.xpenatan.webgpu.WGPUMapMode;
import io.github.libfdx.core.FdxException;
import org.teavm.jso.browser.Window;

/**
 * Browser-thread presentation backpressure. The binding exposes buffer mapping but no queue
 * completion callback. Clear a marker at the end of the same command buffer, then ask to map it.
 * No extra submission, pixel transfer, synchronous wait or mapped-range access is needed.
 */
final class WGPUWebFrameLimiter {
    private final WGPUContext context;
    private final Marker[] markers;
    private final long backlogNanos;
    private int next;

    WGPUWebFrameLimiter(WGPUContext context, int limit, int backlogMillis) {
        this.context = context;
        markers = new Marker[limit];
        backlogNanos = backlogMillis * 1_000_000L;
    }

    boolean available() {
        next = -1;
        int pending = 0;
        boolean delayed = false;
        long now = backlogNanos == 0 ? 0 : System.nanoTime();
        for (int i = 0; i < markers.length; i++) {
            Marker marker = markers[i];
            if (marker != null && marker.pending) {
                pending++;
                if (backlogNanos > 0 && now - marker.submittedAt >= backlogNanos) delayed = true;
                continue;
            }
            if (marker != null) marker.recycle();
            if (next < 0) next = i;
        }
        return next >= 0 && (!delayed || pending < 2);
    }

    void endFrame() {
        if (!context.isFrameStarted()) return;
        Marker marker = markers[next];
        if (marker == null) markers[next] = marker = new Marker(context);
        if (context.endFrame(marker.buffer.nativeBuffer())) marker.watch(backlogNanos == 0 ? 0 : System.nanoTime());
    }

    void dispose() {
        var cleanup = new WGPUCleanup();
        for (Marker marker : markers) {
            if (marker != null) cleanup.run(marker::close);
        }
        cleanup.throwIfFailed();
    }

    private static final class Marker {
        private final WGPUBufferAllocation buffer;
        private final WGPUBufferMapCallbackRegistration callback;
        private boolean pending, closed;
        private long submittedAt;
        private WGPUMapAsyncStatus result;
        private String error;

        Marker(WGPUContext context) {
            WGPUResourceDomain domain = context.resourceDomain();
            // Keep the instance alive if shutdown races an outstanding browser callback.
            domain.retainPreparation();
            WGPUBufferAllocation allocation = null;
            try {
                allocation = new WGPUBufferAllocation(domain, context.createReadbackBuffer(4, "libfdx frame completion"));
                buffer = allocation;
                callback = API.createWGPUBufferMapCallbackRegistration();
                callback.setCallback((status, message) -> {
                    result = status;
                    error = message;
                    pending = false;
                    // Never delete the native callback on its own stack.
                    if (closed) Window.setTimeout(this::release, 0);
                });
            } catch (RuntimeException | Error failure) {
                var cleanup = new WGPUCleanup();
                if (allocation != null) cleanup.run(allocation::retire);
                cleanup.run(domain::releasePreparation);
                try {
                    cleanup.throwIfFailed();
                } catch (RuntimeException | Error rollback) {
                    failure.addSuppressed(rollback);
                }
                throw failure;
            }
        }

        void watch(long now) {
            submittedAt = now;
            pending = true;
            try {
                buffer.nativeBuffer().mapAsync(WGPUMapMode.Read, 0, 4, WGPUCallbackMode.AllowSpontaneous, callback).dispose();
            } catch (RuntimeException | Error failure) {
                pending = false;
                throw failure;
            }
        }

        void recycle() {
            if (result == null) return;
            if (result != WGPUMapAsyncStatus.Success) {
                throw new FdxException("WebGPU frame completion failed (" + result + "): " + error);
            }
            buffer.nativeBuffer().unmap();
            result = null;
            error = null;
        }

        void close() {
            closed = true;
            if (!pending) release();
        }

        private void release() {
            var cleanup = new WGPUCleanup();
            cleanup.run(buffer::retire);
            cleanup.run(callback::dispose);
            cleanup.run(buffer.resourceDomain()::releasePreparation);
            cleanup.throwIfFailed();
        }

    }

}
