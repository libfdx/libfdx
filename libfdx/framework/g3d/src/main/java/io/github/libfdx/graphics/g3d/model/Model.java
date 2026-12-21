package io.github.libfdx.graphics.g3d.model;

import io.github.libfdx.collections.array.ArrayView;
import io.github.libfdx.core.Disposable;
import io.github.libfdx.graphics.g3d.animation.AnimationClip;
import io.github.libfdx.graphics.g3d.material.Material;
import io.github.libfdx.graphics.g3d.skinning.Skin;

/**
 * Defines the contract for model implementations.
 *
 * @author xpenatan
 */
public interface Model extends Disposable {
    /**
     * Returns the nodes.
     *
     * @return the nodes
     */
    ArrayView<ModelNode> nodes();

    /**
     * Returns the materials.
     *
     * @return the materials
     */
    ArrayView<Material> materials();

    /**
     * Returns the animations.
     *
     * @return the animations
     */
    ArrayView<AnimationClip> animations();

    /**
     * Returns the skins.
     *
     * @return the skins
     */
    ArrayView<Skin> skins();
}
