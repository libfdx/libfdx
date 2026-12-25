# 3D visibility

Add `io.github.libfdx:graphics_visibility` at your libFDX version to use these
optional CPU culling tools. The extension brings in [G3D](../../../framework/g3d/README.md)
and keeps both classes in `io.github.libfdx.graphics.g3d.culling`.

## Occlusion

Use [`OcclusionCuller3D`](src/main/java/io/github/libfdx/graphics/g3d/culling/OcclusionCuller3D.java)
for static, two-sided opaque surfaces. Register quads with `addQuad` only where
the entire surface writes depth throughout the specified range. After registering
surfaces or moving the perspective camera, call `update(camera, 0)` for the
current view. Gaps and uncertain coverage keep objects visible. Keep the culler
on one thread. It owns no GPU resources.

## Instance ranges

Use [`InstanceRangeIndex`](src/main/java/io/github/libfdx/graphics/g3d/culling/InstanceRangeIndex.java)
to filter groups of instances while preserving submission order. Append items
with their group ID and world bounds before querying. Each visible group
contributes all its members.

Reuse one `InstanceRangeIndex.Selection` per view. Pass an updated
`FrustumCuller3D` to `select`, or pass `null` for distance alone. Set reach to
`Double.POSITIVE_INFINITY` to disable distance filtering. Read the first
`rangeCount()` pairs in `ranges()` as `[start, end)` before reusing the selection.
