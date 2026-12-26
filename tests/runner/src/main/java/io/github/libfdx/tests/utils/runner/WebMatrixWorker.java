package io.github.libfdx.tests.utils.runner;

import io.github.libfdx.json.JsonValue;
import io.github.libfdx.tests.utils.instancingbasictest.InstancingPixels;
import javax.imageio.ImageIO;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Fresh browser for one pair; the outer JVM supervisor enforces the hard timeout. */
public final class WebMatrixWorker {
    public static void main(String[] args) throws Exception {
        String variant = System.getProperty("libfdx.test.graphics");
        String testName = System.getProperty("libfdx.test.name");
        String visualFile = System.getProperty("libfdx.test.visualFile");
        boolean software = Boolean.getBoolean("libfdx.test.autoWebSoftware");
        String serverUrl = System.getProperty("libfdx.test.autoWebUrl");
        Path marker = Path.of(System.getProperty("libfdx.test.autoCompletionFile"));
        boolean headless = Boolean.getBoolean("libfdx.test.autoWebHeadless");
        List<String> flags = List.of();
        if (software) {
            // Headless Linux needs a Vulkan compositor that can share the WebGPU swap texture.
            // Keep the Vulkan surface enabled or Chromium can return a black canvas without an error.
            boolean linuxWebGpu = variant.equals("webgpu") && System.getProperty("os.name").equals("Linux");
            flags = linuxWebGpu
                    ? List.of("--use-angle=vulkan", "--enable-features=Vulkan", "--use-vulkan=swiftshader",
                            "--enable-unsafe-swiftshader", "--enable-unsafe-webgpu")
                    : List.of("--use-angle=swiftshader", "--enable-unsafe-swiftshader", "--enable-unsafe-webgpu");
        }
        try (ChromeBrowser browser = new ChromeBrowser(headless, flags);
             ChromePage page = browser.openPage(false)) {
            page.monitorConsole((text, url) -> {
                if (!expectedResourceError(text, url, testName, serverUrl)) page.exceptions.add(text + " at " + url);
            });
            boolean concurrentGltf = "ConcurrentGltfLoadingTest".equals(testName);
            boolean defaultPbr = concurrentGltf || List.of("GltfLoadingTest", "ModelBatchTest").contains(testName);
            if (defaultPbr) page.addInitScript("""
                    window.libfdxPbrWorkers={started:0,results:0,terminated:0};
                    window.libfdxImageWorkers={started:0,decoded:0,mipmapped:0,terminated:0};
                    window.libfdxWorkerBlobs={started:0,revoked:0,live:new Set()};
                    const revokeUrl=URL.revokeObjectURL;
                    URL.revokeObjectURL=function(url) {
                        const blobs=window.libfdxWorkerBlobs;
                        if(blobs.live.delete(url))blobs.revoked++;
                        revokeUrl.call(URL,url);
                    };
                    const NativeWorker=window.Worker;
                    window.Worker=class extends NativeWorker {
                        constructor(url,options) {
                            super(url,options);
                            if(String(url).includes('#libfdx-')) {
                                if(!String(url).startsWith('blob:'))throw new Error('Expected application Blob worker');
                                window.libfdxWorkerBlobs.started++;
                                window.libfdxWorkerBlobs.live.add(String(url).split('#')[0]);
                            }
                            this.pbr=String(url).endsWith('#libfdx-pbr');
                            this.image=String(url).endsWith('#libfdx-assets');
                            if(this.image) {
                                window.libfdxImageWorkers.started++;
                                this.jobs=new Map();
                                this.addEventListener('message',event=>{
                                    const m=event.data;
                                    if(m && !m.error && Array.isArray(m.levels) && this.jobs.has(m.id)) {
                                        window.libfdxImageWorkers[this.jobs.get(m.id)?'decoded':'mipmapped']++;
                                        this.jobs.delete(m.id);
                                    }
                                });
                            }
                            if(this.pbr) {
                                window.libfdxPbrWorkers.started++;
                                this.addEventListener('message',event=>{
                                    if(event.data && Array.isArray(event.data.variants) && event.data.variants.length===8)
                                        window.libfdxPbrWorkers.results++;
                                });
                            }
                        }
                        postMessage(message,...args) {
                            if(this.image) this.jobs.set(message.id,message.decode);
                            super.postMessage(message,...args);
                        }
                        terminate() {
                            if(this.pbr) {window.libfdxPbrWorkers.terminated++;this.pbr=false;}
                            if(this.image) {window.libfdxImageWorkers.terminated++;this.image=false;}
                            super.terminate();
                        }
                    };
                    """);
            String url = serverUrl + "/?test="
                    + testName + "&graphics=" + variant + "&frames=-1&autoChild=true&autoDurationSeconds="
                    + System.getProperty("libfdx.test.autoDurationSeconds", "6");
            StringBuilder optionsQuery = new StringBuilder(url);
            for (String option : List.of("shaderAsync", "shaderLoadingOnly", "shaderPreload", "shaderCount",
                    "shaderSeed", "shaderInvalidIndex", "shaderVerifyPixels", "optimizerAnimated")) {
                String value = System.getProperty("libfdx.test." + option);
                if (value != null) optionsQuery.append('&').append(option).append('=')
                        .append(URLEncoder.encode(value, StandardCharsets.UTF_8));
            }
            page.navigate(optionsQuery.toString());
            waitForResult(page, "libfdxAutoReady");
            long readyTime = System.nanoTime();
            // Wait until the scenario installed input handlers before activating browser audio.
            page.activate("#libfdx-canvas");
            if (visualFile != null || "InstancingBasicTest".equals(testName)) {
                // WebGPU may have no synchronous readback. Check the displayed canvas before disposal.
                page.call("() => new Promise(done => requestAnimationFrame(() => requestAnimationFrame(() => done(true))))");
                Path capture = visualFile == null ? Path.of(marker + ".instancing.png") : Path.of(visualFile);
                page.screenshot(capture, "#libfdx-canvas");
                if (visualFile != null) {
                    verifyRenderer(page, variant, software);
                } else {
                    var image = ImageIO.read(capture.toFile());
                    InstancingPixels.verify(image.getWidth(), image.getHeight(), image::getRGB);
                    System.out.println("InstancingBasicTest CANVAS_PIXELS_VERIFIED " + variant);
                }
            }
            if (concurrentGltf) {
                int inputSequence = 0;
                double maxInputMillis = 0;
                while (!page.call("() => !!window.libfdxConcurrentGltfResult").booleanValue()) {
                    if (!page.exceptions.isEmpty()) throw new IllegalStateException(String.join("\n", page.exceptions));
                    if (System.nanoTime() - readyTime > 120_000_000_000L)
                        throw new IllegalStateException("Concurrent model loading did not complete");
                    long inputStart = System.nanoTime();
                    page.move(100 + inputSequence % 40 * 20, 80 + inputSequence % 30 * 10);
                    maxInputMillis = Math.max(maxInputMillis, (System.nanoTime() - inputStart) / 1e6);
                    inputSequence++;
                    Thread.sleep(50);
                }
                page.call("ms => window.libfdxConcurrentGltfResult.maxInputRoundTripMs=ms", JsonValue.value(maxInputMillis));
            }
            double captureSeconds = Double.parseDouble(System.getProperty("libfdx.test.autoCaptureSeconds", "0"));
            if (captureSeconds > 0) {
                double remaining = captureSeconds * 1000 - (System.nanoTime() - readyTime) / 1e6;
                if (remaining > 0) Thread.sleep((long) remaining);
                page.screenshot(Path.of(marker + ".running.png"), null);
            }
            waitForResult(page, "libfdxAutoResult");
            String status = page.evaluate("window.libfdxAutoResult.status").stringValue();
            if (!status.equals("PASS")) throw new IllegalStateException(page.evaluate("window.libfdxAutoResult.detail").stringValue(""));
            if (defaultPbr) {
                Object counts = page.call("() => window.libfdxPbrWorkers");
                if (!page.call("() => {const w=window.libfdxPbrWorkers;return w.started===1 && w.results===1 && w.terminated===1;}").booleanValue())
                    throw new IllegalStateException("Default PBR worker was not used and disposed: " + counts);
                System.out.println("DEFAULT_PBR_WORKER_PASS " + counts);
                Object images = page.call("() => window.libfdxImageWorkers");
                // Ducky explicitly requests mip filtering; the helmet's sampler has no mip filter.
                boolean needsMipmaps = concurrentGltf || "GltfLoadingTest".equals(testName);
                if (!page.call("needsMips => {const w=window.libfdxImageWorkers;return w.started===1 && w.decoded>0 && (!needsMips || w.mipmapped>0) && w.terminated===1;}", JsonValue.value(needsMipmaps)).booleanValue())
                    throw new IllegalStateException("Default image/mipmap worker was not shared, used and disposed: " + images);
                System.out.println("DEFAULT_IMAGE_WORKER_PASS " + images);
                if (!page.call("() => {const b=window.libfdxWorkerBlobs;return b.started>=3 && b.revoked===b.started && b.live.size===0;}").booleanValue())
                    throw new IllegalStateException("Default worker Blob URLs were not released");
                System.out.println("WORKER_BLOB_CLEANUP_PASS " + page.call("() => {const b=window.libfdxWorkerBlobs;return {started:b.started,revoked:b.revoked,live:b.live.size};}"));
            }
            if (concurrentGltf) {
                if (!page.call("() => {const r=window.libfdxConcurrentGltfResult;return r && r.models===12 && r.peakRoots===12 && r.sharedDependencies>0;}").booleanValue())
                    throw new IllegalStateException("Concurrent glTF assertions did not complete");
                System.out.println("CONCURRENT_GLTF_PASS " + page.call("() => window.libfdxConcurrentGltfResult"));
                double frameLimit = Double.parseDouble(System.getProperty("libfdx.test.maxLoadingFrameMs", "100"));
                double updateLimit = Double.parseDouble(System.getProperty("libfdx.test.maxAssetUpdateMs", "25"));
                if (!page.call("limits => {const r=window.libfdxConcurrentGltfResult;"
                        + "return r.inputEvents>=5 && r.preparationInputEvents>=2 && r.maxInputRoundTripMs<=limits[0]"
                        + " && r.maxLoadingFrameGapMs<=limits[0] && r.maxAssetUpdateMs<=limits[1];}",
                        JsonValue.array().add(frameLimit).add(updateLimit)).booleanValue())
                    throw new IllegalStateException("Loading responsiveness exceeded limits (frame=" + frameLimit
                            + "ms, asset update=" + updateLimit + "ms), or input did not progress");
            }
            if (visualFile == null) page.screenshot(Path.of(marker + ".png"), null);
        }
        Files.writeString(marker, "completed\n");
    }

