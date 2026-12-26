# libFDX Gradle Plugin

The `io.github.libfdx` plugin creates platform builds and generated assets. It
is build-time integration only: application code continues to use portable
libFDX APIs, and launcher projects declare their backend/provider dependencies
explicitly.

The plugin owns Gradle DSL and task wiring. Font generation, shader validation,
web application generation, and native project generation remain in their
owning tool or backend modules; plugin tasks delegate to those modules'
command-line entry points.

## UI Preview

An existing Java/desktop module can declare `libfdx { uiPreview {} }` to discover
typed preview entries and refresh the selected entry after source or asset
edits. See [UI Preview](../ui-preview/README.md) for setup, lifecycle, failure
recovery, and the run/stop workflow.

## Platform Targets

Apply the plugin to a launcher/export project and declare only the target
families that project needs:

```kotlin
plugins {
    id("io.github.libfdx") version libfdxVersion
}

libfdx {
    assets(layout.projectDirectory.dir("assets"))

    desktopJvm {
        mainClass.set("com.example.desktop.GameLauncher")
        target("gl") {
            displayName.set("GL")
            systemProperty("libfdx.sample.graphics", "gl")
        }
    }
}
```

The plugin supports `desktopJvm`, `desktopCPP`, `android`, and `web`.
Named targets produce named build/run/generate tasks.
Inspect the tasks created for the current project rather than relying on a
copied catalog:

```powershell
./gradlew tasks --group libfdx
```

Target blocks configure generation and launch behavior; they do not add
backend or provider artifacts. Desktop JVM packaging uses the configured
runtime classpath. A desktop JVM target can override `mainClass`; the family can
also set `minHeapSize` and `maxHeapSize` for every generated run task.

Android application projects apply the Android application plugin before
`io.github.libfdx`. The Android DSL creates launcher tasks and leaves the
manifest, source sets, packaging, and dependencies with the Android project:

```kotlin
plugins {
    id("com.android.application")
    id("io.github.libfdx") version libfdxVersion
}

libfdx {
    android {
        applicationId.set("com.example.game")
        adbExecutable.set(androidComponents.sdkComponents.adb)

        target("gles") {
            activity.set("com.example.game.GlesActivity")
        }
    }
}
```

`libfdx_android_gles_run` depends on `installDebug` by default, then uses the
configured ADB executable to launch the activity. Set `variantName` when the
application uses another installable variant. String and boolean system
properties can be forwarded as Android intent extras with
`forwardStringSystemProperty` and `forwardBooleanSystemProperty`. Use
`forwardStringSystemPropertyPrefix` when a test or application owns a namespace
of string extras.

### Desktop C++ with jNative

`desktopCPP` generates C++ with jNative and compiles it with CMake. Declare the
`backend_desktop_cpp` dependency and the desired C++ graphics platform dependencies
in the launcher project. This example defines an OpenGL launcher.

```kotlin
libfdx {
    assets(layout.projectDirectory.dir("assets"))
    desktopCPP {
        mainClass.set("com.example.desktop.GameLauncher")
        target("opengl") {
            targetFileName.set("game")
            runArgs.set(listOf("gl"))
        }
    }
}
```

For this target, `libfdx_desktop_cpp_opengl_generate_debug` generates the C++
project, `libfdx_desktop_cpp_opengl_build_debug` also compiles it, and
`libfdx_desktop_cpp_opengl_run_debug` launches it. Replace `debug` with `release`
for release builds. Omitting named targets produces the same tasks without the
`_opengl` segment. A target can override the family's `mainClass` and `runArgs`.
`-Plibfdx.desktopCPP.runArgs='gl "argument with spaces"'` overrides the complete
launch argument list.

Outputs default to the owning module's
`build/dist/desktop-cpp/<target>/<debug|release>` (without `<target>` for unnamed builds).
Each contains jNative's `native/src` C++ sources,
CMake project, and `native/<debug|release>` executable directory. Assets and shared
`libfdx-assets` resources are staged in that executable directory's `assets` folder;
run tasks use the assets folder as their working directory. Application assets
override shared resources. Named targets and build types have independent output,
so multiple C++ tasks can run in one invocation.

