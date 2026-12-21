# Starter Project

A clean portable libFDX starting point that clears the screen and draws the
bundled libFDX logo.

Use this sample as the base for a new project. Application code and asset
loading live in `core`; each directory under `platform` contains only the
launcher and build wiring required by that platform.

The desktop JVM launcher supports OpenGL, WGPU, Vulkan, and Direct3D 12.
Android supports OpenGL ES, WGPU, Vulkan, and Vulkan-to-OpenGL fallback.
Web supports JavaScript with WebGL or WebGPU and WebAssembly with WebGL.

For a quick desktop run from the libFDX repository:

```powershell
./gradlew :samples:base:starter-project:platform:desktop:libfdx_desktop_jvm_gl_run
```

Set `-Dlibfdx.sample.exitAfterFrames=120` when a bounded desktop smoke run is
needed.
