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
        if (gpu) config.pipelineFailureAction("Restart in WebGL", () -> switchRenderer("webgl"));
        var demo = new CedarInletApplication(0, gpu, () -> switchRenderer(gpu ? "webgl" : "webgpu"),
                store, new WebOpeningScheduler());
        demo.benchmarkOnLoad(benchmarkRequested());
        demo.shaderReportContext(WebApplicationBackend::diagnosticContext);
        demo.onUiVisibilityChanged(CedarInletWebLauncher::showRevision);
        new WebApplicationBackend().start(config, demo);
    }

    @JSBody(script = "return new URLSearchParams(location.search).get('graphics') === 'webgpu';")
    private static native boolean webGpuRequested();

    @JSBody(script = "var value = new URLSearchParams(location.search).get('benchmark');"
            + "return value === '' || value === '1' || value === 'true';")
    private static native boolean benchmarkRequested();

    // The hosted sample adds a revision link outside the canvas.
    @JSBody(params = "visible", script = "var link = document.querySelector('body > .libfdx-revision');"
            + "if (link) link.style.display = visible ? '' : 'none';")
    private static native void showRevision(boolean visible);

    @JSBody(params = "renderer", script = "var url = new URL(location.href);"
            + "url.searchParams.set('graphics', renderer); location.assign(url.href);")
    private static native void switchRenderer(String renderer);

}
