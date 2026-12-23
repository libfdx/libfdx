package io.github.libfdx.graphics.wgpu;

import static io.github.libfdx.graphics.wgpu.WGPUScratch.API;

import com.github.xpenatan.webgpu.WGPUAndroidWindow;
import com.github.xpenatan.webgpu.WGPUInstance;
import com.github.xpenatan.webgpu.WGPUSurface;
import io.github.libfdx.core.FdxException;
import io.github.libfdx.graphics.attachment.NativeWindow;
import io.github.libfdx.graphics.attachment.NativeWindowPlatform;

/**
 * Represents a WGPU native surface.
 *
 * @author xpenatan
 */
final class WGPUNativeSurface {
    private WGPUNativeSurface() {
    }

    static SurfaceHandle create(WGPUInstance instance, NativeWindow nativeWindow) {
        WGPUSurface surface = API.createWGPUSurface();
        WGPUAndroidWindow owner = null;
        try {
            boolean created = switch (nativeWindow.platform()) {
                case WINDOWS -> instance.createWindowsSurface(nativeWindow.windowHandle(), surface);
                case X11, WAYLAND -> instance.createLinuxSurface(
                        nativeWindow.platform() == NativeWindowPlatform.WAYLAND,
                        nativeWindow.windowHandle(), nativeWindow.displayHandle(), surface);
                case MACOS -> instance.createMacSurface(nativeWindow.windowHandle(), surface);
                case ANDROID -> {
                    owner = API.createWGPUAndroidWindow();
                    owner.initLogcat();
                    setAndroidSurface(owner, nativeWindow.objectHandle());
                    yield instance.createAndroidSurface(owner, surface);
                }
                case WEB -> instance.createWebSurface(webCanvasSelector(nativeWindow), surface);
                default -> throw new FdxException("Unsupported native window platform for WGPU surface: " + nativeWindow.platform());
            };
            if (!created) throw new FdxException("Could not create a valid WGPU surface");
            return new SurfaceHandle(surface, owner);
        } catch (RuntimeException | Error error) {
            surface.dispose();
            if (owner != null) owner.dispose();
            throw error;
        }
    }

    private static void setAndroidSurface(WGPUAndroidWindow window, Object surface) {
        // Keep the Android SDK and JNI bridge out of the portable provider.
        try {
            Class.forName("com.github.xpenatan.webgpu.JWebGPUAndroid")
                    .getMethod("setSurface", WGPUAndroidWindow.class, Class.forName("android.view.Surface"))
                    .invoke(null, window, surface);
        } catch (ReflectiveOperationException error) {
            throw new FdxException("Could not attach WGPU Android surface", error);
        }
    }

    private static String webCanvasSelector(NativeWindow nativeWindow) {
        String selector = nativeWindow.webSelector();
        if (selector == null || selector.length() == 0) {
            selector = webCanvasId(nativeWindow.objectHandle());
        }
        if (selector == null || selector.length() == 0) {
            throw new FdxException("WGPU web surface requires a canvas selector");
        }
        return selector.charAt(0) == '#' ? selector : "#" + selector;
    }

    private static String webCanvasId(Object objectHandle) {
        if (objectHandle instanceof String) {
            return (String) objectHandle;
        }
        if (objectHandle == null) {
            return null;
        }
        try {
            Object id = objectHandle.getClass().getMethod("getId").invoke(objectHandle);
            return id instanceof String ? (String) id : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /**
     * Represents a surface handle.
     *
     * @author xpenatan
     */
    static final class SurfaceHandle {
        private final WGPUSurface surface;
        private final WGPUAndroidWindow owner;

        SurfaceHandle(WGPUSurface surface, WGPUAndroidWindow owner) {
            this.surface = surface;
            this.owner = owner;
        }

        WGPUSurface surface() {
            return surface;
        }

        WGPUAndroidWindow owner() {
            return owner;
        }
    }
}
