plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("graphics_impostors")

dependencies {
    testImplementation(libs.junit)
    testRuntimeOnly(libs.junit.launcher)
}
