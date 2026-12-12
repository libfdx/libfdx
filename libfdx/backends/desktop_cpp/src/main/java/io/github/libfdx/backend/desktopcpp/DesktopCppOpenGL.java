package io.github.libfdx.backend.desktopcpp;

import com.github.xpenatan.jnative.interop.NativeImport;
import com.github.xpenatan.jnative.interop.NativeInclude;
import io.github.libfdx.graphics.gl.internal.NativeGLBindings;

import java.nio.ByteBuffer;

/** jNative bindings for desktop OpenGL. */
@NativeInclude("libfdx_jnative.hpp")
final class DesktopCppOpenGL implements NativeGLBindings {
    static final DesktopCppOpenGL INSTANCE = new DesktopCppOpenGL();

    private DesktopCppOpenGL() {
    }

    @Override
    public boolean enableParallelShaderCompilation(int workers) {
        return native_enableParallelShaderCompilation(workers);
    }

    @NativeImport("fdx_cpp_gl_parallel_shader_compilation")
    private static native boolean native_enableParallelShaderCompilation(int workers);

    @NativeImport("fdx_jn_glewInit")
    static native int glewInit();

    @Override
    public int glCreateProgram() {
        return native_glCreateProgram();
    }

    @NativeImport("fdx_jn_glCreateProgram")
    private static native int native_glCreateProgram();

    @Override
    public int glCreateShader(int type) {
        return native_glCreateShader(type);
    }

    @NativeImport("fdx_jn_glCreateShader")
    private static native int native_glCreateShader(int type);

    @Override
    public void glShaderSource(int shader, String source) {
        native_glShaderSource(shader, source);
    }

    @NativeImport("fdx_jn_glShaderSource")
    private static native void native_glShaderSource(int shader, String source);

    @Override
    public void glCompileShader(int shader) {
        native_glCompileShader(shader);
    }

    @NativeImport("fdx_jn_glCompileShader")
    private static native void native_glCompileShader(int shader);

    @Override
    public void glGetShaderiv(int shader, int name, int[] values) {
        native_glGetShaderiv(shader, name, values);
    }

    @NativeImport("fdx_jn_glGetShaderiv")
    private static native void native_glGetShaderiv(int shader, int name, int[] values);

    @Override
    public void glGetShaderInfoLog(
            int shader, int maxLength, int[] length, byte[] infoLog) {
        native_glGetShaderInfoLog(shader, maxLength, length, infoLog);
    }

    @NativeImport("fdx_jn_glGetShaderInfoLog")
    private static native void native_glGetShaderInfoLog(
            int shader, int maxLength, int[] length, byte[] infoLog);

    @Override
    public void glDeleteShader(int shader) {
        native_glDeleteShader(shader);
    }

    @NativeImport("fdx_jn_glDeleteShader")
    private static native void native_glDeleteShader(int shader);

    @Override
    public void glAttachShader(int program, int shader) {
        native_glAttachShader(program, shader);
    }

    @NativeImport("fdx_jn_glAttachShader")
    private static native void native_glAttachShader(int program, int shader);

    @Override
    public void glLinkProgram(int program) {
        native_glLinkProgram(program);
    }

    @NativeImport("fdx_jn_glLinkProgram")
    private static native void native_glLinkProgram(int program);

    @Override
    public void glGetProgramiv(int program, int name, int[] values) {
        native_glGetProgramiv(program, name, values);
    }

    @NativeImport("fdx_jn_glGetProgramiv")
    private static native void native_glGetProgramiv(int program, int name, int[] values);

    @Override
    public void glGetProgramInfoLog(
            int program, int maxLength, int[] length, byte[] infoLog) {
        native_glGetProgramInfoLog(program, maxLength, length, infoLog);
    }

    @NativeImport("fdx_jn_glGetProgramInfoLog")
    private static native void native_glGetProgramInfoLog(
            int program, int maxLength, int[] length, byte[] infoLog);

    @Override
    public void glDeleteProgram(int program) {
        native_glDeleteProgram(program);
    }

    @NativeImport("fdx_jn_glDeleteProgram")
    private static native void native_glDeleteProgram(int program);

