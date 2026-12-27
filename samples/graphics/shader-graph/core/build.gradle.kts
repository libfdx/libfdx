plugins {
    id("java-library")
}

java {
    sourceCompatibility = JavaVersion.toVersion(25)
    targetCompatibility = JavaVersion.toVersion(25)
}

base {
    archivesName.set("sample_shader_graph_core")
}

dependencies {
    api(project(":libfdx:framework:shader-graph:core"))
    api(project(":libfdx:framework:application"))
    implementation(project(":libfdx:framework:assets:manager"))
    api(project(":libfdx:framework:g3d"))
    implementation(project(":libfdx:framework:input"))
}

tasks.register<JavaExec>("shader_graph_sample_generate_asset") {
    group = "sample"
    description = "Generates all Java-authored example .fdxgraph files in this module's build directory."
    dependsOn(tasks.named("classes"))
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("io.github.libfdx.samples.shadergraph.ShaderGraphSampleGraphs")
    args(layout.buildDirectory.dir("generated-shader-graphs")
            .get().asFile.absolutePath)
}
