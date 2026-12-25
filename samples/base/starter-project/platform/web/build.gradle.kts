plugins {
    id("io.github.libfdx")
}

java {
    sourceCompatibility = JavaVersion.toVersion(25)
    targetCompatibility = JavaVersion.toVersion(25)
}

base {
    archivesName.set("sample_base_starter_project_web")
}

val sampleProjectPath = project.path.substringBefore(":platform:")
val sampleRoot = layout.projectDirectory.dir("../..")

dependencies {
    implementation(project("$sampleProjectPath:core"))
    implementation(libs.teavm.jso)
    implementation(libs.teavm.jso.apis)
    implementation(libs.teavm.jso.impl)
    implementation(project(":libfdx:backends:web"))
    implementation(project(":libfdx:framework:providers:graphics:gl:platform:web"))
    implementation(project(":libfdx:framework:providers:graphics:wgpu:platform:web"))
}

libfdx {
    assets(sampleRoot.dir("assets"))

    web {
        mainClass.set("io.github.libfdx.samples.starter.web.StarterProjectWebLauncher")
        htmlTitle.set("libFDX Starter Project")
        canvasId.set("libfdx-canvas")
        htmlWidth.set(0)
        htmlHeight.set(0)

        target("webgl") {
            buildDescription.set("Builds the Starter Project with WebGL.")
            runDescription.set("Builds and serves the Starter Project with WebGL.")
        }
        target("webgpu") {
            defaultPath.set("/?graphics=webgpu")
            buildDescription.set("Builds the Starter Project with WebGPU.")
            runDescription.set("Builds and serves the Starter Project with WebGPU.")
        }
    }
}
