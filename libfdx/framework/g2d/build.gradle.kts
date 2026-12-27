plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("g2d")

dependencies {
    api(project(":libfdx:framework:graphics"))
    api(project(":libfdx:framework:assets:loaders"))
    api(project(":libfdx:framework:collections"))
    implementation(project(":libfdx:framework:fdx:core"))
    // Resolve the integration test dependency after the manager's production loaders.
    testImplementation(provider { project(":libfdx:framework:assets:manager") })
    testImplementation(libs.junit)
    testRuntimeOnly(libs.junit.launcher)
}
