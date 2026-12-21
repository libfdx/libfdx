package io.github.libfdx.graphics.g3d.render;

import io.github.libfdx.collections.iteration.ObjectIterable;
import io.github.libfdx.core.Disposable;
import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.g3d.environment.Environment;
import io.github.libfdx.graphics.g3d.model.ModelInstance;

/**
 * Defines the contract for render graph3 d implementations.
 *
 * @author xpenatan
 */
public interface RenderGraph3D extends Disposable {
    /**
     * Runs the target step.
     *
     * @param name the name
     * @return the target
     */
    RenderTarget3D target(String name);

    /**
     * Renders the current content.
     *
     * @param camera the camera
     * @param environment the environment
     * @param instances the instances
     */
    void render(Camera camera, Environment environment,
            ObjectIterable<? extends ModelInstance> instances);
}
