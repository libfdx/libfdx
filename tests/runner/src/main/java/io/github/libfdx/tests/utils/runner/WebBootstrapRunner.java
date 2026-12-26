package io.github.libfdx.tests.utils.runner;

import io.github.libfdx.json.JsonValue;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;

/** Real generated-page startup checks, including downloads that remain pending after Java main returns. */
public final class WebBootstrapRunner {
    public static void main(String[] args) throws Exception {
        Path root = Path.of(System.getProperty("libfdx.test.autoWebDirectory")).toAbsolutePath().normalize();
        String html = Files.readString(root.resolve("index.html"));
        if (html.contains("libfdx-bootstrap-data") || html.contains("runtimeBase") || html.contains("application/json")
                || html.contains("scripts/fdx.js") || html.contains("scripts/fdx.wasm")) {
            throw new AssertionError("Framework metadata leaked into index.html");
        }
        try (ChromeBrowser browser = new ChromeBrowser(true, List.of())) {
            for (String graphics : List.of("webgl", "webgpu")) {
                for (String scenario : List.of("delayed-script", "delayed-wasm", "dispose", "missing-script",
                        "invalid-script", "missing-wasm", "invalid-wasm", "missing-app", "invalid-app",
                        "runtime-error", "runtime-rejection")) {
                    run(browser, root, graphics, scenario);
                }
            }
        }
    }

