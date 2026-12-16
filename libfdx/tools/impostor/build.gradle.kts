plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("tools_impostor")

dependencies {
    api(project(":libfdx:framework:g3d"))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}
