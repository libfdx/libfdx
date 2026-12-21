package io.github.libfdx.graphics.g3d.render;

import io.github.libfdx.collections.iteration.ObjectIterable;
import io.github.libfdx.core.Disposable;
import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.g3d.environment.Environment;
import io.github.libfdx.graphics.g3d.material.ShadingModel;
import io.github.libfdx.graphics.g3d.model.ModelInstance;
import io.github.libfdx.graphics.g3d.pipeline.Batch3D;

/**
 * Schedules 3D rendering independently from a material's
 * {@link ShadingModel}.
 *
 * <p>Implementations may use forward, forward-plus, deferred, or custom pass
 * scheduling. Materials describe surface shading and do not select this
 * frame-level path.</p>
 *
 * @author xpenatan
 */
public interface RenderPath3D extends Disposable {
    /**
     * Renders the current content.
     *
     * @param batch the batch
     * @param camera the camera
     * @param environment the environment
     * @param instances the instances
     */
    void render(Batch3D batch, Camera camera, Environment environment,
            ObjectIterable<? extends ModelInstance> instances);
}
