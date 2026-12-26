import org.gradle.api.attributes.java.TargetJvmVersion

plugins {
    id("io.github.libfdx")
}

java {
    sourceCompatibility = JavaVersion.toVersion(25)
    targetCompatibility = JavaVersion.toVersion(25)
}

val glRuntimeClasspath = configurations.create("glRuntimeClasspath") {
    isCanBeConsumed = false
    isCanBeResolved = true
}

val vulkanRuntimeClasspath = configurations.create("vulkanRuntimeClasspath") {
    isCanBeConsumed = false
    isCanBeResolved = true
}

val wgpuRuntimeClasspath = configurations.create("wgpuRuntimeClasspath") {
    isCanBeConsumed = false
    isCanBeResolved = true
    attributes {
        attribute(TargetJvmVersion.TARGET_JVM_VERSION_ATTRIBUTE, 25)
    }
}

base {
    archivesName.set("sample_2d_sprite_movement_desktop")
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

    glRuntimeClasspath(project(":libfdx:framework:providers:graphics:gl:platform:desktop"))
    vulkanRuntimeClasspath(project(":libfdx:framework:providers:graphics:vulkan:platform:desktop"))
    wgpuRuntimeClasspath(project(":libfdx:framework:providers:graphics:wgpu:platform:desktop_ffm"))
}

libfdx {
    assets(appAssets)

    desktopJvm {
        mainClass.set("io.github.libfdx.samples.g2d.spritemovement.desktop.SpriteMovementDesktopLauncher")
        workingDir.set(sampleRoot)
        forwardSystemProperty("libfdx.sample.exitAfterFrames")
        forwardSystemProperty("libfdx.sample.maximized")

        target("gl") {
            displayName.set("GL")
            runtimeClasspath(glRuntimeClasspath)
            systemProperty("libfdx.sample.graphics", "gl")
            systemProperty("libfdx.sample.graphicsLabel", "GL")
            launchProperty("graphics", "gl")
            launchProperty("graphicsLabel", "GL")
            buildDescription.set("Builds the 2D Sprite Movement desktop GL release jar.")
            runDescription.set("Runs the 2D Sprite Movement desktop sample with GL.")
        }
        target("wgpu") {
            displayName.set("WGPU")
            runtimeClasspath(wgpuRuntimeClasspath)
            systemProperty("libfdx.sample.graphics", "wgpu")
            systemProperty("libfdx.sample.graphicsLabel", "WGPU")
            launchProperty("graphics", "wgpu")
            launchProperty("graphicsLabel", "WGPU")
            buildDescription.set("Builds the 2D Sprite Movement desktop WGPU release jar.")
            runDescription.set("Runs the 2D Sprite Movement desktop sample with WGPU.")
        }
        target("vulkan") {
            displayName.set("Vulkan")
            runtimeClasspath(vulkanRuntimeClasspath)
            systemProperty("libfdx.sample.graphics", "vulkan")
            systemProperty("libfdx.sample.graphicsLabel", "Vulkan")
            launchProperty("graphics", "vulkan")
            launchProperty("graphicsLabel", "Vulkan")
            buildDescription.set("Builds the 2D Sprite Movement desktop Vulkan release jar.")
            runDescription.set("Runs the 2D Sprite Movement desktop sample with Vulkan.")
        }
        target("d3d12") {
            displayName.set("Direct3D 12")
            systemProperty("libfdx.sample.graphics", "d3d12")
            systemProperty("libfdx.sample.graphicsLabel", "Direct3D 12")
            launchProperty("graphics", "d3d12")
            launchProperty("graphicsLabel", "Direct3D 12")
            buildDescription.set("Builds the 2D Sprite Movement desktop Direct3D 12 release jar.")
            runDescription.set("Runs the 2D Sprite Movement desktop sample with Direct3D 12 on Windows.")
        }
    }
}