    @Override
    public void glUseProgram(int program) {
        native_glUseProgram(program);
    }

    @NativeImport("fdx_jn_glUseProgram")
    private static native void native_glUseProgram(int program);

    @Override
    public void glGenVertexArrays(int count, int[] values) {
        native_glGenVertexArrays(count, values);
    }

    @NativeImport("fdx_jn_glGenVertexArrays")
    private static native void native_glGenVertexArrays(int count, int[] values);

    @Override
    public void glBindVertexArray(int vertexArray) {
        native_glBindVertexArray(vertexArray);
    }

    @NativeImport("fdx_jn_glBindVertexArray")
    private static native void native_glBindVertexArray(int vertexArray);

    @Override
    public void glDeleteVertexArrays(int count, int[] values) {
        native_glDeleteVertexArrays(count, values);
    }

    @NativeImport("fdx_jn_glDeleteVertexArrays")
    private static native void native_glDeleteVertexArrays(int count, int[] values);

    @Override
    public void glGenBuffers(int count, int[] values) {
        native_glGenBuffers(count, values);
    }

    @NativeImport("fdx_jn_glGenBuffers")
    private static native void native_glGenBuffers(int count, int[] values);

    @Override
    public void glBindBuffer(int target, int buffer) {
        native_glBindBuffer(target, buffer);
    }

    @NativeImport("fdx_jn_glBindBuffer")
    private static native void native_glBindBuffer(int target, int buffer);

    @Override
    public void glBufferData(int target, int size, long data, int usage) {
        native_glBufferData(target, size, data, usage);
    }

    @NativeImport("fdx_jn_glBufferData")
    private static native void native_glBufferData(int target, int size, long data, int usage);

    @Override
    public void glBufferSubData(int target, int offset, int size, ByteBuffer data) {
        native_glBufferSubData(target, offset, size, data);
    }

    @NativeImport("fdx_jn_glBufferSubData")
    private static native void native_glBufferSubData(int target, int offset, int size, ByteBuffer data);

    @Override
    public void glBindBufferBase(int target, int index, int buffer) {
        native_glBindBufferBase(target, index, buffer);
    }

    @NativeImport("fdx_jn_glBindBufferBase")
    private static native void native_glBindBufferBase(int target, int index, int buffer);

    @Override
    public void glDeleteBuffers(int count, int[] values) {
        native_glDeleteBuffers(count, values);
    }

    @NativeImport("fdx_jn_glDeleteBuffers")
    private static native void native_glDeleteBuffers(int count, int[] values);

    @Override
    public void glGenTextures(int count, int[] values) {
        native_glGenTextures(count, values);
    }

    @NativeImport("fdx_jn_glGenTextures")
    private static native void native_glGenTextures(int count, int[] values);

    @Override
    public void glBindTexture(int target, int texture) {
        native_glBindTexture(target, texture);
    }

    @NativeImport("fdx_jn_glBindTexture")
    private static native void native_glBindTexture(int target, int texture);

    @Override
    public void glTexParameteri(int target, int name, int value) {
        native_glTexParameteri(target, name, value);
    }

    @NativeImport("fdx_jn_glTexParameteri")
    private static native void native_glTexParameteri(int target, int name, int value);

    @Override
    public void glTexImage2D(
            int target,
            int level,
            int internalFormat,
            int width,
            int height,
            int border,
            int format,
            int type,
            long data) {
        native_glTexImage2D(target, level, internalFormat, width, height, border, format, type, data);
    }

    @NativeImport("fdx_jn_glTexImage2D")
    private static native void native_glTexImage2D(
            int target,
            int level,
            int internalFormat,
            int width,
            int height,
            int border,
            int format,
            int type,
            long data);

    @Override
    public void glTexSubImage2D(
            int target,
            int level,
            int xOffset,
            int yOffset,
            int width,
            int height,
            int format,
            int type,
            ByteBuffer data) {
        native_glTexSubImage2D(target, level, xOffset, yOffset, width, height, format, type, data);
    }

    @NativeImport("fdx_jn_glTexSubImage2D")
    private static native void native_glTexSubImage2D(
            int target,
            int level,
            int xOffset,
            int yOffset,
            int width,
            int height,
            int format,
            int type,
            ByteBuffer data);

