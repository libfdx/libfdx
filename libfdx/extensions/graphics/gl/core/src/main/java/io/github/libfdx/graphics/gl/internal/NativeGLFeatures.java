package io.github.libfdx.graphics.gl.internal;

import java.nio.ByteBuffer;

/** Desktop GL feature calls for compute, render targets and packed pipeline state. */
public interface NativeGLFeatures {
    boolean supported(int feature);

    int computeProgram(String source);

    void computeBuffer(int slot, int buffer, int offset, int size, boolean uniform);

    void storageImage(int slot, int texture, int format);

    void dispatch(int x, int y, int z);

    void barrier();

    void copyBuffer(
            int source, int sourceOffset, int destination, int destinationOffset, int size);

    void readBuffer(int source, int offset, ByteBuffer output, int size);

    void textureMultisample(
            int texture, int format, int width, int height, int samples);

    void framebufferTexture(int index, int texture, int level, int samples);

    void drawBuffers(int count);

    void clearAttachment(int index, float red, float green, float blue, float alpha);

    void depthMultisample(int width, int height, int samples);

    void resolve(int source, int index, int destination, int width, int height);

    void pipelineState(int[] state);

    void colorTargets(int[] state, int count);

    void resetMasks();

}
