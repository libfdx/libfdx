plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("vulkan_core")

dependencies {
    api(project(":libfdx:framework:fdx:core"))
    api(project(":libfdx:framework:graphics"))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}
