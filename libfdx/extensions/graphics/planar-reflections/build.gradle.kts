plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("graphics_planar_reflections")

dependencies {
    api(project(":libfdx:framework:camera"))
    api(project(":libfdx:framework:graphics"))
    api(project(":libfdx:framework:math"))
    testImplementation(libs.junit)
    testRuntimeOnly(libs.junit.launcher)
}
