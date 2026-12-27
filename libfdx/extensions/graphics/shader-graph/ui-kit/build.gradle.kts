plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("shader_graph_ui_kit")

dependencies {
    api(project(":libfdx:framework:shader-graph:core"))
    api(project(":libfdx:framework:ui-kit"))
    implementation(project(":libfdx:framework:assets:manager"))
    implementation(project(":libfdx:framework:g3d"))
    testImplementation(libs.junit)
    testRuntimeOnly(libs.junit.launcher)
}
