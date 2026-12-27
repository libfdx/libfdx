# Running and reviewing tests

Run `./gradlew :tests:platform:desktop:verify_gallery_hud` to render the Tiled map, scene and audio controls with OpenGL. The task saves framebuffer captures in `tests/platform/desktop/build/reports/gallery-hud/`.

Run `./gradlew :libfdx:tools:shader-graph-editor:verify_node_picker` to open the shader graph picker, type a search and capture the result in `libfdx/tools/shader-graph-editor/build/reports/node-picker/search.ppm`.

The test chooser is both a collection of interactive examples and a runtime
regression suite. Its automatic run visits the scenarios registered in
`TestSelector`; the selector is the authoritative catalog.

Each test implementation has one chooser entry. Useful options belong in the
test's own controls; scenario-specific wrappers must not create extra entries.

The executable class name is the test name, both in the chooser and in launch
arguments, for example `-Dlibfdx.test.name=Fog3DTest` or `?test=Fog3DTest`.
Lookup ignores case and surrounding whitespace. The `auto` and `selector`
values select launcher modes. The chooser lists tests alphabetically, and
search matches part of the class name, ignoring case. Click once to select a row and
double-click (or double-tap) to open it. Clear restores the full list.

## Asset loading examples

Start with [AssetLoadingTest](core/src/main/java/io/github/libfdx/tests/AssetLoadingTest.java).
It creates the [standard asset manager](../libfdx/framework/assets/manager/README.md),
shows a logo as soon as it arrives and opens the menu once the logo and font
are both ready. The preview keeps moving while the font is delayed.

| Example | What to try |
| --- | --- |
| [AssetBatchTest](core/src/main/java/io/github/libfdx/tests/AssetBatchTest.java) | Watch artwork finish while the menu waits. Both batches belong to one scene scope, with separate progress and `whenReady` callbacks. |
| [AssetScopeTest](core/src/main/java/io/github/libfdx/tests/AssetScopeTest.java) | Once both bays fill, press Space to close the first level. The second keeps its cards. Press Space again to release the shared resources. |
| [AssetDependencyTest](core/src/main/java/io/github/libfdx/tests/AssetDependencyTest.java) | Follow [CardLoader](core/src/main/java/io/github/libfdx/tests/utils/assetdemo/CardLoader.java) from CPU preparation through the shared logo and font dependencies to each GPU upload. |

Run a focused check from the repository root.

```powershell
.\gradlew.bat :tests:platform:desktop:validate_desktop_assets
.\gradlew.bat :tests:platform:web:validate_web_assets
.\gradlew.bat :tests:platform:android:validate_android_assets
```

The desktop task exercises the available platform matrix. The web task runs
both WebGL and WebGPU in headless Chrome. The Android task runs GLES on an
authorized device. Open the logged checklist directory for per-case logs
and desktop or browser captures. Automated runs also check reversed
batch completion, a failed dependency, cancellation during loading, shared
reads and disposal after the last level closes. The two cargo examples
record the update budget, upload frames and preparation thread in their logs.

## Adding a test

Keep JUnit tests in the library module that owns the behavior. The chooser and
samples are runnable applications. The chooser uses the shared [assets](assets/)
folder for its platform builds, including the desktop JAR.

