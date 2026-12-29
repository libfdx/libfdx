package io.github.libfdx.graphics.gl.internal;

import io.github.libfdx.core.FdxException;
import io.github.libfdx.graphics.gl.GLApi;
import io.github.libfdx.graphics.gl.GLShaderType;
import io.github.libfdx.graphics.pipeline.state.BlendComponent;
import io.github.libfdx.graphics.pipeline.state.ColorTargetState;
import io.github.libfdx.graphics.pipeline.state.DepthStencilState;
import io.github.libfdx.graphics.pipeline.state.MultisampleState;
import io.github.libfdx.graphics.pipeline.state.PrimitiveState;
import io.github.libfdx.graphics.pipeline.state.PrimitiveTopology;
import io.github.libfdx.graphics.pipeline.state.StencilFaceState;
import io.github.libfdx.graphics.texture.TextureFilter;
import io.github.libfdx.graphics.texture.TextureFormat;
import io.github.libfdx.graphics.texture.TextureMipmapFilter;
import io.github.libfdx.graphics.texture.TextureWrap;
import io.github.libfdx.graphics.vertex.VertexFormat;

import java.nio.ByteBuffer;

/** Shared desktop OpenGL state, format translation and command submission for native backends. */
public abstract class NativeGLApi implements GLApi {
    private static final int FALSE = 0;
    private static final int COLOR_BUFFER_BIT = 0x00004000;
    private static final int DEPTH_BUFFER_BIT = 0x00000100;
    private static final int LINES = 0x0001;
    private static final int TRIANGLES = 0x0004;
    private static final int TRIANGLE_STRIP = 0x0005;
    private static final int DEPTH_TEST = 0x0B71;
    private static final int SCISSOR_TEST = 0x0C11;
    private static final int LEQUAL = 0x0203;
    private static final int UNSIGNED_BYTE = 0x1401;
    private static final int UNSIGNED_SHORT = 0x1403;
    private static final int FLOAT = 0x1406;
    private static final int RGBA = 0x1908;
    private static final int NEAREST = 0x2600;
    private static final int LINEAR = 0x2601;
    private static final int TEXTURE_MAG_FILTER = 0x2800;
    private static final int TEXTURE_MIN_FILTER = 0x2801;
    private static final int TEXTURE_WRAP_S = 0x2802;
    private static final int TEXTURE_WRAP_T = 0x2803;
    private static final int REPEAT = 0x2901;
    private static final int CLAMP_TO_EDGE = 0x812F;
    private static final int MIRRORED_REPEAT = 0x8370;
    private static final int TEXTURE0 = 0x84C0;
    private static final int ARRAY_BUFFER = 0x8892;
    private static final int ELEMENT_ARRAY_BUFFER = 0x8893;
    private static final int UNIFORM_BUFFER = 0x8A11;
    private static final int DYNAMIC_DRAW = 0x88E8;
    private static final int STATIC_DRAW = 0x88E4;
    private static final int FRAGMENT_SHADER = 0x8B30;
    private static final int VERTEX_SHADER = 0x8B31;
    private static final int COMPILE_STATUS = 0x8B81;
    private static final int LINK_STATUS = 0x8B82;
    private static final int INFO_LOG_LENGTH = 0x8B84;
    private static final int TEXTURE_2D = 0x0DE1;
    private static final int BLEND = 0x0BE2;
    private static final int ONE = 1;
    private static final int SRC_ALPHA = 0x0302;
    private static final int ONE_MINUS_SRC_ALPHA = 0x0303;
    private static final int PACK_ALIGNMENT = 0x0D05;
    private static final int DEPTH_COMPONENT24 = 0x81A6;
    private static final int FRAMEBUFFER = 0x8D40;
    private static final int RENDERBUFFER = 0x8D41;
    private static final int COLOR_ATTACHMENT0 = 0x8CE0;
    private static final int DEPTH_ATTACHMENT = 0x8D00;
    private static final int FRAMEBUFFER_COMPLETE = 0x8CD5;

    private final NativeGLBindings gl;
    private final NativeGLFeatures features;
    private final int[] nativePipelineState = new int[21];
    private final int[] nativeColors = new int[64];
    private boolean preparationClosed;
    private Boolean parallelCompilationSupported;

    protected NativeGLApi(NativeGLBindings gl, NativeGLFeatures features) {
        this.gl = gl;
        this.features = features;
    }

