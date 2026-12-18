# Camera viewports

Create a [Viewport](src/main/java/io/github/libfdx/graphics/camera/Viewport.java) once per view. It converts between the game's world, logical pointer positions and the render target. Each layout is reusable and holds no camera, display or GPU resource.

| Factory | Result on a different aspect ratio |
| --- | --- |
| `Viewport.fit(960, 540)` | Shows the whole design with centered bars. |
| `Viewport.fill(960, 540)` | Crops the design around its center to cover the target. |
| `Viewport.extend(960, 540)` | Shows more of the world on the wider or taller axis. |
| `Viewport.extend(960, 540, 1280, 720)` | Limits the extra world and adds bars beyond the limits. A zero limit leaves that axis unrestricted. |
| `Viewport.stretch(960, 540)` | Scales each axis independently. Circles can become ellipses. |
| `Viewport.screen()` | Uses one world unit per logical display pixel. Use `screen(0.5f)` for two logical pixels per unit. |

## Draw and pick with the same layout

```java
var camera = new Camera();
var view = Viewport.fit(960, 540);
var ray = new Ray();

// On startup and whenever the display size or pixel density changes
view.update(display);
camera.viewport(view, true).update();

// On a pass that has already cleared the entire target
view.apply(pass);

// When handling a pointer event
if (view.contains(x, y)) {
    view.getPickRay(camera, x, y, ray);
}
```

The second argument to `camera.viewport(view, true)` centers an orthographic camera. Use `camera.viewport(view)` to preserve a moving camera's position. Apply the viewport and scissor again when switching views in the same pass. The caller owns the pass and its clear color, including the bars.

Input starts at the top left in logical display coordinates. `view.project(camera, world, out)` and `view.unproject(camera, screen, out)` accept caller-owned vectors. Use the projected depth for a round trip. The viewport also implements `CameraPointerRegion` for controller input filtering.

For an offscreen target, call `view.update(display.width(), display.height(), targetWidth, targetHeight)`. The last two arguments are physical pixels. The two-argument overload assumes the display and target sizes match. Skip drawing and updates when either dimension is zero.

## Perspective framing

```java
var camera = new Camera().projection(CameraProjection.PERSPECTIVE);
var view = Viewport.extend(6, 5);

// Reuse the original vertical angle on every resize
view.update(display);
camera.viewport(view).fieldOfView(view.verticalFieldOfView(44)).update();
```

This keeps the original composition visible on tall phones and reveals more scenery on wide displays. For a fixed vertical angle, set the field of view once and only update the viewport. Cedar Inlet uses separate layouts for the scene and the HUD so camera zoom leaves touch targets unchanged.

For whole-number pixel-art scaling with Batch2D, see [PixelArtViewport](../g2d/src/main/java/io/github/libfdx/graphics/g2d/PixelArtViewport.java).
