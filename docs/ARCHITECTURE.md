# libFDX Architecture

This document explains the durable structure of libFDX: who owns each kind of
code, which way dependencies point, and where platform/provider composition
happens. Gradle files are authoritative for the current project, artifact, and
task inventory; Java source is authoritative for package and type placement.

## System Model

libFDX separates portable contracts from selectable implementations:

```text
application code
  -> high-level framework features (assets, 2D, 3D, UI)
     -> provider-neutral runtime and graphics APIs
        -> small foundation contracts

launcher
  -> platform backend
  -> selected graphics/network providers
```

Arrows mean "depends on." Application code may use high-level or low-level
portable APIs, but those APIs never depend back on a concrete backend or
provider. The launcher is the composition boundary.

The backend constructs the typed `Fdx` root and passes it to
`ApplicationListener.create(Fdx)`. `Fdx` contains backend-owned runtime roots
such as application, displays, graphics, input, files, storage, networking, audio, and
logging. Application-owned objects—including asset managers, batches, UI roots,
and application state—are constructed explicitly.

## Repository Ownership

| Folder | Responsibility |
| --- | --- |
| `libfdx/framework/` | Portable contracts, high-level rendering and UI, and separately packaged graphics providers. |
| `libfdx/extensions/` | Opt-in feature families and providers for services such as audio and networking. |
| `libfdx/backends/` | Platform lifecycle, windows/views, input/files, and provider attachment. |
| `libfdx/tools/` | Build-time tools, Gradle integration, and project generation. |
| `tests/` | Shared executable scenarios and platform runners. |
| `samples/` | Applications with shared game code and platform launchers. |
| `benchmark/` | Shared benchmark cases and platform runners. |
| `docs/` | Small cross-module design and domain guides. |

Repository-only tests, samples, and benchmarks remain outside published
framework code.

Framework modules use the shortest stable path that expresses ownership.
Provider families normally keep shared implementation in `core` and native or
platform integration below `platform`. Backends use a concrete platform name.
Samples and tests separate shared logic from platform launchers.

```text
libfdx/framework/<feature>
libfdx/framework/providers/graphics/<provider>/core
libfdx/framework/providers/graphics/<provider>/platform/<variant>
libfdx/extensions/<domain>/<provider>/core
libfdx/extensions/<domain>/<provider>/platform/<variant>
libfdx/backends/<platform>
samples/<category>/<sample>/{core,platform/...}
```

Create a variant module only when it represents a real implementation or
packaging choice. Folder names such as `framework`, `extensions`, `jni`, and
`ffm` describe repository ownership; they do not automatically become Java
package segments.

## Dependency Direction

Foundation modules contain small, provider-neutral contracts such as disposal,
errors, logging, futures, math, JSON, and reusable collections. Runtime-facing
application, display, input, file, storage, and networking APIs depend only on
portable lower layers.

Common graphics owns contexts, devices, resources, frames, descriptors, and
command recording. It does not depend on 2D, 3D, UI, a graphics provider, or a
backend. Higher-level rendering and UI modules build on common graphics.

The [particle extension](../libfdx/extensions/graphics/particles/core/README.md)
shares volume and solid rendering through common graphics. Its 2D and 3D
emitters depend on G2D and G3D independently. Sprite batches and billboards
remain available in the framework without particles.

Source data and provider resources remain separate ownership domains. For
example, decoded image data is not a texture; a loader that creates a GPU
resource belongs in a module that already depends on graphics.

Portable audio contracts separate immutable PCM from device sounds and bounded
playback voices. Backends own optional audio services; applications own sounds,
streamed music, mixers, and their asset scopes. Audio providers and decoding integration remain optional
extensions. See [audio ownership and playback](../libfdx/framework/audio/README.md).

The [Tiled extension](../libfdx/extensions/tiled/core/README.md) owns 2D map
loading and data. Its optional rendering module binds textures and draws through
a borrowed G2D batch. Plain G2D and UI Kit have no map dependency.

Optional application features remain application-owned and opt-in. They may
depend on the portable framework contracts their APIs require, but libFDX does
not depend back on application-specific architecture.

## Backends And Providers

A backend owns application lifecycle and platform integration. A provider
implements a capability such as a graphics API or network transport.
Backends attach compatible providers through provider-neutral setup contracts.

Graphics providers are part of the framework. Each provider depends on
common graphics and ships separately. Applications can use the portable
graphics, G2D, G3D and UI Kit APIs without selecting a provider until they
compose a platform launcher.