    @Override
    public boolean supportsCompute() {
        return features.supported(0);
    }

    @Override
    public boolean supportsMultipleTargets() {
        return features.supported(1);
    }

    @Override
    public boolean supportsCompletePipelineState() {
        return features.supported(2);
    }

    @Override
    public int createComputeProgram(String source) {
        int program = features.computeProgram(source);
        if (program == 0)
            throw new FdxException(
                    "Could not compile OpenGL compute program; see native stderr");
        return program;
    }

    @Override
    public void bindComputeBuffer(int slot, int buffer, int offset, int size, boolean uniform) {
        features.computeBuffer(slot, buffer, offset, size, uniform);
    }

    @Override
    public void bindStorageImage(int slot, int texture, TextureFormat format) {
        features.storageImage(slot, texture, GLApi.colorInternalFormat(format));
    }

    @Override
    public void dispatchCompute(int x, int y, int z) {
        features.dispatch(x, y, z);
    }

    @Override
    public void computeMemoryBarrier() {
        features.barrier();
    }

    @Override
    public void copyBuffer(
            int source, int sourceOffset, int destination, int destinationOffset, int size) {
        features.copyBuffer(source, sourceOffset, destination, destinationOffset, size);
    }

    @Override
    public void readBuffer(int source, int offset, ByteBuffer output) {
        features.readBuffer(source, offset, output, output.remaining());
    }

    @Override
    public void texImageMultisample(
            int texture, TextureFormat format, int width, int height, int samples) {
        int internal =
                format.isDepthStencil()
                        ? (format.hasStencil() ? 0x88F0 : 0x8CAC)
                        : GLApi.colorInternalFormat(format);
        features.textureMultisample(texture, internal, width, height, samples);
    }

    @Override
    public void framebufferTexture(int index, int texture, int level, int samples) {
        features.framebufferTexture(index, texture, level, samples);
    }

    @Override
    public void drawBuffers(int count) {
        features.drawBuffers(count);
    }

    @Override
    public void clearColorAttachment(int index, float red, float green, float blue, float alpha) {
        features.clearAttachment(index, red, green, blue, alpha);
    }

    @Override
    public void renderbufferStorageDepth(int width, int height, int samples) {
        features.depthMultisample(width, height, samples);
    }

    @Override
    public void resolveColorFramebuffer(
            int source, int index, int destination, int width, int height) {
        features.resolve(source, index, destination, width, height);
    }

    @Override
    public void resetAttachmentWriteMasks() {
        features.resetMasks();
    }

    @Override
    public void applyPipelineState(
            PrimitiveState primitive,
            ColorTargetState color,
            DepthStencilState depth,
            MultisampleState samples) {
        int[] values = nativePipelineState;
        values[0] = primitive.cullMode().ordinal();
        values[1] = primitive.frontFace().ordinal();
        values[2] = samples.mask();
        values[3] = samples.alphaToCoverageEnabled() ? 1 : 0;
        values[4] = depth == null ? 0 : 1;
        values[5] = depth != null && depth.depthWriteEnabled() ? 1 : 0;
        values[7] = depth != null && depth.format().hasStencil() ? 1 : 0;
        values[10] = depth == null ? 0 : depth.depthBias();
        values[11] = Float.floatToRawIntBits(depth == null ? 0 : depth.depthBiasSlopeScale());
        values[12] = Float.floatToRawIntBits(depth == null ? 0 : depth.depthBiasClamp());
        if (depth != null) {
            values[6] = depth.depthCompare().ordinal();
            values[8] = depth.stencilReadMask();
            values[9] = depth.stencilWriteMask();
            writeStencil(values, 13, depth.stencilFront());
            writeStencil(values, 17, depth.stencilBack());
        }
        features.pipelineState(values);
        writeColor(0, color);
        features.colorTargets(nativeColors, 1);
    }

    @Override
    public void applyColorTargets(ColorTargetState[] targets) {
        if (targets.length > 8)
            throw new FdxException("OpenGL target count exceeds eight");
        for (int i = 0; i < targets.length; i++) writeColor(i, targets[i]);
        features.colorTargets(nativeColors, targets.length);
    }

