package io.github.libfdx.backend.web;

import io.github.libfdx.core.FdxException;
import io.github.libfdx.core.concurrent.FdxFuture;
import io.github.libfdx.graphics.shader.runtime.ShaderPipelineException;
import org.teavm.jso.JSBody;
import org.teavm.jso.JSFunctor;
import org.teavm.jso.JSObject;
import org.teavm.jso.dom.html.HTMLDocument;
import org.teavm.jso.dom.html.HTMLScriptElement;

/** Page-owned native runtime and bootstrap logo. Application callbacks remain gated by the backend.
 * Access only on the browser event loop. Concurrent backends share one initialization; disposing a
 * backend does not cancel the page's native module or create listeners after disposal. */
final class WebRuntimeBootstrap {
    private static WebRuntimeBootstrap shared;
    private final FdxFuture<Void> result = FdxFuture.pending();
    private boolean nativeReady, logoReady;

    private WebRuntimeBootstrap() { }

    static FdxFuture<Void> start() {
        if (shared != null) return shared.result;
        shared = new WebRuntimeBootstrap();
        shared.begin();
        return shared.result;
    }

    private void begin() {
        try {
            installErrorReporting(WebRuntimeBootstrap::reportFailure);
            String base = runtimeBaseUrl();
            var document = HTMLDocument.current();
            var script = (HTMLScriptElement) document.createElement("script");
            script.setSrc(base + "fdx.js");
            script.addEventListener("load", event -> {
                if (result.isDone()) return;
                initializeNative(base, module -> {
                    if (result.isDone()) return;
                    try {
                        installNative(module);
                        nativeReady = true;
                        completeIfReady();
                    } catch (RuntimeException | Error failure) { fail(failure.toString()); }
                }, this::fail);
            });
            script.addEventListener("error", event -> fail("Could not load script: " + base + "fdx.js"));
            document.getHead().appendChild(script);
            prepareLogo(WebAssets.DEFAULT_PRELOAD_LOGO_PATH, () -> {
                logoReady = true;
                completeIfReady();
            }, this::fail);
        } catch (RuntimeException | Error failure) { fail(failure.toString()); }
    }

    private void completeIfReady() {
        if (!result.isDone() && nativeReady && logoReady) {
            result.complete(null);
        }
    }

    private void fail(String message) {
        if (result.isDone()) return;
        String detail = "Web runtime startup failed: " + message;
        result.completeExceptionally(new FdxException(detail));
        reportFailure(detail);
    }

    @JSBody(params = "report", script = """
            function describe(error, fallback) {
                var message = String(error && error.message || fallback);
                var stack = error && error.stack;
                if (!stack) return message;
                return stack.includes(message) ? stack : message + '\\n' + stack;
            }
            window.addEventListener('error', function(event) { report(describe(event.error, event.message)); });
            window.addEventListener('unhandledrejection', function(event) { report(describe(event.reason, event.reason)); });
            """)
    private static native void installErrorReporting(Failure report);

    // A failed GPU cannot render the UI. Keep the report outside the canvas and
    // preserve the Java cause, which can be absent from a TeaVM browser Error.
    static void reportException(Throwable error) {
        var text = new java.io.StringWriter();
        error.printStackTrace(new java.io.PrintWriter(text));
        reportFailure(text.toString());
    }

    static void reportFailure(String message) {
        if (!hasFailure()) show(WebDiagnostics.failure(message), null, null, null, true);
    }

    static void reportPipelineFailure(ShaderPipelineException failure, WebApplicationConfig.PipelineFailureAction recovery) {
        if (!hasFailure()) show(WebDiagnostics.failure(failure.getMessage()), failure.report(),
                recovery != null ? recovery.label() : null,
                recovery != null ? recovery.action()::run : null, true);
    }

    static void showReport(String message) {
        if (!hasFailure()) show(message, null, null, null, false);
    }

    @JSBody(script = "return !!document.getElementById('libfdx-error');")
    static native boolean hasFailure();

