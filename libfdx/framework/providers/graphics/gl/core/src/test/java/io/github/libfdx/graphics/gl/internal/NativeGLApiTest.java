package io.github.libfdx.graphics.gl.internal;

import io.github.libfdx.core.FdxException;
import io.github.libfdx.graphics.pipeline.state.PrimitiveTopology;
import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class NativeGLApiTest {
    @Test
    void translatesTextureAndIndexedDrawArgumentsAndPreservesBufferRanges() {
        List<List<Object>> calls = new ArrayList<>();
        TestApi gl = new TestApi((proxy, method, args) -> {
            List<Object> call = new ArrayList<>();
            call.add(method.getName());
            call.addAll(List.of(args));
            calls.add(call);
            return null;
        });
        ByteBuffer data = ByteBuffer.allocateDirect(32).position(7).limit(20);
        gl.activeTexture(3);
        gl.bufferSubData(16, data);
        gl.readBuffer(22, 4, data);
        gl.drawElementsInstancedBaseVertex(PrimitiveTopology.TRIANGLE_STRIP, 12, 8, 5, -2);

        assertEquals(List.of(
                List.of("glActiveTexture", 0x84C3),
                List.of("glBufferSubData", 0x8892, 16, 13, data),
                List.of("readBuffer", 22, 4, data, 13),
                List.of("glDrawElementsInstancedBaseVertex", 5, 12, 0x1403, 8L, 5, -2)), calls);
        assertSame(data, calls.get(1).get(4));
        assertSame(data, calls.get(2).get(3));
        assertEquals(7, data.position());
        assertEquals(20, data.limit());
    }

    @Test
    void readbackKeepsTheCurrentReadBuffer() {
        List<String> calls = new ArrayList<>();
        TestApi gl = new TestApi((proxy, method, args) -> {
            calls.add(method.getName());
            return null;
        });
        gl.bindFramebuffer(7);
        ByteBuffer pixels = gl.readPixelsRgba8(3, 2);
        assertEquals(24, pixels.remaining());
        assertEquals(List.of("glBindFramebuffer", "glPixelStorei", "glReadPixels"), calls);
    }

    @Test
    void shaderLogUsesOnlyWrittenBytesAndStripsTrailingNuls() {
        TestApi gl = new TestApi((proxy, method, args) -> {
            assertEquals(42, args[0]);
            switch (method.getName()) {
                case "glGetShaderiv" -> {
                    assertEquals(0x8B84, args[1]);
                    ((int[]) args[2])[0] = 5;
                }
                case "glGetShaderInfoLog" -> {
                    assertEquals(5, args[1]);
                    ((int[]) args[2])[0] = 4;
                    byte[] bytes = (byte[]) args[3];
                    bytes[0] = 'O';
                    bytes[1] = 'K';
                    bytes[4] = '!';
                }
                default -> fail(method.getName());
            }
            return null;
        });
        assertEquals("OK", gl.shaderInfoLog(42));
    }

    @Test
    void fullQueueAndClosedPreparationRejectNewTasks() {
        TestApi gl = new TestApi((proxy, method, args) -> fail(method.getName()));
        Runnable task = () -> fail("Only the worker should execute this");
        gl.executeShaderPreparation(task);
        assertSame(task, gl.pending);
        assertThrows(FdxException.class, () -> gl.executeShaderPreparation(task));
        gl.closeShaderPreparation();
        assertTrue(gl.closed);
        assertThrows(FdxException.class, () -> gl.executeShaderPreparation(task));
        assertEquals(2, gl.submissions);
    }

    private static final class TestApi extends NativeGLApi {
        private Runnable pending;
        private int submissions;
        private boolean closed;

        TestApi(InvocationHandler handler) {
            super(binding(NativeGLBindings.class, handler), binding(NativeGLFeatures.class, handler));
        }

        private static <T> T binding(Class<T> type, InvocationHandler handler) {
            return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, handler));
        }

        @Override
        protected boolean submitPreparation(Runnable task) {
            submissions++;
            if (pending != null) return false;
            pending = task;
            return true;
        }

        @Override
        protected void disposePreparationWorkers() {
            closed = true;
        }

    }

}
