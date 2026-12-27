plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("g3d")

dependencies {
    api(project(":libfdx:framework:collections"))
    api(project(":libfdx:framework:graphics"))
    api(project(":libfdx:framework:shader-graph:runtime"))
    api(project(":libfdx:framework:camera"))
    api(project(":libfdx:framework:math"))
    api(project(":libfdx:framework:json"))
    api(project(":libfdx:framework:assets:loaders"))
    // Resolve the integration test dependency after the manager's production loaders.
    testImplementation(provider { project(":libfdx:framework:assets:manager") })
    testImplementation(libs.junit)
    testRuntimeOnly(libs.junit.launcher)
}