    private static void run(ChromeBrowser browser, Path root, String graphics, String scenario) throws Exception {
        String label = graphics + " " + scenario;
        System.out.println("BOOTSTRAP_START " + label);
        boolean mobile = scenario.equals("runtime-error");
        try (WebBootstrapServer server = new WebBootstrapServer(root, scenario);
             ChromePage page = browser.openPage(mobile)) {
            List<String> requests = page.recordRequests();
            page.addInitScript("""
                    window.bootstrapFrames=0;window.nativeStarts=0;window.nativeReady=false;
                    requestAnimationFrame(function tick(){window.bootstrapFrames++;requestAnimationFrame(tick);});
                    """);
            page.navigate(server.url() + "?bootstrapProbe=true&graphics=" + graphics);
            boolean pending = scenario.startsWith("delayed-") || scenario.equals("dispose");
            if (pending) {
                server.awaitDownload();
                page.waitForFunction("() => window.libfdxBootstrapProbe?.startReturned===1");
                JsonValue initialFrames = page.evaluate("window.bootstrapFrames");
                page.waitForFunction("initial => window.bootstrapFrames > initial+5", initialFrames);
                require(page, "() => !window.nativeReady && window.libfdxBootstrapProbe.preload===0 && window.libfdxBootstrapProbe.created===0", "Listeners created before native runtime");
                if (scenario.equals("dispose")) page.evaluate("window.libfdxBootstrapProbe.dispose()");
                server.releaseDownload();
                page.waitForFunction("() => window.nativeReady");
                if (scenario.equals("dispose")) {
                    JsonValue readyFrames = page.evaluate("window.bootstrapFrames");
                    page.waitForFunction("initial => window.bootstrapFrames > initial+10", readyFrames);
                    require(page, "() => window.libfdxBootstrapProbe.disposed===1 && window.libfdxBootstrapProbe.preload===0 && window.libfdxBootstrapProbe.created===0", "Late listener creation after disposal");
                } else {
                    waitForStartup(page, requests, graphics);
                    checkCompiledMetadata(page, root);
                    require(page, "() => window.libfdxBootstrapProbe.preload===1", "Preload listener count");
                    page.evaluate("window.libfdxBootstrapProbe.dispose()");
                }
                require(page, "() => window.nativeStarts===1", "Native initialization count");
                if (requests.stream().filter(request -> request.endsWith("/scripts/fdx.wasm")).count() != 1)
                    throw new AssertionError("Native Wasm must be fetched exactly once");
                if (!page.exceptions.isEmpty()) throw new AssertionError(page.exceptions.toString());
            } else if (scenario.startsWith("runtime-")) {
                waitForStartup(page, requests, graphics);
                if (mobile) {
                    page.waitForFunction("() => document.querySelector('canvas').width===618 && document.querySelector('canvas').height===1163");
                    verifyFullscreenRefusal(page);
                    page.setViewportSize(740, 268);
                    page.waitForFunction("() => document.querySelector('canvas').width===1110 && document.querySelector('canvas').height===402");
                    page.call("""
                            () => {
                                Object.defineProperty(navigator,'clipboard',{configurable:true,value:{
                                    writeText: text => {window.copiedText=text;return Promise.resolve();}
                                }});
                                setTimeout(() => { throw new Error('runtime error probe '+ 'x'.repeat(4000)+' end-marker'); }, 0);
                            }
                            """);
                } else {
                    page.call("() => { Promise.reject(new Error('runtime rejection probe')); }");
                }
                page.waitForFunction("() => document.getElementById('libfdx-error')?.textContent.includes('probe')");
                require(page, "() => document.querySelectorAll('#libfdx-error').length===1", "Duplicate error overlay");
                if (mobile) verifyMobileReport(page);
                page.evaluate("window.libfdxBootstrapProbe.dispose()");
            } else {
                if (scenario.endsWith("-app")) {
                    // The backend cannot display an overlay when the application never executes.
                    page.waitUntil(() -> !page.exceptions.isEmpty(), "application load error", 30);
                    require(page, "() => !document.getElementById('libfdx-error')", "Page owns runtime error handling");
                } else {
                    page.waitForFunction("() => !!document.getElementById('libfdx-error')?.textContent");
                    String detail = page.evaluate("document.getElementById('libfdx-error').textContent").stringValue();
                    if (!detail.contains("Web runtime startup failed:") || !detail.contains("fdx."))
                        throw new AssertionError("Startup failure lost its actionable cause: " + detail);
                }
                require(page, "() => !window.libfdxBootstrapProbe || (window.libfdxBootstrapProbe.preload===0 && window.libfdxBootstrapProbe.created===0)", "Listener created after startup failure");
                if (scenario.equals("missing-script")) {
                    Path captures = Path.of("build/web-bootstrap");
                    Files.createDirectories(captures);
                    page.screenshot(captures.resolve(label.replace(' ', '-') + ".png"), null);
                }
            }
            require(page, "() => typeof window.libfdxStartupError==='undefined'", "HTML startup error global remains");
            require(page, "() => window.libfdxPublishedAssets===undefined && window.libfdxShaderCompilerIdentity===undefined"
                    + " && window.libfdxRuntimeBaseUrl===undefined", "Legacy page configuration remains");
            if (requests.stream().anyMatch(request -> request.contains("fdx-loader.js"))) throw new AssertionError("Legacy loader requested");
            if (requests.stream().anyMatch(request -> request.endsWith("/app.js"))) throw new AssertionError("Legacy application requested");
            if (!scenario.endsWith("-app")) {
                int application = indexOf(requests, "/app.wasm");
                int nativeRequest = indexOf(requests, "/scripts/fdx.js");
                if (application < 0 || nativeRequest <= application) throw new AssertionError("Application must load before native runtime: " + requests);
            }
            System.out.println("BOOTSTRAP_PASS " + label);
        }
    }

    private static void waitForStartup(ChromePage page, List<String> requests, String graphics) throws Exception {
        // The listener is created only after the selected graphics provider has finished loading.
        page.waitForFunction("() => window.libfdxBootstrapProbe?.created===1");
        int expected = graphics.equals("webgpu") ? 1 : 0;
        for (String file : List.of("jWebGPU.js", "jWebGPU.wasm")) {
            long count = requests.stream().filter(url -> url.endsWith("/" + file)).count();
            if (count != expected) throw new AssertionError(graphics + " expected " + expected
                    + " requests for " + file + ", got " + count + ": " + requests);
        }
    }