Set `outputDir`, `cmakeExecutable`, `generator`, `cmakeArguments`,
`cmakeBuildArguments`, and `buildTimeoutMinutes` to customize the build.
`-Plibfdx.desktopCPP.generator=...` also selects the generator. An empty generator
uses the [desktop backend's host default](../../backends/desktop_cpp/README.md).
Debug generation includes Java stack traces and source locations; release disables
them. `debugInformation` overrides that choice for both configurations. The build
uses `sourceLayout = "PACKAGE_DIRECTORIES"` by default to keep native object
filenames short; `sourceLayout.set("PACKAGE_FILENAME")` selects flat package filenames.
The build task lets CMake check its native inputs on each invocation; unchanged Java inputs
do not require regeneration. Use JDK 25 and the backend's documented native tools.

`desktopCPP.sourceSet` selects the Java source set used for application classes,
runtime dependencies, and shared assets. It defaults to `main`. The
[native test project](../../../tests/platform/desktop_native/build.gradle.kts)
defines separate OpenGL and Vulkan launchers in that source set.

## Bitmap Fonts

`bitmapFont("name")` creates a named source-asset generation task:

```kotlin
libfdx {
    bitmapFont("ui_24") {
        sourceFile.set(layout.projectDirectory.file("assets/font/ui.ttf"))
        outputDir.set(layout.projectDirectory.dir("assets"))
        assetPath.set("font/bitmap")
        size.set(24)
        maxTextureSize.set(512)
    }
}
```

Font generation is explicit; it does not run as a side effect of every
platform build. The project owns the generated assets and decides when to
commit or package them.

## Local web serving

Use one `web` block in the launcher module. Web applications require a browser
with WebAssembly GC support. WebGL and WebGPU can share one compiled game.
The launcher selects the graphics provider at startup.

```kotlin
libfdx {
    web {
        mainClass.set("example.GameWebLauncher")
        target("webgl") {}
        target("webgpu") {
            defaultPath.set("/?graphics=webgpu")
        }
    }
}
```

With these targets, run `libfdx_web_webgl_run` or `libfdx_web_webgpu_run`.
Without named targets use `libfdx_web_build` and `libfdx_web_run`. The default
output is `build/dist/web/webapp`. The plugin enables TeaVM async support so
WebGPU readback can suspend while the browser maps a buffer. Applications
with no reachable suspending methods can set `asyncEnabled.set(false)`.

### Migrating existing web projects

Upgrade the plugin and backend together. Merge the old `js` and `wasm`
blocks into `web`, keep one launcher with the renderer selection logic,
and change both `libfdx_web_js_` and `libfdx_web_wasm_` task prefixes to
`libfdx_web_`. Update scripts that read the old output directories.
Java build integrations use `WebBuilder.create()` in place of the former
runtime factories. Remove calls to `WebApp.Builder.wasm(...)`, `WebApp.isWasm()`
and `WebBuildResult.getTarget()`. Use `getTargetFile()` for the compiled file.

### Startup and native dependencies

Generated `index.html` uses TeaVM's companion runtime to load the application
and call its entry point. The Java web backend then
loads `scripts/fdx.js` and initializes `scripts/fdx.wasm` asynchronously before
creating preload or game listeners. The asset inventory (including shared
classpath assets) and native compiler cache identity are embedded during TeaVM
compilation. Rebuild the application when those inputs change. The backend
resolves runtime and asset paths relative to the page, so the complete generated
directory can be served from a subdirectory.

The default asset loaders use browser workers for image decoding and mipmap
generation when available. Games need no worker configuration or separate
script deployment. The backend build runs `:libfdx:backends:web:compileWebWorkers`
with `WebBuilder` to package the preparation and optional model LOD scripts.
TeaVM embeds the scripts used by the application. If a browser cannot start
an asset worker, loading falls back to the application thread.

The packager copies public `.js` and `.wasm` files from runtime JARs that
contain WebAssembly into `scripts/`, preserving their paths. Each library
owns its startup. On first WebGPU use, the provider calls `JWebGPULoader.init`
and jWebGPU loads its native files relative to the page. WebGL starts without
fetching jWebGPU. Custom HTML only needs the TeaVM application startup.

For shared memory, select jWebGPU's `wasm-shared` classifier in place of
its standalone runtime. On first WebGPU use, the shared runtime reserves
its own regions in the running game's memory. Direct buffers allocated before
initialization remain valid. No extra game code or TeaVM property is needed.
Standalone builds keep separate storage.

Use ordinary runtime dependencies when the game supplies its own native
JARs. The libFDX WebGPU provider supplies `wasm-standalone` by default. To override
that default or build both distributions in one project, a web target can call
`replaceRuntime(original, selected, output)` with two file collections and
a distinct output directory. Both targets reuse the same compiled game.
Only the native runtime files change. For local composites, keep
the classifier selector on the `webgpu-web` substitution. Gradle builds the
selected native dependency from the included jWebGPU web binding.

The current web binding borrows positioned direct buffers for queue writes
and mapped reads. With a common heap, it passes offsets into the original
buffer. With separate heaps, it passes typed views. The GPU transfer and
the mapped-range copy into the destination still occur. Heap buffers and
uploads that need padding can still require staging.

The [web test targets](../../../tests/platform/web/build.gradle.kts) use
published dependencies by default. Run
`:tests:platform:web:libfdx_web_tests_webgpu_shared_build` to package
the same test application with the shared host in
`tests/platform/web/build/dist/web-shared/webapp`. The default
`libfdx_web_tests_webgpu_build` task uses `wasm-standalone`.

The Java web backend owns the startup/runtime error overlay and its styling.
Failures that prevent the application from starting are reported
by the browser console.

The local web runner serves files with bounded buffers and supports GET, HEAD,
and single HTTP byte ranges. This allows deferred assets and streamed audio to
request small slices without loading whole files into the server. Unsatisfiable
ranges return 416; multiple ranges are ignored and receive a full response.
See [file input](../../framework/files/README.md) for the runtime contract and
browser startup exclusions.

## Shaders

The `shaders` block configures the WGSL source directory, default portability
profile, and validation report. Shader authoring and provider translation are
described in [Shaders](../../../docs/SHADERS.md).

Exact extension properties and generated task behavior are defined by
`LibfdxExtension.kt` and `LibfdxGradlePlugin.kt`. Add focused plugin tests when
changing the public DSL or task wiring.