Use `io.github.libfdx.tests` for the executable class. Keep dedicated helpers
under `io.github.libfdx.tests.utils.<lowercase-test-class>`. For example,
`UiKitTest` uses `io.github.libfdx.tests.utils.uikittest`. See the
[repository test package rules](../AGENTS.md#change-and-validation).

## What a result proves

- Unit tests check specific contracts with assertions. Gradle's `UP-TO-DATE`
  means a previous result was reused, not that the test executed again.
- An automatic runtime pass means creation, rendering, frame-end checks and
  cleanup completed without reported errors. Scenarios with loading, streaming
  or audio completion checks must finish those checks too.
- A skipped scenario was not validated. Read its reason: missing graphics
  features and an absent audio provider are platform limitations.
- A visual check requires inspecting the rendered scene or comparing a capture
  with the expected image. A clear-only screen, a successful build,
  or an automatic pass is not proof that a picture is correct.
- Input, camera controls and audible playback also need interaction. In a
  browser, click the audio scene to activate playback. An unactivated automatic
  audio scenario must fail its completion check.

The automatic runner gives each scenario six seconds after its frame-stability
warm-up. Music needs at least 4.8 seconds after loading and activation to finish
its crossfade, pause, seek and release sequence. For a slower device, increase
`libfdx.test.autoDurationSeconds`; do not remove completion assertions to obtain
a green result. Zero frame limits mean interactive use; negative limits are
reserved for the automatic runner and still enforce completion checks.

## Visual regression

`GraphicsRegressionTest` draws two instances in one call. A textured cutout in
front of a yellow layer tests upload, sampling, alpha discard, instance indexing,
orientation, depth and color channels. The host checks every pixel against an
independent color grid. A valid black trunk and bright green foliage exercise
black-pixel detection. The fixture uses exact endpoint colors to avoid rounding
differences between linear and sRGB targets. It measures correctness only.

| Named Gradle task | Platform checks |
| --- | --- |
| `:tests:platform:desktop:validate_desktop_visuals` | GL and WGPU on macOS, plus Vulkan on Linux and Windows, plus D3D12 on Windows |
| `:tests:platform:web:validate_web_visuals` | Installed Chrome, WebGL and WebGPU, rejects known software or missing renderer identities |
| `:tests:platform:web:validate_web_visuals_software` | WebGL and WebGPU with explicit software rendering for the local test page |
| `:tests:platform:web:validate_web_visuals_shared` | Installed Chrome, WebGPU with shared Wasm memory on the system GPU |
| `:tests:platform:android:validate_android_visuals_emulator` | GLES on one authorized emulator |
| `:tests:platform:android:validate_android_visuals` | GLES, Vulkan and WGPU JNI on one authorized device |

Run a task from the root, for example
`./gradlew :tests:platform:desktop:validate_desktop_visuals`. The desktop and web
checks build their native runtime from source. Web requires Emscripten. The
Android tasks install the debug APK and fetch its private framebuffer via ADB.
Browser checks capture the displayed canvas and log the configured adapter.

Each run creates `build/visual-regression/<profile>/run-*/` with a checklist,
worker logs, actual and expected PNGs and a difference image. A wrong provider,
missing frame, timeout, crash, cleanup failure or mismatch fails the task.
The [scenario validator](../libfdx/extensions/scenario_validator/README.md#reusable-frame-comparisons)
explains the pixel counts and how to use the comparison in other projects.

Run [Graphics regression](../.github/workflows/workflow_graphics.yml) manually
from **Actions → Graphics regression → Run workflow**. The default `hosted`
option checks Chrome software rendering on Windows, macOS and Linux, native
desktop rendering on Linux Mesa and an Android GLES emulator. Snapshots,
releases and pull requests run independently of these checks.

Software jobs cannot demonstrate Apple Metal or physical GPU behavior.
For hardware coverage, dispatch Graphics regression on trusted `master` with a
registered `libfdx-windows-gpu`, `libfdx-macos-gpu`, `libfdx-linux-gpu` or
`libfdx-android-device` runner. Provision its native build toolchain, graphical
session and Chrome with Emscripten, or Android SDK and connected device.
The Mac browser job needs an Apple GPU to exercise the Metal driver.
The standalone desktop C++ launchers have no capture job here.
Projects with complex shaders need additional fixtures that exercise them.

## Windows

### WebGPU driver checks

The desktop backend runs its WebGPU checks in separate JVMs so each one
loads a single native library and binding. Run the task for the combination
you want to check from the repository root.

| Driver | FFM | JNI |
| --- | --- | --- |
| wgpu-native | `./gradlew :libfdx:backends:desktop:test_desktop_wgpu_ffm` | `./gradlew :libfdx:backends:desktop:test_desktop_wgpu_jni` |
| Dawn | `./gradlew :libfdx:backends:desktop:test_desktop_dawn_ffm` | `./gradlew :libfdx:backends:desktop:test_desktop_dawn_jni` |

### Complete platform matrices

Run one of these from the repository root:

```powershell
.\gradlew.bat validate_desktop_graphics
.\gradlew.bat validate_android_graphics
.\gradlew.bat validate_web_graphics
```

Shared IDE run configurations expose these exact names in the `libfdx-tests` folder.
Each root task delegates to `:tests:platform:<platform>:validate_<platform>_graphics`.
The host supervisor visits the chooser catalog, runs each supported target
combination in isolation, and writes a numbered checklist plus per-case logs
under `build/<platform>-auto/run-*/`. Test exceptions, crashes and timeouts do
not stop later cases. Setup errors (such as an APK build/install failure or a
disconnected device) can prevent a matrix from starting. Unsuccessful results
make Gradle fail after the matrix finishes, keeping the report available.

| Task | Default combinations | Prerequisite |
| --- | --- | --- |
| `validate_desktop_graphics` | GL, Vulkan, Direct3D 12, WGPU | Desktop graphics drivers |
| `validate_android_graphics` | GLES, Vulkan, WGPU JNI | One authorized ADB device; use `ANDROID_SERIAL` to select it |
| `validate_web_graphics` | WebGL, WebGPU | Installed Chrome or Chromium |

Android installs the debug APK once, then force-stops and relaunches the test
application for every pair. Completion uses a unique token emitted after
activity/backend cleanup; logcat is scoped to the test application's UID.
The supervisor also force-stops the app after a timed-out worker.

Web builds the application once and serves it locally with the Gradle web
runner's HTTP byte-range support for deferred assets. Every pair uses a
fresh browser worker with console/error collection, an activation click after
the test is ready, and completion verification after backend disposal.
The browser version is logged. The final-page PNG helps diagnose failures.
The libFDX Java runner controls the installed browser directly through the
Chrome DevTools Protocol. It uses a loopback connection and a temporary profile
under the web module's build directory. The default task opens a browser
window so graphics support reflects an ordinary desktop session.

Games automatically [validate graphics calls and check startup drawing](../docs/COMMON_API.md#graphics-and-frame-lifetime)
during normal play. The following optional tests compare the displayed output
across multiple providers and save evidence for debugging.
On macOS or Linux use `./gradlew` in place of `.\gradlew.bat`.

```powershell
.\gradlew.bat :tests:platform:web:validate_web_instancing
.\gradlew.bat :tests:platform:desktop:validate_desktop_instancing
```

Both run `InstancingBasicTest`, also included in the full matrices. The web
task uses installed Chrome by default and checks the displayed canvas on
WebGL and WebGPU. It saves a live `.instancing.png`
beside the case log. The desktop task checks GL and WGPU, plus Vulkan on
Linux and Windows and Direct3D 12 on Windows. The test reads the framebuffer
when supported. It checks a batch, a single stream, a single instance after
a pipeline switch, and the clear color. A missing draw fails the case even
when the driver reports no error.

Run `:tests:platform:web:validate_web_workers` to verify automatic worker use during
glTF loading, image decoding, mipmaps, PBR and shader preparation, including fallback
and disposal on WebGL and WebGPU.

Run `:tests:platform:web:validate_web_loading` in isolation to check input response,
frame gaps and worker cleanup while loading 12 models concurrently on both renderers.

Run the full web matrix in headless Chrome or check startup separately.
The startup task exercises delayed and failed downloads, disposal, and
mobile error reporting on both WebGL and WebGPU. It checks that WebGL skips
the jWebGPU downloads and WebGPU fetches each runtime file exactly once.

```powershell
.\gradlew.bat :tests:platform:web:validate_web_graphics_chrome
.\gradlew.bat :tests:platform:web:validate_web_bootstrap
```

The runner checks standard Chrome install locations and the system `PATH`.
The default matrix looks for Chrome first, then Chromium. It never downloads a
browser. Set `autoWebChannel` to `chrome` or `chromium` to select one, or
`autoWebExecutable` to override discovery with an explicit browser path.
`autoWebHeadless=true` selects headless mode.

All matrix tasks accept `libfdx.test.autoTests` (comma-separated test class
names), `libfdx.test.autoGraphics` (combinations from the table, using
`gl,vulkan,d3d12,wgpu`, `gles,vulkan,wgpu_jni`, or
`webgl,webgpu`), `autoTimeoutSeconds` (180 by default),
`autoDurationSeconds` (six by default), and `autoReportDirectory`.
These are system properties with the `libfdx.test.` prefix. For example:

```powershell
.\gradlew.bat validate_web_graphics '-Dlibfdx.test.autoTests=CircleTest,TextureTest' '-Dlibfdx.test.autoGraphics=webgl,webgpu'
```

The report distinguishes PASS, FAIL, TIMEOUT, UNSUPPORTED, LAUNCH ERROR,
RUNNING and PENDING. PASS proves runtime observation, built-in checks and
cleanup; it does not certify visuals, every input control, or audible output.

From the repository root:

```powershell
.\gradlew.bat test :gradle-plugin:test --rerun-tasks --continue
.\gradlew.bat :libfdx:tools:project-generator:core:test_generate_project :libfdx:tools:project-generator:platform:desktop:test_export_project :libfdx:tools:project-generator:platform:web:test_archive_project
.\gradlew.bat :tests:platform:desktop:libfdx_desktop_jvm_tests_gl_run '-Dlibfdx.test.name=auto'
```

Desktop Auto (including the chooser's Auto button) visits each chooser test
across GL, Vulkan, Direct3D 12 and WGPU in a fresh JVM per pair. The selected
chooser provider does not restrict Auto. Crashes, exceptions, unsupported
features and timeouts are recorded, then the next pair runs. Unsupported
features reported by the capability guard appear as UNSUPPORTED, not
successful skips. Other startup failures retain their error details. The supervisor returns a nonzero exit code only after all
pairs finish if any were unsuccessful.

Each invocation prints a unique `build/desktop-auto/run-*/checklist.md` path.
The numbered checklist is updated before and after each pair and links to
individual logs. PASS requires the full observation interval, scenario
completion assertions, cleanup and a clean child exit. Early closure is a
failure. Pending/running entries are not passes. Runtime success does not
certify image correctness, manual input or audible playback.

`libfdx.test.autoTimeoutSeconds` sets the wall-clock limit per pair (default
180 seconds, including startup and cleanup). Desktop additionally limits shutdown
to 15 seconds after observation completes, controlled by
`libfdx.test.autoShutdownTimeoutSeconds`. A shutdown hang is recorded as TIMEOUT
and the child is forcibly terminated before continuing. Existing `autoDurationSeconds`
and stabilization properties control observation (six seconds by default).
For focused reruns, `libfdx.test.autoTests` and `libfdx.test.autoGraphics` accept
comma-separated catalog names and providers. `libfdx.test.autoReportDirectory`
changes the parent output directory; each run still gets a unique subdirectory.
For example:

```powershell
.\gradlew.bat :tests:platform:desktop:libfdx_desktop_jvm_tests_gl_run '-Dlibfdx.test.name=auto' '-Dlibfdx.test.autoTests=CircleTest,ShadowQualityTest' '-Dlibfdx.test.autoGraphics=gl,vulkan,d3d12,wgpu'
```

Android and web chooser Auto buttons still use their in-process runner.
Use the root matrix tasks above for host supervision and recovery on those platforms.

The project generator uses executable smoke checks instead of JUnit, hence its
separate tasks. Use the chooser for focused visual and interactive review.
Select other graphics providers through the desktop launch tasks when reviewing
features unavailable through GL. Gradle task help describes the available targets.

## Android

```powershell
adb devices -l
.\gradlew.bat :tests:platform:android:libfdx_android_gles_run '-Dlibfdx.test.name=auto'
```

Use a booted emulator or device with enough space to install the app. With
multiple devices, set `ANDROID_SERIAL` to the intended device before launching.
Inspect a real frame and retain the app's log output through the final summary;
installation and launch success do not prove that the suite finished.
See [Android graphics tests](platform/android/README.md) for backend selection,
frame capture and device-loss checks.

## Web

```powershell
.\gradlew.bat :tests:platform:web:libfdx_web_tests_webgl_run
```

Open the served page in a real browser. Append `?auto` for the automatic run,
or use the chooser to open individual scenarios. Keep the tab visible because
browsers can throttle background rendering. Retain console errors and the final
summary. To check WebGPU, run `:tests:platform:web:libfdx_web_tests_webgpu_run`.
Verify the active renderer and report WebGL and WebGPU separately.

The chooser explains unavailable device features. Its Auto run lists these
scenarios as skipped. The isolated graphics matrix still attempts every pair
and reports unsupported features as unsuccessful. Both browser providers
prepare shaders during loading. Tests that require nonblocking preparation
during gameplay need a provider that supports it.

## Model LOD

Open `ModelLodTest` in the chooser, or launch it directly from the repository root:

```powershell
.\gradlew.bat :tests:platform:desktop:libfdx_desktop_jvm_tests_gl_run '-Dlibfdx.test.name=ModelLodTest'
```

The left view always renders full detail (4,096 triangles). The right view uses
the public [model LOD API](../libfdx/framework/g3d/LOD.md) to select among 4,096,
576 and 64 triangles. Both views use the same material, lighting and root pose.
The three meshes are prepared once; moving the camera does not rebuild geometry.

Use Near/Middle/Far, the distance slider or Distance tour to watch automatic
switching. Preview LOD 1/2 brings the camera close so the reduced silhouette is
easy to inspect. Full detail disables automatic selection. Adjust the pixel
thresholds and hysteresis, switch to orthographic projection, rotate the models,
or simulate a missing LOD 2 to observe higher-detail fallback. Reset restores
the defaults. Distance presets/ranges adapt to viewport height and pixel density
so each level remains reachable on different desktop sizes.

A nonzero frame limit or the automatic runner exercises the actual buttons,
checkboxes and sliders through the UI input path. Its 18 checks render subsequent
frames and assert level selection, reduced geometry, fallback/restoration,
independent reference state, projection changes, settings, camera tour and reset.
Incomplete sequences fail during cleanup. For a focused desktop run:

```powershell
.\gradlew.bat validate_desktop_graphics '-Dlibfdx.test.autoTests=ModelLodTest' '-Dlibfdx.test.autoGraphics=gl,vulkan,d3d12,wgpu'
```

For repeatable single-provider captures, use a frame limit so readback/file
output does not exhaust the automatic runner's observation interval:

```powershell
.\gradlew.bat :tests:platform:desktop:libfdx_desktop_jvm_tests_gl_run '-Dlibfdx.test.name=ModelLodTest' '-Dlibfdx.test.frames=300' '-Dlibfdx.test.width=1100' '-Dlibfdx.test.height=760' '-Dlibfdx.test.vsync=false' '-Dlibfdx.test.lodCaptures=build/model-lod/captures'
```

PPM files are written below that directory by provider and check name. Captures
also check that both cyan models are visible and centered in their viewports.
These runs are correctness checks, not performance benchmarks.

## Generate LODs from loaded models

Open **ModelLodOptimizerTest** in the platform chooser. It loads Helmet, Duck or
Dragon, or a glTF/GLB asset path, and generates reduced meshes using the optional
[meshoptimizer extension](../libfdx/extensions/graphics/meshoptimizer/README.md).
It provides one to eight editable levels, Quality/Balanced/Small presets,
triangle/error/pixel targets, border and seam options, attribute weights,
cache/fetch optimization and hysteresis. Scroll the settings to reach advanced
options. Generate applies the settings; the paired previews show actual geometry
and counts. Selecting a preview level returns to a close view; Auto uses distance.

With a nonzero frame limit, real UI input exercises loading, generation,
preview/automatic selection, adding/removing levels, rebuilding, rejecting
invalid settings and animated input, changing models and releasing old meshes.
Frame counting begins after the asynchronous sequence completes; an incomplete
sequence fails. Captures verify both models are visible and the duck is upright.

```powershell
.\gradlew.bat :tests:platform:desktop:libfdx_desktop_jvm_tests_gl_run '-Dlibfdx.test.name=ModelLodOptimizerTest' '-Dlibfdx.test.frames=8' '-Dlibfdx.test.width=1380' '-Dlibfdx.test.height=900' '-Dlibfdx.test.optimizerCaptures=build/model-lod/optimizer-captures'
```

Replace `tests_gl_run` with `tests_vulkan_run`, `tests_d3d12_run` or
`tests_wgpu_run` to exercise another desktop provider. The portable Java optimizer
is used on every platform. Web/mobile prepare cooperatively; desktop uses
a worker unless `-Dlibfdx.test.cooperativeLod=true` is set. The example does not
export GLBs or modify assets.

## Keeping the suite useful

Keep small shape tests: they isolate geometry, shader and presentation failures
that complex scenes obscure. Keep paired rendering tests when the two sides
provide a meaningful reference. Combined showcases exercise interaction between
features, but do not replace focused assertions. Performance checks should state
what they measure and warm the measured code before collecting samples.

Every new scene should tell the viewer what to expect, provide understandable
controls, and fail when required work never completed. For example, the shader
graph program displays its actual offscreen outputs: a blue triangle, plus an
orange triangle when multiple render targets are available. A plain status color
would not demonstrate that the shader drew anything.

Use the expectations for each scene when inspecting a capture. The
[glTF material fixtures](assets/gltf-materials/README.md) describe which
regions to compare and the allowed rounding error. The
[visual regression tasks](#visual-regression) check a separate color grid.
