plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("json")

dependencies {
    api(project(":libfdx:framework:fdx:core"))
    api(project(":libfdx:framework:collections"))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}
