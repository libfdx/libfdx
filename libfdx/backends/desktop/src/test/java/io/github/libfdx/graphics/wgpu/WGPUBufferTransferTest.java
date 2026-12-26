package io.github.libfdx.graphics.wgpu;

import com.github.xpenatan.webgpu.JWebGPU;
import com.github.xpenatan.webgpu.WGPUBufferUsage;
import io.github.libfdx.Fdx;
import io.github.libfdx.application.ApplicationAdapter;
import io.github.libfdx.backend.desktop.DesktopApplicationBackend;
import io.github.libfdx.backend.desktop.DesktopApplicationConfig;
import io.github.libfdx.graphics.buffer.Buffer;
import io.github.libfdx.graphics.buffer.BufferDescriptor;
import io.github.libfdx.graphics.buffer.BufferUsage;
import java.nio.ByteBuffer;
import java.util.stream.Stream;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import static org.junit.jupiter.api.Assertions.*;

@EnabledOnOs(OS.WINDOWS)
@Timeout(25)
final class WGPUBufferTransferTest extends ApplicationAdapter {
    private static final byte[] EXPECTED = {
            1, 2, 3, 4, -5, -6, -7, -8,
            9, 10, 11, 12, 13, 14, 15, 16,
            17, 18, 19, 20, 21, 0, 0, 0,
            31, 32, 33, 34, 1, 2, 3, 4, -5, -6, -7, -8, 43, 44, 45, 46
    };
    private boolean verified;

    private static Stream<WGPUBackend> backends() {
        return "DAWN".equals(System.getProperty("libfdx.test.wgpuLoader"))
                ? Stream.of(WGPUBackend.D3D12) : Stream.of(WGPUBackend.D3D12, WGPUBackend.VULKAN);
    }

    @ParameterizedTest
    @MethodSource("backends")
    void uploadsPreserveSourceRangesAndMappedBytes(WGPUBackend backend) {
        WGPUProvider provider = new WGPUProvider().backend(backend);
        if ("DAWN".equals(System.getProperty("libfdx.test.wgpuLoader"))) provider.loaderBackend(WGPULoaderBackend.DAWN);
        provider.configuration().offscreenReadback(true).vSync(false);
        new DesktopApplicationBackend().start(new DesktopApplicationConfig().title("WGPU buffer transfers")
                .size(128, 128).visible(false).vSync(false).graphics(provider), this);
        assertTrue(verified);
    }

    @Override
    public void create(Fdx fdx) {
        WGPUContext context = fdx.graphics().main().as();
        Buffer readback = context.device().createBuffer(new BufferDescriptor().label("transfer readback")
                .usage(BufferUsage.READBACK).size(EXPECTED.length));
        try {
            ByteBuffer direct = ByteBuffer.allocateDirect(20).put(new byte[]{
                    91, 92, 93, 94, 95, 96, 97, 98, 1, 2, 3, 4, -5, -6, -7, -8, 99, 100, 101, 102
            }).flip().position(4).slice().position(4).limit(12).asReadOnlyBuffer();
            ByteBuffer heap = ByteBuffer.wrap(new byte[]{90, 9, 10, 11, 12, 13, 14, 15, 16, 91}, 1, 8);
            ByteBuffer padded = ByteBuffer.wrap(new byte[]{90, 17, 18, 19, 20, 21, 91, 92, 93}, 1, 5);
            assertTrue(context.beginFrame());
            try {
                upload(context, readback, 0, direct);
                upload(context, readback, 8, heap);
                upload(context, readback, 16, padded);
                initializeRange(context, readback.as(), direct);
            } finally {
                context.endFrame();
            }
            assertMapped(context.device().readBuffer(readback, 0, EXPECTED.length), 0, EXPECTED.length);
            assertMapped(context.device().readBuffer(readback, 8, 16), 8, 16);
            verified = true;
        } finally {
            readback.dispose();
        }
        fdx.app().requestExit();
    }

    private static void upload(WGPUContext context, Buffer readback, int offset, ByteBuffer source) {
        Buffer buffer = context.device().createBuffer(new BufferDescriptor().label("upload")
                .usage(BufferUsage.STORAGE).size(8));
        try {
            int position = source.position();
            int limit = source.limit();
            context.device().writeBuffer(buffer, source);
            assertEquals(position, source.position());
            assertEquals(limit, source.limit());
            context.currentFrame().commandEncoder().copyBufferToBuffer(buffer, 0, readback, offset, 8);
        } finally {
            buffer.dispose();
        }
    }

    private static void initializeRange(WGPUContext context, WGPUBufferHandle readback, ByteBuffer source) {
        // Ordinary vertex buffers lack CopySrc. Add it only to this fixture to inspect the initialized bytes.
        var api = new JWebGPU();
        var nativeBuffer = api.createWGPUBuffer();
        var allocation = new WGPUBufferAllocation(context.resourceDomain(), nativeBuffer);
        var vertex = new WGPUBufferHandle(context.resourceDomain(), allocation, "range", 16, BufferUsage.VERTEX);
        try {
            var descriptor = context.scratch.bufferDescriptor;
            descriptor.setLabel("range");
            descriptor.setSize(vertex.size());
            descriptor.setUsage(WGPUBufferUsage.CUSTOM.setValue(WGPUBufferUsage.Vertex.getValue()
                    | WGPUBufferUsage.CopyDst.getValue() | WGPUBufferUsage.CopySrc.getValue()));
            descriptor.setMappedAtCreation(false);
            context.nativeDevice().createBuffer(descriptor, nativeBuffer);
            assertTrue(context.device().supportsBufferRangeInitialization());
            context.device().initializeBufferRange(vertex, 0, ByteBuffer.wrap(new byte[]{31, 32, 33, 34}));
            context.device().initializeBufferRange(vertex, 12, ByteBuffer.wrap(new byte[]{43, 44, 45, 46}));
            context.device().initializeBufferRange(vertex, 4, source);
            assertEquals(4, source.position());
            assertEquals(12, source.limit());
            context.markRecordedResource(allocation);
            context.markRecordedResource(readback.allocation());
            context.frameEncoder().copyBufferToBuffer(nativeBuffer, 0, readback.nativeBuffer(), 24, vertex.size());
        } finally {
            vertex.dispose();
        }
    }

    private static void assertMapped(ByteBuffer result, int offset, int size) {
        assertTrue(result.isDirect());
        assertEquals(0, result.position());
        assertEquals(size, result.limit());
        for (int i = 0; i < size; i++) assertEquals(EXPECTED[offset + i], result.get(i), "byte " + (offset + i));
    }

}
