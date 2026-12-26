<img src="data/libfdx_logo_dark.svg" width="300" />

[![Build](https://github.com/libfdx/libfdx/actions/workflows/workflow_snapshot.yml/badge.svg)](https://github.com/libfdx/libfdx/actions/workflows/workflow_snapshot.yml)
[![Maven Central Version](https://img.shields.io/maven-central/v/io.github.libfdx/fdx)](https://central.sonatype.com/artifact/io.github.libfdx/fdx)
[![Development snapshots](https://img.shields.io/badge/snapshot-commit--based-red)](https://github.com/libfdx/libfdx/actions/workflows/workflow_snapshot.yml)
[![License](https://img.shields.io/badge/license-Apache%202.0-blue)](LICENSE)

> [!WARNING]
> libFDX is in an early stage of development and is not intended for use in
> production projects while it remains a work in progress.

libFDX is a modular Java game framework. Shared game code uses portable APIs;
platform launchers select a backend and optional graphics/network providers.
It is inspired by libGDX, but is a new framework rather than a fork or
compatibility layer.

## Structure

libFDX separates four responsibilities:

1. **Framework modules** define portable runtime, graphics, asset, 2D, 3D, and
   UI APIs.
2. **Extensions** add optional providers and features.
3. **Backends** connect the runtime to desktop, web, Android, and native
   platforms.
4. **Launchers** select the backend/provider stack for one application.

The backend passes a typed `Fdx` runtime root to application code. User-owned
objects such as asset managers, batches, UI roots, and application state remain
explicit rather than becoming global services.

```java
public final class MyGame extends ApplicationAdapter {
    private Fdx fdx;

    @Override
    public void create(Fdx fdx) {
        this.fdx = fdx;
    }

    @Override
    public void render() {
        float deltaTime = fdx.app().deltaTime();
        // Update and render application-owned state.
    }
}
```

See [Architecture](docs/ARCHITECTURE.md) for the dependency model and
[Common API](docs/COMMON_API.md) for cross-cutting lifecycle and ownership
rules.

## Try It

Use JDK 25 and the repository Gradle wrapper. From the repository root on
Windows:

```powershell
.\gradlew.bat :samples:2d:sprite-movement:platform:desktop:libfdx_desktop_jvm_gl_run
```

Hosted tools and demos:

- [Project Generator](https://libfdx.github.io/project-generator/): copies a
  bundled sample into a standalone project pinned to the generator's libFDX
  version.
- [Tests](https://libfdx.github.io/tests/)
- [Browse all hosted samples](https://libfdx.github.io/samples/) or explore the
  [FDX Playground](https://github.com/libfdx/fdx-playground) examples.
  [Play Cedar Inlet](https://libfdx.github.io/samples/3d/cedar-inlet/) or
  [view its source and art](https://github.com/libfdx/fdx-playground/tree/master/3d/cedar-inlet).

For direct Maven or Gradle use, the development version of libFDX and its
Gradle plugin is `<first-seven-commit-characters>-SNAPSHOT`. Generated
development projects use the same version. Sonatype retains development
snapshots for 90 days.

## Guides

- [Testing guide](tests/README.md) covers running the test suite and checking
  rendered frames on desktop, Android, and web.
- [Shaders](docs/SHADERS.md): WGSL authoring and provider translation.
- Run three saved or Java-authored surfaces in a standalone game window, or open
  them in the editor. [Shader graph sample](samples/graphics/shader-graph/)
- [UI Kit](docs/UI_KIT.md): UI ownership, composition, state, and rendering.
- [Gradle plugin](libfdx/tools/gradle-plugin/README.md): project-generation DSL.
- [Project generator](libfdx/tools/project-generator/README.md): bundled-sample
  generation and snapshot/release version pinning.
- [Scenario validator](libfdx/extensions/scenario_validator/README.md): runtime
  validation flows.
- The physics adapters have independent releases. [Box2D](https://github.com/libfdx/fdx-box2d), [Box3D](https://github.com/libfdx/fdx-box3d), and [Jolt](https://github.com/libfdx/fdx-jolt).
- The ImGui adapter provides rendering, input, and viewport integration. [ImGui](https://github.com/libfdx/fdx-imgui).
- [WebRTC](https://github.com/libfdx/fdx-webrtc) includes data channels, a signaling server, and a multiplayer sample for desktop, Android, and web.
- [2D samples](samples/2d/) and [benchmarks](benchmark/README.md): executable
  examples and performance entry points.

## Community
- [Discord](https://discord.gg/CutyWq27Gu)

## Support

If this project is useful to you, consider [sponsoring](https://github.com/sponsors/xpenatan) its development.

libFDX is licensed under the [Apache License 2.0](LICENSE).
