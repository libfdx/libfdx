plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("particles_g3d")

dependencies {
    api(project(":libfdx:extensions:graphics:particles:core"))
    api(project(":libfdx:framework:g3d"))
    testImplementation(libs.junit)
    testRuntimeOnly(libs.junit.launcher)
}
