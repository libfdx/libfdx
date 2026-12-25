plugins {
    id("libfdx.java-library")
}

libfdxArtifact("wgpu_desktop_ffm")

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
    }
}

val localNatives = gradle.includedBuilds.find { it.name == "jWebGPU" }?.let {
    val dawn = System.getProperty("libfdx.test.nativeWgpuAsync") == "true" &&
        System.getProperty("libfdx.test.wgpuLoader", "DAWN") == "DAWN"
    fileTree(it.projectDir.resolve("webgpu/bindings/ffm/build/classifiers")) {
        include(if (dawn) "*-dawn.jar" else "*-wgpu.jar")
        exclude("android-*")
    }
}

dependencies {
    api(project(":libfdx:framework:providers:graphics:wgpu:core"))
    compileOnly(libs.jwebgpu.core)
    runtimeOnly(libs.jwebgpu.ffm)
    runtimeOnly(variantOf(libs.jwebgpu.ffm) { classifier("windows-x86_64-wgpu") })
    runtimeOnly(variantOf(libs.jwebgpu.ffm) { classifier("linux-x86_64-wgpu") })
    runtimeOnly(variantOf(libs.jwebgpu.ffm) { classifier("macos-x86_64-wgpu") })
    runtimeOnly(variantOf(libs.jwebgpu.ffm) { classifier("macos-aarch64-wgpu") })
    if (localNatives != null) runtimeOnly(localNatives)
}