    private static void writeStencil(int[] values, int offset, StencilFaceState face) {
        values[offset] = face.compare().ordinal();
        values[offset + 1] = face.fail().ordinal();
        values[offset + 2] = face.depthFail().ordinal();
        values[offset + 3] = face.pass().ordinal();
    }

    private void writeColor(int index, ColorTargetState color) {
        int offset = index * 8;
        nativeColors[offset] = color.blend() == null ? 0 : 1;
        nativeColors[offset + 1] = color.writeMask();
        if (color.blend() != null) {
            writeBlend(offset + 2, color.blend().color());
            writeBlend(offset + 5, color.blend().alpha());
        }
    }

    private void writeBlend(int offset, BlendComponent blend) {
        nativeColors[offset] = blend.sourceFactor().ordinal();
        nativeColors[offset + 1] = blend.destinationFactor().ordinal();
        nativeColors[offset + 2] = blend.operation().ordinal();
    }

    @Override
    public int shaderPreparationWorkers() {
        return 2;
    }

    @Override
    public synchronized void executeShaderPreparation(Runnable task) {
        if (preparationClosed) throw new FdxException("GL shader preparation is closed");
        if (!submitPreparation(task))
            throw new FdxException("GL shader preparation queue is full");
    }

    @Override
    public synchronized void closeShaderPreparation() {
        preparationClosed = true;
        disposePreparationWorkers();
    }

    /** Queues the task on backend workers, returning false if the bounded queue is full. */
    protected abstract boolean submitPreparation(Runnable task);

    /** Stops admission and lets the backend drain work already accepted. */
    protected abstract void disposePreparationWorkers();

    @Override
    public boolean supportsParallelShaderCompilation() {
        if (parallelCompilationSupported == null) {
            parallelCompilationSupported = gl.enableParallelShaderCompilation(2);
        }
        return parallelCompilationSupported;
    }

    @Override
    public boolean programCompilationComplete(int program) {
        return getProgramInt(program, 0x91B1) != 0;
    }

    @Override
    public boolean supportsMipTextures() {
        return true;
    }

    @Override
    public boolean supportsRgba16FloatTextures() {
        return true;
    }

    @Override
    public void textureMipRange2D(int levels) {
        gl.glTexParameteri(TEXTURE_2D, 0x813C, 0);
        gl.glTexParameteri(TEXTURE_2D, 0x813D, levels - 1);
    }

    @Override
    public void textureFilters2D(TextureFilter min, TextureFilter mag, TextureMipmapFilter mip) {
        gl.glTexParameteri(
                TEXTURE_2D,
                TEXTURE_MIN_FILTER,
                GLApi.minificationFilter(min, mip));
        gl.glTexParameteri(
                TEXTURE_2D, TEXTURE_MAG_FILTER, toNative(mag));
    }

    @Override
    public void framebufferTexture2D(int texture, int level) {
        gl.glFramebufferTexture2D(
                FRAMEBUFFER,
                COLOR_ATTACHMENT0,
                TEXTURE_2D,
                texture,
                level);
    }

    @Override
    public boolean supportsDepthTextures() {
        return true;
    }

    @Override
    public void texImageDepth32F(int width, int height) {
        gl.glTexImage2D(
                TEXTURE_2D, 0, 0x8CAC, width, height, 0, 0x1902, 0x1406, 0L);
    }

    @Override
    public void framebufferDepthTexture2D(int texture) {
        gl.glFramebufferTexture2D(
                FRAMEBUFFER, 0x8D00, TEXTURE_2D, texture, 0);
    }

    @Override
    public int createProgram() {
        return gl.glCreateProgram();
    }

    @Override
    public int createShader(GLShaderType type) {
        if (type == GLShaderType.VERTEX) {
            return gl.glCreateShader(VERTEX_SHADER);
        }
        if (type == GLShaderType.FRAGMENT) {
            return gl.glCreateShader(FRAGMENT_SHADER);
        }
        throw new FdxException("Unsupported GL shader type: " + type);
    }

    @Override
    public void shaderSource(int shader, String source) {
        gl.glShaderSource(shader, source);
    }

    @Override
    public void compileShader(int shader) {
        gl.glCompileShader(shader);
    }

    @Override
    public boolean shaderCompileStatus(int shader) {
        return getShaderInt(shader, COMPILE_STATUS)
                != FALSE;
    }

