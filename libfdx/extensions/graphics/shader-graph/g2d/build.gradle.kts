plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("shader_graph_g2d")

dependencies {
    api(project(":libfdx:framework:shader-graph:runtime"))
    api(project(":libfdx:framework:g2d"))
    testImplementation(libs.junit)
    testRuntimeOnly(libs.junit.launcher)
}
