package io.github.libfdx.backend.desktopcpp;

import io.github.libfdx.graphics.gl.internal.NativeGLApi;

final class DesktopCppGLApi extends NativeGLApi {
    private DesktopCppAssetExecutor workers;

    DesktopCppGLApi() {
        super(DesktopCppOpenGL.INSTANCE, DesktopCppGLFeatures.INSTANCE);
    }

    @Override
    protected boolean submitPreparation(Runnable task) {
        if (workers == null) workers = new DesktopCppAssetExecutor(shaderPreparationWorkers(), 256);
        return workers.submit(task);
    }

    @Override
    protected void disposePreparationWorkers() {
        if (workers != null) workers.dispose();
    }

}
