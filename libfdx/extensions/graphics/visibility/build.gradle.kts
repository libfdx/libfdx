plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("graphics_visibility")

dependencies {
    api(project(":libfdx:framework:g3d"))
    testImplementation(libs.junit)
    testRuntimeOnly(libs.junit.launcher)
}
