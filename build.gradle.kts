import org.gradle.api.publish.maven.tasks.PublishToMavenRepository
import org.gradle.api.tasks.bundling.Jar
import org.gradle.api.tasks.javadoc.Javadoc
import org.gradle.external.javadoc.StandardJavadocDocletOptions

plugins {
    id("base")
    alias(libs.plugins.easyPublishing)
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
}

tasks.register<Exec>("test_ci_gradle") {
    group = "verification"
    description = "Tests the CI Gradle retry policy with a local wrapper and simulated network errors."
    commandLine("bash", ".github/scripts/test-gradle.sh")
}

val checkPackageLayout = tasks.register("check_package_layout") {
    group = "verification"
    description = "Checks libFDX Java package paths and the g3d and camera package rules."
    val sources = fileTree("libfdx") {
        include("**/src/*/java/**/*.java")
        exclude("**/build/**", "**/module-info.java")
    }
    inputs.files(sources).withPathSensitivity(PathSensitivity.RELATIVE)
    doLast {
        val sourceRoot = Regex("""^.*/src/[^/]+/java/""")
        val declaration = Regex("""^\s*package\s+([\w.]+)\s*;""")
        val problems = mutableListOf<String>()
        for (source in sources) {
            val expected = source.invariantSeparatorsPath
                .replaceFirst(sourceRoot, "")
                .substringBeforeLast('/', "").replace('/', '.')
            val actual = source.useLines { lines ->
                lines.firstNotNullOfOrNull { declaration.find(it)?.groupValues?.get(1) }
            }
            if (actual != expected) {
                problems.add("$source should declare package $expected")
            } else if (actual == "io.github.libfdx.graphics.g3d" && source.name != "package-info.java") {
                problems.add("$source belongs in a g3d topic subpackage")
            } else if (actual == "io.github.libfdx.graphics.camera" && "Viewport" in source.nameWithoutExtension) {
                problems.add("$source belongs in graphics.camera.viewport")
            }
        }
        check(problems.isEmpty()) { problems.sorted().joinToString("\n") }
    }
}

tasks.named("check") {
    dependsOn(checkPackageLayout)
}

// Platform adapters have their own toolchains and launch tasks.
val jvmTestProjects = project(":libfdx:framework").subprojects +
    project(":libfdx:extensions").subprojects +
    project(":libfdx:backends").subprojects.filter {
        it.name.startsWith("desktop") || it.name.endsWith("_shared")
    }

tasks.register("test_jvm") {
    group = "verification"
    dependsOn(checkPackageLayout)
    description = "Runs framework, extension and desktop JVM tests without the GPU lifecycle suite."
    // Use task paths so Gradle discovers the suites even with configuration on demand.
    val suites = jvmTestProjects
        .filter { ":platform:" !in it.path && it.file("src/test").isDirectory }
        .map { "${it.path}:test" }
    check(suites.isNotEmpty()) { "No libFDX JVM test suites found" }
    // The Kotlin DSL needs each parent classloader before Gradle evaluates a nested project on demand.
    jvmTestProjects.flatMap { generateSequence(it.parent) { parent -> parent.parent } }
        .distinct()
        .sortedBy { it.depth }
        .filter { it != rootProject }
        .forEach { rootProject.evaluationDependsOn(it.path) }
    dependsOn(suites)
}

listOf("desktop", "android", "web").forEach { platform ->
    tasks.register("validate_${platform}_graphics") {
        group = "verification"
        description = "Runs every test across the $platform graphics matrix and produces a checklist."
        dependsOn(":tests:platform:$platform:validate_${platform}_graphics")
    }
}

System.getProperty("libfdx.compositeBuildDir")
    ?.trim()
    ?.takeIf { it.isNotEmpty() }
    ?.let { isolatedRootPath ->
        val isolatedRoot = file(isolatedRootPath)
        allprojects {
            if(path != ":libfdx:framework:fdx:fdx-build") {
                val relativeProjectPath = if(path == ":") "root"
                else path.removePrefix(":").replace(':', '/')
                layout.buildDirectory.set(isolatedRoot.resolve(relativeProjectPath))
            }
        }
    }

val libfdxGroup = libs.versions.libfdxGroup.get()
val libfdxVersion = libs.versions.libfdxRelease.get()
val checkoutSnapshot = providers.exec {
    workingDir(rootDir)
    commandLine("git", "rev-parse", "HEAD")
}.standardOutput.asText.map { "${it.trim().take(7)}-SNAPSHOT" }

