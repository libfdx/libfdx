# Wind simulation

Add `graphics_wind` to use the
[`WindField`](src/main/java/io/github/libfdx/graphics/g3d/environment/WindField.java)
API previously included in G3D. The Java import stays
`io.github.libfdx.graphics.g3d.environment.WindField`. The extension depends
on common graphics for shader parameters and works independently of G3D.

Use the same field for CPU motion and WGSL deformation. For example, a bird
perched on a moving branch can sample the gust that bends the branch.

```java
WindField wind = new WindField(1, 0, 0.3, 1,
        new WindField.Band(0.1, 0.05, 1.2, 0.4));
double pressure = wind.pressure(x, z, seconds);
```

The field returns signed pressure. The application decides how strongly each
object responds along the field's axis. For shader setup, use `vectorCount()`
to size the uniform array and `wgsl()` to generate the matching function.
Cache a `WindField.Parameters` binding per layout and call `write()` when the
field or the shader's origin changes.
