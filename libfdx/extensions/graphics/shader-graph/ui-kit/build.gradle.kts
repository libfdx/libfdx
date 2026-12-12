plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("shader_graph_ui_kit")

dependencies {
    api(project(":libfdx:extensions:graphics:shader-graph:core"))
    api(project(":libfdx:framework:ui-kit"))
    implementation(project(":libfdx:framework:g3d"))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}
