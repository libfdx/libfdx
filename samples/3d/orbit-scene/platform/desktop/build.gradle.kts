plugins {
    id("io.github.libfdx")
}

val sampleProjectPath = project.path.substringBefore(":platform:")

val sampleRoot = layout.projectDirectory.dir("../..")
val appAssets = sampleRoot.dir("assets")

sourceSets.main {
    resources.srcDir(appAssets)
}

dependencies {
    implementation(project("$sampleProjectPath:core"))
    implementation(project(":libfdx:backends:desktop"))
    runtimeOnly(project(":libfdx:framework:providers:graphics:gl:platform:desktop"))
}

libfdx {
    assets(appAssets)

    desktopJvm {
        mainClass.set("io.github.libfdx.samples.orbitscene.desktop.OrbitSceneDesktopLauncher")
        forwardSystemProperty("libfdx.sample.exitAfterFrames")
        target("gl") {
            displayName.set("OpenGL")
        }
    }
}