val libfdxPublishableProjectPaths = listOf(
    ":libfdx:framework:math",
    ":libfdx:framework:json",
    ":libfdx:framework:collections",
    ":libfdx:framework:fdx:core",
    ":libfdx:framework:fdx:platform:shared",
    ":libfdx:framework:fdx:platform:desktop",
    ":libfdx:framework:fdx:platform:android",
    ":libfdx:framework:fdx:platform:web",
    ":libfdx:framework:application",
    ":libfdx:framework:audio",
    ":libfdx:framework:maps",
    ":libfdx:framework:display",
    ":libfdx:framework:files",
    ":libfdx:framework:input",
    ":libfdx:framework:net",
    ":libfdx:framework:storage",
    ":libfdx:framework:assets:manager",
    ":libfdx:framework:assets:loaders",
    ":libfdx:framework:graphics",
    ":libfdx:framework:camera",
    ":libfdx:framework:g2d",
    ":libfdx:framework:g3d",
    ":libfdx:framework:ui-kit",
    ":libfdx:extensions:scenario_validator:core",
    ":libfdx:extensions:scenario_validator:ui-kit",
    ":libfdx:tools:font",
    ":libfdx:tools:texturepacker",
    ":libfdx:tools:ibl",
    ":libfdx:tools:impostor",
    ":libfdx:extensions:audio:loaders",
    ":libfdx:extensions:audio:openal",
    ":libfdx:extensions:audio:web",
    ":libfdx:extensions:maps:tiled",
    ":libfdx:extensions:maps:streaming",
    ":libfdx:extensions:graphics:effects",
    ":libfdx:extensions:graphics:water",
    ":libfdx:tools:shader",
    ":libfdx:extensions:graphics:gl:core",
    ":libfdx:extensions:graphics:gl:platform:desktop",
    ":libfdx:extensions:graphics:gl:platform:desktop_c",
    ":libfdx:extensions:graphics:gl:platform:desktop_cpp",
    ":libfdx:extensions:graphics:gl:platform:web",
    ":libfdx:extensions:graphics:vulkan:core",
    ":libfdx:extensions:graphics:vulkan:platform:desktop",
    ":libfdx:extensions:graphics:vulkan:platform:desktop_c",
    ":libfdx:extensions:graphics:vulkan:platform:desktop_cpp",
    ":libfdx:extensions:graphics:vulkan:platform:android_jni",
    ":libfdx:extensions:graphics:d3d12:core",
    ":libfdx:extensions:graphics:wgpu:core",
    ":libfdx:extensions:graphics:wgpu:platform:desktop_jni",
    ":libfdx:extensions:graphics:wgpu:platform:desktop_ffm",
    ":libfdx:extensions:graphics:wgpu:platform:android_jni",
    ":libfdx:extensions:graphics:wgpu:platform:web",
    ":libfdx:extensions:graphics:shader-graph:core",
    ":libfdx:extensions:graphics:shader-graph:runtime",
    ":libfdx:extensions:graphics:shader-graph:g2d",
    ":libfdx:extensions:graphics:shader-graph:g3d",
    ":libfdx:extensions:graphics:shader-graph:ui-kit",
    ":libfdx:extensions:net:webrtc:core",
    ":libfdx:extensions:net:webrtc:signaling_server",
    ":libfdx:extensions:net:webrtc:platform:desktop_jni",
    ":libfdx:extensions:net:webrtc:platform:web",
    ":libfdx:extensions:net:webrtc:platform:android_jni",
    ":libfdx:backends:desktop",
    ":libfdx:backends:desktop_c",
    ":libfdx:backends:desktop_cpp",
    ":libfdx:backends:ios_c",
    ":libfdx:backends:psp",
    ":libfdx:backends:android",
    ":libfdx:backends:web",
    ":libfdx:backends:c_shared",
    ":libfdx:backends:cpp_shared"
)

