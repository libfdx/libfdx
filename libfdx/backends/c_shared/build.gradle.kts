import org.gradle.api.tasks.Copy

plugins {
    id("libfdx.java-library")
}

libfdxArtifact("backend_c_shared")

val runtimeFdxSharedNativeSourceDir =
    rootProject.layout.projectDirectory.dir("libfdx/framework/fdx/platform/shared/src/main/cpp")
val generatedRuntimeFdxSharedNativeResources =
    layout.buildDirectory.dir("generated/resources/runtimeFdxSharedNative")

val copyRuntimeFdxSharedNativeResources =
    tasks.register<Copy>("copy_runtime_fdx_shared_native_resources") {
        group = "libfdx native"
        description = "Copies shared native resources into backend_c_shared resources."
        from(runtimeFdxSharedNativeSourceDir.dir("common/native_optimizations")) {
            into("libfdx-native/shared/native_optimizations")
        }
        from(runtimeFdxSharedNativeSourceDir.dir("common/stb")) {
            into("libfdx-native/shared/stb")
        }
        into(generatedRuntimeFdxSharedNativeResources)
    }

sourceSets {
    named("main") {
        resources.srcDir(generatedRuntimeFdxSharedNativeResources)
    }
}

tasks.named("processResources") {
    dependsOn(copyRuntimeFdxSharedNativeResources)
}

dependencies {
    api(libs.teavm.tooling)
    api(libs.teavm.classlib)
}

tasks.named("sourcesJar") {
    dependsOn(copyRuntimeFdxSharedNativeResources)
}
