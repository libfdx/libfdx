# Outlines

Add [`outlines_g2d`](g2d/build.gradle.kts) for sprites or
[`outlines_g3d`](g3d/build.gradle.kts) for models. Each includes the matching
framework rendering module. Existing Java imports stay the same.

| Renderer | Use | Width units |
| --- | --- | --- |
| [SpriteOutlineRenderer2D](g2d/src/main/java/io/github/libfdx/graphics/g2d/effect/SpriteOutlineRenderer2D.java) | Outline the alpha silhouette of a textured sprite | Source texture texels |
| [OutlineRenderer3D](g3d/src/main/java/io/github/libfdx/graphics/g3d/effect/OutlineRenderer3D.java) | Expand a shell around a static mesh with normals | World units |
| [EdgeDetectionOutlineRenderer3D](g3d/src/main/java/io/github/libfdx/graphics/g3d/effect/EdgeDetectionOutlineRenderer3D.java) | Outline a selection of static or standard PBR skinned models using a screen-space mask | Framebuffer pixels |

Create the renderer once and dispose it when its owner shuts down.

**Shell outlines.** Draw the background, then the expanded shell, then the
original model. The shell draws a solid silhouette with depth testing disabled.
The model covers its center, leaving the expanded rim visible.

**Edge detection.** For a constant-width selection outline, draw the scene
first. Then submit the selected models together so they share a silhouette.

```java
edges.outlineColor(0.2f, 0.85f, 1.0f, 1.0f).outlineWidth(2.0f);
edges.begin(camera);
edges.render(selectedModels);
edges.end();
```

The edge mask ignores scene depth. Occluded selections can still produce a
visible outline. Skinned models use the G3D `SkinningPalette.MAX_GPU_BONES`
limit.
