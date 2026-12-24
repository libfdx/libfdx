plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("map_streaming")

dependencies {
    api(project(":libfdx:framework:maps"))
    api(project(":libfdx:framework:assets:manager"))
    testImplementation(libs.junit)
    testRuntimeOnly(libs.junit.launcher)
}
