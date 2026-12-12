plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("fdx")

dependencies {
    api(project(":libfdx:framework:collections"))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}
