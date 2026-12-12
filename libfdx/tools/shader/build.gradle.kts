plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("tools_shader")

dependencies {
    implementation(project(":libfdx:framework:graphics"))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}
