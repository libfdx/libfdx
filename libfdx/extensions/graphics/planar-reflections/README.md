# Planar reflections

Add `graphics_planar_reflections` to use
[`PlanarReflection3D`](src/main/java/io/github/libfdx/graphics/g3d/reflection/PlanarReflection3D.java)
and [`CaptureHistory3D`](src/main/java/io/github/libfdx/graphics/g3d/reflection/CaptureHistory3D.java).
Existing imports under `io.github.libfdx.graphics.g3d.reflection` stay the same.
The extension works independently of G3D and the water extension.

For a lake at `y = 0`, create the plane once and update it before each capture.

```java
PlanarReflection3D lake = new PlanarReflection3D(0, 1, 0, 0);

// Leave a guard band around the view for small camera movements.
lake.update(camera, 0.8);
Matrix4 worldToClip = lake.worldToClip();
```

Use `worldToClip` with unmirrored world positions. If the shader already
mirrors geometry, use `lake.camera()` for that draw. Mirroring reverses
winding, so switch the front face or draw both sides. The returned camera
and matrices are borrowed until the next update.

The application owns the render target and decides when to refresh it.
Publish capture history after a successful pass. Check the target, camera
motion and coverage before reusing the image. Invalidate history before
overwriting the target or cutting to a new view.
