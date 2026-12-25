package io.github.libfdx.graphics.gl.web;

import io.github.libfdx.graphics.gl.GLSurface;
import org.teavm.jso.JSBody;
import org.teavm.jso.webgl.WebGLRenderingContext;

/**
 * Represents a web GL surface.
 *
 * @author xpenatan
 */
final class WebGLSurface implements GLSurface {
    private final WebGLRenderingContext context;
    private final int fenceInterval;
    private int framesUntilFence;

    WebGLSurface(WebGLRenderingContext context, int fenceInterval) {
        this.context = context;
        this.fenceInterval = fenceInterval > 0 && supportsFences(context) ? fenceInterval : 0;
        framesUntilFence = this.fenceInterval;
    }

    @Override
    public void makeCurrent() {
    }

    @Override
    public void swapBuffers() {
        // The browser presents the canvas. Mark the end of the frame without waiting for the GPU.
        if (fenceInterval == 0 || --framesUntilFence != 0) return;
        framesUntilFence = fenceInterval;
        insertFence(context);
    }

    @JSBody(params = "gl", script = "return typeof gl.fenceSync === 'function' && typeof gl.deleteSync === 'function';")
    private static native boolean supportsFences(WebGLRenderingContext gl);

    @JSBody(params = "gl", script = """
            var fence = gl.fenceSync(gl.SYNC_GPU_COMMANDS_COMPLETE, 0);
            if (fence) gl.deleteSync(fence);
            """)
    private static native void insertFence(WebGLRenderingContext gl);

    @Override
    public void releaseCurrent() {
    }

}
