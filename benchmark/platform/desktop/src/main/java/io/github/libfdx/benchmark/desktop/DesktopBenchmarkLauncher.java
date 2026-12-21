package io.github.libfdx.benchmark.desktop;

import io.github.libfdx.application.ApplicationListener;
import io.github.libfdx.backend.desktop.DesktopApplicationBackend;
import io.github.libfdx.backend.desktop.DesktopApplicationConfig;
import io.github.libfdx.backend.desktop.gl.DesktopOpenGLProvider;
import io.github.libfdx.backend.desktop.vulkan.DesktopVulkanProvider;
import io.github.libfdx.benchmark.graphics.SpriteBatchStressBenchmark;
import io.github.libfdx.core.FdxException;
import io.github.libfdx.graphics.attachment.GraphicsAttachmentProvider;
import io.github.libfdx.graphics.d3d12.D3D12Provider;
import io.github.libfdx.graphics.wgpu.WGPUProvider;
import java.nio.file.Path;

public final class DesktopBenchmarkLauncher {
    private DesktopBenchmarkLauncher() {
    }

    public static void main(String[] args) {
        String benchmarkName = System.getProperty("libfdx.benchmark.name", SpriteBatchStressBenchmark.NAME);
        String graphics = graphicsName();
        boolean vSync = Boolean.parseBoolean(System.getProperty("libfdx.benchmark.vsync", "false"));
        DesktopApplicationConfig config = new DesktopApplicationConfig()
                .title("libfdx Benchmark: " + benchmarkName + " - " + graphicsDisplayName(graphics))
                .size(640, 480)
                .visible(Boolean.parseBoolean(System.getProperty("libfdx.benchmark.visible", "true")))
                .vSync(vSync)
                .foregroundFps(Integer.parseInt(System.getProperty("libfdx.benchmark.foregroundFps", "0")))
                .graphics(graphicsProvider(graphics, vSync));

        new DesktopApplicationBackend().start(config, benchmark(benchmarkName));
    }

    private static ApplicationListener benchmark(String benchmarkName) {
        String normalized = benchmarkName != null ? benchmarkName.trim() : "";
        String result = System.getProperty("libfdx.benchmark.result");
        String packingMode = System.getProperty("libfdx.benchmark.spritePacking");
        if (packingMode != null) {
            if (!SpriteBatchStressBenchmark.LIBFDX_NAME.equals(normalized)) {
                throw new FdxException("spritePacking requires sprite_batch_libfdx");
            }
            return switch (packingMode) {
                case "java" -> new SpriteBatchStressBenchmark(exitAfterNanos(), result, packingMode, null);
                case "cpp" -> {
                    String library = System.getProperty("libfdx.benchmark.spritePackingLibrary");
                    if (library == null || library.isBlank()) {
                        throw new FdxException("C++ sprite packing requires libfdx.benchmark.spritePackingLibrary");
                    }
                    System.load(Path.of(library).toAbsolutePath().toString());
                    yield new SpriteBatchStressBenchmark(exitAfterNanos(), result, packingMode,
                            DesktopBenchmarkLauncher::packSprites);
                }
                default -> throw new FdxException("spritePacking must be java or cpp: " + packingMode);
            };
        }
        if (normalized.length() == 0 || SpriteBatchStressBenchmark.NAME.equals(normalized)) {
            return new SpriteBatchStressBenchmark(exitAfterNanos(), result);
        }
        if (SpriteBatchStressBenchmark.LIBFDX_NAME.equals(normalized)) {
            return new SpriteBatchStressBenchmark(exitAfterNanos(), result, true);
        }
        throw new FdxException("Unknown benchmark: " + benchmarkName);
    }

    private static void packSprites(float[] sprites, float[] vertices, float[] sineTable, float rotationStep,
            float scale) {
        if (!packSpritesNative(sprites, vertices, sineTable, rotationStep, scale)) {
            throw new FdxException("C++ sprite packer could not access its input or output arrays");
        }
    }

    private static native boolean packSpritesNative(float[] sprites, float[] vertices, float[] sineTable,
            float rotationStep, float scale);

    private static GraphicsAttachmentProvider graphicsProvider(String graphics, boolean vSync) {
        if ("gl".equalsIgnoreCase(graphics) || "opengl".equalsIgnoreCase(graphics)) {
            return new DesktopOpenGLProvider();
        }
        if ("vulkan".equalsIgnoreCase(graphics) || "vk".equalsIgnoreCase(graphics)) {
            DesktopVulkanProvider provider = new DesktopVulkanProvider().vSync(vSync).framesInFlight(3);
            if (!vSync) {
                provider.configuration().preferMailboxPresentMode(false);
            }
            return provider;
        }
        if (isD3D12(graphics)) {
            return new D3D12Provider().vSync(vSync).framesInFlight(3);
        }
        return new WGPUProvider().vSync(vSync).processEventsEachFrame(false);
    }

    private static String graphicsName() {
        String graphics = System.getProperty("libfdx.benchmark.graphics", "wgpu");
        if ("wgpu-jni".equalsIgnoreCase(graphics) || "wgpu-ffm".equalsIgnoreCase(graphics)) {
            return "wgpu";
        }
        return graphics;
    }

    private static String graphicsDisplayName(String graphics) {
        String configured = System.getProperty("libfdx.benchmark.graphicsLabel");
        if (configured != null && configured.trim().length() > 0) {
            return configured.trim();
        }
        if ("gl".equalsIgnoreCase(graphics) || "opengl".equalsIgnoreCase(graphics)) {
            return "GL";
        }
        if ("vulkan".equalsIgnoreCase(graphics) || "vk".equalsIgnoreCase(graphics)) {
            return "Vulkan";
        }
        if (isD3D12(graphics)) {
            return "Direct3D 12";
        }
        return "WGPU";
    }

    private static boolean isD3D12(String graphics) {
        return "d3d12".equalsIgnoreCase(graphics)
                || "direct3d12".equalsIgnoreCase(graphics)
                || "directx12".equalsIgnoreCase(graphics)
                || "dx12".equalsIgnoreCase(graphics);
    }

    private static long exitAfterNanos() {
        String value = System.getProperty("libfdx.benchmark.seconds", "8");
        if (value == null || value.trim().length() == 0) {
            return 0L;
        }
        double seconds = Double.parseDouble(value.trim());
        if (seconds <= 0.0) {
            return 0L;
        }
        double nanos = seconds * 1_000_000_000.0;
        if (nanos >= Long.MAX_VALUE) {
            return Long.MAX_VALUE;
        }
        return (long) nanos;
    }
}
