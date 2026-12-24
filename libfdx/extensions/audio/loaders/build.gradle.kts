plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("audio_loaders")

dependencies {
    api(project(":libfdx:framework:audio"))
    api(project(":libfdx:framework:assets:manager"))
    testImplementation(libs.junit)
    testRuntimeOnly(libs.junit.launcher)
}
