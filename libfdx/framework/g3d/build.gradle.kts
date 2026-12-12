plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("g3d")

dependencies {
    api(project(":libfdx:framework:collections"))
    api(project(":libfdx:framework:graphics"))
    api(project(":libfdx:extensions:graphics:shader-graph:runtime"))
    api(project(":libfdx:framework:camera"))
    api(project(":libfdx:framework:math"))
    api(project(":libfdx:framework:json"))
    api(project(":libfdx:framework:assets:manager"))
    api(project(":libfdx:framework:assets:loaders"))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}
