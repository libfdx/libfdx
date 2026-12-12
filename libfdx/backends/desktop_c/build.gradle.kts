import org.gradle.api.tasks.Copy

plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("backend_desktop_c")

val runtimeFdxSharedNativeSourceDir = rootProject.layout.projectDirectory.dir("libfdx/framework/fdx/platform/shared/src/main/cpp")
val generatedRuntimeFdxNativeResources = layout.buildDirectory.dir("generated/resources/runtimeFdxNative")

val copyRuntimeFdxDesktopCSources = tasks.register<Copy>("copy_runtime_fdx_desktop_c_sources") {
    group = "libfdx native"
    description = "Copies shared runtime fdx native sources into backend_desktop_c resources."
    from(runtimeFdxSharedNativeSourceDir.dir("runtime_fdx")) {
        into("libfdx-native/desktop/runtime_fdx")
    }
    into(generatedRuntimeFdxNativeResources)
}

sourceSets {
    named("main") {
        resources.srcDir(generatedRuntimeFdxNativeResources)
    }
}

tasks.named("processResources") {
    dependsOn(copyRuntimeFdxDesktopCSources)
}

dependencies {
    implementation(project(":libfdx:backends:c_shared"))

    api(project(":libfdx:framework:fdx:core"))
    api(project(":libfdx:framework:application"))
    api(project(":libfdx:framework:audio"))
    api(project(":libfdx:framework:display"))
    api(project(":libfdx:framework:files"))
    api(project(":libfdx:framework:input"))
    api(project(":libfdx:framework:graphics"))
    api(project(":libfdx:framework:assets:manager"))
    api(project(":libfdx:extensions:graphics:gl:core"))
    api(project(":libfdx:extensions:graphics:vulkan:core"))
    api(libs.teavm.interop)

    runtimeOnly(project(":libfdx:framework:fdx:platform:shared"))
    runtimeOnly(project(":libfdx:framework:fdx:platform:desktop"))
    runtimeOnly("org.lwjgl:lwjgl-openal:${libs.versions.lwjgl.get()}:natives-windows")
    runtimeOnly("org.lwjgl:lwjgl-openal:${libs.versions.lwjgl.get()}:natives-linux")
    runtimeOnly("org.lwjgl:lwjgl-openal:${libs.versions.lwjgl.get()}:natives-macos")
    runtimeOnly("org.lwjgl:lwjgl-openal:${libs.versions.lwjgl.get()}:natives-macos-arm64")

    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.named("sourcesJar") {
    dependsOn(copyRuntimeFdxDesktopCSources)
}
