package io.github.libfdx.backend.desktopcpp;

import com.github.xpenatan.jnative.interop.NativeImport;
import com.github.xpenatan.jnative.interop.NativeInclude;
import io.github.libfdx.graphics.gl.internal.NativeGLFeatures;

import java.nio.ByteBuffer;

/** jNative bindings for desktop OpenGL extensions. */
@NativeInclude("libfdx_jnative.hpp")
final class DesktopCppGLFeatures implements NativeGLFeatures {
    static final DesktopCppGLFeatures INSTANCE = new DesktopCppGLFeatures();

    private DesktopCppGLFeatures() {
    }

    @Override
    public boolean supported(int feature) {
        return native_supported(feature);
    }

    @NativeImport("fdx_jn_gl_features_supported")
    private static native boolean native_supported(int feature);

    @Override
    public int computeProgram(String source) {
        return native_computeProgram(source);
    }

    @NativeImport("fdx_jn_gl_compute_program")
    private static native int native_computeProgram(String source);

    @Override
    public void computeBuffer(int slot, int buffer, int offset, int size, boolean uniform) {
        native_computeBuffer(slot, buffer, offset, size, uniform);
    }

    @NativeImport("fdx_jn_gl_compute_buffer")
    private static native void native_computeBuffer(
            int slot, int buffer, int offset, int size, boolean uniform);

    @Override
    public void storageImage(int slot, int texture, int format) {
        native_storageImage(slot, texture, format);
    }

    @NativeImport("fdx_jn_gl_storage_image")
    private static native void native_storageImage(int slot, int texture, int format);

    @Override
    public void dispatch(int x, int y, int z) {
        native_dispatch(x, y, z);
    }

    @NativeImport("fdx_jn_gl_dispatch_compute")
    private static native void native_dispatch(int x, int y, int z);

    @Override
    public void barrier() {
        native_barrier();
    }

    @NativeImport("fdx_jn_gl_compute_barrier")
    private static native void native_barrier();

    @Override
    public void copyBuffer(
            int source, int sourceOffset, int destination, int destinationOffset, int size) {
        native_copyBuffer(source, sourceOffset, destination, destinationOffset, size);
    }

    @NativeImport("fdx_jn_gl_copy_buffer")
    private static native void native_copyBuffer(
            int source, int sourceOffset, int destination, int destinationOffset, int size);

    @Override
    public void readBuffer(int source, int offset, ByteBuffer output, int size) {
        native_readBuffer(source, offset, output, size);
    }

    @NativeImport("fdx_jn_gl_read_buffer")
    private static native void native_readBuffer(int source, int offset, ByteBuffer output, int size);

    @Override
    public void textureMultisample(
            int texture, int format, int width, int height, int samples) {
        native_textureMultisample(texture, format, width, height, samples);
    }

    @NativeImport("fdx_jn_gl_texture_multisample")
    private static native void native_textureMultisample(
            int texture, int format, int width, int height, int samples);

    @Override
    public void framebufferTexture(int index, int texture, int level, int samples) {
        native_framebufferTexture(index, texture, level, samples);
    }

    @NativeImport("fdx_jn_gl_framebuffer_texture")
    private static native void native_framebufferTexture(int index, int texture, int level, int samples);

    @Override
    public void drawBuffers(int count) {
        native_drawBuffers(count);
    }

    @NativeImport("fdx_jn_gl_draw_buffers")
    private static native void native_drawBuffers(int count);

    @Override
    public void clearAttachment(int index, float red, float green, float blue, float alpha) {
        native_clearAttachment(index, red, green, blue, alpha);
    }

    @NativeImport("fdx_jn_gl_clear_attachment")
    private static native void native_clearAttachment(
            int index, float red, float green, float blue, float alpha);

    @Override
    public void depthMultisample(int width, int height, int samples) {
        native_depthMultisample(width, height, samples);
    }

    @NativeImport("fdx_jn_gl_depth_multisample")
    private static native void native_depthMultisample(int width, int height, int samples);

    @Override
    public void resolve(int source, int index, int destination, int width, int height) {
        native_resolve(source, index, destination, width, height);
    }

    @NativeImport("fdx_jn_gl_resolve_framebuffer")
    private static native void native_resolve(int source, int index, int destination, int width, int height);

    @Override
    public void pipelineState(int[] state) {
        native_pipelineState(state);
    }

    @NativeImport("fdx_jn_gl_pipeline_state")
    private static native void native_pipelineState(int[] state);

    @Override
    public void colorTargets(int[] state, int count) {
        native_colorTargets(state, count);
    }

    @NativeImport("fdx_jn_gl_color_targets")
    private static native void native_colorTargets(int[] state, int count);

    @Override
    public void resetMasks() {
        native_resetMasks();
    }

    @NativeImport("fdx_jn_gl_reset_masks")
    private static native void native_resetMasks();

}
