plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("tools_texturepacker")

dependencies {
    api(project(":libfdx:framework:assets:loaders"))
    testImplementation(libs.junit)
    testRuntimeOnly(libs.junit.launcher)
}