    @Override
    public String shaderInfoLog(int shader) {
        int length = Math.max(1, getShaderInt(shader, INFO_LOG_LENGTH));
        byte[] bytes = new byte[length];
        int[] written = new int[1];
        gl.glGetShaderInfoLog(shader, length, written, bytes);
        return infoLog(bytes, written[0]);
    }

    @Override
    public void deleteShader(int shader) {
        gl.glDeleteShader(shader);
    }

    @Override
    public void attachShader(int program, int shader) {
        gl.glAttachShader(program, shader);
    }

    @Override
    public void linkProgram(int program) {
        gl.glLinkProgram(program);
    }

    @Override
    public boolean programLinkStatus(int program) {
        return getProgramInt(program, LINK_STATUS)
                != FALSE;
    }

    @Override
    public String programInfoLog(int program) {
        int length = Math.max(1, getProgramInt(program, INFO_LOG_LENGTH));
        byte[] bytes = new byte[length];
        int[] written = new int[1];
        gl.glGetProgramInfoLog(program, length, written, bytes);
        return infoLog(bytes, written[0]);
    }

    @Override
    public void deleteProgram(int program) {
        gl.glDeleteProgram(program);
    }

    @Override
    public void useProgram(int program) {
        gl.glUseProgram(program);
    }

    @Override
    public int genVertexArray() {
        int[] values = new int[1];
        gl.glGenVertexArrays(1, values);
        return values[0];
    }

    @Override
    public void bindVertexArray(int vertexArray) {
        gl.glBindVertexArray(vertexArray);
    }

    @Override
    public void deleteVertexArray(int vertexArray) {
        int[] values = new int[] {vertexArray};
        gl.glDeleteVertexArrays(1, values);
    }

    @Override
    public int genBuffer() {
        int[] values = new int[1];
        gl.glGenBuffers(1, values);
        return values[0];
    }

    @Override
    public void bindArrayBuffer(int buffer) {
        gl.glBindBuffer(ARRAY_BUFFER, buffer);
    }

    @Override
    public void bindElementArrayBuffer(int buffer) {
        gl.glBindBuffer(ELEMENT_ARRAY_BUFFER, buffer);
    }

    @Override
    public void bufferData(int size) {
        gl.glBufferData(
                ARRAY_BUFFER, size, 0L, DYNAMIC_DRAW);
    }

    @Override
    public void elementBufferData(int size) {
        gl.glBufferData(
                ELEMENT_ARRAY_BUFFER, size, 0L, STATIC_DRAW);
    }

    @Override
    public void bufferSubData(ByteBuffer data) {
        gl.glBufferSubData(ARRAY_BUFFER, 0, data.remaining(), data);
    }

    @Override
    public boolean supportsBufferRangeInitialization() {
        return true;
    }

    @Override
    public void bufferSubData(int offset, ByteBuffer data) {
        gl.glBufferSubData(
                ARRAY_BUFFER, offset, data.remaining(), data);
    }

    @Override
    public void bindUniformBuffer(int buffer) {
        gl.glBindBuffer(UNIFORM_BUFFER, buffer);
    }

    @Override
    public void uniformBufferData(int size) {
        gl.glBufferData(
                UNIFORM_BUFFER, size, 0L, DYNAMIC_DRAW);
    }

    @Override
    public void uniformBufferSubData(ByteBuffer data) {
        gl.glBufferSubData(
                UNIFORM_BUFFER, 0, data.remaining(), data);
    }

    @Override
    public void bindUniformBufferBase(int binding, int buffer) {
        gl.glBindBufferBase(UNIFORM_BUFFER, binding, buffer);
    }

    @Override
    public void elementBufferSubData(ByteBuffer data) {
        gl.glBufferSubData(
                ELEMENT_ARRAY_BUFFER, 0, data.remaining(), data);
    }

    @Override
    public void deleteBuffer(int buffer) {
        int[] values = new int[] {buffer};
        gl.glDeleteBuffers(1, values);
    }

    @Override
    public int genTexture() {
        int[] values = new int[1];
        gl.glGenTextures(1, values);
        return values[0];
    }

    @Override
    public void bindTexture2D(int texture) {
        gl.glBindTexture(TEXTURE_2D, texture);
    }

    @Override
    public void texImage2D(int width, int height, ByteBuffer data) {
        texImage2D(io.github.libfdx.graphics.texture.TextureFormat.RGBA8_UNORM, width, height, data);
    }