    @Override
    public void glDeleteTextures(int count, int[] values) {
        native_glDeleteTextures(count, values);
    }

    @NativeImport("fdx_jn_glDeleteTextures")
    private static native void native_glDeleteTextures(int count, int[] values);

    @Override
    public void glGenFramebuffers(int count, int[] values) {
        native_glGenFramebuffers(count, values);
    }

    @NativeImport("fdx_jn_glGenFramebuffers")
    private static native void native_glGenFramebuffers(int count, int[] values);

    @Override
    public void glBindFramebuffer(int target, int framebuffer) {
        native_glBindFramebuffer(target, framebuffer);
    }

    @NativeImport("fdx_jn_glBindFramebuffer")
    private static native void native_glBindFramebuffer(int target, int framebuffer);

    @Override
    public void glFramebufferTexture2D(
            int target, int attachment, int textureTarget, int texture, int level) {
        native_glFramebufferTexture2D(target, attachment, textureTarget, texture, level);
    }

    @NativeImport("fdx_jn_glFramebufferTexture2D")
    private static native void native_glFramebufferTexture2D(
            int target, int attachment, int textureTarget, int texture, int level);

    @Override
    public int glCheckFramebufferStatus(int target) {
        return native_glCheckFramebufferStatus(target);
    }

    @NativeImport("fdx_jn_glCheckFramebufferStatus")
    private static native int native_glCheckFramebufferStatus(int target);

    @Override
    public void glDeleteFramebuffers(int count, int[] values) {
        native_glDeleteFramebuffers(count, values);
    }

    @NativeImport("fdx_jn_glDeleteFramebuffers")
    private static native void native_glDeleteFramebuffers(int count, int[] values);

    @Override
    public void glGenRenderbuffers(int count, int[] values) {
        native_glGenRenderbuffers(count, values);
    }

    @NativeImport("fdx_jn_glGenRenderbuffers")
    private static native void native_glGenRenderbuffers(int count, int[] values);

    @Override
    public void glBindRenderbuffer(int target, int renderbuffer) {
        native_glBindRenderbuffer(target, renderbuffer);
    }

    @NativeImport("fdx_jn_glBindRenderbuffer")
    private static native void native_glBindRenderbuffer(int target, int renderbuffer);

    @Override
    public void glRenderbufferStorage(int target, int internalFormat, int width, int height) {
        native_glRenderbufferStorage(target, internalFormat, width, height);
    }

    @NativeImport("fdx_jn_glRenderbufferStorage")
    private static native void native_glRenderbufferStorage(
            int target, int internalFormat, int width, int height);

    @Override
    public void glFramebufferRenderbuffer(
            int target, int attachment, int renderbufferTarget, int renderbuffer) {
        native_glFramebufferRenderbuffer(target, attachment, renderbufferTarget, renderbuffer);
    }

    @NativeImport("fdx_jn_glFramebufferRenderbuffer")
    private static native void native_glFramebufferRenderbuffer(
            int target, int attachment, int renderbufferTarget, int renderbuffer);

    @Override
    public void glDeleteRenderbuffers(int count, int[] values) {
        native_glDeleteRenderbuffers(count, values);
    }

    @NativeImport("fdx_jn_glDeleteRenderbuffers")
    private static native void native_glDeleteRenderbuffers(int count, int[] values);

    @Override
    public void glActiveTexture(int texture) {
        native_glActiveTexture(texture);
    }

    @NativeImport("fdx_jn_glActiveTexture")
    private static native void native_glActiveTexture(int texture);

    @Override
    public int glGetUniformLocation(int program, String name) {
        return native_glGetUniformLocation(program, name);
    }

    @NativeImport("fdx_jn_glGetUniformLocation")
    private static native int native_glGetUniformLocation(int program, String name);

    @Override
    public void glUniform1i(int location, int value) {
        native_glUniform1i(location, value);
    }

    @NativeImport("fdx_jn_glUniform1i")
    private static native void native_glUniform1i(int location, int value);

