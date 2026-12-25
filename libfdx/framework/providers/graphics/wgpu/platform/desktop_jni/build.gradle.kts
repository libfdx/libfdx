plugins {
    id("libfdx.java-library")
}

libfdxArtifact("wgpu_desktop_jni")

val localNatives = gradle.includedBuilds.find { it.name == "jWebGPU" }?.let {
    val dawn = System.getProperty("libfdx.test.nativeWgpuAsync") == "true" &&
        System.getProperty("libfdx.test.wgpuLoader", "DAWN") == "DAWN"
    fileTree(it.projectDir.resolve("webgpu/bindings/jni/build/classifiers")) {
        include(if (dawn) "*-dawn.jar" else "*-wgpu.jar")
        exclude("android-*")
    }
}

dependencies {
    api(project(":libfdx:framework:providers:graphics:wgpu:core"))
    runtimeOnly(libs.jwebgpu.jni)
    runtimeOnly(variantOf(libs.jwebgpu.jni) { classifier("windows-x86_64-wgpu") })
    runtimeOnly(variantOf(libs.jwebgpu.jni) { classifier("linux-x86_64-wgpu") })
    runtimeOnly(variantOf(libs.jwebgpu.jni) { classifier("macos-x86_64-wgpu") })
    runtimeOnly(variantOf(libs.jwebgpu.jni) { classifier("macos-aarch64-wgpu") })
    if (localNatives != null) runtimeOnly(localNatives)
}
