plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("camera")

dependencies {
    api(project(":libfdx:framework:graphics"))
    api(project(":libfdx:framework:math"))
    api(project(":libfdx:framework:fdx:core"))
    api(project(":libfdx:framework:input"))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}
