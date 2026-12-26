import org.gradle.api.artifacts.component.ModuleComponentIdentifier

plugins {
    id("libfdx.java-library")
    id("libfdx.junit")
}

libfdxArtifact("backend_web")

dependencies {
    implementation(libs.teavm.tooling)
    implementation(libs.teavm.classlib)
    implementation(project(":libfdx:tools:font"))

    api(project(":libfdx:framework:fdx:core"))
    api(project(":libfdx:framework:application"))
    api(project(":libfdx:framework:display"))
    api(project(":libfdx:framework:files"))
    api(project(":libfdx:framework:graphics"))
    api(project(":libfdx:framework:assets:loaders"))
    api(project(":libfdx:framework:ui-kit"))
    // The web compiler binds model worker defaults only in applications using G3D.
    compileOnly(project(":libfdx:framework:g3d"))
    compileOnly(project(":libfdx:extensions:graphics:meshoptimizer:core"))

    runtimeOnly(project(":libfdx:framework:fdx:platform:web"))

    implementation(libs.teavm.jso)
    implementation(libs.teavm.jso.apis)
    implementation(libs.teavm.jso.impl)
    implementation("org.teavm:teavm-platform:${libs.versions.teavm.get()}")
    compileOnly(libs.teavm.core)

    testImplementation(libs.junit)
    testRuntimeOnly(libs.junit.launcher)
}

val workerResources = layout.buildDirectory.dir("generated/resources/webWorkers")
val compileWebWorkers = tasks.register<JavaExec>("compileWebWorkers") {
    description = "Builds the bundled preparation and model LOD workers with WebBuilder."
    val main = sourceSets.main.get()
    // Include compile-only model code and TeaVM's runtime libraries without the resources being built.
    val libraries = configurations.runtimeClasspath.get().incoming.artifactView {
        componentFilter { it is ModuleComponentIdentifier }
    }
    classpath(main.output.classesDirs, main.compileClasspath, libraries.files)
    mainClass.set("io.github.libfdx.backend.web.WebAppTool")
    args("--workers", workerResources.get().asFile.absolutePath)
    outputs.dir(workerResources)
}

tasks.named<ProcessResources>("processResources") {
    from(compileWebWorkers)
}