    @Override
    public int glGetUniformBlockIndex(int program, String uniformBlockName) {
        return native_glGetUniformBlockIndex(program, uniformBlockName);
    }

    @NativeImport("fdx_jn_glGetUniformBlockIndex")
    private static native int native_glGetUniformBlockIndex(int program, String uniformBlockName);

    @Override
    public void glUniformBlockBinding(
            int program, int uniformBlockIndex, int uniformBlockBinding) {
        native_glUniformBlockBinding(program, uniformBlockIndex, uniformBlockBinding);
    }

    @NativeImport("fdx_jn_glUniformBlockBinding")
    private static native void native_glUniformBlockBinding(
            int program, int uniformBlockIndex, int uniformBlockBinding);

    @Override
    public void glUniform1f(int location, float value) {
        native_glUniform1f(location, value);
    }

    @NativeImport("fdx_jn_glUniform1f")
    private static native void native_glUniform1f(int location, float value);

    @Override
    public void glUniform3f(int location, float x, float y, float z) {
        native_glUniform3f(location, x, y, z);
    }

    @NativeImport("fdx_jn_glUniform3f")
    private static native void native_glUniform3f(int location, float x, float y, float z);

    @Override
    public void glUniform4f(int location, float x, float y, float z, float w) {
        native_glUniform4f(location, x, y, z, w);
    }

    @NativeImport("fdx_jn_glUniform4f")
    private static native void native_glUniform4f(int location, float x, float y, float z, float w);

    @Override
    public void glUniformMatrix4fv(
            int location, int count, boolean transpose, float[] values) {
        native_glUniformMatrix4fv(location, count, transpose, values);
    }

    @NativeImport("fdx_jn_glUniformMatrix4fv")
    private static native void native_glUniformMatrix4fv(
            int location, int count, boolean transpose, float[] values);

    @Override
    public void glEnable(int value) {
        native_glEnable(value);
    }

    @NativeImport("fdx_jn_glEnable")
    private static native void native_glEnable(int value);

    @Override
    public void glDisable(int value) {
        native_glDisable(value);
    }

    @NativeImport("fdx_jn_glDisable")
    private static native void native_glDisable(int value);

    @Override
    public void glDepthMask(boolean enabled) {
        native_glDepthMask(enabled);
    }

    @NativeImport("fdx_jn_glDepthMask")
    private static native void native_glDepthMask(boolean enabled);

    @Override
    public void glDepthFunc(int func) {
        native_glDepthFunc(func);
    }

    @NativeImport("fdx_jn_glDepthFunc")
    private static native void native_glDepthFunc(int func);

    @Override
    public void glBlendFuncSeparate(
            int sourceRgb, int destinationRgb, int sourceAlpha, int destinationAlpha) {
        native_glBlendFuncSeparate(sourceRgb, destinationRgb, sourceAlpha, destinationAlpha);
    }

    @NativeImport("fdx_jn_glBlendFuncSeparate")
    private static native void native_glBlendFuncSeparate(
            int sourceRgb, int destinationRgb, int sourceAlpha, int destinationAlpha);

    @Override
    public void glEnableVertexAttribArray(int index) {
        native_glEnableVertexAttribArray(index);
    }

    @NativeImport("fdx_jn_glEnableVertexAttribArray")
    private static native void native_glEnableVertexAttribArray(int index);

    @Override
    public void glDisableVertexAttribArray(int index) {
        native_glDisableVertexAttribArray(index);
    }

    @NativeImport("fdx_jn_glDisableVertexAttribArray")
    private static native void native_glDisableVertexAttribArray(int index);

    @Override
    public void glVertexAttribPointer(
            int index, int size, int type, boolean normalized, int stride, long offset) {
        native_glVertexAttribPointer(index, size, type, normalized, stride, offset);
    }

    @NativeImport("fdx_jn_glVertexAttribPointer")
    private static native void native_glVertexAttribPointer(
            int index, int size, int type, boolean normalized, int stride, long offset);

    @Override
    public void glVertexAttribDivisor(int index, int divisor) {
        native_glVertexAttribDivisor(index, divisor);
    }

