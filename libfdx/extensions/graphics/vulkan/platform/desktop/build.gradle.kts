plugins {
    id("libfdx.java-library")
}

libfdxArtifact("vulkan_desktop")

dependencies {
    api(project(":libfdx:extensions:graphics:vulkan:core"))
    runtimeOnly(libs.lwjgl.vulkan)
}
