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

tasks.register<JavaExec>("bakeShoreStones") {
    group = "assets"
    description = "Trim the scanned rocks to their ground contact at all three levels of detail."
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set("io.github.libfdx.samples.cedarinlet.desktop.art.ShoreStoneBaker")
    args(layout.projectDirectory.file("art/shore-stones-full.bin").asFile.absolutePath,
            sampleRoot.file("assets/terrain/shore-stones.bin").asFile.absolutePath)
}

tasks.register<JavaExec>("bakeBasinCover") {
    group = "assets"
    description = "Bake forest habitat from the orthoimage and canopy closure from the planted trees."
    dependsOn("bakeShoreStones")
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set("io.github.libfdx.samples.cedarinlet.desktop.art.BasinCoverBaker")
    args(sampleRoot.dir("assets").asFile.absolutePath)
}

tasks.register<JavaExec>("bakeMeadowGrass") {
    group = "assets"
    description = "Place scanned talus and rooted grass stands on the surveyed basin around the planted forest."
    dependsOn("bakeBasinCover")
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set("io.github.libfdx.samples.cedarinlet.world.MeadowGrassBaker")
    args(sampleRoot.dir("assets/terrain").asFile.absolutePath)
    maxHeapSize = "2g"
}

tasks.register<JavaExec>("bakeHeadwall") {
    group = "assets"
    description = "Bake the periodic cliff-face gradients and lightness for the alpine basin."
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set("io.github.libfdx.samples.cedarinlet.desktop.art.HeadwallBaker")
    args(layout.projectDirectory.file("art/alpine-headwall.jpg").asFile.absolutePath,
            sampleRoot.file("assets/terrain/alpine-headwall.png").asFile.absolutePath)
}

tasks.register<JavaExec>("bakeCloudVolume") {
    group = "assets"
    description = "Bake periodic cumulus density and the two solar transmission fields."
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set("io.github.libfdx.samples.cedarinlet.desktop.art.CloudVolumeBaker")
    args(sampleRoot.file("assets/sky/cloud-density.png").asFile.absolutePath)
}

tasks.register<JavaExec>("bakeSurfaceHeights") {
    group = "assets"
    description = "Bake the Cedar Inlet surface heights, pebble and timber lighting, and sawn end grain."
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set("io.github.libfdx.samples.cedarinlet.desktop.art.SurfaceHeightBaker")
    args(layout.buildDirectory.dir("height-scans").get().asFile.absolutePath,
            sampleRoot.file("assets/terrain/surface-heights.png").asFile.absolutePath)
}

tasks.register<JavaExec>("bakeShoreShaders") {
    group = "assets"
    description = "Compile Cedar Inlet's shoreline stages and shared reflection for web startup."
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set("io.github.libfdx.samples.cedarinlet.desktop.art.ShoreShaderBaker")
    args(sampleRoot.dir("assets").asFile.absolutePath)
}
