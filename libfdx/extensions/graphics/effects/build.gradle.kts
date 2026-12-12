plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("graphics_effects")

dependencies {
    api(project(":libfdx:framework:graphics"))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}
