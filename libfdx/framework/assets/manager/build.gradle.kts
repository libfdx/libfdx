plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("asset_manager")

dependencies {
    api(project(":libfdx:framework:fdx:core"))
    api(project(":libfdx:framework:files"))
    testImplementation(libs.junit)
    testRuntimeOnly(libs.junit.launcher)
}