easyPublishing {
    modules(libfdxPublishableProjectPaths)
    groupId.set(libfdxGroup)
    releaseVersion.set(libfdxVersion)
    snapshotVersion.set(providers.gradleProperty("libfdxSnapshot").orElse(checkoutSnapshot))

    snapshotRepositoryUrl.set("https://central.sonatype.com/repository/maven-snapshots/")
    releaseRepositoryUrl.set("https://central.sonatype.com")
    username.set(providers.environmentVariable("CENTRAL_PORTAL_USERNAME"))
    password.set(providers.environmentVariable("CENTRAL_PORTAL_PASSWORD"))
    signingKey.set(providers.environmentVariable("SIGNING_KEY"))
    signingPassword.set(providers.environmentVariable("SIGNING_PASSWORD"))
    automaticRelease.set(
        providers.environmentVariable("CENTRAL_PUBLISHING_TYPE")
            .map { it.equals("AUTOMATIC", ignoreCase = true) }
            .orElse(false)
    )

    pomName.set("libFDX")
    pomDescription.set("A modular, cross-platform Java framework for games and interactive applications.")
    projectUrl.set("https://github.com/libfdx/libfdx")
    developerId.set("Xpe")
    developerName.set("Natan")
    scmUrl.set("https://github.com/libfdx/libfdx")
    scmConnection.set("scm:git:https://github.com/libfdx/libfdx.git")
    scmDeveloperConnection.set("scm:git:ssh://git@github.com/libfdx/libfdx.git")

    nestedBuild("gradle-plugin") {
        directory.set(layout.projectDirectory.dir("libfdx/tools/gradle-plugin"))
    }
}

allprojects {
    version = libfdxVersion

    tasks.withType<Javadoc>().configureEach {
        (options as StandardJavadocDocletOptions).addBooleanOption("-no-fonts", true)
    }

    tasks.withType<Jar>().matching { it.name == "sourcesJar" }.configureEach {
        // Compiled native libraries belong in runtime artifacts, not source archives.
        exclude("**/*.dll", "**/*.so", "**/*.dylib", "**/*.lib", "**/*.a", "**/*.wasm")
    }

    repositories {
        google {
            content {
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.google.android")
                includeGroup("com.google.testing.platform")
            }
        }
        mavenCentral {
            mavenContent { releasesOnly() }
        }
        maven {
            url = uri("https://teavm.org/maven/repository")
            content { includeVersionByRegex("org\\.teavm(\\..*)?", ".+", ".+-.*") }
        }
        maven {
            url = uri("https://central.sonatype.com/repository/maven-snapshots/")
            mavenContent { snapshotsOnly() }
        }
    }

    configurations.configureEach {
        // Check for updates every sync
        resolutionStrategy.cacheChangingModulesFor(0, "seconds")
    }
}

fun runtimeFdxHostNativeTaskPath(): String {
    val os = System.getProperty("os.name").lowercase()
    return when {
        os.contains("windows") -> ":libfdx:framework:fdx:platform:desktop:generate_runtime_fdx_windows_native"
        os.contains("linux") -> ":libfdx:framework:fdx:platform:desktop:generate_runtime_fdx_linux_native"
        os.contains("mac") || os.contains("darwin") -> ":libfdx:framework:fdx:platform:desktop:generate_runtime_fdx_macos_native"
        else -> throw GradleException("Unsupported host OS for runtime fdx native artifacts: ${System.getProperty("os.name")}")
    }
}

val nativeArtifactTaskPaths = listOf(
    runtimeFdxHostNativeTaskPath(),
    ":libfdx:framework:fdx:platform:web:generate_runtime_fdx_web_native",
    ":libfdx:framework:fdx:platform:android:assembleRelease",
    ":libfdx:backends:android:assembleRelease",
    ":libfdx:extensions:graphics:vulkan:platform:android_jni:assembleRelease",
    ":libfdx:extensions:graphics:wgpu:platform:android_jni:assembleRelease",
    ":libfdx:extensions:net:webrtc:platform:android_jni:assembleRelease"
)

tasks.register("libfdx_build_native_artifacts") {
    group = "libfdx native"
    description = "Builds native artifacts using prebuilt fdx-natives dependency packages."
    dependsOn(nativeArtifactTaskPaths)
}

tasks.register("libfdx_build_native_artifacts_prebuilt") {
    group = "libfdx native"
    description = "Builds native artifacts using prebuilt fdx-natives dependency packages."
    dependsOn(nativeArtifactTaskPaths)
}

tasks.register("libfdx_build_windows_native_artifact_prebuilt") {
    group = "libfdx native"
    description = "Builds the Windows runtime fdx native artifact using prebuilt fdx-natives dependency packages."
    dependsOn(":libfdx:framework:fdx:platform:desktop:generate_runtime_fdx_windows_native_prebuilt")
}

tasks.register("libfdx_build_linux_native_artifact_prebuilt") {
    group = "libfdx native"
    description = "Builds the Linux runtime fdx native artifact using prebuilt fdx-natives dependency packages."
    dependsOn(":libfdx:framework:fdx:platform:desktop:generate_runtime_fdx_linux_native_prebuilt")
}

