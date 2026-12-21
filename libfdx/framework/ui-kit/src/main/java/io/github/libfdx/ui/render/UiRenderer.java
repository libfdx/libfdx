package io.github.libfdx.ui.render;

import io.github.libfdx.core.Disposable;
import io.github.libfdx.ui.UiNode;
import io.github.libfdx.ui.UiRoot;

/**
 * Draws a composed UI tree. Installing a renderer with {@link UiRoot#renderer(UiRenderer)}
 * transfers ownership to that root. Give each root its own renderer.
 *
 * @author xpenatan
 */
public interface UiRenderer extends Disposable {
    /**
     * Draws the current composition. The root owns the node and may reuse it
     * or dispose it during a later composition.
     *
     * @param root the UI being rendered
     * @param node the root node for this draw
     */
    void render(UiRoot root, UiNode node);
}
