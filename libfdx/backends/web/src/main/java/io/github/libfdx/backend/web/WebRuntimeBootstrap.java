package io.github.libfdx.backend.web;

import io.github.libfdx.core.FdxException;
import io.github.libfdx.core.FdxFuture;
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

    // Owned by the application, including custom hosts. Errors before Java starts use the browser console.
    // TeaVM's browser Error stack may omit the Java exception message. Preserve the actionable cause.
    static void reportFailure(String message) {
        showFailure(message, null, null, null);
    }

    static void reportPipelineFailure(ShaderPipelineException failure, WebApplicationConfig.PipelineFailureAction recovery) {
        showFailure(failure.getMessage() + "\n" + WebApplicationBackend.diagnosticContext(), failure.report(),
                recovery != null ? recovery.label() : null,
                recovery != null ? recovery.action()::run : null);
    }

    // A failed GPU and disposed application cannot render a canvas UI. Keep this page-owned
    // and insert diagnostics as plain text, including any native shader source.
    @JSBody(params = {"message", "report", "label", "recover"}, script = """
            console.error(message);
            if(document.getElementById('libfdx-error'))return;
            var output=document.createElement(report ? 'div' : 'pre');
            output.id='libfdx-error';
            output.style.cssText='position:fixed;inset:0;z-index:2147483647;box-sizing:border-box;'
                +'overflow:auto;margin:0;padding:16px;background:rgba(20,20,20,0.94);color:#ff6b6b;'
                +'font:13px/1.45 Consolas,Monaco,monospace;white-space:pre-wrap;';
            output.textContent='libfdx startup/runtime failed\\n'+message;
            if(report) {
                output.style.cssText+='overflow-wrap:anywhere;font-size:15px;line-height:1.6;padding:24px;color:#ffe7dc;';
                output.style.userSelect='text';
                output.textContent+='\\n\\n';
                var button=function(text,action) {
                    var element=document.createElement('button');
                    element.type='button';
                    element.textContent=text;
                    element.style.cssText='font:inherit;padding:8px 14px;margin:0 12px 12px 0;cursor:pointer;'
                        +'border:1px solid #89aca4;border-radius:5px;background:#25423e;color:white;';
                    element.onclick=action;
                    output.appendChild(element);
                    return element;
                };
                var details=document.createElement('details');
                var summary=document.createElement('summary');
                summary.textContent='Full driver output (may include shader source)';
                summary.style.cursor='pointer';
                details.appendChild(summary);
                details.appendChild(document.createTextNode(report));
                var manual=function() {
                    var selection=window.getSelection();
                    if(selection) {
                        var range=document.createRange();
                        range.selectNodeContents(output.firstChild);
                        selection.removeAllRanges();
                        selection.addRange(range);
                    }
                    copy.textContent='Copy the selected report manually';
                };
                var copy=button('Copy shader report',function() {
                    if(!navigator.clipboard || !navigator.clipboard.writeText) { manual(); return; }
                    navigator.clipboard.writeText(message).then(function(){copy.textContent='Report copied';},manual);
                });
                if(recover) button(label,function(){recover();});
                output.appendChild(details);
            }
            document.body.appendChild(output);
            """)
    private static native void showFailure(String message, String report, String label, Ready recover);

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