    @NativeImport("fdx_jn_glVertexAttribDivisor")
    private static native void native_glVertexAttribDivisor(int index, int divisor);

    @Override
    public void glViewport(int x, int y, int width, int height) {
        native_glViewport(x, y, width, height);
    }

    @NativeImport("fdx_jn_glViewport")
    private static native void native_glViewport(int x, int y, int width, int height);

    @Override
    public void glScissor(int x, int y, int width, int height) {
        native_glScissor(x, y, width, height);
    }

    @NativeImport("fdx_jn_glScissor")
    private static native void native_glScissor(int x, int y, int width, int height);

    @Override
    public void glClearColor(float red, float green, float blue, float alpha) {
        native_glClearColor(red, green, blue, alpha);
    }

    @NativeImport("fdx_jn_glClearColor")
    private static native void native_glClearColor(float red, float green, float blue, float alpha);

    @Override
    public void glClearDepth(double depth) {
        native_glClearDepth(depth);
    }

    @NativeImport("fdx_jn_glClearDepth")
    private static native void native_glClearDepth(double depth);

    @Override
    public void glClear(int mask) {
        native_glClear(mask);
    }

    @NativeImport("fdx_jn_glClear")
    private static native void native_glClear(int mask);

    @Override
    public void glPixelStorei(int name, int value) {
        native_glPixelStorei(name, value);
    }

    @NativeImport("fdx_jn_glPixelStorei")
    private static native void native_glPixelStorei(int name, int value);

    @Override
    public void glReadBuffer(int source) {
        native_glReadBuffer(source);
    }

    @NativeImport("fdx_jn_glReadBuffer")
    private static native void native_glReadBuffer(int source);

    @Override
    public void glReadPixels(
            int x, int y, int width, int height, int format, int type, ByteBuffer pixels) {
        native_glReadPixels(x, y, width, height, format, type, pixels);
    }

    @NativeImport("fdx_jn_glReadPixels")
    private static native void native_glReadPixels(
            int x, int y, int width, int height, int format, int type, ByteBuffer pixels);

    @Override
    public void glDrawArrays(int mode, int first, int count) {
        native_glDrawArrays(mode, first, count);
    }

    @NativeImport("fdx_jn_glDrawArrays")
    private static native void native_glDrawArrays(int mode, int first, int count);

    @Override
    public void glDrawArraysInstanced(int mode, int first, int count, int instanceCount) {
        native_glDrawArraysInstanced(mode, first, count, instanceCount);
    }

    @NativeImport("fdx_jn_glDrawArraysInstanced")
    private static native void native_glDrawArraysInstanced(
            int mode, int first, int count, int instanceCount);

    @Override
    public void glDrawElements(int mode, int count, int type, long indices) {
        native_glDrawElements(mode, count, type, indices);
    }

    @NativeImport("fdx_jn_glDrawElements")
    private static native void native_glDrawElements(int mode, int count, int type, long indices);

    @Override
    public void glDrawElementsBaseVertex(
            int mode, int count, int type, long indices, int baseVertex) {
        native_glDrawElementsBaseVertex(mode, count, type, indices, baseVertex);
    }

    @NativeImport("fdx_jn_glDrawElementsBaseVertex")
    private static native void native_glDrawElementsBaseVertex(
            int mode, int count, int type, long indices, int baseVertex);

    @Override
    public void glDrawElementsInstanced(
            int mode, int count, int type, long indices, int instanceCount) {
        native_glDrawElementsInstanced(mode, count, type, indices, instanceCount);
    }

    @NativeImport("fdx_jn_glDrawElementsInstanced")
    private static native void native_glDrawElementsInstanced(
            int mode, int count, int type, long indices, int instanceCount);

    @Override
    public void glDrawElementsInstancedBaseVertex(
            int mode, int count, int type, long indices, int instanceCount, int baseVertex) {
        native_glDrawElementsInstancedBaseVertex(mode, count, type, indices, instanceCount, baseVertex);
    }

    @NativeImport("fdx_jn_glDrawElementsInstancedBaseVertex")
    private static native void native_glDrawElementsInstancedBaseVertex(
            int mode, int count, int type, long indices, int instanceCount, int baseVertex);

}
