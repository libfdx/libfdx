plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("input")

dependencies {
    api(project(":libfdx:framework:fdx:core"))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}
