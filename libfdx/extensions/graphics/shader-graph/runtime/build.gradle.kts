plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("shader_graph_runtime")

// Provider-neutral runtime; checked transitively with its framework consumers.
extra["libfdx.portable"] = true

dependencies {
    api(project(":libfdx:extensions:graphics:shader-graph:core"))
    api(project(":libfdx:framework:graphics"))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}
