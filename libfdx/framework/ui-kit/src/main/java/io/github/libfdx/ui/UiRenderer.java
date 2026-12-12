package io.github.libfdx.ui;

import io.github.libfdx.core.Disposable;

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
