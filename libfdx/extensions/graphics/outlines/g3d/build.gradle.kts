plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("outlines_g3d")

dependencies {
    api(project(":libfdx:framework:g3d"))
    testImplementation(libs.junit)
    testRuntimeOnly(libs.junit.launcher)
}