tasks.register("libfdx_build_macos_native_artifact_prebuilt") {
    group = "libfdx native"
    description = "Builds the macOS runtime fdx native artifact for the current runner using prebuilt fdx-natives dependency packages."
    dependsOn(":libfdx:framework:fdx:platform:desktop:generate_runtime_fdx_macos_native_prebuilt")
}

tasks.register("libfdx_build_web_native_artifacts_prebuilt") {
    group = "libfdx native"
    description = "Builds web runtime fdx native artifacts using prebuilt fdx-natives dependency packages."
    dependsOn(":libfdx:framework:fdx:platform:web:generate_runtime_fdx_web_native_prebuilt")
}

tasks.register("libfdx_build_android_native_artifacts_prebuilt") {
    group = "libfdx native"
    description = "Builds Android native/library artifacts using prebuilt fdx-natives dependency packages for runtime fdx."
    dependsOn(
        ":libfdx:framework:fdx:platform:android:assemble_runtime_fdx_android_release_prebuilt",
        ":libfdx:backends:android:assembleRelease",
        ":libfdx:extensions:graphics:vulkan:platform:android_jni:assembleRelease",
        ":libfdx:extensions:graphics:wgpu:platform:android_jni:assembleRelease",
        ":libfdx:extensions:net:webrtc:platform:android_jni:assembleRelease"
    )
}

tasks.register("printFdxVersion") {
    group = "help"
    description = "Prints the libFDX version from the version catalog."
    doLast {
        println(libfdxVersion)
    }
}

tasks.register("benchmark_desktop") {
    group = "benchmark"
    description = "Runs the full desktop JVM benchmark suite and generates Markdown reports."
    dependsOn(":benchmark:platform:desktop:benchmark_desktop")
}

listOf("c", "cpp", "native").forEach { runtime ->
    listOf("debug", "release").forEach { mode ->
        tasks.register("benchmark_desktop_${runtime}_$mode") {
            group = "benchmark"
            description = "Runs the desktop_$runtime $mode benchmark suite and generates Markdown reports."
            dependsOn(":benchmark:platform:desktop_native:benchmark_desktop_${runtime}_$mode")
        }
    }
}

data class PagesSample(val category: String, val slug: String, val title: String, val runtimeSelector: Boolean = false) {
    val path get() = "$category/$slug"
    val webProject get() = ":samples:$category:$slug:platform:web"
}

val pagesSamples = listOf(
    PagesSample("2d", "sprite-movement", "Sprite Movement", runtimeSelector = true),
    PagesSample("2d", "platformer", "Platformer", runtimeSelector = true),
    PagesSample("3d", "cedar-inlet", "Cedar Inlet")
)
val pagesStagingDir = layout.buildDirectory.dir("pages")

tasks.register<Sync>("stage_pages") {
    group = "publishing"
    description = "Builds and stages hosted web outputs under build/pages."
    into(pagesStagingDir)
    pagesWebapp(
        projectPath = ":libfdx:tools:project-generator:platform:web",
        buildTaskName = "project_generator_webgpu_wasm_build",
        webappPath = "dist/webgpu-wasm/webapp",
        pagesPath = "project-generator"
    )
    pagesWebapp(
        projectPath = ":tests:platform:web",
        buildTaskName = "libfdx_web_js_tests_webgl_build",
        webappPath = "dist/web-js/webapp",
        pagesPath = "tests/webgl-js"
    )
    pagesWebapp(
        projectPath = ":tests:platform:web",
        buildTaskName = "libfdx_web_wasm_tests_webgl_build",
        webappPath = "dist/web-wasm/webapp",
        pagesPath = "tests/webgl-wasm"
    )
    pagesWebapp(
        projectPath = ":tests:platform:web",
        buildTaskName = "libfdx_web_js_tests_webgpu_build",
        webappPath = "dist/web-js/webapp",
        pagesPath = "tests/webgpu-js"
    )
    for (sample in pagesSamples) {
        val root = "samples/${sample.path}"
        val web = sample.webProject
        if (sample.runtimeSelector) {
            pagesWebapp(web, "libfdx_web_js_webgl_build", "dist/web-js/webapp", "$root/webgl-js")
            pagesWebapp(web, "libfdx_web_wasm_webgl_build", "dist/web-wasm/webapp", "$root/webgl-wasm")
            pagesWebapp(web, "libfdx_web_js_webgpu_build", "dist/web-js/webapp", "$root/webgpu-js")
        } else {
            pagesWebapp(web, "libfdx_web_js_webgl_build", "dist/web-js/webapp", root)
        }
    }
    doLast {
        val root = pagesStagingDir.get().asFile
        writeSelectorPage(
            root.resolve("tests/index.html"),
            "Tests",
            listOf(
                "WebGL JS" to "webgl-js/",
                "WebGL Wasm" to "webgl-wasm/",
                "WebGPU JS" to "webgpu-js/?graphics=webgpu"
            )
        )
        writeSelectorPage(
            root.resolve("samples/index.html"), "Samples",
            pagesSamples.map { it.title to "${it.path}/" }, "Choose a sample to play."
        )
        for ((category, samples) in pagesSamples.groupBy { it.category }) {
            writeSelectorPage(
                root.resolve("samples/$category/index.html"), "${category.uppercase()} Samples",
                samples.map { it.title to "${it.slug}/" }, "Choose a sample to play."
            )
        }
        for (sample in pagesSamples.filter { it.runtimeSelector }) {
            writeSelectorPage(
                root.resolve("samples/${sample.path}/index.html"), sample.title,
                listOf(
                    "WebGL JS" to "webgl-js/",
                    "WebGL Wasm" to "webgl-wasm/",
                    "WebGPU JS" to "webgpu-js/?graphics=webgpu"
                )
            )
        }
    }
}

