plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("gl_core")

dependencies {
    api(project(":libfdx:framework:fdx:core"))
    api(project(":libfdx:framework:graphics"))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}
