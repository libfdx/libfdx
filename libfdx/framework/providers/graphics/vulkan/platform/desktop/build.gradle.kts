plugins {
    id("libfdx.java-library")
}

libfdxArtifact("vulkan_desktop")

dependencies {
    api(project(":libfdx:framework:providers:graphics:vulkan:core"))
    runtimeOnly(libs.lwjgl.vulkan)
}
