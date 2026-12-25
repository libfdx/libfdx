plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("graphics_wind")

dependencies {
    api(project(":libfdx:framework:graphics"))
    testImplementation(libs.junit)
    testRuntimeOnly(libs.junit.launcher)
}