    @Override
    public void framebufferSrgb(boolean enabled) {
        if (enabled) gl.glEnable(0x8DB9);
        else gl.glDisable(0x8DB9);
    }

    @Override
    public void texImage2D(
            io.github.libfdx.graphics.texture.TextureFormat format,
            int width,
            int height,
            ByteBuffer data) {
        gl.glTexParameteri(
                TEXTURE_2D,
                TEXTURE_MIN_FILTER,
                LINEAR);
        gl.glTexParameteri(
                TEXTURE_2D,
                TEXTURE_MAG_FILTER,
                LINEAR);
        gl.glTexParameteri(
                TEXTURE_2D,
                TEXTURE_WRAP_S,
                CLAMP_TO_EDGE);
        gl.glTexParameteri(
                TEXTURE_2D,
                TEXTURE_WRAP_T,
                CLAMP_TO_EDGE);
        allocateTextureLevel(format, 0, width, height, data);
    }

    @Override
    public void texImage2D(
            TextureFormat format, int level, int width, int height, ByteBuffer data) {
        if (level == 0) texImage2D(format, width, height, data);
        else allocateTextureLevel(format, level, width, height, data);
    }

    private void allocateTextureLevel(
            TextureFormat format, int level, int width, int height, ByteBuffer data) {
        gl.glTexImage2D(
                TEXTURE_2D,
                level,
                GLApi.colorInternalFormat(format),
                width,
                height,
                0,
                format == TextureFormat.R32_FLOAT ? 0x1903 : RGBA,
                GLApi.colorTransferType(format),
                0L);
        if (data != null) {
            texSubImage2D(format, level, width, height, data);
        }
    }

    @Override
    public void texSubImage2D(
            TextureFormat format, int level, int width, int height, ByteBuffer data) {
        gl.glTexSubImage2D(
                TEXTURE_2D,
                level,
                0,
                0,
                width,
                height,
                format == TextureFormat.R32_FLOAT ? 0x1903 : RGBA,
                GLApi.colorTransferType(format),
                data);
    }

    @Override
    public void texSubImage2D(int level, int width, int height, ByteBuffer data) {
        texSubImage2D(TextureFormat.RGBA8_UNORM, level, width, height, data);
    }

    @Override
    public void texSubImage2D(int width, int height, ByteBuffer data) {
        gl.glTexSubImage2D(
                TEXTURE_2D,
                0,
                0,
                0,
                width,
                height,
                RGBA,
                UNSIGNED_BYTE,
                data);
    }

    @Override
    public void textureWrap2D(TextureWrap wrapS, TextureWrap wrapT) {
        gl.glTexParameteri(
                TEXTURE_2D, TEXTURE_WRAP_S, toNative(wrapS));
        gl.glTexParameteri(
                TEXTURE_2D, TEXTURE_WRAP_T, toNative(wrapT));
    }

    @Override
    public void textureFilter2D(TextureFilter filter) {
        int nativeFilter = toNative(filter);
        gl.glTexParameteri(
                TEXTURE_2D, TEXTURE_MIN_FILTER, nativeFilter);
        gl.glTexParameteri(
                TEXTURE_2D, TEXTURE_MAG_FILTER, nativeFilter);
    }

    @Override
    public void deleteTexture(int texture) {
        int[] values = new int[] {texture};
        gl.glDeleteTextures(1, values);
    }

    @Override
    public int genFramebuffer() {
        int[] values = new int[1];
        gl.glGenFramebuffers(1, values);
        return values[0];
    }

    @Override
    public void bindFramebuffer(int framebuffer) {
        gl.glBindFramebuffer(FRAMEBUFFER, framebuffer);
    }

    @Override
    public void framebufferTexture2D(int texture) {
        gl.glFramebufferTexture2D(
                FRAMEBUFFER,
                COLOR_ATTACHMENT0,
                TEXTURE_2D,
                texture,
                0);
    }

    @Override
    public boolean framebufferComplete() {
        return gl.glCheckFramebufferStatus(FRAMEBUFFER)
                == FRAMEBUFFER_COMPLETE;
    }

    @Override
    public void deleteFramebuffer(int framebuffer) {
        int[] values = new int[] {framebuffer};
        gl.glDeleteFramebuffers(1, values);
    }

