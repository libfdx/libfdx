package io.github.libfdx.graphics.wgpu.internal;

import com.github.xpenatan.webgpu.JWebGPULoader;
import io.github.libfdx.core.FdxException;
import org.teavm.jso.JSBody;
import org.teavm.jso.JSFunctor;
import org.teavm.jso.JSObject;

/** Load the published Wasm factory and its jParser registration on first WebGPU use. */
public final class WebModuleInitialization {
    private WebModuleInitialization() {
    }

    public static void initialize(JWebGPULoader.OnLoad listener) {
        loadScripts(() -> JWebGPULoader.init(listener),
                reason -> listener.onLoad(false, new FdxException("Could not initialize jWebGPU: " + reason)));
    }

    @JSBody(params = {"ready", "fail"}, script = """
            if (!globalThis.libfdxWebGPU) {
                globalThis.libfdxWebGPU = globalThis.jpLoad('scripts/')
                        .catch(error => { delete globalThis.libfdxWebGPU; throw error; });
            }
            globalThis.libfdxWebGPU.then(() => ready(), error => fail(String(error)));
            """)
    private static native void loadScripts(Ready ready, Failure fail);

    @JSFunctor
    private interface Ready extends JSObject {
        void run();

    }

    @JSFunctor
    private interface Failure extends JSObject {
        void accept(String reason);

    }

}
