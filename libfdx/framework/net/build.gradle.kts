plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("net")

dependencies {
    api(project(":libfdx:framework:fdx:core"))
    testImplementation(libs.junit)
    testRuntimeOnly(libs.junit.launcher)
}