    private static void checkCompiledMetadata(ChromePage page, Path root) throws Exception {
        var expected = new java.util.TreeMap<String, Long>();
        Path assetsRoot = root.resolve("assets");
        try (var files = Files.walk(assetsRoot)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                expected.put(assetsRoot.relativize(file).toString().replace('\\', '/'), Files.size(file));
            }
        }
        JsonValue actual = page.evaluate("window.libfdxBootstrapProbe.assets");
        if (!actual.isObject() || expected.size() != actual.size()) throw new AssertionError("Compiled and packaged asset paths differ");
        for (var entry : expected.entrySet()) {
            if (actual.require(entry.getKey()).longValue() != entry.getValue())
                throw new AssertionError("Compiled asset size differs: " + entry.getKey());
        }
        StringBuilder identity = new StringBuilder("fdx-web-fdxr2-v1");
        for (String file : List.of("fdx.js", "fdx.wasm")) {
            identity.append(':').append(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(Files.readAllBytes(root.resolve("scripts").resolve(file)))));
        }
        if (!identity.toString().equals(page.evaluate("window.libfdxBootstrapProbe.compilerIdentity").stringValue()))
            throw new AssertionError("Compiled compiler fingerprint differs from packaged binaries");
    }

    private static void verifyFullscreenRefusal(ChromePage page) throws Exception {
        page.call("""
                () => {
                    window.fullscreenRequests = [];
                    Object.defineProperty(document, 'fullscreenEnabled', {configurable:true, value:true});
                    document.documentElement.requestFullscreen = options => {
                        window.fullscreenRequests.push([options.navigationUI, navigator.userActivation.isActive]);
                        return Promise.reject(new TypeError('fullscreen denied'));
                    };
                    document.querySelector('canvas').dispatchEvent(new MouseEvent('mousedown', {button:0}));
                }
                """);
        require(page, "() => window.fullscreenRequests.length === 0", "Synthetic fullscreen request");
        page.tap(64, 64);
        page.tap(96, 96);
        require(page, """
                () => window.fullscreenRequests.length === 1 && window.fullscreenRequests[0][0] === 'hide'
                    && window.fullscreenRequests[0][1] && !document.getElementById('libfdx-error')
                """, "Expected one non-fatal fullscreen request inside a touch gesture");
    }

    private static void verifyMobileReport(ChromePage page) throws Exception {
        for (int width : new int[]{740, 360}) {
            page.setViewportSize(width, width == 740 ? 268 : 690);
            page.waitForFunction("""
                    () => {
                        const panel = document.getElementById('libfdx-error');
                        const rect = panel.querySelector('button').getBoundingClientRect();
                        const log = panel.lastElementChild;
                        return rect.top >= 0 && rect.left >= 0 && rect.right <= innerWidth && rect.bottom <= innerHeight
                            && panel.clientWidth === innerWidth && panel.clientHeight === innerHeight
                            && log.scrollWidth <= log.clientWidth && log.scrollHeight > log.clientHeight;
                    }
                    """);
        }
        page.activate("#libfdx-error button");
        require(page, """
                () => window.copiedText.includes('end-marker') && window.copiedText.includes('Mobile startup probe')
                    && sessionStorage.getItem('libfdx.report:' + location.pathname).includes('runtime error probe')
                """, "Incomplete mobile failure report");
        page.call("() => {navigator.clipboard.writeText = () => Promise.reject(new Error('denied'));}");
        page.activate("#libfdx-error button");
        page.waitForFunction("() => window.getSelection().toString().includes('end-marker')");
    }

    private static int indexOf(List<String> requests, String suffix) {
        for (int i = 0; i < requests.size(); i++) if (requests.get(i).endsWith(suffix)) return i;
        return -1;
    }

    private static void require(ChromePage page, String condition, String message) throws Exception {
        if (!page.call(condition).booleanValue(false)) throw new AssertionError(message);
    }

}
