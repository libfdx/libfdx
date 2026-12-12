plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("webrtc_core")

dependencies {
    api(project(":libfdx:framework:collections"))
    api(project(":libfdx:framework:net"))
    api(project(":libfdx:framework:json"))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}
