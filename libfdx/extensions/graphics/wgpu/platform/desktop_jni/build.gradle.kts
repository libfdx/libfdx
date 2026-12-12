plugins {
    id("libfdx.java-library")
}

libfdxArtifact("wgpu_desktop_jni")

dependencies {
    api(project(":libfdx:extensions:graphics:wgpu:core"))
    runtimeOnly(libs.bundles.jwebgpu.desktop.jni)
}
