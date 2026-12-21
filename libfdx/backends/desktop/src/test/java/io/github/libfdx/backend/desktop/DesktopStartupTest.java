package io.github.libfdx.backend.desktop;

import io.github.libfdx.Fdx;
import io.github.libfdx.application.ApplicationAdapter;
import io.github.libfdx.application.ApplicationLifecycle;
import io.github.libfdx.core.ProviderId;
import io.github.libfdx.graphics.GraphicsCapabilities;
import io.github.libfdx.graphics.GraphicsDevice;
import io.github.libfdx.graphics.GraphicsEnvironment;
import io.github.libfdx.graphics.attachment.GraphicsAttachment;
import io.github.libfdx.graphics.attachment.GraphicsAttachmentProvider;
import io.github.libfdx.graphics.attachment.GraphicsAttachmentRequirements;
import io.github.libfdx.math.ClipDepthRange;
import io.github.libfdx.math.internal.MathAcceleration;
import io.github.libfdx.math.internal.MathAccelerator;
import io.github.libfdx.runtime.core.RuntimeCore;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWErrorCallback;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Exercises the Windows GLFW lifecycle with a hidden window and no graphics driver requirement. */
@EnabledOnOs(OS.WINDOWS)
@Timeout(15)
final class DesktopStartupTest {
    @Test
    void failedProviderRestoresProcessStateAndAllowsRestartOnTheSameBackend() {
        DesktopApplicationBackend backend = new DesktopApplicationBackend();
        var initialRuntime = RuntimeCore.provider();
        var failure = new IllegalStateException("provider");
        List<String> events = new ArrayList<>();
        ApplicationAdapter listener = new ApplicationAdapter() {
            @Override
            public void create(Fdx fdx) {
                events.add("create");
                fdx.app().requestExit();
            }

            @Override
            public void pause() {
                events.add("pause");
            }

            @Override
            public void dispose() {
                events.add("dispose");
            }

        };
        GLFWErrorCallback sentinel = GLFWErrorCallback.createPrint(System.err);
        GLFWErrorCallback previous = GLFW.glfwSetErrorCallback(sentinel);
        var previousAccelerator = MathAcceleration.current();
        var previousDepth = ClipDepthRange.deviceDefault();
        try {
            MathAccelerator accelerator = (MathAccelerator) Proxy.newProxyInstance(
                    getClass().getClassLoader(), new Class<?>[] {MathAccelerator.class},
                    (proxy, method, args) -> method.getName().equals("available"));
            MathAcceleration.register(accelerator);
            ClipDepthRange.setDefault(ClipDepthRange.ZERO_TO_ONE_REVERSED);
            DesktopApplicationConfig failing = config(() -> { throw failure; });
            assertSame(failure, assertThrows(IllegalStateException.class, () -> backend.start(failing, listener)));
            assertTrue(events.isEmpty());
            assertTrue(backend.isDisposed());
            assertSame(ApplicationLifecycle.DISPOSED, backend.lifecycle());
            assertSame(initialRuntime, RuntimeCore.provider());
            assertSame(accelerator, MathAcceleration.current());
            assertSame(ClipDepthRange.ZERO_TO_ONE_REVERSED, ClipDepthRange.deviceDefault());
            assertSame(sentinel, GLFW.glfwSetErrorCallback(sentinel));

            backend.start(config(() -> attachment(() -> events.add("graphics"))), listener);
            assertEquals(List.of("create", "pause", "dispose", "graphics"), events);
            assertTrue(backend.isDisposed());
            assertSame(initialRuntime, RuntimeCore.provider());
            assertSame(accelerator, MathAcceleration.current());
            assertSame(ClipDepthRange.ZERO_TO_ONE_REVERSED, ClipDepthRange.deviceDefault());
            assertSame(sentinel, GLFW.glfwSetErrorCallback(sentinel));
        } finally {
            ClipDepthRange.setDefault(previousDepth);
            MathAcceleration.register(previousAccelerator);
            GLFW.glfwSetErrorCallback(previous);
            sentinel.free();
        }
    }

