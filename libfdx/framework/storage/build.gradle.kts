plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("storage")

dependencies {
    api(project(":libfdx:framework:fdx:core"))
    api(project(":libfdx:framework:files"))
    api(project(":libfdx:framework:json"))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}
