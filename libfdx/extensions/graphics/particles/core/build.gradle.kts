plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("particles_core")

dependencies {
    api(project(":libfdx:framework:graphics"))
    testImplementation(libs.junit)
    testRuntimeOnly(libs.junit.launcher)
}
