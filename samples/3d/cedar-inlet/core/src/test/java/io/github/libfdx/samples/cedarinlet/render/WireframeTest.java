package io.github.libfdx.samples.cedarinlet.render;

import io.github.libfdx.graphics.Buffer;
import io.github.libfdx.graphics.GraphicsDevice;
import io.github.libfdx.graphics.RenderPass;
import io.github.libfdx.graphics.RenderPipeline;
import io.github.libfdx.graphics.Texture;
import io.github.libfdx.graphics.shader.reflection.ShaderParameter;
import io.github.libfdx.graphics.shader.reflection.ShaderParameterLayout;
import io.github.libfdx.graphics.shader.reflection.ShaderScalarType;
import io.github.libfdx.graphics.shader.reflection.ShaderValueType;
import io.github.libfdx.graphics.shader.runtime.ShaderParameterBlock;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WireframeTest {
    @Test
    void preservesUnsignedIndicesAndBoundariesOfIndependentlyCulledTriangles() {
        var source = triangles();
        var edges = ByteBuffer.allocateDirect(96).order(ByteOrder.nativeOrder());
        Wireframe.expand(source, edges);
        assertEquals(0, source.position());
        assertEquals(24, edges.remaining());
        short[] values = new short[12];
        edges.asShortBuffer().get(values);
        assertArrayEquals(new short[] {3, 2, 2, 1, 1, 3, 1, 2, 2, -1, -1, 1}, values);
    }

    @Test
    void replaysVisibleRangesAndCountsInstancesOnceAcrossToggles() {
        var wire = new Wireframe();
        var allocated = new ArrayList<Buffer>();
        var released = new ArrayList<Buffer>();
        var device = proxy(GraphicsDevice.class, (p, method, args) -> {
            if (method.getName().equals("writeBuffer")) return null;
            assertEquals("createBuffer", method.getName());
            var buffer = proxy(Buffer.class, (b, call, params) -> {
                if (call.getName().equals("dispose")) released.add((Buffer) b);
                return null;
            });
            allocated.add(buffer);
            return buffer;
        });
        var full = token(Buffer.class);
        var reduced = token(Buffer.class);
        wire.register(full, triangles(), 0);
        wire.register(reduced, triangles(), 2);
        assertTrue(allocated.isEmpty());
        wire.prepare(device);
        wire.prepare(device);
        assertEquals(2, allocated.size());

        var layout = ShaderParameterLayout.of(16, 16, ShaderParameter.of("options",
                ShaderValueType.vector(ShaderScalarType.F32, 4), 0, 16, 16));
        var params = ShaderParameterBlock.allocate(layout);
        var lake = token(RenderPipeline.class);
        var fringe = token(RenderPipeline.class);
        var survey = token(Texture.class);
        var surveys = new ArrayList<Texture>();
        wire.configure(token(RenderPipeline.class), token(RenderPipeline.class), token(RenderPipeline.class),
                token(RenderPipeline.class), lake, fringe, params, layout.requireHandle("options"), null, null, survey);
        var ranges = new ArrayList<List<Integer>>();
        var direct = new ArrayList<List<Integer>>();
        var bindings = new ArrayList<Buffer>();
        var pass = proxy(RenderPass.class, (p, method, args) -> {
            if (method.getName().equals("setTextureBinding") && (int) args[1] == 20) surveys.add((Texture) args[2]);
            if (method.getName().equals("setIndexBuffer")) bindings.add((Buffer) args[0]);
            if (method.getName().equals("draw")) {
                var uniform = params.readOnlyData().order(ByteOrder.nativeOrder());
                direct.add(List.of((int) args[0], (int) args[2], (int) uniform.getFloat(0), (int) uniform.getFloat(4)));
            }
            if (method.getName().equals("drawIndexed")) {
                var uniform = params.readOnlyData().order(ByteOrder.nativeOrder());
                ranges.add(List.of((int) args[0], (int) args[1], (int) args[2], (int) uniform.getFloat(4)));
            }
            return null;
        });
        wire.begin(pass);
        wire.terrainRange(10, 6);
        wire.terrainRange(4, 4);
        wire.setPipeline(token(RenderPipeline.class));
        wire.setVertexBuffer(token(Buffer.class));
        wire.setVertexBuffer(1, token(Buffer.class));
        wire.directTriangles(12, 9, 1);
        wire.setIndexBuffer(full);
        wire.drawIndexed(6, 5, 0, 0, 0);
        wire.setIndexBuffer(reduced);
        wire.drawIndexed(3, 3, 3, 0, 0);
        wire.setPipeline(fringe);
        wire.drawIndexed(3, 3, 3, 0, 0);
        wire.setPipeline(lake);
        wire.setIndexBuffer(full);
        wire.drawIndexed(3, 1, 0, 0, 0);
        wire.end();
        assertEquals(2, surveys.size());
        for (Texture bound : surveys) assertSame(survey, bound);
        assertEquals(10, wire.primaryTriangles());
        assertEquals(7, wire.reducedTriangles());
        assertEquals(List.of(List.of(12, 9, 4, 1)), direct);
        assertEquals(1, wire.waterTriangles());
        assertEquals(14, wire.originalTerrain());
        assertEquals(10, wire.submittedTerrain());
        assertEquals(List.of(List.of(6, 5, 0, 0), List.of(3, 3, 3, 0), List.of(3, 1, 0, 0),
                List.of(12, 5, 0, 0), List.of(6, 3, 6, 2), List.of(6, 1, 0, 0)), ranges);
        assertSame(reduced, bindings.get(1));
        assertSame(allocated.get(1), bindings.get(4));
        wire.begin(pass);
        wire.end();
        assertEquals(0, wire.primaryTriangles() + wire.reducedTriangles() + wire.waterTriangles());
        assertEquals(0, wire.originalTerrain() + wire.submittedTerrain());
        wire.releaseEdges();
        assertEquals(2, released.size());
        wire.prepare(device);
        wire.dispose();
        assertEquals(4, released.size());
        assertTrue(wire.isDisposed());
    }

    private static ByteBuffer triangles() {
        return ByteBuffer.allocateDirect(12).order(ByteOrder.nativeOrder())
                .putShort((short) 3).putShort((short) 2).putShort((short) 1)
                .putShort((short) 1).putShort((short) 2).putShort((short) 65535).flip();
    }

    private static <T> T token(Class<T> type) {
        return proxy(type, (p, method, args) -> null);
    }

    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }

}
