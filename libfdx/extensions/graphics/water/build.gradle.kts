plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("graphics_water")

dependencies {
    api(project(":libfdx:framework:graphics"))
    testImplementation(libs.junit)
    testRuntimeOnly(libs.junit.launcher)
}