    @JSBody(params = {"message", "report", "label", "recover", "fatal"}, script = """
            if (fatal) console.error(message);
            var open = document.getElementById('libfdx-diagnostics');
            if (open) open.closeReport();
            var panel = document.createElement('section');
            panel.id = fatal ? 'libfdx-error' : 'libfdx-diagnostics';
            panel.setAttribute('role', fatal ? 'alertdialog' : 'dialog');
            panel.setAttribute('aria-label', 'libFDX diagnostics');
            panel.style.cssText = 'position:fixed;inset:0;z-index:2147483647;box-sizing:border-box;'
                +'display:flex;flex-direction:column;gap:8px;max-height:100dvh;overflow:auto;'
                +'padding:max(10px,env(safe-area-inset-top)) max(12px,env(safe-area-inset-right)) '
                +'max(10px,env(safe-area-inset-bottom)) max(12px,env(safe-area-inset-left));'
                +'background:#122422;color:#f3efdf;font:15px/1.45 system-ui,sans-serif;touch-action:auto;';
            var title = document.createElement('strong');
            title.textContent = fatal ? 'libfdx startup/runtime failed' : 'libFDX diagnostics';
            title.style.color = fatal ? '#ffb59e' : '#e6ca98';
            var actions = document.createElement('div');
            actions.style.cssText = 'display:flex;flex-wrap:wrap;gap:6px;flex:none;';
            var body = document.createElement('div');
            body.style.cssText = 'overflow:auto;overscroll-behavior:contain;min-height:48px;touch-action:pan-y;'
                +'white-space:pre-wrap;overflow-wrap:anywhere;user-select:text;-webkit-user-select:text;'
                +'font:14px/1.5 ui-monospace,monospace;';
            var content = document.createElement('div');
            content.textContent = message;
            body.appendChild(content);
            function button(text, action) {
                var b = document.createElement('button');
                b.type = 'button';
                b.textContent = text;
                b.style.cssText = 'font:inherit;min-height:44px;padding:6px 12px;cursor:pointer;'
                    +'border:1px solid #89aca4;border-radius:5px;background:#25423e;color:white;';
                b.onclick = action;
                actions.appendChild(b);
                return b;
            }
            function copyButton(text, source) {
                var copy = button(text, function() {
                    function manual() {
                        var selection = window.getSelection();
                        if (selection) {
                            var range = document.createRange();
                            range.selectNodeContents(source);
                            selection.removeAllRanges();
                            selection.addRange(range);
                        }
                        copy.textContent = 'Select text to copy';
                    }
                    try {
                        navigator.clipboard.writeText(source.textContent).then(function() {
                            copy.textContent = 'Report copied';
                        }, manual);
                    } catch (ignored) { manual(); }
                });
            }
            copyButton(report ? 'Copy shader report' : 'Copy report', content);
            if (recover) button(label, function() { recover(); });
            var view = window.visualViewport;
            function fit() {
                if (view.width < 1 || view.height < 1) return;
                panel.style.left = view.offsetLeft + 'px';
                panel.style.top = view.offsetTop + 'px';
                panel.style.width = view.width + 'px';
                panel.style.height = view.height + 'px';
                title.hidden = view.height < 200;
            }
            if (view) {
                fit();
                view.addEventListener('resize', fit);
                view.addEventListener('scroll', fit);
            }
            panel.closeReport = function() {
                if (view) {
                    view.removeEventListener('resize', fit);
                    view.removeEventListener('scroll', fit);
                }
                panel.remove();
            };
            if (!fatal) button('Close', panel.closeReport);
            if (report) {
                var details = document.createElement('details');
                var summary = document.createElement('summary');
                summary.textContent = 'Full driver output (may include shader source)';
                summary.style.cssText = 'padding:12px 0;cursor:pointer;';
                details.appendChild(summary);
                details.appendChild(document.createTextNode(report));
                body.appendChild(details);
            }
            panel.appendChild(title);
            panel.appendChild(actions);
            panel.appendChild(body);
            document.body.appendChild(panel);
            """)
    private static native void show(String message, String report, String label, Ready recover, boolean fatal);

    @JSBody(script = "return new URL('scripts/',document.baseURI).href;")
    private static native String runtimeBaseUrl();

    @JSFunctor
    private interface Success extends JSObject { void run(JSObject module); }
    @JSFunctor
    private interface Failure extends JSObject { void run(String message); }
    @JSFunctor
    private interface Ready extends JSObject { void run(); }

    // The packaged Emscripten incoming API accepts instantiateWasm, not wasmBinary. Reject the
    // outer promise explicitly if instantiation fails: the native callback handshake would stay pending.
    @JSBody(params = {"base", "success", "failure"}, script = """
            Promise.resolve().then(function() {
                if(typeof FdxModule!=='function')throw new Error('fdx.js did not define FdxModule');
                return fetch(new URL('fdx.wasm',base).href);
            }).then(function(response) {
                if(!response.ok)throw new Error('Could not load fdx.wasm: '+response.status);
                return response.arrayBuffer();
            }).then(function(bytes) {
                return new Promise(function(resolve,reject) {
                    var factory=FdxModule({instantiateWasm:function(imports,accept) {
                        WebAssembly.instantiate(bytes,imports).then(function(result) {
                            accept(result.instance);
                        }).catch(reject);
                        return {};
                    },locateFile:function(path) { return new URL(path,base).href; }});
                    Promise.resolve(factory).then(resolve,reject);
                });
            }).then(success,function(error){failure('Could not initialize fdx.wasm: '+String(error && error.stack || error));});
            """)
    private static native void initializeNative(String base, Success success, Failure failure);

    @JSBody(params = "module", script = "var root=globalThis;\n" + WebShaderCompilerScript.SOURCE
            + "\ninstallShaderCompiler(module); root.libfdxCoreModule=module;")
    private static native void installNative(JSObject module);

    @JSBody(params = {"path", "ready", "failure"}, script = """
            globalThis.libfdxPreloadAssets([path]).then(function(){ready();},function(error){failure(String(error));});
            """)
    private static native void prepareLogo(String path, Ready ready, Failure failure);
}