    private static void waitForResult(ChromePage page, String name) throws Exception {
        page.waitUntil(() -> !page.exceptions.isEmpty() || page.evaluate("!!window." + name).booleanValue(),
                name, Long.getLong("libfdx.test.autoTimeoutSeconds", 180));
        if (!page.exceptions.isEmpty()) throw new IllegalStateException(String.join("\n", page.exceptions));
    }

    private static void verifyRenderer(ChromePage page, String api, boolean software) throws Exception {
        // Query the device that configured this canvas. A new requestAdapter() could select another one.
        String renderer = page.call("""
                api => {
                    const canvas = document.querySelector('#libfdx-canvas');
                    if (api === 'webgpu') {
                        const info = canvas.getContext('webgpu')?.getConfiguration()?.device.adapterInfo;
                        if (!info) return '';
                        return [info.vendor, info.architecture, info.device, info.description,
                            info.isFallbackAdapter ? 'fallback' : ''].join(' ').trim();
                    }
                    const gl = canvas.getContext('webgl2');
                    const ext = gl?.getExtension('WEBGL_debug_renderer_info');
                    return ext ? gl.getParameter(ext.UNMASKED_RENDERER_WEBGL) : '';
                }
                """, JsonValue.value(api)).stringValue();
        System.out.println("Active " + api + " renderer: " + renderer);
        if (renderer == null || renderer.isBlank()) throw new IllegalStateException("No renderer identity for " + api);
        boolean fallback = renderer.toLowerCase(java.util.Locale.ROOT)
                .matches(".*(swiftshader|llvmpipe|lavapipe|software|basic render|fallback|warp).*");
        if (software != fallback) throw new IllegalStateException("Unexpected graphics adapter for "
                + (software ? "software" : "hardware") + " profile: " + renderer);
    }

    private static boolean expectedResourceError(String text, String location, String test, String serverUrl) {
        // These fixtures exercise the application's handling of specific HTTP failures.
        return switch (test) {
            case "FileStreamingTest" -> resourceError(text, location, serverUrl + "/assets/streaming/empty.bin", 416);
            case "ModelLodOptimizerTest" -> resourceError(text, location, serverUrl + "/assets/gltf-animation/missing.glb", 404);
            default -> false;
        };
    }

    private static boolean resourceError(String text, String location, String url, int status) {
        return location.equals(url)
                && text.startsWith("Failed to load resource: the server responded with a status of " + status + " ");
    }

}
