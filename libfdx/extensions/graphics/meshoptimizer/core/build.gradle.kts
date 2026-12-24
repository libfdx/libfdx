plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("meshoptimizer_core")

dependencies {
    api(project(":libfdx:framework:g3d"))
    testImplementation(libs.junit)
    testRuntimeOnly(libs.junit.launcher)
}
