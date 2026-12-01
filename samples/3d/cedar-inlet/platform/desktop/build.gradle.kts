plugins {
    id("io.github.libfdx")
}

val sampleProjectPath = project.path.substringBefore(":platform:")

val sampleRoot = layout.projectDirectory.dir("../..")

dependencies {
    implementation(project("$sampleProjectPath:core"))
    implementation(project(":libfdx:backends:desktop"))
    runtimeOnly(project(":libfdx:extensions:graphics:gl:platform:desktop"))
}

libfdx {
    assets(sampleRoot.dir("assets"))

    desktopJvm {
        mainClass.set("io.github.libfdx.samples.cedarinlet.desktop.CedarInletDesktopLauncher")
        forwardSystemProperty("libfdx.sample.exitAfterFrames")
        target("gl") {
            displayName.set("OpenGL")
        }
    }
}

tasks.register<JavaExec>("bakeFirImpostors") {
    group = "assets"
    description = "Assemble the fir bough from scanned shoots and bake the matching relightable crown views."
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set("io.github.libfdx.samples.cedarinlet.desktop.art.FirAtlasBaker")
    args(sampleRoot.dir("assets").asFile.absolutePath, layout.projectDirectory.dir("art").asFile.absolutePath)
}

tasks.register<JavaExec>("bakeWindRipples") {
    group = "assets"
    description = "Bake the lake's periodic wind-wave slopes and subpixel roughness."
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set("io.github.libfdx.samples.cedarinlet.desktop.art.WindRippleBaker")
    args(sampleRoot.file("assets/water/wind-ripples.png").asFile.absolutePath)
}

tasks.register<JavaExec>("bakeBasinCover") {
    group = "assets"
    description = "Extract the basin forest cover from the registered orthoimage."
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set("io.github.libfdx.samples.cedarinlet.desktop.art.BasinCoverBaker")
    args(sampleRoot.dir("assets").asFile.absolutePath)
}

tasks.register<JavaExec>("bakeCloudVolume") {
    group = "assets"
    description = "Bake periodic cumulus density and the two solar transmission fields."
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set("io.github.libfdx.samples.cedarinlet.desktop.art.CloudVolumeBaker")
    args(sampleRoot.file("assets/sky/cloud-density.png").asFile.absolutePath)
}
