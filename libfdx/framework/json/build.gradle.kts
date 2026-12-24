plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("json")

dependencies {
    api(project(":libfdx:framework:fdx:core"))
    api(project(":libfdx:framework:collections"))
    testImplementation(libs.junit)
    testRuntimeOnly(libs.junit.launcher)
}
