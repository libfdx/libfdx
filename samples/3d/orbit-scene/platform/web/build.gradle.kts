plugins {
    id("io.github.libfdx")
}

val sampleProjectPath = project.path.substringBefore(":platform:")

val sampleRoot = layout.projectDirectory.dir("../..")

dependencies {
    implementation(project("$sampleProjectPath:core"))
    implementation(project(":libfdx:backends:web"))
    implementation(project(":libfdx:framework:providers:graphics:gl:platform:web"))
}

libfdx {
    assets(sampleRoot.dir("assets"))

    web {
        mainClass.set("io.github.libfdx.samples.orbitscene.web.OrbitSceneWebLauncher")
        htmlTitle.set("Orbit Scene")
        canvasId.set("libfdx-canvas")
        htmlWidth.set(0)
        htmlHeight.set(0)
        target("webgl") {
            buildDescription.set("Builds the Orbit Scene WebGL application.")
        }
    }
}
