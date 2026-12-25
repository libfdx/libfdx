plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("graphics_terrain")

dependencies {
    api(project(":libfdx:framework:math"))
    testImplementation(libs.junit)
    testRuntimeOnly(libs.junit.launcher)
}
