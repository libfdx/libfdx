package io.github.libfdx.backend.desktop.vulkan;

import io.github.libfdx.Fdx;
import io.github.libfdx.application.ApplicationAdapter;
import io.github.libfdx.backend.desktop.DesktopApplicationBackend;
import io.github.libfdx.backend.desktop.DesktopApplicationConfig;
import io.github.libfdx.backend.desktop.NativePreparationLifecycle;
import io.github.libfdx.core.FdxException;
import io.github.libfdx.graphics.attachment.GraphicsAttachment;
import io.github.libfdx.graphics.buffer.BufferDescriptor;
import io.github.libfdx.graphics.buffer.BufferUsage;
import io.github.libfdx.graphics.pass.LoadOp;
import io.github.libfdx.graphics.pass.RenderPassDescriptor;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@NativePreparationLifecycle
@Timeout(30)
final class DesktopVulkanBufferLifecycleTest {
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void recordedCopyKeepsTheOriginalBytesAfterAWrite(boolean dynamic) {
        var config = new DesktopApplicationConfig().title("Vulkan buffer lifetime")
                .size(64, 64).visible(false).vSync(false).graphics(new DesktopVulkanProvider());
        new DesktopApplicationBackend().start(config, new ApplicationAdapter() {
            @Override
            public void create(Fdx fdx) {
                try {
                    verifyCopies(fdx.graphics().main().as(), dynamic);
                } finally {
                    fdx.app().requestExit();
                }
            }

        });
    }

    private static void verifyCopies(GraphicsAttachment context, boolean dynamic) {
        var device = context.device();
        var source = device.createBuffer(BufferDescriptor.vertex("vertex", 8).dynamic(dynamic));
        var destination = device.createBuffer(new BufferDescriptor().size(8).usage(BufferUsage.READBACK));
        try {
            ByteBuffer input = ByteBuffer.allocateDirect(8).order(ByteOrder.nativeOrder());
            input.putInt(0).putInt(123).flip().position(4);
            device.initializeBufferRange(source, 4, input);
            assertEquals(4, input.position());
            assertTrue(context.beginFrame());
            var frame = context.currentFrame();
            var encoder = frame.commandEncoder();
            encoder.copyBufferToBuffer(source, 4, destination, 0, 4);
            assertThrows(FdxException.class, () -> device.initializeBufferRange(source, 4, input));

            input.clear().putInt(456).putInt(789).flip();
            device.writeBuffer(source, input);
            assertEquals(0, input.position());
            encoder.copyBufferToBuffer(source, 0, destination, 4, 4);
            var descriptor = new RenderPassDescriptor().colorAttachment(frame.colorAttachment())
                    .colorLoadOp(LoadOp.clear(0, 0, 0, 1));
            var pass = encoder.beginRenderPass(descriptor);
            try {
                assertThrows(FdxException.class, () -> encoder.beginRenderPass(descriptor));
                assertThrows(FdxException.class, () -> pass.draw(3, 1, 0, 0));
            } finally {
                pass.end();
            }
            context.endFrame();

            ByteBuffer result = device.readBuffer(destination, 0, 8);
            assertEquals(123, result.getInt());
            assertEquals(456, result.getInt());

            // Continue past both frame slots. Each recorded copy must see its own
            // bytes even when the next write reuses a previously completed mapping.
            if (dynamic) {
                for (int i = 0; i < 6; i++) {
                    assertTrue(context.beginFrame());
                    var next = context.currentFrame();
                    var commands = next.commandEncoder();
                    input.clear().putInt(0).putInt(100 + i).flip().position(4);
                    device.writeBuffer(source, input);
                    commands.copyBufferToBuffer(source, 0, destination, 0, 4);
                    input.putInt(4, 200 + i);
                    device.writeBuffer(source, input);
                    assertEquals(4, input.position());
                    commands.copyBufferToBuffer(source, 0, destination, 4, 4);
                    commands.beginRenderPass(new RenderPassDescriptor().colorAttachment(next.colorAttachment())
                            .colorLoadOp(LoadOp.clear(0, 0, 0, 1))).end();
                    context.endFrame();
                    var copied = device.readBuffer(destination, 0, 8);
                    assertEquals(100 + i, copied.getInt());
                    assertEquals(200 + i, copied.getInt());
                }
            }
        } finally {
            destination.dispose();
            source.dispose();
        }
    }

}