    @Test
    void borderlessStartupUsesWholeMonitorAndPreservesWindowPreferences() {
        var config = config(() -> attachment(() -> {})).size(512, 384);
        assertFalse(config.borderlessFullscreen());
        assertSame(config, config.borderlessFullscreen(true));
        config.maximized(true);
        var backend = new DesktopApplicationBackend();
        backend.start(config, new ApplicationAdapter() {
            @Override
            public void create(Fdx fdx) {
                var display = fdx.displays().main();
                assertEquals(display.monitorWidth(), display.width());
                assertEquals(display.monitorHeight(), display.height());
                assertEquals(display.monitorX(), display.x());
                assertEquals(display.monitorY(), display.y());
                assertEquals(display.width(), display.framebufferWidth());
                assertEquals(display.height(), display.framebufferHeight());
                fdx.app().requestExit();
            }

        });
        assertTrue(config.displayConfig().maximized());
        assertFalse(config.displayConfig().visible());
        assertEquals(512, config.displayConfig().width());
        assertEquals(384, config.displayConfig().height());
        backend.start(config.borderlessFullscreen(false).maximized(false), new ApplicationAdapter() {
            @Override
            public void create(Fdx fdx) {
                var display = fdx.displays().main();
                assertEquals(512, display.width());
                assertEquals(384, display.height());
                fdx.app().requestExit();
            }

        });
    }

    @Test
    void listenerAndGraphicsCleanupFailuresDoNotMaskTheStartupFailure() {
        DesktopApplicationBackend backend = new DesktopApplicationBackend();
        var initialRuntime = RuntimeCore.provider();
        var resize = new IllegalStateException("resize");
        var pause = new IllegalStateException("pause");
        var dispose = new IllegalStateException("dispose");
        var graphics = new IllegalStateException("graphics");
        DesktopApplicationConfig config = config(() -> attachment(() -> { throw graphics; }));
        ApplicationAdapter listener = new ApplicationAdapter() {
            @Override
            public void resize(int width, int height) {
                throw resize;
            }

            @Override
            public void pause() {
                throw pause;
            }

            @Override
            public void dispose() {
                throw dispose;
            }

        };
        assertSame(resize, assertThrows(IllegalStateException.class, () -> backend.start(config, listener)));
        assertArrayEquals(new Throwable[] {pause, dispose, graphics}, resize.getSuppressed());
        assertTrue(backend.isDisposed());
        assertSame(initialRuntime, RuntimeCore.provider());
    }

    private static DesktopApplicationConfig config(Supplier<GraphicsAttachment> create) {
        return new DesktopApplicationConfig().size(64, 64).visible(false).graphics(new GraphicsAttachmentProvider() {
            @Override
            public ProviderId providerId() {
                return ProviderId.of("startup-test");
            }

            @Override
            public GraphicsAttachmentRequirements requirements() {
                return GraphicsAttachmentRequirements.noApi();
            }

            @Override
            public GraphicsAttachment create(GraphicsEnvironment environment) {
                return create.get();
            }

        });
    }

    private static GraphicsAttachment attachment(Runnable dispose) {
        ClassLoader loader = DesktopStartupTest.class.getClassLoader();
        GraphicsDevice device = (GraphicsDevice) Proxy.newProxyInstance(loader, new Class<?>[] {GraphicsDevice.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("capabilities")) return GraphicsCapabilities.conservativeRender();
                    throw new AssertionError(method);
                });
        return (GraphicsAttachment) Proxy.newProxyInstance(loader, new Class<?>[] {GraphicsAttachment.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("device")) return device;
                    if (method.getName().equals("dispose")) {
                        dispose.run();
                        return null;
                    }
                    throw new AssertionError(method);
                });
    }

}
