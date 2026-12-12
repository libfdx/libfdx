package io.github.libfdx.graphics.gl.internal;

import java.nio.ByteBuffer;

/** Desktop GL entry points with Java buffer and string types shared by both native compilers. */
public interface NativeGLBindings {
    boolean enableParallelShaderCompilation(int workers);

    int glCreateProgram();

    int glCreateShader(int type);

    void glShaderSource(int shader, String source);

    void glCompileShader(int shader);

    void glGetShaderiv(int shader, int name, int[] values);

    void glGetShaderInfoLog(
            int shader, int maxLength, int[] length, byte[] infoLog);

    void glDeleteShader(int shader);

    void glAttachShader(int program, int shader);

    void glLinkProgram(int program);

    void glGetProgramiv(int program, int name, int[] values);

    void glGetProgramInfoLog(
            int program, int maxLength, int[] length, byte[] infoLog);

    void glDeleteProgram(int program);

    void glUseProgram(int program);

    void glGenVertexArrays(int count, int[] values);

    void glBindVertexArray(int vertexArray);

    void glDeleteVertexArrays(int count, int[] values);

    void glGenBuffers(int count, int[] values);

    void glBindBuffer(int target, int buffer);

    void glBufferData(int target, int size, long data, int usage);

    void glBufferSubData(int target, int offset, int size, ByteBuffer data);

    void glBindBufferBase(int target, int index, int buffer);

    void glDeleteBuffers(int count, int[] values);

    void glGenTextures(int count, int[] values);

    void glBindTexture(int target, int texture);

    void glTexParameteri(int target, int name, int value);

    void glTexImage2D(
            int target,
            int level,
            int internalFormat,
            int width,
            int height,
            int border,
            int format,
            int type,
            long data);

    void glTexSubImage2D(
            int target,
            int level,
            int xOffset,
            int yOffset,
            int width,
            int height,
            int format,
            int type,
            ByteBuffer data);

    void glDeleteTextures(int count, int[] values);

    void glGenFramebuffers(int count, int[] values);

    void glBindFramebuffer(int target, int framebuffer);

    void glFramebufferTexture2D(
            int target, int attachment, int textureTarget, int texture, int level);

    int glCheckFramebufferStatus(int target);

    void glDeleteFramebuffers(int count, int[] values);

    void glGenRenderbuffers(int count, int[] values);

    void glBindRenderbuffer(int target, int renderbuffer);

    void glRenderbufferStorage(int target, int internalFormat, int width, int height);

    void glFramebufferRenderbuffer(
            int target, int attachment, int renderbufferTarget, int renderbuffer);

    void glDeleteRenderbuffers(int count, int[] values);

    void glActiveTexture(int texture);

    int glGetUniformLocation(int program, String name);

    void glUniform1i(int location, int value);

    int glGetUniformBlockIndex(int program, String uniformBlockName);

    void glUniformBlockBinding(
            int program, int uniformBlockIndex, int uniformBlockBinding);

    void glUniform1f(int location, float value);

    void glUniform3f(int location, float x, float y, float z);

    void glUniform4f(int location, float x, float y, float z, float w);

    void glUniformMatrix4fv(
            int location, int count, boolean transpose, float[] values);

    void glEnable(int value);

    void glDisable(int value);

    void glDepthMask(boolean enabled);

    void glDepthFunc(int func);

    void glBlendFuncSeparate(
            int sourceRgb, int destinationRgb, int sourceAlpha, int destinationAlpha);

    void glEnableVertexAttribArray(int index);

    void glDisableVertexAttribArray(int index);

    void glVertexAttribPointer(
            int index, int size, int type, boolean normalized, int stride, long offset);

    void glVertexAttribDivisor(int index, int divisor);

    void glViewport(int x, int y, int width, int height);

    void glScissor(int x, int y, int width, int height);

    void glClearColor(float red, float green, float blue, float alpha);

    void glClearDepth(double depth);

    void glClear(int mask);

    void glPixelStorei(int name, int value);

    void glReadBuffer(int source);

    void glReadPixels(
            int x, int y, int width, int height, int format, int type, ByteBuffer pixels);

    void glDrawArrays(int mode, int first, int count);

    void glDrawArraysInstanced(int mode, int first, int count, int instanceCount);

    void glDrawElements(int mode, int count, int type, long indices);

    void glDrawElementsBaseVertex(
            int mode, int count, int type, long indices, int baseVertex);

    void glDrawElementsInstanced(
            int mode, int count, int type, long indices, int instanceCount);

    void glDrawElementsInstancedBaseVertex(
            int mode, int count, int type, long indices, int instanceCount, int baseVertex);

}