    @Override
    public int genRenderbuffer() {
        int[] values = new int[1];
        gl.glGenRenderbuffers(1, values);
        return values[0];
    }

    @Override
    public void bindRenderbuffer(int renderbuffer) {
        gl.glBindRenderbuffer(RENDERBUFFER, renderbuffer);
    }

    @Override
    public void renderbufferStorageDepth(int width, int height) {
        gl.glRenderbufferStorage(
                RENDERBUFFER, DEPTH_COMPONENT24, width, height);
    }

    @Override
    public void framebufferRenderbufferDepth(int renderbuffer) {
        gl.glFramebufferRenderbuffer(
                FRAMEBUFFER,
                DEPTH_ATTACHMENT,
                RENDERBUFFER,
                renderbuffer);
    }

    @Override
    public void deleteRenderbuffer(int renderbuffer) {
        int[] values = new int[] {renderbuffer};
        gl.glDeleteRenderbuffers(1, values);
    }

    @Override
    public void activeTexture(int slot) {
        gl.glActiveTexture(TEXTURE0 + slot);
    }

    @Override
    public int uniformLocation(int program, String name) {
        return gl.glGetUniformLocation(program, name);
    }

    @Override
    public void uniform1i(int location, int value) {
        gl.glUniform1i(location, value);
    }

    @Override
    public int uniformBlockIndex(int program, String name) {
        return gl.glGetUniformBlockIndex(program, name);
    }

    @Override
    public void uniformBlockBinding(int program, int blockIndex, int binding) {
        gl.glUniformBlockBinding(program, blockIndex, binding);
    }

    @Override
    public void uniform1f(int location, float value) {
        gl.glUniform1f(location, value);
    }

    @Override
    public void uniform3f(int location, float x, float y, float z) {
        gl.glUniform3f(location, x, y, z);
    }

    @Override
    public void uniform4f(int location, float x, float y, float z, float w) {
        gl.glUniform4f(location, x, y, z, w);
    }

    @Override
    public void uniformMatrix4fv(int location, boolean transpose, float[] values) {
        gl.glUniformMatrix4fv(location, 1, transpose, values);
    }

    @Override
    public void enableAlphaBlending() {
        gl.glEnable(BLEND);
        gl.glBlendFuncSeparate(
                SRC_ALPHA,
                ONE_MINUS_SRC_ALPHA,
                ONE,
                ONE_MINUS_SRC_ALPHA);
    }

    @Override
    public void disableAlphaBlending() {
        gl.glDisable(BLEND);
    }

    @Override
    public void enableDepthTest(boolean enabled) {
        if (enabled) {
            gl.glEnable(DEPTH_TEST);
        } else {
            gl.glDisable(DEPTH_TEST);
        }
    }

    @Override
    public void depthMask(boolean enabled) {
        gl.glDepthMask(enabled);
    }

    @Override
    public void depthFuncLessEqual() {
        gl.glDepthFunc(LEQUAL);
    }

    @Override
    public void enableVertexAttribArray(int index) {
        gl.glEnableVertexAttribArray(index);
    }

    @Override
    public void disableVertexAttribArray(int index) {
        gl.glDisableVertexAttribArray(index);
    }

    @Override
    public void vertexAttribPointer(int index, int size, int stride, int offset) {
        gl.glVertexAttribPointer(
                index, size, FLOAT, false, stride, offset);
    }

    @Override
    public void vertexAttribPointer(int index, VertexFormat format, int stride, int offset) {
        int nativeType =
                format == VertexFormat.UNORM8X4
                        ? UNSIGNED_BYTE
                        : FLOAT;
        boolean normalized = format == VertexFormat.UNORM8X4;
        gl.glVertexAttribPointer(
                index, format.componentCount(), nativeType, normalized, stride, offset);
    }

    @Override
    public void vertexAttribDivisor(int index, int divisor) {
        gl.glVertexAttribDivisor(index, divisor);
    }

    @Override
    public void viewport(int x, int y, int width, int height) {
        gl.glViewport(x, y, width, height);
    }

    @Override
    public void enableScissorTest(boolean enabled) {
        if (enabled) {
            gl.glEnable(SCISSOR_TEST);
        } else {
            gl.glDisable(SCISSOR_TEST);
        }
    }

    @Override
    public void scissor(int x, int y, int width, int height) {
        gl.glScissor(x, y, width, height);
    }

