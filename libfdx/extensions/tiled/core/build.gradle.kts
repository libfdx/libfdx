plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("tiled")

dependencies {
    api(project(":libfdx:framework:collections"))
    api(project(":libfdx:framework:fdx:core"))
    api(project(":libfdx:framework:assets:manager"))
    api(project(":libfdx:framework:json"))
    testImplementation(libs.junit)
    testRuntimeOnly(libs.junit.launcher)
}