Dependencies determine which providers are available; launcher configuration
chooses the active provider. Selection must be explicit when more than one
compatible provider is available, and unsupported combinations fail clearly.
Provider changes normally require application restart.

On the web, selecting WebGPU also supplies WebGL as a startup fallback. The backend
tries it once if WebGPU initialization fails. Preload and application listeners
receive the ready attachment's actual provider ID and device capabilities. Device
loss after startup follows the selected provider's normal lifecycle.

Portable code uses common handles. Advanced access checks `providerId()` and
uses typed `as()` access only inside the owning resource lifetime. Matching
provider IDs alone do not prove that two resources share a compatible native
device or resource domain.

WGSL is the portable shader-language boundary. Applications may author it
directly or compile typed shader graphs to canonical WGSL; providers either
consume WGSL or translate it while creating shader modules. See
[Shaders](SHADERS.md).

The framework owns shader graph core and runtime under
`libfdx/framework/shader-graph`. Core compiles semantic graphs to canonical
WGSL and complete shader interfaces. Runtime resolves a technique pass
through the common `ShaderProvider` contract. Standard G3D PBR uses this
runtime. Graphics providers consume ordinary shader artifacts and remain
independent of graph classes.

The G2D and G3D technique adapters and the UI Kit editor remain optional
under `libfdx/extensions/graphics/shader-graph`.

One versioned `.fdxgraph` owns required semantics plus optional editor state and
an optional compiled cache. Runtime loading selects an exact embedded entry or
compiles the semantics in memory; no dedicated build/package module or
companion shader artifacts are required.

The optional UI Kit shader editor uses graph core and UI Kit for authoring and
portable G3D for its built-in surface preview. It owns the preview models and GPU
resources. The desktop editor tool owns file selection, persistence, and window setup.
Graph core, runtime, standard PBR, and providers can all run independently of the editor. Frame/pass
scheduling remains in renderers and render graphs rather than shader nodes or
techniques.

## Runtime And Resource Ownership

Runtime creates and runs applications, presentation areas, input, files,
storage, and networking. Graphics owns GPU work. A `Display` and its
`GraphicsContext` therefore have related but distinct lifetimes.

Persistent resources belong to the device/resource domain that created them.
Frame, framebuffer, encoder, attachment, and pass views are borrowed from the
active frame and never survive it. Complete lifecycle and failure rules are in
[Common API](COMMON_API.md).

## Build And Publication

The `io.github.libfdx` Gradle plugin owns build DSL and Gradle task wiring. Font
generation, shader validation, web application generation, and native project
generation remain owned by their tool or backend modules. Those modules expose
command-line entry points that plugin tasks invoke without moving their
implementation classes into the plugin.

Framework, backend, tool, and Gradle plugin modules are published as separate
artifacts. Exact versions, project topology, publication coordinates, and task
names are defined by Gradle source.

## Package organization

Public packages start with `io.github.libfdx`. Group related types under the
module that owns their feature. Keep the root small and use a short lowercase
topic name when a family has its own vocabulary and callers. A package can span
artifacts. For example, G3D provides frustum culling in `graphics.g3d.culling`
and the [visibility extension](../libfdx/extensions/graphics/visibility/README.md)
adds occlusion and instance range selection in the same package.
Use the same rule for smaller modules. In Camera, projection and camera state
stay at the root, viewport layouts and strategies live in `viewport`, and
input and motion controllers live in `controller`.

Keep collaborating implementation classes together when they share
package-private state. Avoid catch-all packages such as `misc`, packages
for individual classes and public signatures that expose `internal` types.
Source and generated Javadocs define the exact type locations.

Run `./gradlew check_package_layout` to verify Java package paths in libFDX
and catch new classes at the `graphics.g3d` root or misplaced viewport types
at the `graphics.camera` root. This also runs with
`test_jvm`. Review topic choice alongside the code.

## Invariants

- One portable concept has one owning module and one public type family.
- Portable framework modules depend on foundation contracts and remain
  independent of concrete providers and backends.
- `Fdx` remains finite, typed, and backend-owned.
- Application-owned features remain explicit and optional.
- Providers are selected at setup boundaries and expose advanced access
  explicitly.
- Backend/provider setup may carry native handles; ordinary game APIs do not.
- Resources respect owner, resource-domain, frame, and disposal lifetimes.
- Hot paths use reusable or bounded storage rather than steady-state Java
  allocation.
- Exact inventories live in source/build metadata; this document changes only
  when a durable ownership or dependency rule changes.
