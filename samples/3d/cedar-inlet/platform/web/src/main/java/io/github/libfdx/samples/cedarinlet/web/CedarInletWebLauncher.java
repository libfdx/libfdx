package io.github.libfdx.samples.cedarinlet.web;

import io.github.libfdx.backend.web.WebApplicationBackend;
import io.github.libfdx.backend.web.WebApplicationConfig;
import io.github.libfdx.backend.web.WebShaderCacheStore;
import io.github.libfdx.graphics.gl.web.WebGLProvider;
import io.github.libfdx.graphics.shader.runtime.ShaderArtifactCache;
import io.github.libfdx.graphics.wgpu.WGPUBackend;
import io.github.libfdx.graphics.wgpu.WGPUConfiguration;
import io.github.libfdx.graphics.wgpu.WebWGPUProvider;
import io.github.libfdx.samples.cedarinlet.CedarInletApplication;
import org.teavm.jso.JSBody;

public final class CedarInletWebLauncher {
    private CedarInletWebLauncher() {
    }

    public static void main(String[] args) {
        boolean gpu = webGpuRequested();
        var store = new WebShaderCacheStore("cedar-inlet-shaders", 32 * 1024 * 1024);
        var shaders = new ShaderArtifactCache(store);
        var provider = gpu ? new WebWGPUProvider().configuration(new WGPUConfiguration()
                .backend(WGPUBackend.WEBGPU).shaderCache(shaders)) : new WebGLProvider().shaderCache(shaders);
        WebApplicationConfig config = new WebApplicationConfig()
                .title("Cedar Inlet").size(0, 0).canvasId("libfdx-canvas")
                .deferAssets(CedarInletApplication.streamedWebAssets())
                .graphics(provider);
        new WebApplicationBackend().start(config, new CedarInletApplication(0, gpu,
                () -> switchRenderer(gpu ? "webgl" : "webgpu"), store,
                new WebOpeningScheduler()));
    }

    @JSBody(script = "return new URLSearchParams(location.search).get('graphics') === 'webgpu';")
    private static native boolean webGpuRequested();

    @JSBody(params = "renderer", script = "var url = new URL(location.href);"
            + "url.searchParams.set('graphics', renderer); location.assign(url.href);")
    private static native void switchRenderer(String renderer);

}
