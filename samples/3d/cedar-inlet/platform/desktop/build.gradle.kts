plugins {
    id("io.github.libfdx")
}

val sampleProjectPath = project.path.substringBefore(":platform:")

val sampleRoot = layout.projectDirectory.dir("../..")

val glRuntime = configurations.create("glRuntimeClasspath") { isCanBeConsumed = false }
val vulkanRuntime = configurations.create("vulkanRuntimeClasspath") { isCanBeConsumed = false }
val webGpuRuntime = configurations.create("wgpuRuntimeClasspath") {
    isCanBeConsumed = false
    attributes.attribute(org.gradle.api.attributes.java.TargetJvmVersion.TARGET_JVM_VERSION_ATTRIBUTE, 25)
}

dependencies {
    implementation(project("$sampleProjectPath:core"))
    implementation(project(":libfdx:framework:g3d"))
    implementation(project(":libfdx:backends:desktop"))
    implementation(project(":libfdx:extensions:graphics:wgpu:core"))
    glRuntime(project(":libfdx:extensions:graphics:gl:platform:desktop"))
    vulkanRuntime(project(":libfdx:extensions:graphics:vulkan:platform:desktop"))
    webGpuRuntime(project(":libfdx:extensions:graphics:wgpu:platform:desktop_ffm"))
}

libfdx {
    assets(sampleRoot.dir("assets"))

    desktopJvm {
        mainClass.set("io.github.libfdx.samples.cedarinlet.desktop.CedarInletDesktopLauncher")
        forwardSystemProperty("libfdx.sample.exitAfterFrames")
        target("gl") {
            displayName.set("OpenGL")
            runtimeClasspath(glRuntime)
            systemProperty("libfdx.sample.graphics", "gl")
            launchProperty("graphics", "gl")
        }
        target("vulkan") {
            displayName.set("Vulkan")
            runtimeClasspath(vulkanRuntime)
            systemProperty("libfdx.sample.graphics", "vulkan")
            launchProperty("graphics", "vulkan")
        }
        for (hidden in listOf(false, true)) {
            target(if (hidden) "benchmark_hidden" else "benchmark") {
                displayName.set(if (hidden) "Hidden benchmark (Vulkan)" else "Benchmark (Vulkan)")
                runtimeClasspath(vulkanRuntime)
                systemProperty("libfdx.sample.graphics", "vulkan")
                systemProperty("libfdx.sample.benchmark", "true")
                systemProperty("libfdx.sample.hidden", hidden.toString())
                launchProperty("graphics", "vulkan")
                launchProperty("benchmark", "true")
                launchProperty("hidden", hidden.toString())
            }
        }
        target("wgpu") {
            displayName.set("WebGPU")
            runtimeClasspath(webGpuRuntime)
            systemProperty("libfdx.sample.graphics", "wgpu")
            launchProperty("graphics", "wgpu")
        }
    }
}

// Keep the original task paths available in checkouts with the authoring project.
val art = "$sampleProjectPath:art"
if (findProject(art) != null) {
    listOf(
        "bakeFirImpostors", "bakeShoreDeposits", "bakeWindRipples", "bakeShoreStones",
        "bakeBasinCover", "bakeMeadowGrass", "bakeHeadwall", "bakeCloudVolume",
        "bakeSurfaceHeights", "exportDriftwood", "exportWarehouse", "bakeSurfaceWear",
        "bakeWindowGlass", "bakeWarehouse", "bakeShoreShaders"
    ).forEach { name ->
        tasks.register(name) {
            description = "Forward to the Cedar Inlet art project."
            dependsOn("$art:$name")
        }
    }
}
