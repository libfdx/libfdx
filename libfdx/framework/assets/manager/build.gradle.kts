plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("asset_manager")

dependencies {
    api(project(":libfdx:framework:application"))
    api(project(":libfdx:framework:assets:loaders"))
    api(project(":libfdx:framework:g2d"))
    implementation(project(":libfdx:extensions:audio:loaders"))
    testImplementation(project(":libfdx:framework:g3d"))
    testImplementation(project(":libfdx:extensions:tiled:core"))
    testImplementation(libs.junit)
    testRuntimeOnly(libs.junit.launcher)
}
