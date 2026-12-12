package io.github.libfdx.backend.desktopc;

import io.github.libfdx.graphics.gl.internal.NativeGLApi;

final class DesktopCGLApi extends NativeGLApi {
    private DesktopCAssetExecutor workers;

    DesktopCGLApi() {
        super(DesktopCOpenGL.INSTANCE, DesktopCGLFeatures.INSTANCE);
    }

    @Override
    protected boolean submitPreparation(Runnable task) {
        if (workers == null) workers = new DesktopCAssetExecutor(shaderPreparationWorkers(), 256);
        return workers.submit(task);
    }

    @Override
    protected void disposePreparationWorkers() {
        if (workers != null) workers.dispose();
    }

}