    @Override
    public void clearColor(float red, float green, float blue, float alpha) {
        gl.glClearColor(red, green, blue, alpha);
    }

    @Override
    public void clearColorBuffer() {
        gl.glClear(COLOR_BUFFER_BIT);
    }

    @Override
    public void clearDepth(float depth) {
        gl.glClearDepth(depth);
    }

    @Override
    public void clearDepthBuffer() {
        gl.glClear(DEPTH_BUFFER_BIT);
    }

    @Override
    public void drawArrays(PrimitiveTopology topology, int firstVertex, int vertexCount) {
        gl.glDrawArrays(toNative(topology), firstVertex, vertexCount);
    }

    @Override
    public void drawArraysInstanced(
            PrimitiveTopology topology, int firstVertex, int vertexCount, int instanceCount) {
        gl.glDrawArraysInstanced(
                toNative(topology), firstVertex, vertexCount, instanceCount);
    }

    @Override
    public ByteBuffer readPixelsRgba8(int width, int height) {
        if (width <= 0 || height <= 0) {
            return ByteBuffer.allocateDirect(0);
        }
        int byteCount = Math.multiplyExact(Math.multiplyExact(width, height), 4);
        ByteBuffer pixels = ByteBuffer.allocateDirect(byteCount);
        gl.glPixelStorei(PACK_ALIGNMENT, 1);
        // Use the bound framebuffer's read buffer. GL_BACK is invalid for offscreen attachments.
        gl.glReadPixels(
                0, 0, width, height, RGBA, UNSIGNED_BYTE, pixels);
        pixels.position(0);
        pixels.limit(byteCount);
        return pixels;
    }

    @Override
    public void drawElements(PrimitiveTopology topology, int indexCount, int offsetBytes) {
        gl.glDrawElements(
                toNative(topology), indexCount, UNSIGNED_SHORT, offsetBytes);
    }

    @Override
    public void drawElementsBaseVertex(
            PrimitiveTopology topology, int indexCount, int offsetBytes, int baseVertex) {
        gl.glDrawElementsBaseVertex(
                toNative(topology),
                indexCount,
                UNSIGNED_SHORT,
                offsetBytes,
                baseVertex);
    }

    @Override
    public void drawElementsInstanced(
            PrimitiveTopology topology, int indexCount, int offsetBytes, int instanceCount) {
        gl.glDrawElementsInstanced(
                toNative(topology),
                indexCount,
                UNSIGNED_SHORT,
                offsetBytes,
                instanceCount);
    }

    @Override
    public void drawElementsInstancedBaseVertex(
            PrimitiveTopology topology,
            int indexCount,
            int offsetBytes,
            int instanceCount,
            int baseVertex) {
        gl.glDrawElementsInstancedBaseVertex(
                toNative(topology),
                indexCount,
                UNSIGNED_SHORT,
                offsetBytes,
                instanceCount,
                baseVertex);
    }

    private int toNative(PrimitiveTopology topology) {
        if (topology == PrimitiveTopology.LINE_LIST) {
            return LINES;
        }
        if (topology == PrimitiveTopology.TRIANGLE_STRIP) {
            return TRIANGLE_STRIP;
        }
        return TRIANGLES;
    }

    private int toNative(TextureWrap wrap) {
        if (wrap == TextureWrap.REPEAT) {
            return REPEAT;
        }
        if (wrap == TextureWrap.MIRRORED_REPEAT) {
            return MIRRORED_REPEAT;
        }
        return CLAMP_TO_EDGE;
    }

    private int toNative(TextureFilter filter) {
        return filter == TextureFilter.NEAREST ? NEAREST : LINEAR;
    }

    private int getShaderInt(int shader, int name) {
        int[] values = new int[1];
        gl.glGetShaderiv(shader, name, values);
        return values[0];
    }

    private int getProgramInt(int program, int name) {
        int[] values = new int[1];
        gl.glGetProgramiv(program, name, values);
        return values[0];
    }

    private static String infoLog(byte[] bytes, int length) {
        int actualLength = Math.max(0, Math.min(length, bytes.length));
        while (actualLength > 0 && bytes[actualLength - 1] == 0) {
            actualLength--;
        }
        if (actualLength == 0) {
            return "";
        }
        return new String(bytes, 0, actualLength);
    }

}
