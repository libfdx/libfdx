plugins {
    id("io.github.libfdx")
}

java {
    sourceCompatibility = JavaVersion.toVersion(25)
    targetCompatibility = JavaVersion.toVersion(25)
}

base {
    archivesName.set("sample_platformer_desktop")
}

val sampleProjectPath = project.path.substringBefore(":platform:")
val sampleRoot = layout.projectDirectory.dir("../..")
val appAssets = sampleRoot.dir("assets")

sourceSets.main {
    resources.srcDir(appAssets)
}

dependencies {
    implementation(project("$sampleProjectPath:core"))
    implementation(project(":libfdx:framework:application"))
    implementation(project(":libfdx:framework:display"))
    implementation(project(":libfdx:framework:providers:graphics:d3d12:core"))
    implementation(project(":libfdx:framework:providers:graphics:wgpu:core"))
    implementation(project(":libfdx:backends:desktop"))
    implementation(project(":libfdx:extensions:audio:openal"))
    runtimeOnly(project(":libfdx:framework:providers:graphics:gl:platform:desktop"))
    runtimeOnly(project(":libfdx:framework:providers:graphics:vulkan:platform:desktop"))
    runtimeOnly(project(":libfdx:framework:providers:graphics:wgpu:platform:desktop_ffm"))
}

libfdx {
    assets(appAssets)

    desktopJvm {
        mainClass.set("io.github.libfdx.samples.g2d.platformer.desktop.PlatformerDesktopLauncher")
        workingDir.set(sampleRoot)
        forwardSystemProperty("libfdx.sample.exitAfterFrames")
        forwardSystemProperty("libfdx.sample.capture")
        forwardSystemProperty("libfdx.sample.captureFrame")
        forwardSystemProperty("libfdx.sample.maximized")
        forwardSystemProperty("libfdx.sample.visible")
        forwardSystemProperty("libfdx.sample.audio")
        target("gl") {
            displayName.set("GL")
            systemProperty("libfdx.sample.graphics", "gl")
            systemProperty("libfdx.sample.graphicsLabel", "GL")
            launchProperty("graphics", "gl")
            launchProperty("graphicsLabel", "GL")
            buildDescription.set("Builds the platformer desktop GL release jar.")
            runDescription.set("Runs the platformer desktop sample with GL.")
        }
        target("wgpu") {
            displayName.set("WGPU")
            systemProperty("libfdx.sample.graphics", "wgpu")
            systemProperty("libfdx.sample.graphicsLabel", "WGPU")
            launchProperty("graphics", "wgpu")
            launchProperty("graphicsLabel", "WGPU")
            buildDescription.set("Builds the platformer desktop WGPU release jar.")
            runDescription.set("Runs the platformer desktop sample with WGPU.")
        }
        target("vulkan") {
            displayName.set("Vulkan")
            systemProperty("libfdx.sample.graphics", "vulkan")
            systemProperty("libfdx.sample.graphicsLabel", "Vulkan")
            launchProperty("graphics", "vulkan")
            launchProperty("graphicsLabel", "Vulkan")
            buildDescription.set("Builds the platformer desktop Vulkan release jar.")
            runDescription.set("Runs the platformer desktop sample with Vulkan.")
        }
        target("d3d12") {
            displayName.set("Direct3D 12")
            systemProperty("libfdx.sample.graphics", "d3d12")
            systemProperty("libfdx.sample.graphicsLabel", "Direct3D 12")
            launchProperty("graphics", "d3d12")
            launchProperty("graphicsLabel", "Direct3D 12")
            buildDescription.set("Builds the platformer desktop Direct3D 12 release jar.")
            runDescription.set("Runs the platformer desktop sample with Direct3D 12 on Windows.")
        }
    }
}
