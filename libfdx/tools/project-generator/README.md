# libFDX Project Generator

The project generator creates a standalone Gradle project from one of the
repository samples embedded in the generator build. The default **Starter
Project** is a clean application base; the other starting points preserve the
code and assets of their sample.

## Sample and version model

When the generator core is compiled, its build discovers every directory under
`samples/` that owns a `core/build.gradle.kts`. It streams each sample into a ZIP
resource with the code and ready-to-use assets. The sample's top-level `art/`
directory stays in the repository.

[FDX Playground](https://github.com/libfdx/fdx-playground) hosts additional
examples outside the generator. The [Cedar Inlet graphics showcase](https://github.com/libfdx/fdx-playground/tree/master/3d/cedar-inlet)
includes its source art and tools.
You can also [play it in the browser](https://libfdx.github.io/samples/3d/cedar-inlet/).

The desktop generator reads the ZIP locally. The web generator fetches the
selected sample from the same deployment when you choose **Create project**.

By default, the development generator records the first seven hexadecimal characters of the
checked-out libFDX commit followed by `-SNAPSHOT`, for example
`8c99044-SNAPSHOT`. External projects can use that version once the artifacts
are available. Development snapshots expire after 90 days.

The version beside the generator title and on the dependency line can be
selected and copied. Double-click the hash to select it, or triple-click the
version to select the complete dependency version.

A release generator uses the numbered `libfdxRelease` version.

The generator writes its version to `libfdxVersion` in the project's
`gradle.properties`. The `io.github.libfdx` Gradle plugin and the `libfdx`
version in the exported catalog both read that property.

## Project choices

The Starter Project is listed first and selected by default. It lets users set
the Java package before generation. Desktop is the initial platform selection,
and users can select any combination of Desktop, Android, and Web supported
by the sample. Only the selected platform directories are exported.

## Generated layout

The generator copies the selected sample's Java, assets, manifests,
documentation, and Gradle modules. It replaces local libFDX project
dependencies with version catalog aliases derived from the modules' Maven
publications. It adds `settings.gradle.kts`, `build.gradle.kts`,
`gradle.properties`, and `gradle/libs.versions.toml`. It also adds a
`.gitignore` when the sample does not provide one.

`:core`, optional `:editor`, and the selected platform modules are included.
Each launcher module applies `io.github.libfdx` directly and owns the plugin
target configuration for that platform.

Sample Gradle files must own their dependencies and derive their sample root
and sibling project paths from their own project location. Repository-root
build logic must not be required by a copied sample.

## Desktop generator

Run the snapshot-pinned generator:

```powershell
./gradlew :libfdx:tools:project-generator:platform:desktop:project_generator_desktop_gl_run
```

Build the distributable snapshot generator:

```powershell
./gradlew :libfdx:tools:project-generator:platform:desktop:project_generator_desktop_gl_build
```

Build a release-pinned generator:

```powershell
./gradlew --project-prop=libfdx.projectGenerator.release=true :libfdx:tools:project-generator:platform:desktop:project_generator_desktop_gl_build
```

The desktop UI uses the bundled Liberation Sans 2.1.5 TrueType font. Its SIL
Open Font License is packaged beside the font.

## Hosted web generator

The public project generator starts with WebGPU. Build it with

```powershell
./gradlew :libfdx:tools:project-generator:platform:web:project_generator_webgpu_build
```

## Validation

Run the focused generator checks:

```powershell
./gradlew :libfdx:tools:project-generator:core:test_generate_project
./gradlew :libfdx:tools:project-generator:platform:desktop:test_export_project
./gradlew :libfdx:tools:project-generator:platform:web:test_archive_project
```

After an export, validate the copied sample from its generated root, for
example:

```powershell
./gradlew -p <generated-project> :core:classes :platform:desktop:classes
```