fun Sync.pagesWebapp(
    projectPath: String,
    buildTaskName: String,
    webappPath: String,
    pagesPath: String,
    outputProjectPath: String = projectPath
) {
    dependsOn("$projectPath:$buildTaskName")
    from(project(outputProjectPath).layout.buildDirectory.dir(webappPath)) {
        exclude("webgpu.html")
        into(pagesPath)
    }
}

fun writeSelectorPage(output: File, title: String, links: List<Pair<String, String>>, prompt: String = "Select a web runtime and graphics API.") {
    output.parentFile.mkdirs()
    val linkHtml = links.joinToString("\n") { (label, href) ->
        """        <a href="$href">$label</a>"""
    }
    output.writeText(
        """
        <!doctype html>
        <html lang="en">
          <head>
            <meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <title>libfdx $title</title>
            <style>
              :root { color-scheme: light dark; font-family: Arial, Helvetica, sans-serif; }
              body { margin: 0; min-height: 100vh; display: grid; place-items: center; background: #f6f7f9; color: #1f2328; }
              main { width: min(720px, calc(100% - 48px)); }
              h1 { margin: 0 0 12px; font-size: 3rem; line-height: 1; }
              p { margin: 0 0 24px; font-size: 1.125rem; line-height: 1.6; }
              nav { display: flex; flex-wrap: wrap; gap: 12px; }
              a { color: #0969da; font-weight: 700; text-decoration: none; }
              a:hover, a:focus { text-decoration: underline; }
              @media (max-width: 560px) {
                h1 { font-size: 2.25rem; }
              }
              @media (prefers-color-scheme: dark) {
                body { background: #0d1117; color: #f0f6fc; }
                a { color: #58a6ff; }
              }
            </style>
          </head>
          <body>
            <main>
              <h1>$title</h1>
              <p>$prompt</p>
              <nav aria-label="$title">
        $linkHtml
              </nav>
            </main>
          </body>
        </html>
        """.trimIndent(),
        Charsets.UTF_8
    )
}

fun writeRedirectPage(output: File, target: String) {
    output.parentFile.mkdirs()
    val scriptTarget = if ('?' in target) {
        """"$target" + location.hash"""
    } else {
        """"$target" + location.search + location.hash"""
    }
    output.writeText(
        """
        <!doctype html>
        <html lang="en">
          <head>
            <meta charset="utf-8">
            <meta http-equiv="refresh" content="0; url=$target">
            <title>Platformer moved</title>
            <script>location.replace($scriptTarget);</script>
          </head>
          <body>
            <p>This sample moved to <a href="$target">Platformer</a>.</p>
          </body>
        </html>
        """.trimIndent(),
        Charsets.UTF_8
    )
}

gradle.projectsEvaluated {
    val libraryPublishingTasks = libfdxPublishableProjectPaths.flatMap { projectPath ->
        project(projectPath).tasks.withType(PublishToMavenRepository::class.java)
            .matching { it.name.endsWith("ToEasyPublishingRepository") }
            .toList()
    }

    listOf(
        "prepareGradlePluginSnapshot",
        "publishGradlePluginSnapshot",
        "prepareGradlePluginRelease"
    ).forEach { taskName ->
        tasks.named(taskName) {
            dependsOn(libraryPublishingTasks)
        }
    }
}
