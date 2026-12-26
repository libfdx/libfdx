# Water in a custom renderer

The optional `:libfdx:extensions:graphics:water` module supplies live surface queries, shoreline distances, local ripples and adaptive geometry. It depends on common graphics. The scene supplies its water level, time, wind, bottom height, visibility, bindings and shading. Coordinates are in metres on the XZ plane, with Y up.

## Keep the simulation and shader in phase

Create one spectrum for a water body and retain one output per simulation thread. Compile the shader source once per spectrum. For example, a pond can combine two short bands.

```java
var pond = new WaveField(WaveField.Groups.NONE, 1.3, .05,
        WaveField.Band.deepWater(3.2, .035, .2),
        WaveField.Band.deepWater(1.1, .012, .7));
var sample = new WaveField.Sample();
String spectrum = pond.wgsl();
```

For a floating object call `pond.sample(x, z, seconds, sample)`. Add `sample.height` to the water level. The unit surface normal is the normalized vector `(-sample.slopeX, 1, -sample.slopeZ)`. The vertical velocity describes the moving surface. Supply a separate horizontal current for advection.

Include `spectrum` once in a WGSL module. Point sampling uses the same coordinates and clock.

```wgsl
let wave = sampleWaveField(xz, seconds, vec3f(1., 0., 0.), 0., vec2f(0.), vec2f(0.));
let surfaceY = level + wave.height;
```

Use local coordinates and a bounded clock to limit GPU phase error. For rendering, pass mesh spacing or pixel footprint vectors to filter unresolved waves. The fetch vector contains exposure and its XZ derivatives. Apply the same exposure when querying objects. Changing time, visibility or object positions requires no rebake.

## Shorelines, wakes and geometry

- `ShorelineField.rebuild` samples a bed on an integer lattice. Its bilinear query takes distances from sample (0,0). Translate world positions by the lattice origin. Positive results are offshore. Rebuild when the bed or level changes. Use the actual bed for collision.
- `RippleGrid.center` consumes bed heights at **world** coordinates. Call it before `advance`. Recentring preserves the overlapping samples. Call `reset` and centre again after changing the bed or water level. Apply a localized `impulse` or `aerate` directly, or provide a forcing callback for each fixed step. For GPU use, supply a linear RGBA8 texture with width three times the grid size. The caller owns its lifetime. The packing and interpolation conventions are documented on `pack` and `interpolation`.
- `WaterPatchGrid.triangles` emits a reusable unit mesh. Reserve `capacity(maximumSplit)` instance slots, call `select` with the current eye, and store one instance per accepted patch. Include `wgsl()` and merge the odd vertices with `waterPatchVertex` **before** evaluating displacement. Use its returned pitch when filtering waves. Adjacent patches must evaluate the same wave spectrum and clock.

Cedar Inlet's [lake surface](https://github.com/libfdx/fdx-playground/blob/master/3d/cedar-inlet/core/src/main/java/io/github/libfdx/samples/cedarinlet/render/LakeSurface.java) shows buffer ownership and submission. Its [canoe wake](https://github.com/libfdx/fdx-playground/blob/master/3d/cedar-inlet/core/src/main/java/io/github/libfdx/samples/cedarinlet/boating/CanoeWake.java) supplies hull-specific pressure. Neither class is required by this module.

Run `./gradlew :libfdx:extensions:graphics:water:test` for the independent CPU and mesh tests.
