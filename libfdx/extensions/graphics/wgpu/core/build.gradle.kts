plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("wgpu_core")

dependencies {
    api(project(":libfdx:framework:fdx:core"))
    api(project(":libfdx:framework:graphics"))
    compileOnlyApi(libs.jwebgpu.core)
    compileOnly(libs.jwebgpu.jni)
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.jwebgpu.core)
    testRuntimeOnly(libs.junit.platform.launcher)
}
